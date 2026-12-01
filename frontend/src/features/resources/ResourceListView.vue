<template>
  <div class="page-enter">
    <header class="page-heading">
      <div><span class="eyebrow">{{ resourceLabels[kind].eyebrow }}</span>
        <h1>{{ resourceLabels[kind].plural }}</h1>
        <p>{{ descriptions[kind] }}</p></div>
      <button v-if="canCreate" ref="addButton" class="button button-primary" type="button" @click="openEditor">
        <Plus :size="16" /> Add {{ resourceLabels[kind].singular }}
      </button>
      <div v-if="kind === 'flights'" class="flight-export-controls">
        <label class="sr-only" for="flight-export-format">Export format</label>
        <select id="flight-export-format" v-model="exportFormat" class="filter-select">
          <option value="csv">CSV</option>
          <option value="xlsx">XLSX</option>
        </select>
        <label v-if="exportFormat === 'csv'" class="export-bom">
          <input v-model="exportBom" type="checkbox" />
          Include UTF-8 BOM
        </label>
        <button class="button button-secondary" type="button" :disabled="exportBusy" @click="exportFlights">
          {{ exportBusy ? 'Preparing export…' : 'Export flights' }}
        </button>
        <span v-if="exportBusy" class="sr-only" role="status">Preparing flight export</span>
        <span v-if="exportStatus" class="sr-only" role="status">{{ exportStatus }}</span>
        <p v-if="exportError" class="export-error" role="alert">{{ exportError }}</p>
      </div>
      <button v-if="canImportFlights" ref="importInvoker" class="button button-secondary" type="button"
        @click="openFlightImport">Import flights</button>
    </header>

    <section v-if="kind === 'airfields'" class="airfield-view-controls" role="group" aria-label="Airfield views">
      <button class="button" :class="airfieldMapView ? 'button-secondary' : 'button-primary'" type="button"
        :aria-pressed="!airfieldMapView" @click="setAirfieldView(false)">List</button>
      <button class="button" :class="airfieldMapView ? 'button-primary' : 'button-secondary'" type="button"
        :aria-pressed="airfieldMapView" @click="setAirfieldView(true)">Map</button>
    </section>

    <section v-if="kind === 'airfields' && airfieldMapView" class="airfield-overview section-card"
      aria-labelledby="airfield-map-title">
      <div class="section-band"><div><span>COMPLETE COLLECTION</span><h2 id="airfield-map-title">Airfield map</h2></div></div>
      <p v-if="overviewBusy" class="inline-state" role="status">Loading every airfield page for the map…</p>
      <div v-else-if="overviewError" class="inline-state state-error" role="alert">
        <p>{{ overviewError }} No partial collection is shown as a complete map.</p>
        <button class="button button-secondary" type="button" @click="loadOverview">Retry complete map</button>
      </div>
      <p v-else-if="overviewData.length === 0" class="inline-state">No airfields are available to map.</p>
      <template v-else>
        <AirfieldMap :points="overviewMapPoints" :auto-fit="true" label="Complete airfield overview map"
          @open-point="openMapPoint" />
        <section v-if="overviewFallbackPoints.length > 0" class="airfield-map-fallback"
          aria-labelledby="airfield-map-fallback-title">
          <h3 id="airfield-map-fallback-title">Outside map imagery coverage</h3>
          <p>These valid stored coordinates are beyond Web Mercator imagery coverage. Their exact positions are not drawn at a different location.</p>
          <ul>
            <li v-for="field in overviewFallbackPoints" :key="field.id">
              <RouterLink :to="airfieldDetailTarget(field.id)">{{ field.name }} · {{ field.latitude }}, {{ field.longitude }} · record {{ field.id }}</RouterLink>
            </li>
          </ul>
        </section>
        <section class="airfield-map-locations" aria-labelledby="airfield-map-locations-title">
          <h3 id="airfield-map-locations-title">All airfields and locations</h3>
          <p>Each record is listed separately, including duplicate names and coincident map markers.</p>
          <ul>
            <li v-for="field in overviewData" :key="field.id">
              <RouterLink :to="airfieldDetailTarget(field.id)">
                {{ field.name }} · {{ field.latitude }}, {{ field.longitude }} · record {{ field.id }}
              </RouterLink>
            </li>
          </ul>
        </section>
      </template>
    </section>

    <section v-if="kind === 'flights' && canImportFlights && importOpen" class="section-card flight-import"
      aria-labelledby="flight-import-title">
      <h2 id="flight-import-title">Import flight history</h2>
      <p>Merge is the default: matching keys are updated, missing keys are created, and other flights remain unchanged.</p>
      <label class="form-field" for="flight-import-mode">
        <span>Import mode</span>
        <select id="flight-import-mode" v-model="importMode" :disabled="importBusy">
          <option value="merge">Merge</option>
          <option value="replace">Replace scoped history</option>
        </select>
      </label>
      <template v-if="importMode === 'replace'">
        <p class="replace-warning" role="note">Replace removes existing flights in the selected pilot/date scope when they are absent from this file. Matching flights keep their IDs and linked history; flight-only import never changes cycles or other records.</p>
        <fieldset class="pilot-scope" :disabled="importBusy">
          <legend>Managed pilots to replace</legend>
          <p v-if="replacePilotsLoading" class="inline-state" role="status">Loading writable pilots…</p>
          <p v-else-if="replacePilotsError" class="inline-state state-error" role="alert">{{ replacePilotsError }}</p>
          <p v-else-if="replacePilotOptions.length === 0" class="inline-state">No writable pilots are available.</p>
          <label v-for="option in replacePilotOptions" :key="option.key" class="pilot-scope-option">
            <input type="checkbox" :value="option.key" :checked="replacePilotKeys.includes(option.key)"
              :disabled="!option.usable" @change="toggleReplacePilot(option.key, $event)">
            <span>{{ option.label }}</span>
            <span v-if="option.ambiguous" class="scope-option-state">Ambiguous choice</span>
            <span v-else-if="!option.writeEligible" class="scope-option-state">Read only</span>
          </label>
        </fieldset>
        <div class="date-scope">
          <label class="form-field" for="flight-replace-from">
            <span>From date (inclusive, UTC)</span>
            <input id="flight-replace-from" v-model="replaceFromDate" type="date" :disabled="importBusy">
          </label>
          <label class="form-field" for="flight-replace-to">
            <span>To date (inclusive, UTC)</span>
            <input id="flight-replace-to" v-model="replaceToDate" type="date" :disabled="importBusy">
          </label>
        </div>
      </template>
      <label class="form-field" for="flight-import-format">
        <span>File format</span>
        <select id="flight-import-format" v-model="importFormat" :disabled="importBusy">
          <option value="csv">CSV</option>
          <option value="xlsx">XLSX</option>
        </select>
      </label>
      <label class="form-field" for="flight-import-file">
        <span>Flight history file</span>
        <input id="flight-import-file" ref="importFileInput" type="file" :accept="importFormat === 'csv' ? '.csv,text/csv' : '.xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'"
          :disabled="importBusy" @change="selectFlightImportFile">
      </label>
      <p v-if="importBusy" class="inline-state" role="status" aria-live="polite">
        {{ importPhase === 'preview' ? 'Validating import without changing flights…' : importMode === 'replace' ? 'Replacing scoped flights…' : 'Merging flights…' }}
      </p>
      <p v-if="importError" class="inline-state state-error" role="alert">{{ importError }}</p>
      <div v-if="importPreview" class="preview-result">
        <p>No changes have been made. This {{ importPreview.mode }} preview will create {{ importPreview.flights.create }}, update
          {{ importPreview.flights.update }}, remove {{ importPreview.flights.remove }}, and leave {{ importPreview.flights.noOp }} matching flights unchanged.</p>
        <p v-if="importPreview.scope" class="scope-summary">Scope: {{ replaceScopeSummary(importPreview.scope) }}</p>
        <label v-if="importPreview.mode === 'replace'" class="replace-confirm">
          <input v-model="replaceConfirmed" type="checkbox" :disabled="importBusy">
          I understand that the previewed scoped flights absent from the file will be removed.
        </label>
        <div class="button-row">
          <button class="button-primary" type="button"
            :disabled="importBusy || (importPreview.mode === 'replace' && !replaceConfirmed)"
            @click="submitFlightImport">{{ importPreview.mode === 'replace' ? 'Confirm replacement' : 'Import merge' }}</button>
          <button class="button-secondary" type="button" :disabled="importBusy" @click="cancelFlightImport">Cancel</button>
        </div>
      </div>
      <div v-else class="button-row">
        <button class="button-primary" type="button" :disabled="importBusy || !canPreviewFlightImport" @click="previewFlightImport">
          {{ importBusy && importPhase === 'preview' ? 'Previewing…' : `Preview ${importMode === 'replace' ? 'replacement' : 'merge'}` }}
        </button>
        <button class="button-secondary" type="button" :disabled="importBusy" @click="cancelFlightImport">Cancel</button>
      </div>
    </section>
    <p v-if="importSuccess" class="inline-state state-success" role="status" aria-live="polite">{{ importSuccess }}</p>

    <div class="table-shell">
      <div class="table-toolbar">
        <span class="table-toolbar-title">{{ pageData.totalElements }} RECORDS</span>
        <div v-if="kind === 'flights'" class="filter-row" role="search" aria-label="Filter flights">
          <select v-model="filters.pilotId" class="filter-select" aria-label="Filter by pilot"><option value="">All pilots</option><option v-for="pilot in pilots" :key="pilot.id" :value="String(pilot.id)">{{ pilot.name }}</option></select>
          <select v-model="filters.modelId" class="filter-select" aria-label="Filter by model"><option value="">All models</option><option v-for="model in models" :key="model.id" :value="String(model.id)">{{ model.name }}</option></select>
          <select v-model="filters.airfieldId" class="filter-select" aria-label="Filter by airfield"><option value="">All airfields</option><option v-for="field in airfields" :key="field.id" :value="String(field.id)">{{ field.name }}</option></select>
          <select v-model="filters.batteryId" class="filter-select" aria-label="Filter by battery"><option value="">All batteries</option><option v-for="battery in batteries" :key="battery.id" :value="String(battery.id)">{{ battery.name }}</option></select>
          <input v-model="filters.fromDate" class="filter-input" type="date" aria-label="Takeoff on or after" />
          <input v-model="filters.toDate" class="filter-input" type="date" aria-label="Takeoff on or before" />
          <button class="button button-secondary filter-apply" type="button" @click="applyFilters"><SlidersHorizontal :size="14" /> Apply</button>
        </div>
        <span v-else class="table-toolbar-note">Sorted by most recently added</span>
      </div>

      <AsyncState :busy="busy" :error="error" :empty="rows.length === 0" :empty-title="`No ${resourceLabels[kind].plural.toLowerCase()} yet`"
        :empty-message="`When a ${resourceLabels[kind].singular} is added, it will appear in this register.`" @retry="load">
        <template #empty-action><button v-if="canCreate" class="button button-primary" type="button" @click="openEditor"><Plus :size="15" /> Add first {{ resourceLabels[kind].singular }}</button></template>
        <div class="table-scroll">
          <table class="data-table">
            <thead><tr><th v-for="column in columns" :key="column.key">{{ column.title }}</th><th><span class="sr-only">Open record</span></th></tr></thead>
            <tbody>
              <tr v-for="row in rows" :key="String(row.id)">
                <td v-for="(column, index) in columns" :key="column.key">
                  <RouterLink v-if="index === 0" class="table-primary table-link" :to="detailTarget(row)">
                    <span v-if="kind === 'models'" class="cell-with-image">
                      <ModelImage :src="String(row.imageUrl ?? '')" :alt="`${row.name} image`" />
                      <span class="cell-with-image-text">{{ firstValue(row, column.key) }}
                        <span v-if="secondaryValue(row)" class="table-secondary">{{ secondaryValue(row) }}</span></span>
                    </span>
                    <template v-else>
                      {{ firstValue(row, column.key) }}
                      <span v-if="secondaryValue(row)" class="table-secondary">{{ secondaryValue(row) }}</span>
                    </template>
                  </RouterLink>
                  <a v-else-if="kind === 'airfields' && column.key === 'websiteUrl' && safeExternalUrl(row.websiteUrl)"
                    class="table-link" :href="safeExternalUrl(row.websiteUrl)" target="_blank" rel="noopener noreferrer">Open website</a>
                  <a v-else-if="kind === 'airfields' && column.key === 'madbId' && madbHref(row.madbId)"
                    class="table-link" :href="madbHref(row.madbId)" target="_blank" rel="noopener noreferrer">
                    Open MADB · {{ String(row.madbId) }}
                  </a>
                  <span v-else-if="kind === 'flights' && column.key === 'modelId'" class="cell-with-image">
                    <ModelImage :src="String(row.modelImageUrl ?? '')" :alt="`${modelLabel(row)} image`" />
                    <span class="cell-text">{{ modelLabel(row) }}</span>
                  </span>
                  <span v-else-if="column.key === 'status'" class="status-chip" :class="statusClass(String(row.status))">{{ humanize(String(row.status)) }}</span>
                  <span v-else class="cell-text" :class="{ mono: column.mono }">{{ displayValue(row, column.key) }}</span>
                </td>
                <td class="row-open"><RouterLink :to="detailTarget(row)" :aria-label="`Open ${resourceLabels[kind].singular}`"><ArrowUpRight :size="15" /></RouterLink></td>
              </tr>
            </tbody>
          </table>
        </div>
      </AsyncState>
      <PaginationBar v-if="!busy && !error && rows.length > 0" :page="page" :total-pages="totalPages"
        :total-elements="totalElements" @change="changePage" />
    </div>

    <ResourceEditor :open="editorOpen" :kind="kind" @close="closeEditor" @saved="load" />
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter, type RouteLocationRaw } from 'vue-router'
import { ArrowUpRight, Plus, SlidersHorizontal } from '@lucide/vue'
import AsyncState from '../../components/AsyncState.vue'
import ModelImage from '../../components/ModelImage.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import { ApiError } from '../../api/client'
import type {
  AirfieldResponse, BatteryResponse, FlightReferenceResponse, ModelResponse, PilotResponse,
} from '../../api/types'
import { flightlogApi } from '../../services/flightlogApi'
import { useAuthStore } from '../../stores/auth'
import AirfieldMap from './AirfieldMap.vue'
import { isMapLatitude, type MapPoint } from './airfieldMapGeometry'
import ResourceEditor from './ResourceEditor.vue'
import { detailRouteNames, resourceLabels, type ResourceKind } from './resourceTypes'
import { fetchAllPages } from './resourcePaging'

type Row = Record<string, unknown>
type Column = { key: string; title: string; mono?: boolean }
type ReplacePilotOption = FlightReferenceResponse & {
  label: string
  ambiguous: boolean
  usable: boolean
}

function safeExternalUrl(value: unknown): string {
  if (typeof value !== 'string' || value.trim() === '') return ''
  try {
    const url = new URL(value.trim())
    return (url.protocol === 'http:' || url.protocol === 'https:')
      && !url.username && !url.password ? url.href : ''
  } catch {
    return ''
  }
}

function madbHref(value: unknown): string {
  if (typeof value !== 'string' || value.trim() === '') return ''
  const identifier = canonicalMadbId(value.trim())
  return identifier ? `https://ma-db.com/airfield/${identifier}` : ''
}

function canonicalMadbId(value: string): string {
  if (/^[0-9]+$/.test(value)) return value
  const name = /^([A-Z]{2})([0-9]+)$/.exec(value)
  if (name) return name[2]
  const url = /^https:\/\/ma-db\.com\/airfield\/([0-9]+)$/.exec(value)
  return url?.[1] ?? ''
}

const descriptions: Record<ResourceKind, string> = {
  pilots: 'People and profiles responsible for aircraft and their flight history.',
  models: 'Aircraft register, current status and maintenance record.',
  airfields: 'Public airfields and private locations available to you.',
  flights: 'Recorded takeoffs, aircraft, airfields and battery usage.',
  batteries: 'Battery inventory, cycle counts and charge history.',
}
const columnMap: Record<ResourceKind, Column[]> = {
  pilots: [{ key: 'name', title: 'PILOT' }, { key: 'registration', title: 'REGISTRATION', mono: true }, { key: 'managerIds', title: 'MANAGERS' }],
  models: [{ key: 'name', title: 'MODEL' }, { key: 'type', title: 'TYPE' }, { key: 'pilots', title: 'PILOTS' }, { key: 'buildDate', title: 'BUILD DATE', mono: true }, { key: 'status', title: 'STATUS' }],
  airfields: [{ key: 'name', title: 'AIRFIELD' }, { key: 'latitude', title: 'LATITUDE', mono: true },
    { key: 'longitude', title: 'LONGITUDE', mono: true }, { key: 'elevationMeters', title: 'ELEVATION' },
    { key: 'types', title: 'FLYING TYPES' }, { key: 'visibility', title: 'VISIBILITY' },
    { key: 'websiteUrl', title: 'WEBSITE' }, { key: 'madbId', title: 'MADB' }],
  flights: [{ key: 'pilotId', title: 'PILOT' }, { key: 'modelId', title: 'MODEL' }, { key: 'takeoffAt', title: 'TAKEOFF', mono: true }, { key: 'durationSeconds', title: 'DURATION', mono: true }, { key: 'takeoffLandingCount', title: 'TAKEOFFS / LANDINGS', mono: true }, { key: 'batteryIds', title: 'BATTERIES' }],
  batteries: [{ key: 'name', title: 'BATTERY' }, { key: 'pilotId', title: 'PILOT' }, { key: 'cellCount', title: 'CELLS', mono: true }, { key: 'cycles', title: 'LIFETIME CYCLES', mono: true }, { key: 'status', title: 'STATUS' }],
}

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const kind = computed(() => (route.meta.resource ?? 'pilots') as ResourceKind)
const columns = computed(() => columnMap[kind.value])
const canCreate = computed(() => auth.hasRole('ADMIN', 'PILOT'))
const rows = ref<Row[]>([])
const pilots = ref<PilotResponse[]>([])
const models = ref<ModelResponse[]>([])
const airfields = ref<AirfieldResponse[]>([])
const batteries = ref<BatteryResponse[]>([])
const replacePilotReferences = ref<FlightReferenceResponse[]>([])
const replacePilotsLoading = ref(false)
const replacePilotsError = ref('')
const pilotNames = ref(new Map<number, string>())
const modelNames = ref(new Map<number, string>())
const airfieldNames = ref(new Map<number, string>())
const busy = ref(true)
const error = ref('')
const editorOpen = ref(false)
const addButton = ref<HTMLButtonElement | null>(null)
const airfieldMapView = ref(false)
const overviewData = ref<AirfieldResponse[]>([])
const overviewBusy = ref(false)
const overviewError = ref('')
const page = ref(Math.max(0, Number(route.query.page) || 0))
const totalPages = ref(0)
const totalElements = ref(0)
const pageData = reactive({ totalElements: 0 })
const filters = reactive({ pilotId: '', modelId: '', airfieldId: '', batteryId: '', fromDate: '', toDate: '' })
const exportFormat = ref<'csv' | 'xlsx'>('csv')
const exportBom = ref(false)
const exportBusy = ref(false)
const exportError = ref('')

function openEditor(): void {
  editorOpen.value = true
}

async function closeEditor(): Promise<void> {
  editorOpen.value = false
  await nextTick()
  addButton.value?.focus()
}
const exportStatus = ref('')
const importInvoker = ref<HTMLButtonElement | null>(null)
const importOpen = ref(false)
const importFormat = ref<'csv' | 'xlsx'>('csv')
const importMode = ref<'merge' | 'replace'>('merge')
const replacePilotKeys = ref<string[]>([])
const replaceFromDate = ref('')
const replaceToDate = ref('')
const replaceConfirmed = ref(false)
const importFileInput = ref<HTMLInputElement | null>(null)
const importFile = ref<File | null>(null)
const importBusy = ref(false)
const importPhase = ref<'preview' | 'import' | ''>('')
const importPreview = ref<Awaited<ReturnType<typeof flightlogApi.flightTransfers.previewImport>> | null>(null)
const importError = ref('')
const importSuccess = ref('')
const importGeneration = ref(0)
let exportGeneration = 0
let airfieldListGeneration = 0
let overviewGeneration = 0
let viewActive = true
const overviewMapPoints = computed<MapPoint[]>(() => overviewData.value
  .filter((field) => field.id !== undefined && field.name !== undefined
    && Number.isFinite(field.latitude) && Number.isFinite(field.longitude)
    && isMapLatitude(field.latitude))
  .map((field) => ({ id: field.id, name: field.name, latitude: field.latitude, longitude: field.longitude })))
const overviewFallbackPoints = computed(() => overviewData.value
  .filter((field) => !isMapLatitude(field.latitude)))
const canImportFlights = computed(() => kind.value === 'flights' && auth.hasRole('ADMIN', 'PILOT'))
const replacePilotOptions = computed<ReplacePilotOption[]>(() => {
  const labels = replacePilotReferences.value.map((pilot) =>
    `${pilot.name}${pilot.context ? ` · ${pilot.context}` : ''}`)
  const counts = new Map<string, number>()
  labels.forEach((label) => counts.set(label, (counts.get(label) ?? 0) + 1))
  return replacePilotReferences.value.map((pilot, index) => {
    const label = labels[index]
    const ambiguous = (counts.get(label) ?? 0) > 1
    return { ...pilot, label, ambiguous, usable: pilot.writeEligible && !ambiguous }
  })
})
const canPreviewFlightImport = computed(() => Boolean(importFile.value)
  && (importMode.value === 'merge' || (replacePilotKeys.value.length > 0
    && !replacePilotsLoading.value && !replacePilotsError.value
    && !(replaceFromDate.value && replaceToDate.value && replaceFromDate.value > replaceToDate.value))))

watch(() => route.fullPath, () => {
  exportGeneration++
  exportBusy.value = false
  exportError.value = ''
  exportStatus.value = ''
  invalidateFlightPreview()
})

watch(() => [
  importMode.value, importFormat.value, replacePilotKeys.value.slice().sort().join('\u0000'),
  replaceFromDate.value, replaceToDate.value,
], () => {
  if (importOpen.value) invalidateFlightPreview()
}, { flush: 'sync' })

watch(() => [auth.username, auth.role, auth.session?.userId], () => {
  invalidateFlightPreview()
  if (!canImportFlights.value) importOpen.value = false
})

onBeforeUnmount(() => {
  viewActive = false
  airfieldListGeneration++
  overviewGeneration++
  exportGeneration++
  importGeneration.value++
})

function mapRows<T extends object>(content: T[]): Row[] {
  return content.map((item) => ({ ...item }) as Row)
}

function setPageMeta(result: { totalPages: number; totalElements: number }): void {
  totalPages.value = result.totalPages
  totalElements.value = result.totalElements
  pageData.totalElements = result.totalElements
}

async function loadReferences(isCurrent: () => boolean = () => true): Promise<void> {
  if (kind.value === 'flights') {
    replacePilotsLoading.value = true
    replacePilotsError.value = ''
    const [allPilots, allModels, allFields, allBatteries] = await Promise.all([
      fetchAllPages((page) => flightlogApi.pilots.list(page)),
      fetchAllPages((page) => flightlogApi.models.list(page)),
      fetchAllPages((page) => flightlogApi.airfields.list(page)),
      fetchAllPages((page) => flightlogApi.batteries.list(page)),
    ])
    if (!isCurrent()) return
    pilots.value = allPilots
    models.value = allModels
    airfields.value = allFields
    batteries.value = allBatteries
    modelNames.value = new Map(models.value.map((model) => [model.id ?? 0, model.name ?? `Model #${model.id}`]))
    airfieldNames.value = new Map(airfields.value.map((field) => [field.id ?? 0, field.name ?? `Airfield #${field.id}`]))
    try {
      replacePilotReferences.value = await fetchAllPages((page) =>
        flightlogApi.flightTransfers.references({ kind: 'pilot', page, size: 20 }))
    } catch (cause) {
      replacePilotReferences.value = []
      replacePilotsError.value = cause instanceof ApiError
        ? cause.message : 'Unable to load writable pilots.'
    } finally {
      replacePilotsLoading.value = false
    }
  } else if (kind.value === 'models' || kind.value === 'batteries') {
    pilots.value = await fetchAllPages((page) => flightlogApi.pilots.list(page))
  } else {
    return
  }
  pilotNames.value = new Map(pilots.value.map((pilot) => [pilot.id ?? 0, pilot.name ?? `Pilot #${pilot.id}`]))
}

async function load(): Promise<void> {
  if (kind.value !== 'airfields') {
    await loadListForVisit(() => true)
    return
  }
  const generation = ++airfieldListGeneration
  const isCurrent = () => viewActive && generation === airfieldListGeneration && kind.value === 'airfields'
  await Promise.all([
    loadListForVisit(isCurrent),
    airfieldMapView.value ? loadOverview() : Promise.resolve(),
  ])
}

async function loadOverview(): Promise<void> {
  const generation = ++overviewGeneration
  const isCurrent = () => viewActive && generation === overviewGeneration
    && kind.value === 'airfields' && airfieldMapView.value
  overviewBusy.value = true
  overviewError.value = ''
  overviewData.value = []
  try {
    const complete = await fetchAllPages((pageNumber) => flightlogApi.airfields.list(pageNumber))
    if (!isCurrent()) return
    overviewData.value = complete
  } catch (cause) {
    if (!isCurrent()) return
    overviewError.value = cause instanceof ApiError ? cause.message : 'Unable to load every airfield page.'
  } finally {
    if (isCurrent()) overviewBusy.value = false
  }
}

function setAirfieldView(map: boolean): void {
  if (airfieldMapView.value === map) return
  airfieldMapView.value = map
  if (!map) {
    overviewGeneration++
    overviewBusy.value = false
    overviewError.value = ''
  }
  const query = { ...route.query }
  if (map) query.view = 'map'
  else delete query.view
  void router.replace({ query })
  if (map) void loadOverview()
}

function airfieldDetailTarget(id: number): RouteLocationRaw {
  return { name: detailRouteNames.airfields, params: { id: String(id) }, query: route.query }
}

function openMapPoint(point: MapPoint): void {
  void router.push(airfieldDetailTarget(point.id))
}

async function loadListForVisit(isCurrent: () => boolean): Promise<void> {
  busy.value = true
  error.value = ''
  try {
    await loadReferences(isCurrent)
    if (!isCurrent()) return
    switch (kind.value) {
      case 'pilots': {
        const result = await flightlogApi.pilots.list(page.value)
        rows.value = mapRows(result.content)
        setPageMeta(result)
        break
      }
      case 'models': {
        const result = await flightlogApi.models.list(page.value)
        rows.value = mapRows(result.content)
        setPageMeta(result)
        break
      }
      case 'airfields': {
        const result = await flightlogApi.airfields.list(page.value)
        if (!isCurrent()) return
        rows.value = mapRows(result.content)
        setPageMeta(result)
        break
      }
      case 'flights': {
        const result = await flightlogApi.flights.list({
          pilotId: filters.pilotId ? Number(filters.pilotId) : undefined,
          modelId: filters.modelId ? Number(filters.modelId) : undefined,
          airfieldId: filters.airfieldId ? Number(filters.airfieldId) : undefined,
          batteryId: filters.batteryId ? Number(filters.batteryId) : undefined,
          fromDate: filters.fromDate || undefined, toDate: filters.toDate || undefined, page: page.value,
        })
        if (!isCurrent()) return
        rows.value = mapRows(result.content)
        setPageMeta(result)
        break
      }
      case 'batteries': {
        const result = await flightlogApi.batteries.list(page.value)
        rows.value = mapRows(result.content)
        setPageMeta(result)
        break
      }
    }
  } catch (cause) {
    if (isCurrent()) error.value = cause instanceof ApiError ? cause.message : 'Unable to load records.'
  } finally {
    if (isCurrent()) busy.value = false
  }
}

function applyFilters(): void {
  page.value = 0
  saveFilters()
  load()
}

function saveFilters(): void {
  const query = kind.value === 'flights' ? {
    pilotId: filters.pilotId || undefined, modelId: filters.modelId || undefined,
    airfieldId: filters.airfieldId || undefined, batteryId: filters.batteryId || undefined,
    fromDate: filters.fromDate || undefined, toDate: filters.toDate || undefined,
    page: page.value || undefined,
  } : { page: page.value || undefined,
    ...(kind.value === 'airfields' && airfieldMapView.value ? { view: 'map' } : {}) }
  router.replace({ query })
}

function changePage(nextPage: number): void {
  page.value = nextPage
  saveFilters()
  load()
}

async function exportFlights(): Promise<void> {
  const generation = ++exportGeneration
  const expectedRoute = route.fullPath
  exportBusy.value = true
  exportError.value = ''
  exportStatus.value = ''
  try {
    const result = await flightlogApi.flightTransfers.export({
      format: exportFormat.value,
      bom: exportFormat.value === 'csv' ? exportBom.value : false,
      pilotId: filters.pilotId ? Number(filters.pilotId) : undefined,
      modelId: filters.modelId ? Number(filters.modelId) : undefined,
      airfieldId: filters.airfieldId ? Number(filters.airfieldId) : undefined,
      batteryId: filters.batteryId ? Number(filters.batteryId) : undefined,
      fromDate: filters.fromDate || undefined,
      toDate: filters.toDate || undefined,
    })
    if (!viewActive || generation !== exportGeneration || route.fullPath !== expectedRoute
      || kind.value !== 'flights') return
    const objectUrl = URL.createObjectURL(result.blob)
    const link = document.createElement('a')
    link.href = objectUrl
    link.download = result.filename
    link.style.display = 'none'
    document.body.append(link)
    link.click()
    link.remove()
    URL.revokeObjectURL(objectUrl)
    exportStatus.value = `Saved ${result.filename}`
  } catch (cause) {
    if (viewActive && generation === exportGeneration && route.fullPath === expectedRoute) {
      exportError.value = cause instanceof ApiError ? cause.message : 'Unable to export flights.'
    }
  } finally {
    if (generation === exportGeneration) exportBusy.value = false
  }
}

function openFlightImport(): void {
  if (!importOpen.value) {
    importFile.value = null
    importMode.value = 'merge'
    replacePilotKeys.value = []
    replaceFromDate.value = ''
    replaceToDate.value = ''
    replaceConfirmed.value = false
    if (importFileInput.value) importFileInput.value.value = ''
    invalidateFlightPreview()
  }
  importOpen.value = true
  importError.value = ''
  importSuccess.value = ''
}

function invalidateFlightPreview(): void {
  importGeneration.value++
  importPreview.value = null
  importError.value = ''
  importSuccess.value = ''
  importBusy.value = false
  importPhase.value = ''
  replaceConfirmed.value = false
}

function selectFlightImportFile(event: Event): void {
  const target = event.currentTarget
  importFile.value = target instanceof HTMLInputElement ? target.files?.[0] ?? null : null
  invalidateFlightPreview()
}

async function previewFlightImport(): Promise<void> {
  const file = importFile.value
  if (!file || importBusy.value) return
  const generation = ++importGeneration.value
  const format = importFormat.value
  const mode = importMode.value
  const options = flightImportOptions()
  importBusy.value = true
  importPhase.value = 'preview'
  importError.value = ''
  try {
    const result = await flightlogApi.flightTransfers.previewImport(file, format, options)
    if (!viewActive || generation !== importGeneration.value || importFile.value !== file
      || importFormat.value !== format || importMode.value !== mode || !canImportFlights.value) return
    importPreview.value = result
  } catch (cause) {
    if (viewActive && generation === importGeneration.value && importFile.value === file) {
      importError.value = cause instanceof ApiError ? cause.message : 'Flight import preview failed. Please retry.'
    }
  } finally {
    if (generation === importGeneration.value) {
      importBusy.value = false
      importPhase.value = ''
    }
  }
}

async function submitFlightImport(): Promise<void> {
  const file = importFile.value
  const preview = importPreview.value
  if (!file || !preview || importBusy.value) return
  const generation = ++importGeneration.value
  const format = importFormat.value
  const mode = importMode.value
  const options = flightImportOptions()
  importBusy.value = true
  importPhase.value = 'import'
  importError.value = ''
  importSuccess.value = ''
  try {
    const result = await flightlogApi.flightTransfers.import(file, format, preview.previewToken, {
      ...options, confirmReplace: mode === 'replace' && replaceConfirmed.value,
    })
    if (!viewActive || generation !== importGeneration.value || importFile.value !== file
      || importPreview.value !== preview || importFormat.value !== format || importMode.value !== mode
      || !canImportFlights.value) return
    importSuccess.value = `${mode === 'replace' ? 'Replacement' : 'Merge'} complete: ${result.flights.create} created, ${result.flights.update} updated, ${result.flights.remove} removed, ${result.flights.noOp} unchanged.`
    importOpen.value = false
    importPreview.value = null
    const isCurrent = () => viewActive && generation === importGeneration.value
    await loadListForVisit(isCurrent)
    if (isCurrent()) void nextTick(() => { if (isCurrent()) importInvoker.value?.focus() })
  } catch (cause) {
    if (viewActive && generation === importGeneration.value && importFile.value === file) {
      importError.value = cause instanceof ApiError ? cause.message : 'Flight import failed. Please retry.'
      if (cause instanceof ApiError && cause.status === 409) importPreview.value = null
    }
  } finally {
    if (generation === importGeneration.value) {
      importBusy.value = false
      importPhase.value = ''
    }
  }
}

function cancelFlightImport(): void {
  if (importBusy.value) return
  invalidateFlightPreview()
  importFile.value = null
  importMode.value = 'merge'
  replacePilotKeys.value = []
  replaceFromDate.value = ''
  replaceToDate.value = ''
  if (importFileInput.value) importFileInput.value.value = ''
  importOpen.value = false
  void nextTick(() => importInvoker.value?.focus())
}

function flightImportOptions() {
  return importMode.value === 'replace' ? {
    mode: 'replace' as const,
    pilotKeys: [...replacePilotKeys.value].sort(),
    fromDate: replaceFromDate.value || undefined,
    toDate: replaceToDate.value || undefined,
  } : { mode: 'merge' as const }
}

function toggleReplacePilot(key: string, event: Event): void {
  const checked = (event.currentTarget as HTMLInputElement).checked
  replacePilotKeys.value = checked
    ? [...new Set([...replacePilotKeys.value, key])]
    : replacePilotKeys.value.filter((selected) => selected !== key)
}

function replaceScopeSummary(scope: { pilotKeys: string[]; fromDate?: string | null; toDate?: string | null }): string {
  const names = scope.pilotKeys.map((key) => replacePilotOptions.value.find((pilot) => pilot.key === key)?.label ?? 'Unavailable pilot')
  const dates = scope.fromDate || scope.toDate
    ? `${scope.fromDate || 'any date'} through ${scope.toDate || 'any date'} UTC (inclusive)`
    : 'all history'
  return `${names.join(', ')}; ${dates}`
}

function detailTarget(row: Row): RouteLocationRaw {
  return { name: detailRouteNames[kind.value], params: { id: String(row.id ?? '') }, query: route.query }
}

function humanize(value: string): string {
  return value.replaceAll('_', ' ').toLowerCase().replace(/(^| )\w/g, (letter) => letter.toUpperCase())
}

function firstValue(row: Row, key: string): string {
  if (key === 'pilotId') return pilotNames.value.get(Number(row[key])) ?? `Pilot #${row[key] ?? ''}`
  if (key === 'modelId') return modelNames.value.get(Number(row[key])) ?? `Model #${row[key] ?? ''}`
  if (key === 'airfieldId') return airfieldNames.value.get(Number(row[key])) ?? `Airfield #${row[key] ?? ''}`
  if (key === 'takeoffAt') return row[key] ? new Intl.DateTimeFormat('en', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(String(row[key]))) : '—'
  return String(row[key] ?? '—')
}

function secondaryValue(row: Row): string {
  if (kind.value === 'pilots') return row.registration ? `REG ${row.registration}` : `${Array.isArray(row.managerIds) ? row.managerIds.length : 0} assigned managers`
  if (kind.value === 'models') return row.buildDate ? `Built ${row.buildDate}` : `${Array.isArray(row.pilots) ? row.pilots.length : 0} associated pilots`
  if (kind.value === 'flights') return row.event ? String(row.event)
    : row.airfieldId == null ? 'Hidden airfield'
      : `Airfield · ${airfieldNames.value.get(Number(row.airfieldId)) ?? `#${row.airfieldId}`}`
  if (kind.value === 'batteries') return `${row.capacity ?? '—'} mAh · Manufacturer: ${row.manufacturer ?? 'Unknown'} · Type: ${row.batteryType ?? 'Unknown'} · Continuous discharge (C): ${row.cRating ?? 'Unknown'} · Charge (C): ${row.chargeCRating ?? 'Unknown'} · Maximum discharge (C): ${row.maxDischargeCRating ?? 'Unknown'} · Purchase date: ${row.purchaseDate ?? 'Unknown'} · Weight (g): ${row.weightGrams ?? 'Unknown'}`
  return ''
}

function modelLabel(row: Row): string {
  return modelNames.value.get(Number(row.modelId)) ?? `Model #${row.modelId ?? ''}`
}

function displayValue(row: Row, key: string): string {
  if (kind.value === 'batteries' && key === 'cycles') return String(row.cycles ?? 'Unknown')
  if (key === 'elevationMeters') return row.elevationMeters == null ? '—' : `${row.elevationMeters} m`
  if (key === 'types') return Array.isArray(row.types)
    ? (row.types as string[]).map(humanize).join(', ') || '—' : '—'
  if (key === 'type') return humanize(String(row.type ?? 'OTHER'))
  if (key === 'visibility') return humanize(String(row.visibility ?? 'PUBLIC'))
  if (key === 'pilots' && Array.isArray(row.pilots)) {
    return (row.pilots as Array<{ name?: string }>).map((pilot) => pilot.name ?? 'Unnamed pilot').join(', ')
  }
  if (key === 'pilotId') return pilotNames.value.get(Number(row[key])) ?? `Pilot #${row[key] ?? ''}`
  if (key === 'batteryIds') return Array.isArray(row[key]) ? `${(row[key] as unknown[]).length} packs` : '—'
  if (key === 'durationSeconds') {
    const seconds = Number(row[key] ?? 0)
    return seconds ? `${Math.floor(seconds / 60)}m ${String(seconds % 60).padStart(2, '0')}s` : '—'
  }
  if (key === 'takeoffLandingCount') {
    const count = Number(row[key])
    return Number.isInteger(count) && count > 0 ? `${count} takeoffs and ${count} landings` : '—'
  }
  return String(row[key] ?? '—')
}

function statusClass(value: string): string {
  if (value === 'RETIRED' || value === 'CRASHED') return 'status-danger'
  if (value === 'MAINTENANCE_NEEDED' || value === 'BUILDING') return 'status-warning'
  return value === 'ACTIVE' || value === 'READY' ? '' : 'status-neutral'
}

onMounted(() => {
  airfieldMapView.value = kind.value === 'airfields' && route.query.view === 'map'
  if (route.query.create === '1' && canCreate.value) editorOpen.value = true
  if (route.query.pilotId) filters.pilotId = String(route.query.pilotId)
  if (route.query.modelId) filters.modelId = String(route.query.modelId)
  if (route.query.airfieldId) filters.airfieldId = String(route.query.airfieldId)
  if (route.query.batteryId) filters.batteryId = String(route.query.batteryId)
  if (route.query.fromDate) filters.fromDate = String(route.query.fromDate)
  if (route.query.toDate) filters.toDate = String(route.query.toDate)
  load()
})

watch(() => route.query.view, (view) => {
  if (kind.value !== 'airfields') return
  const map = view === 'map'
  if (airfieldMapView.value === map) return
  airfieldMapView.value = map
  if (map) void loadOverview()
  else {
    overviewGeneration++
    overviewBusy.value = false
    overviewError.value = ''
  }
})
</script>

<style scoped>
.airfield-view-controls { display: flex; gap: 7px; margin: -4px 0 15px; }
.airfield-overview { display: grid; gap: 8px; margin-bottom: 16px; }
.airfield-overview h2, .airfield-overview h3, .airfield-overview p { margin-top: 0; }
.airfield-overview .inline-state { margin: 0; }
.airfield-overview .state-error { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.airfield-overview .state-error p { margin: 0; }
.airfield-map-fallback, .airfield-map-locations { padding-top: 12px; border-top: 1px solid #e6ebe5; }
.airfield-map-fallback h3, .airfield-map-locations h3 { margin-bottom: 5px; font-size: 13px; }
.airfield-map-fallback p, .airfield-map-locations p { margin: 0 0 8px; color: #718076; font-size: 11px; }
.airfield-map-fallback ul, .airfield-map-locations ul { display: grid; gap: 5px; margin: 0; padding-left: 20px; }
.airfield-map-fallback a, .airfield-map-locations a { color: #425b49; font-size: 11px; text-decoration: underline; }
.row-open { width: 35px; padding: 0 12px !important; text-align: right; }
.row-open a { display: inline-grid; width: 27px; height: 27px; place-items: center; color: #8b998e; border-radius: 4px; }
.row-open a:hover { color: #d45d3d; background: #f8eee9; }
.cell-text { color: #637168; font-size: 11px; }
.cell-with-image { display: flex; align-items: center; gap: 10px; }
.cell-with-image-text { display: grid; gap: 3px; }
.filter-apply { min-height: 36px; padding: 0 10px; font-size: 10px; }
.flight-export-controls { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.flight-import { display: grid; gap: 12px; margin-bottom: 16px; }
.flight-import h2, .flight-import p { margin: 0; }
.flight-import .form-field { display: grid; gap: 5px; max-width: 420px; }
.replace-warning { padding: 10px 12px; border-left: 3px solid #d45d3d; background: #fbf3ef; color: #713e2e; }
.pilot-scope { display: grid; gap: 8px; max-height: 220px; overflow: auto; border: 1px solid #dbe2dc; border-radius: 6px; padding: 12px; }
.pilot-scope legend { padding: 0 5px; font-weight: 700; }
.pilot-scope-option { display: flex; align-items: center; gap: 8px; }
.scope-option-state { color: #7a5141; font-size: 11px; }
.date-scope { display: flex; gap: 12px; flex-wrap: wrap; }
.scope-summary { font-weight: 600; }
.replace-confirm { display: flex; gap: 8px; align-items: flex-start; }
.export-bom { display: inline-flex; align-items: center; gap: 5px; color: #637168; font-size: 11px; }
.export-error { flex-basis: 100%; margin: 0; color: #a23827; font-size: 12px; }
@media (max-width: 780px) { .filter-row { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); } .filter-select, .filter-input { min-width: 0; } }
</style>