<template>
  <section class="attachments-section" :aria-labelledby="headingId">
    <div class="section-band">
      <div><span>FILES / RECORDS</span><h2 :id="headingId">Attachments</h2></div>
    </div>
    <div class="detail-panel attachments-panel">
      <p v-if="loading" class="attachments-state" role="status">Loading attachments…</p>
      <div v-else-if="loadError" class="attachments-state form-error" role="alert">
        <p>{{ loadError }}</p>
        <button class="button button-secondary" type="button" @click="loadAttachments">Retry</button>
      </div>
      <template v-else>
        <p v-if="attachments.length === 0" class="attachments-state">No attachments.</p>
        <ul v-else class="attachments-list" aria-label="Attachment list">
          <li v-for="attachment in attachments" :key="attachment.id" class="attachments-row">
            <div class="attachments-meta">
              <span class="attachments-kind">{{ attachmentKindLabel(attachment.kind) }}</span>
              <strong class="attachments-filename">{{ attachment.filename }}</strong>
              <span class="attachments-size">{{ formatAttachmentSize(attachment.sizeBytes) }}</span>
            </div>
            <img v-if="attachment.kind === 'PHOTO' && previewUrls[attachment.id]"
              class="attachments-preview" :src="previewUrls[attachment.id]"
              :alt="`${attachment.filename} photo`" />
            <div class="attachments-actions">
              <button class="button button-secondary button-small" type="button"
                :aria-label="`Download ${attachment.filename}`" :disabled="downloadingId === attachment.id"
                @click="downloadAttachment(attachment)">Download {{ attachment.filename }}</button>
              <button v-if="canManage" class="button button-danger button-small" type="button"
                :aria-label="`Delete attachment ${attachment.filename}`"
                @click="openDeleteDialog(attachment, $event)">Delete</button>
            </div>
          </li>
        </ul>
      </template>
      <p v-if="downloadError" class="form-error" role="alert">{{ downloadError }}</p>
      <p v-if="actionStatus" class="attachments-state" role="status" aria-live="polite">{{ actionStatus }}</p>
      <div v-if="canManage" class="attachments-upload">
        <div class="attachments-upload-row">
          <label class="field-label" :for="kindId">Kind</label>
          <select :id="kindId" v-model="uploadKind" class="filter-select">
            <option v-for="kind in ATTACHMENT_KINDS" :key="kind" :value="kind">
              {{ attachmentKindLabel(kind) }}
            </option>
          </select>
          <label class="field-label" :for="fileId">Choose file</label>
          <input :id="fileId" ref="fileInput" class="attachments-file-input" type="file" @change="onFileChange" />
          <button class="button button-primary" type="button" :disabled="uploading" @click="submitUpload">
            Upload attachment
          </button>
        </div>
        <p v-if="uploadError" class="form-error" role="alert">{{ uploadError }}</p>
      </div>
    </div>

    <div v-if="deleteTarget" class="modal-backdrop" @click.self="dismissDeleteDialog">
      <section ref="deleteDialog" class="modal-panel attachments-confirm" role="alertdialog" aria-modal="true"
        :aria-labelledby="deleteTitleId" :aria-describedby="deleteDescriptionId"
        @keydown.esc.stop.prevent="dismissDeleteDialog" @keydown.tab="trapDeleteFocus">
        <header class="modal-header">
          <div><p class="eyebrow">ATTACHMENT / DELETE</p><h2 :id="deleteTitleId">Delete attachment?</h2></div>
        </header>
        <div class="modal-body">
          <p :id="deleteDescriptionId">Delete {{ deleteTarget.filename }}? This cannot be undone.</p>
          <p v-if="deleteError" class="form-error" role="alert">{{ deleteError }}</p>
          <div class="form-actions">
            <button ref="deleteCancelButton" class="button button-secondary" type="button"
              @click="dismissDeleteDialog">Cancel</button>
            <button class="button button-danger" type="button" :disabled="deleting"
              @click="confirmDeleteAttachment">Delete attachment</button>
          </div>
        </div>
      </section>
    </div>
  </section>
</template>

<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, useId, watch } from 'vue'
import { ApiError } from '../../api/client'
import type { AttachmentKind, AttachmentResponse } from '../../api/types'
import { flightlogApi } from '../../services/flightlogApi'
import { fetchAllPages } from '../resources/resourcePaging'
import { ATTACHMENT_KINDS, attachmentKindLabel, formatAttachmentSize } from './attachments'

type AttachmentTargetType = 'flights' | 'maintenance'

const props = defineProps<{
  targetType: AttachmentTargetType
  targetId: number
  canManage: boolean
}>()

const uid = useId()
const headingId = `attachments-heading-${uid}`
const kindId = `attachments-kind-${uid}`
const fileId = `attachments-file-${uid}`
const deleteTitleId = `attachments-delete-title-${uid}`
const deleteDescriptionId = `attachments-delete-description-${uid}`

const loading = ref(false)
const loadError = ref('')
const attachments = ref<AttachmentResponse[]>([])
const previewUrls = ref<Record<number, string>>({})
const uploadKind = ref<AttachmentKind>('PHOTO')
const selectedFile = ref<File | null>(null)
const fileInput = ref<HTMLInputElement | null>(null)
const uploading = ref(false)
const uploadError = ref('')
const downloadError = ref('')
const downloadingId = ref<number | null>(null)
const actionStatus = ref('')
const deleteTarget = ref<AttachmentResponse | null>(null)
const deleteDialog = ref<HTMLElement | null>(null)
const deleteCancelButton = ref<HTMLButtonElement | null>(null)
const deleteTrigger = ref<HTMLElement | null>(null)
const deleting = ref(false)
const deleteError = ref('')

let mounted = true
let loadGeneration = 0

function currentTarget(type = props.targetType, id = Number(props.targetId)): boolean {
  return mounted && props.targetType === type && Number(props.targetId) === id
}

function revokePreviews(): void {
  Object.values(previewUrls.value).forEach((url) => URL.revokeObjectURL(url))
  previewUrls.value = {}
}

async function loadPreviews(rows: AttachmentResponse[], isCurrent: () => boolean): Promise<void> {
  const previewRows = rows.filter((row) => row.kind === 'PHOTO')
  if (!previewRows.length) return
  const created: Array<[number, string]> = []
  await Promise.all(previewRows.map(async (row) => {
    try {
      const blob = await flightlogApi.attachments.content(row.contentUrl)
      if (!isCurrent()) return
      created.push([row.id, URL.createObjectURL(blob)])
    } catch {
      // A preview failure does not hide attachment metadata or downloads.
    }
  }))
  if (!isCurrent()) {
    created.forEach(([, url]) => URL.revokeObjectURL(url))
    return
  }
  const urls: Record<number, string> = {}
  created.forEach(([id, url]) => { urls[id] = url })
  previewUrls.value = urls
}

async function loadAttachments(): Promise<void> {
  const type = props.targetType
  const id = Number(props.targetId)
  const generation = ++loadGeneration
  const isCurrent = () => generation === loadGeneration && currentTarget(type, id)
  loading.value = true
  loadError.value = ''
  try {
    if (!flightlogApi.attachments) {
      attachments.value = []
      loading.value = false
      return
    }
    const rows = await fetchAllPages((page) => flightlogApi.attachments.list(type, id, page))
    if (!isCurrent()) return
    attachments.value = rows
    revokePreviews()
    loading.value = false
    void loadPreviews(rows, isCurrent)
  } catch (cause) {
    if (isCurrent()) {
      loadError.value = cause instanceof ApiError ? cause.message : 'Unable to load attachments.'
    }
  } finally {
    if (isCurrent()) loading.value = false
  }
}

function onFileChange(event: Event): void {
  const input = event.target as HTMLInputElement
  selectedFile.value = input.files?.[0] ?? null
  uploadError.value = ''
}

async function submitUpload(): Promise<void> {
  if (uploading.value) return
  if (!selectedFile.value) {
    uploadError.value = 'Choose a file first.'
    actionStatus.value = ''
    return
  }
  const file = selectedFile.value
  const kind = uploadKind.value
  const type = props.targetType
  const id = Number(props.targetId)
  const isCurrent = () => currentTarget(type, id)
  uploading.value = true
  uploadError.value = ''
  downloadError.value = ''
  actionStatus.value = ''
  try {
    await flightlogApi.attachments.upload(type, id, kind, file)
    if (!isCurrent()) return
    if (fileInput.value) fileInput.value.value = ''
    selectedFile.value = null
    actionStatus.value = 'Attachment uploaded.'
    await loadAttachments()
    if (!isCurrent()) return
    await nextTick()
    fileInput.value?.focus()
  } catch (cause) {
    if (isCurrent()) {
      uploadError.value = cause instanceof ApiError ? cause.message : 'Unable to upload attachment.'
    }
  } finally {
    if (isCurrent()) uploading.value = false
  }
}

async function downloadAttachment(attachment: AttachmentResponse): Promise<void> {
  if (downloadingId.value === attachment.id) return
  const type = props.targetType
  const id = Number(props.targetId)
  const isCurrent = () => currentTarget(type, id)
  downloadingId.value = attachment.id
  downloadError.value = ''
  try {
    const blob = await flightlogApi.attachments.content(attachment.contentUrl)
    if (!isCurrent()) return
    const objectUrl = URL.createObjectURL(blob)
    const anchor = document.createElement('a')
    anchor.href = objectUrl
    anchor.download = attachment.filename
    anchor.style.display = 'none'
    document.body.append(anchor)
    anchor.click()
    anchor.remove()
    URL.revokeObjectURL(objectUrl)
  } catch (cause) {
    if (isCurrent()) {
      downloadError.value = cause instanceof ApiError ? cause.message : 'Unable to download attachment.'
    }
  } finally {
    if (isCurrent() && downloadingId.value === attachment.id) downloadingId.value = null
  }
}

function openDeleteDialog(attachment: AttachmentResponse, event: Event): void {
  if (!props.canManage || deleting.value) return
  deleteTrigger.value = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  deleteError.value = ''
  deleteTarget.value = attachment
  void nextTick().then(() => { deleteCancelButton.value?.focus() })
}

async function dismissDeleteDialog(): Promise<void> {
  if (deleting.value) return
  deleteTarget.value = null
  deleteError.value = ''
  await nextTick()
  if (props.canManage && deleteTrigger.value?.isConnected) deleteTrigger.value.focus()
}

function deleteFocusableElements(): HTMLElement[] {
  const root = deleteDialog.value
  if (!root) return []
  return [...root.querySelectorAll<HTMLElement>(
    'a[href], button, input, select, textarea, [tabindex]:not([tabindex="-1"])',
  )].filter((element) => !(element as HTMLButtonElement).disabled
    && element.getAttribute('aria-hidden') !== 'true'
    && (element as HTMLInputElement).type !== 'hidden')
}

function trapDeleteFocus(event: KeyboardEvent): void {
  if (event.key !== 'Tab') return
  const items = deleteFocusableElements()
  if (!items.length) {
    event.preventDefault()
    return
  }
  const first = items[0]
  const last = items[items.length - 1]
  const active = document.activeElement
  if (event.shiftKey) {
    if (active === first || !deleteDialog.value?.contains(active)) {
      event.preventDefault()
      last.focus()
    }
  } else if (active === last || !deleteDialog.value?.contains(active)) {
    event.preventDefault()
    first.focus()
  }
}

function handleDeleteDocumentKeydown(event: KeyboardEvent): void {
  if (event.key !== 'Escape' || event.defaultPrevented || !deleteTarget.value) return
  event.preventDefault()
  void dismissDeleteDialog()
}

async function confirmDeleteAttachment(): Promise<void> {
  if (deleting.value || !deleteTarget.value) return
  const target = deleteTarget.value
  const type = props.targetType
  const id = Number(props.targetId)
  const isCurrent = () => currentTarget(type, id)
  deleting.value = true
  deleteError.value = ''
  actionStatus.value = ''
  try {
    await flightlogApi.attachments.remove(type, id, target.id)
    if (!isCurrent()) return
    deleteTarget.value = null
    actionStatus.value = 'Attachment deleted.'
    await loadAttachments()
    if (!isCurrent()) return
    await nextTick()
    fileInput.value?.focus()
  } catch (cause) {
    if (isCurrent()) {
      deleteError.value = cause instanceof ApiError ? cause.message : 'Unable to delete attachment.'
    }
  } finally {
    if (isCurrent()) deleting.value = false
  }
}

watch(deleteTarget, (target) => {
  if (target) document.addEventListener('keydown', handleDeleteDocumentKeydown)
  else document.removeEventListener('keydown', handleDeleteDocumentKeydown)
})

watch(() => [props.targetType, props.targetId], () => {
  loadGeneration += 1
  revokePreviews()
  attachments.value = []
  loadError.value = ''
  loading.value = false
  downloadError.value = ''
  actionStatus.value = ''
  uploading.value = false
  uploadError.value = ''
  selectedFile.value = null
  if (fileInput.value) fileInput.value.value = ''
  deleteTarget.value = null
  deleting.value = false
  deleteError.value = ''
  void loadAttachments()
})

onMounted(() => {
  void loadAttachments()
})

onBeforeUnmount(() => {
  mounted = false
  loadGeneration += 1
  revokePreviews()
  document.removeEventListener('keydown', handleDeleteDocumentKeydown)
})
</script>

<style scoped>
.attachments-panel { display: grid; gap: 12px; }
.attachments-state { margin: 0; }
.attachments-list { display: grid; gap: 10px; margin: 0; padding: 0; list-style: none; }
.attachments-row { display: flex; flex-wrap: wrap; align-items: center; gap: 12px; padding: 10px 0; border-bottom: 1px solid var(--c-edf0ec); }
.attachments-row:last-child { border-bottom: 0; }
.attachments-meta { display: grid; min-width: 160px; flex: 1; gap: 3px; }
.attachments-kind { font-family: 'DM Mono', monospace; font-size: 10px; }
.attachments-filename { font-size: 12px; overflow-wrap: anywhere; }
.attachments-size { font-size: 10px; }
.attachments-preview { width: 72px; height: 72px; border-radius: 4px; object-fit: cover; }
.attachments-actions { display: flex; flex-wrap: wrap; gap: 8px; }
.attachments-upload { display: grid; gap: 8px; padding-top: 10px; border-top: 1px solid var(--c-edf0ec); }
.attachments-upload-row { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
.attachments-file-input { font-size: 11px; }
</style>
