<template>
  <section class="saved-views" role="group" aria-label="Saved views">
    <div class="saved-views-row">
      <div class="saved-views-field">
        <label class="field-label saved-views-label" for="saved-view-select">Saved views</label>
        <select id="saved-view-select" ref="selectElement" v-model="selectedId" class="filter-select saved-views-select"
          :disabled="loading">
          <option value="">Choose a saved view</option>
          <option v-for="view in views" :key="view.id" :value="String(view.id)">{{ view.name }}</option>
        </select>
      </div>
      <button type="button" class="button button-secondary saved-views-action" :disabled="!canApply"
        @click="applySelectedView">Apply view</button>
      <button ref="deleteButton" type="button" class="button button-secondary saved-views-action"
        :disabled="!canDelete" @click="deleteSelectedView">Delete view</button>
      <div class="saved-views-field">
        <label class="field-label saved-views-label" for="saved-view-name">View name</label>
        <input id="saved-view-name" v-model="nameInput" class="filter-input saved-views-input" type="text" />
      </div>
      <button ref="saveButton" type="button" class="button button-primary saved-views-action"
        :disabled="saving" @click="saveView">Save view</button>
    </div>
    <p v-if="loading" class="inline-state saved-views-loading" role="status">Loading saved views…</p>
    <div v-if="loadError" class="form-error saved-views-load-error" role="alert">
      <span>{{ loadError }}</span>
      <button type="button" class="button button-secondary" @click="loadViews">Retry</button>
    </div>
    <p v-if="alertMessage" class="form-error saved-views-alert" role="alert">{{ alertMessage }}</p>
    <p v-if="statusMessage" class="saved-views-status" role="status">{{ statusMessage }}</p>
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError } from '../../api/client'
import type { SavedViewKind, SavedViewResponse } from '../../api/types'
import { flightlogApi } from '../../services/flightlogApi'
import { useAuthStore } from '../../stores/auth'
import { fetchAllPages } from '../resources/resourcePaging'
import {
  buildSavedViewRequest,
  deleteCachedSavedView,
  getCachedSavedViews,
  getSelectedSavedViewId,
  savedViewRouteQuery,
  setCachedSavedViews,
  setSelectedSavedViewId,
  sortSavedViews,
  upsertCachedSavedView,
} from './savedViews'

const props = defineProps<{ kind: SavedViewKind }>()

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const views = ref<SavedViewResponse[]>([])
const selectedId = ref('')
const nameInput = ref('')
const loading = ref(false)
const loadError = ref('')
const saving = ref(false)
const deleting = ref(false)
const alertMessage = ref('')
const statusMessage = ref('')
const selectElement = ref<HTMLSelectElement | null>(null)
const deleteButton = ref<HTMLButtonElement | null>(null)
const saveButton = ref<HTMLButtonElement | null>(null)
let loadGeneration = 0
let active = true

const selectedView = computed(() => views.value.find((view) => String(view.id) === selectedId.value))
const canApply = computed(() => selectedView.value !== undefined && !loading.value && !loadError.value)
const canDelete = computed(() => selectedView.value !== undefined && !loading.value && !loadError.value
  && !deleting.value)

function currentUserId(): number {
  return auth.session?.userId ?? 0
}

function restoreSelection(userId: number, kind: SavedViewKind): void {
  const selected = getSelectedSavedViewId(userId, kind)
  if (selected !== undefined && views.value.some((view) => view.id === selected)) {
    selectedId.value = String(selected)
    return
  }
  selectedId.value = ''
  setSelectedSavedViewId(userId, kind, undefined)
}

async function loadViews(): Promise<void> {
  const generation = ++loadGeneration
  const userId = currentUserId()
  const kind = props.kind
  const cached = getCachedSavedViews(userId, kind)
  if (cached) {
    views.value = cached
    loading.value = false
    loadError.value = ''
    restoreSelection(userId, kind)
    return
  }
  loading.value = true
  loadError.value = ''
  try {
    const loaded = await fetchAllPages((page) => flightlogApi.savedViews.list(kind, page))
    if (!active || generation !== loadGeneration || props.kind !== kind) return
    const sorted = sortSavedViews(loaded)
    setCachedSavedViews(userId, kind, sorted)
    views.value = sorted
    restoreSelection(userId, kind)
  } catch (cause) {
    if (!active || generation !== loadGeneration || props.kind !== kind) return
    views.value = []
    selectedId.value = ''
    loadError.value = cause instanceof ApiError ? cause.message : 'Unable to load saved views.'
  } finally {
    if (active && generation === loadGeneration && props.kind === kind) loading.value = false
  }
}

async function focusControl(control: HTMLButtonElement | HTMLSelectElement | null): Promise<void> {
  await nextTick()
  if (active) control?.focus()
}

async function applySelectedView(): Promise<void> {
  const view = selectedView.value
  if (!view || !canApply.value) return
  alertMessage.value = ''
  statusMessage.value = ''
  await router.replace({ query: savedViewRouteQuery(view) })
}

async function saveView(): Promise<void> {
  if (saving.value) return
  alertMessage.value = ''
  statusMessage.value = ''
  const trimmedName = nameInput.value.trim()
  if (trimmedName === '') {
    alertMessage.value = 'View name is required.'
    await focusControl(saveButton.value)
    return
  }
  const userId = currentUserId()
  const kind = props.kind
  const request = buildSavedViewRequest(kind, trimmedName, route.query as Record<string, unknown>)
  saving.value = true
  let saved: SavedViewResponse | null = null
  try {
    saved = await flightlogApi.savedViews.create(request)
  } catch (cause) {
    if (!active) return
    alertMessage.value = cause instanceof ApiError ? cause.message : 'Unable to save the saved view.'
  } finally {
    saving.value = false
  }
  if (!active) return
  if (!saved || props.kind !== kind) {
    await focusControl(saveButton.value)
    return
  }
  upsertCachedSavedView(userId, kind, saved)
  views.value = sortSavedViews([...views.value.filter((view) => view.id !== saved!.id), saved])
  selectedId.value = String(saved.id)
  setSelectedSavedViewId(userId, kind, saved.id)
  nameInput.value = ''
  statusMessage.value = 'View saved.'
  alertMessage.value = ''
  await focusControl(saveButton.value)
}

async function deleteSelectedView(): Promise<void> {
  const view = selectedView.value
  if (!view || !canDelete.value) return
  const userId = currentUserId()
  const kind = props.kind
  alertMessage.value = ''
  statusMessage.value = ''
  deleting.value = true
  let deleted = false
  try {
    await flightlogApi.savedViews.remove(view.id)
    deleted = true
  } catch (cause) {
    if (!active) return
    alertMessage.value = cause instanceof ApiError ? cause.message : 'Unable to delete the saved view.'
  } finally {
    deleting.value = false
  }
  if (!active) return
  if (!deleted || props.kind !== kind) {
    await focusControl(deleteButton.value)
    return
  }
  deleteCachedSavedView(userId, kind, view.id)
  views.value = views.value.filter((item) => item.id !== view.id)
  selectedId.value = ''
  setSelectedSavedViewId(userId, kind, undefined)
  statusMessage.value = 'View deleted.'
  alertMessage.value = ''
  await focusControl(selectElement.value)
}

watch(selectedId, (value) => {
  const id = Number(value)
  setSelectedSavedViewId(currentUserId(), props.kind,
    value !== '' && Number.isSafeInteger(id) ? id : undefined)
})

watch(() => props.kind, () => {
  selectedId.value = ''
  views.value = []
  nameInput.value = ''
  alertMessage.value = ''
  statusMessage.value = ''
  void loadViews()
})

onMounted(() => {
  void loadViews()
})

onBeforeUnmount(() => {
  active = false
  loadGeneration++
})
</script>
