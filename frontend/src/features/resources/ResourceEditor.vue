<template>
  <div v-if="open" class="modal-backdrop" @click.self="$emit('close')">
    <section class="modal-panel" role="dialog" aria-modal="true" :aria-labelledby="`editor-title-${kind}`" @keydown.esc="$emit('close')">
      <header class="modal-header">
        <div><p class="eyebrow">NEW {{ resourceLabels[kind].singular.toUpperCase() }} / ENTRY</p>
          <h2 :id="`editor-title-${kind}`">{{ createHeading }}</h2></div>
        <button class="icon-button modal-close" type="button" aria-label="Close form" @click="$emit('close')"><X :size="19" /></button>
      </header>

      <form class="modal-body" novalidate @submit.prevent="submit">
        <div class="form-grid">
          <template v-if="kind === 'pilots'">
            <FormField label="Pilot name" field-id="pilot-name" :error="fieldErrors.name" required class="form-field-full">
              <input id="pilot-name" v-model.trim="form.name" class="form-control" required maxlength="120" />
            </FormField>
            <FormField label="Registration" field-id="pilot-registration" hint="Optional unique club registration.">
              <input id="pilot-registration" v-model.trim="form.registration" class="form-control" maxlength="40" />
            </FormField>
            <FormField label="Description" field-id="pilot-description" class="form-field-full">
              <textarea id="pilot-description" v-model.trim="form.description" class="form-control" maxlength="2000" />
            </FormField>
          </template>

          <template v-else-if="kind === 'models'">
            <FormField label="Assigned pilot" field-id="model-pilot" :error="fieldErrors.pilotId" required class="form-field-full">
              <select id="model-pilot" v-model.number="form.pilotId" class="form-control" required :disabled="optionsLoading || Boolean(optionsError) || duplicatePilotNames">
                <option value="" disabled>Select pilot</option><option v-for="pilot in pilots" :key="pilot.id" :value="pilot.id">{{ pilot.name }}</option>
              </select>
            </FormField>
            <FormField label="Model name" field-id="model-name" :error="fieldErrors.name" required>
              <input id="model-name" v-model.trim="form.name" class="form-control" required maxlength="120" />
            </FormField>
            <FormField label="Build date" field-id="model-build-date">
              <input id="model-build-date" v-model="form.buildDate" class="form-control" type="date" />
            </FormField>
            <FormField label="Type" field-id="model-type" :error="fieldErrors.type" required>
              <select id="model-type" v-model="form.type" class="form-control" required>
                <option value="" disabled>Select type</option>
                <option v-for="type in modelTypes" :key="type" :value="type">{{ humanize(type) }}</option>
              </select>
            </FormField>
            <FormField label="Status" field-id="model-status" required class="form-field-full">
              <select id="model-status" v-model="form.status" class="form-control" required>
                <option v-for="status in modelStatuses" :key="status" :value="status">{{ humanize(status) }}</option>
              </select>
            </FormField>
            <ModelImageField v-model="imageFile" input-id="model-image" />
          </template>

          <template v-else-if="kind === 'airfields'">
            <FormField label="Airfield name" field-id="airfield-name" :error="fieldErrors.name" required class="form-field-full">
              <input id="airfield-name" v-model.trim="form.name" class="form-control" required maxlength="120" />
            </FormField>
            <FormField label="Latitude" field-id="airfield-latitude" :error="fieldErrors.latitude" required>
              <input id="airfield-latitude" v-model.number="form.latitude" class="form-control" type="number" min="-90" max="90" step="any" required />
            </FormField>
            <FormField label="Longitude" field-id="airfield-longitude" :error="fieldErrors.longitude" required>
              <input id="airfield-longitude" v-model.number="form.longitude" class="form-control" type="number" min="-180" max="180" step="any" required />
            </FormField>
          </template>

          <template v-else-if="kind === 'batteries'">
            <FormField label="Assigned pilot" field-id="battery-pilot" :error="fieldErrors.pilotId" required class="form-field-full">
              <select id="battery-pilot" v-model.number="form.pilotId" class="form-control" required :disabled="optionsLoading || Boolean(optionsError) || duplicatePilotNames">
                <option value="" disabled>Select pilot</option><option v-for="pilot in pilots" :key="pilot.id" :value="pilot.id">{{ pilot.name }}</option>
              </select>
            </FormField>
            <FormField label="Battery name" field-id="battery-name" :error="fieldErrors.name" required>
              <input id="battery-name" v-model.trim="form.name" class="form-control" required maxlength="120" />
            </FormField>
            <FormField label="Cells" field-id="battery-cells" :error="fieldErrors.cellCount" required>
              <input id="battery-cells" v-model.number="form.cellCount" class="form-control" type="number" min="1" step="1" required />
            </FormField>
            <FormField label="Capacity (mAh)" field-id="battery-capacity" :error="fieldErrors.capacity" required>
              <input id="battery-capacity" v-model.number="form.capacity" class="form-control" type="number" min="0.01" step="any" required />
            </FormField>
            <FormField label="C rating" field-id="battery-c-rating" :error="fieldErrors.cRating" required>
              <input id="battery-c-rating" v-model.number="form.cRating" class="form-control" type="number" min="0.01" step="any" required />
            </FormField>
            <FormField label="Purchase date" field-id="battery-date" :error="fieldErrors.purchaseDate" required class="form-field-full">
              <input id="battery-date" v-model="form.purchaseDate" class="form-control" type="date" required />
            </FormField>
          </template>

          <template v-else>
            <FormField label="Pilot" field-id="flight-pilot" :error="fieldErrors.pilotId" required>
              <select id="flight-pilot" v-model.number="form.pilotId" class="form-control" required :disabled="optionsLoading || Boolean(optionsError) || duplicatePilotNames" @change="changeFlightPilot">
                <option :value="0" disabled>Select pilot</option><option v-for="pilot in pilots" :key="pilot.id" :value="pilot.id">{{ pilot.name }}</option>
              </select>
            </FormField>
            <FormField label="Model" field-id="flight-model" :error="fieldErrors.modelId" required>
              <select id="flight-model" v-model.number="form.modelId" class="form-control" required
                :disabled="optionsLoading || modelsLoading || Boolean(optionsError) || Boolean(modelOptionsError) || !form.pilotId || modelNameAmbiguous">
                <option :value="0" disabled>Select model</option>
                <option v-for="model in availableModels" :key="model.id" :value="model.id">{{ model.name }} · {{ humanize(model.status ?? '') }}</option>
              </select>
            </FormField>
            <FormField label="Airfield" field-id="flight-airfield" :error="fieldErrors.airfieldId" required>
              <select id="flight-airfield" v-model.number="form.airfieldId" class="form-control" required :disabled="optionsLoading || Boolean(optionsError)">
                <option :value="0" disabled>Select airfield</option><option v-for="airfield in airfields" :key="airfield.id" :value="airfield.id">{{ airfield.name }}</option>
              </select>
            </FormField>
            <FormField label="Batteries" field-id="flight-batteries" :error="fieldErrors.batteryIds" required>
              <select id="flight-batteries" v-model="form.batteryIds" class="form-control multi-select" multiple required :disabled="optionsLoading || Boolean(optionsError)">
                <option v-for="battery in availableBatteries" :key="battery.id" :value="String(battery.id)">{{ battery.name }} · {{ battery.cycles }} cycles</option>
              </select>
              <small class="field-hint">Select one or more active packs. Logging a flight does not increase cycles.</small>
            </FormField>
            <FormField label="Takeoff" field-id="flight-takeoff" :error="fieldErrors.takeoffAt" required>
              <input id="flight-takeoff" v-model="form.takeoffAt" class="form-control" type="datetime-local" required />
            </FormField>
            <FormField label="Duration (seconds)" field-id="flight-duration" :error="fieldErrors.durationSeconds" required>
              <input id="flight-duration" v-model.number="form.durationSeconds" class="form-control" type="number" min="1" step="1" required />
            </FormField>
            <FormField label="Incident / event" field-id="flight-event" class="form-field-full">
              <textarea id="flight-event" v-model.trim="form.event" class="form-control" maxlength="2000" />
            </FormField>
          </template>
        </div>

        <p v-if="optionsLoading" class="field-hint" role="status">Loading selection options…</p>
        <p v-if="optionsError" class="form-error" role="alert">{{ optionsError }}</p>
        <button v-if="optionsError" class="button button-secondary" type="button" @click="loadOptions">Retry loading options</button>
        <p v-if="kind === 'flights' && modelsLoading" class="field-hint" role="status">Loading models for the selected pilot…</p>
        <p v-if="kind === 'flights' && modelOptionsError" class="form-error" role="alert">{{ modelOptionsError }}</p>
        <button v-if="kind === 'flights' && modelOptionsError" class="button button-secondary" type="button" @click="changeFlightPilot">Retry model loading</button>
        <p v-if="kind === 'flights' && noModelsForPilot" class="field-hint" role="status">No models are associated with this pilot.</p>
        <p v-if="(kind === 'models' || kind === 'flights') && !optionsLoading && !optionsError && pilots.length === 0"
          class="field-hint" role="status">No pilot profiles are available.</p>
        <p v-if="duplicatePilotNames" class="form-error" role="alert">
          Multiple pilot profiles have the same visible name. Resolve the profile ambiguity before selecting.
        </p>
        <p v-if="kind === 'flights' && modelNameAmbiguous" class="form-error" role="alert">
          Multiple associated models have the same visible name. Resolve the model list before selecting.
        </p>
        <p v-if="formError" class="form-error" role="alert"><CircleAlert :size="16" /> {{ formError }}</p>
        <div class="form-actions">
          <button class="button button-secondary" type="button" @click="$emit('close')">Cancel</button>
          <button class="button button-primary" type="submit" :disabled="busy">
            <LoaderCircle v-if="busy" class="spin" :size="15" /><Save v-else :size="15" />
            {{ busy ? 'Saving…' : `Save ${resourceLabels[kind].singular}` }}
          </button>
        </div>
      </form>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { CircleAlert, LoaderCircle, Save, X } from '@lucide/vue'
import FormField from '../../components/FormField.vue'
import { ApiError } from '../../api/client'
import type { AirfieldResponse, BatteryResponse, ModelResponse, ModelStatus, ModelType, PilotResponse } from '../../api/types'
import { flightlogApi } from '../../services/flightlogApi'
import { useAuthStore } from '../../stores/auth'
import { activeBatteriesForPilot, pilotsUserCanManage, toBatteryIds } from '../flights/flightRules'
import ModelImageField from './ModelImageField.vue'
import { resourceLabels, type ResourceKind } from './resourceTypes'

const props = defineProps<{ open: boolean; kind: ResourceKind }>()
const emit = defineEmits<{ close: []; saved: [] }>()
const auth = useAuthStore()
const modelStatuses: ModelStatus[] = ['BUILDING', 'READY', 'MAINTENANCE_NEEDED', 'CRASHED']
const modelTypes: ModelType[] = ['PLANE', 'HELICOPTER', 'DRONE', 'OTHER']
const imageFile = ref<File | null>(null)
const createdModelId = ref<number | null>(null)
const pilots = ref<PilotResponse[]>([])
const models = ref<ModelResponse[]>([])
const batteries = ref<BatteryResponse[]>([])
const airfields = ref<AirfieldResponse[]>([])
const busy = ref(false)
const optionsLoading = ref(false)
const optionsError = ref('')
const modelsLoading = ref(false)
const modelOptionsError = ref('')
const formError = ref('')
const fieldErrors = reactive<Record<string, string>>({})
const form = reactive({ name: '', description: '', registration: '', latitude: '' as number | '',
  longitude: '' as number | '', pilotId: 0,
  buildDate: '', status: 'BUILDING' as ModelStatus, type: '' as ModelType | '', cellCount: 3, capacity: 2200, cRating: 45,
  purchaseDate: '', modelId: 0, airfieldId: 0, batteryIds: [] as string[], takeoffAt: '', durationSeconds: 300,
  event: '' })
const createHeading = computed(() => `Add ${resourceLabels[props.kind].singular}`)
const availableModels = computed(() => models.value)
const modelNameAmbiguous = computed(() => {
  const counts = new Map<string, number>()
  for (const model of availableModels.value) {
    const name = model.name ?? ''
    counts.set(name, (counts.get(name) ?? 0) + 1)
  }
  return [...counts.values()].some((count) => count > 1)
})
const noModelsForPilot = computed(() => props.kind === 'flights' && Boolean(form.pilotId)
  && !modelsLoading.value && !modelOptionsError.value && models.value.length === 0)
const availableBatteries = computed(() => activeBatteriesForPilot(batteries.value, form.pilotId))
const duplicatePilotNames = computed(() => {
  const names = pilots.value.map((pilot) => pilot.name ?? '')
  return new Set(names).size !== names.length
})

function humanize(value: string): string {
  return value.replaceAll('_', ' ').toLowerCase().replace(/(^| )\w/g, (letter) => letter.toUpperCase())
}

function resetForm(): void {
  Object.assign(form, { name: '', description: '', registration: '', latitude: '', longitude: '', pilotId: 0,
    buildDate: '', status: 'BUILDING', type: '', cellCount: 3, capacity: 2200, cRating: 45, purchaseDate: '',
    modelId: 0, airfieldId: 0, batteryIds: [], takeoffAt: new Date(Date.now() - new Date().getTimezoneOffset() * 60_000)
      .toISOString().slice(0, 16), durationSeconds: 300, event: '' })
  Object.keys(fieldErrors).forEach((key) => delete fieldErrors[key])
  formError.value = ''
  optionsError.value = ''
  optionsLoading.value = false
  modelsLoading.value = false
  modelOptionsError.value = ''
  imageFile.value = null
  createdModelId.value = null
}

async function loadOptions(): Promise<void> {
  if (props.kind === 'pilots' || props.kind === 'airfields') return
  optionsLoading.value = true
  optionsError.value = ''
  try {
    const allPages = async <T,>(loadPage: (page: number) => Promise<{ content: T[]; totalPages: number }>): Promise<T[]> => {
      const first = await loadPage(0)
      const content = [...first.content]
      for (let page = 1; page < first.totalPages; page++) content.push(...(await loadPage(page)).content)
      return content
    }
    pilots.value = pilotsUserCanManage(await allPages((page) => flightlogApi.pilots.list(page)),
      auth.session?.userId, auth.role)
    if (props.kind === 'models') {
      models.value = await allPages((page) => flightlogApi.models.list(page))
    }
    if (props.kind === 'flights') {
      airfields.value = await allPages((page) => flightlogApi.airfields.list(page))
      batteries.value = await allPages((page) => flightlogApi.batteries.list(page))
    }
  } finally {
    optionsLoading.value = false
  }
}

async function changeFlightPilot(): Promise<void> {
  form.modelId = 0
  form.batteryIds = []
  models.value = []
  modelOptionsError.value = ''
  const pilotId = form.pilotId
  if (!pilotId) {
    modelsLoading.value = false
    return
  }
  modelsLoading.value = true
  try {
    const allPages = async (): Promise<ModelResponse[]> => {
      const first = await flightlogApi.models.list(0, 20, pilotId)
      const content = [...first.content]
      for (let page = 1; page < first.totalPages; page++) {
        content.push(...(await flightlogApi.models.list(page, 20, pilotId)).content)
      }
      return content
    }
    const results = await allPages()
    if (form.pilotId === pilotId) models.value = results
  } catch (cause) {
    if (form.pilotId === pilotId) {
      modelOptionsError.value = cause instanceof ApiError ? cause.message : 'Could not load models for this pilot.'
    }
  } finally {
    if (form.pilotId === pilotId) modelsLoading.value = false
  }
}

async function saveModel(): Promise<boolean> {
  if (createdModelId.value === null) {
    const model = await flightlogApi.models.create({ pilotId: form.pilotId, name: form.name,
      buildDate: form.buildDate || undefined, status: form.status, type: form.type as ModelType })
    createdModelId.value = model.id ?? null
  }
  if (!imageFile.value || createdModelId.value === null) return true
  try {
    await flightlogApi.models.uploadImage(createdModelId.value, imageFile.value)
    return true
  } catch (cause) {
    const reason = cause instanceof ApiError ? cause.message : 'Unexpected error.'
    formError.value = `The model was saved, but its image could not be uploaded: ${reason} `
      + 'Choose another image and save again, or close this form.'
    emit('saved')
    return false
  }
}

async function submit(): Promise<void> {
  formError.value = ''
  Object.keys(fieldErrors).forEach((key) => delete fieldErrors[key])
  if (props.kind === 'models' && !form.type) {
    fieldErrors.type = 'Select a model type.'
    return
  }
  if (props.kind === 'flights' && form.batteryIds.length === 0) {
    fieldErrors.batteryIds = 'Select at least one active battery.'
    return
  }
  if (props.kind === 'airfields') {
    if (typeof form.latitude !== 'number' || !Number.isFinite(form.latitude)
        || form.latitude < -90 || form.latitude > 90) {
      fieldErrors.latitude = 'Enter a latitude from -90 to 90.'
    }
    if (typeof form.longitude !== 'number' || !Number.isFinite(form.longitude)
        || form.longitude < -180 || form.longitude > 180) {
      fieldErrors.longitude = 'Enter a longitude from -180 to 180.'
    }
    if (fieldErrors.latitude || fieldErrors.longitude) return
  }
  busy.value = true
  try {
    switch (props.kind) {
      case 'pilots':
        await flightlogApi.pilots.create({ name: form.name, description: form.description, registration: form.registration || undefined })
        break
      case 'models':
        if (!(await saveModel())) return
        break
      case 'airfields':
        await flightlogApi.airfields.create({ name: form.name, latitude: Number(form.latitude),
          longitude: Number(form.longitude) })
        break
      case 'batteries':
        await flightlogApi.batteries.create({ pilotId: form.pilotId, name: form.name, cellCount: form.cellCount,
          capacity: form.capacity, cRating: form.cRating, purchaseDate: form.purchaseDate })
        break
      case 'flights':
        await flightlogApi.flights.create({ pilotId: form.pilotId, modelId: form.modelId,
          airfieldId: form.airfieldId, batteryIds: toBatteryIds(form.batteryIds),
          takeoffAt: new Date(form.takeoffAt).toISOString(), durationSeconds: form.durationSeconds,
          event: form.event || undefined })
        break
    }
    emit('saved')
    emit('close')
  } catch (cause) {
    if (cause instanceof ApiError) {
      Object.assign(fieldErrors, cause.fieldErrors)
      formError.value = cause.status === 403 ? 'The server denied this action for your account.' : cause.message
    } else {
      formError.value = 'Unable to save this record. Try again.'
    }
  } finally {
    busy.value = false
  }
}

watch(() => props.open, async (open) => {
  if (!open) return
  resetForm()
  try {
    await loadOptions()
  } catch (cause) {
    optionsError.value = cause instanceof ApiError ? cause.message : 'Could not load selection options.'
  }
}, { immediate: true })
</script>

<style scoped>
.multi-select { min-height: 92px; padding: 6px; }
.multi-select option { padding: 5px 7px; }
</style>