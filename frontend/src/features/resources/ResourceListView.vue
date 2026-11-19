<template>
  <div class="page-enter">
    <header class="page-heading">
      <div><span class="eyebrow">{{ resourceLabels[kind].eyebrow }}</span>
        <h1>{{ resourceLabels[kind].plural }}</h1>
        <p>{{ descriptions[kind] }}</p></div>
      <button v-if="canCreate" class="button button-primary" type="button" @click="editorOpen = true">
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

    <section v-if="kind === 'flights' && canImportFlights && importOpen" class="section-card flight-import"
      aria-labelledby="flight-import-title">
      <h2 id="flight-import-title">Merge flight history</h2>
      <p>Import only adds missing flight keys or updates matching flights. Existing comments and audit history are retained; Replace is not available.</p>
      <label class="form-field" for="flight-import-format">
        <span>File format</span>
        <select id="flight-import-format" v-model="importFormat" :disabled="importBusy" @change="invalidateFlightPreview">
          <option value="csv">CSV</option>
          <option value="xlsx">XLSX</option>
        </select>
      </label>
      <label class="form-field" for="flight-import-file">
        <span>Flight history file</span>
        <input id="flight-import-file" type="file" :accept="importFormat === 'csv' ? '.csv,text/csv' : '.xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'"
          :disabled="importBusy" @change="selectFlightImportFile">
      </label>
      <p v-if="importBusy" class="inline-state" role="status" aria-live="polite">
        {{ importPhase === 'preview' ? 'Validating import without changing flights…' : 'Merging flights…' }}
      </p>
      <p v-if="importError" class="inline-state state-error" role="alert">{{ importError }}</p>
      <div v-if="importPreview" class="preview-result">
        <p>No changes have been made. This file will create {{ importPreview.flights.create }}, update
          {{ importPreview.flights.update }}, and leave {{ importPreview.flights.noOp }} flights unchanged.</p>
        <div class="button-row">
          <button class="button-primary" type="button" :disabled="importBusy" @click="submitFlightImport">Import merge</button>
          <button class="button-secondary" type="button" :disabled="importBusy" @click="cancelFlightImport">Cancel</button>
        </div>
      </div>
      <div v-else class="button-row">
        <button class="button-primary" type="button" :disabled="importBusy || !importFile" @click="previewFlightImport">
          {{ importBusy && importPhase === 'preview' ? 'Previewing…' : 'Preview merge' }}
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
        <template #empty-action><button v-if="canCreate" class="button button-primary" type="button" @click="editorOpen = true"><Plus :size="15" /> Add first {{ resourceLabels[kind].singular }}</button></template>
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

    <ResourceEditor :open="editorOpen" :kind="kind" @close="editorOpen = false" @saved="load" />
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
import type { AirfieldResponse, BatteryResponse, ModelResponse, PageResponse, PilotResponse } from '../../api/types'
import { flightlogApi } from '../../services/flightlogApi'
import { useAuthStore } from '../../stores/auth'
import ResourceEditor from './ResourceEditor.vue'
import { detailRouteNames, resourceLabels, type ResourceKind } from './resourceTypes'

type Row = Record<string, unknown>
type Column = { key: string; title: string; mono?: boolean }

const descriptions: Record<ResourceKind, string> = {
  pilots: 'People and profiles responsible for aircraft and their flight history.',
  models: 'Aircraft register, current status and maintenance record.',
  airfields: 'Shared locations used across the club flight log.',
  flights: 'Recorded takeoffs, aircraft, airfields and battery usage.',
  batteries: 'Battery inventory, cycle counts and charge history.',
}
const columnMap: Record<ResourceKind, Column[]> = {
  pilots: [{ key: 'name', title: 'PILOT' }, { key: 'registration', title: 'REGISTRATION', mono: true }, { key: 'managerIds', title: 'MANAGERS' }],
  models: [{ key: 'name', title: 'MODEL' }, { key: 'type', title: 'TYPE' }, { key: 'pilots', title: 'PILOTS' }, { key: 'buildDate', title: 'BUILD DATE', mono: true }, { key: 'status', title: 'STATUS' }],
  airfields: [{ key: 'name', title: 'AIRFIELD' }, { key: 'latitude', title: 'LATITUDE', mono: true },
    { key: 'longitude', title: 'LONGITUDE', mono: true }],
  flights: [{ key: 'pilotId', title: 'PILOT' }, { key: 'modelId', title: 'MODEL' }, { key: 'takeoffAt', title: 'TAKEOFF', mono: true }, { key: 'durationSeconds', title: 'DURATION', mono: true }, { key: 'batteryIds', title: 'BATTERIES' }],
  batteries: [{ key: 'name', title: 'BATTERY' }, { key: 'pilotId', title: 'PILOT' }, { key: 'cellCount', title: 'CELLS', mono: true }, { key: 'cycles', title: 'CYCLES', mono: true }, { key: 'status', title: 'STATUS' }],
}

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const kind = computed(() => (route.meta.resource ?? 'pilots') as ResourceKind)
const columns = computed(() => columnMap[kind.value])
const canCreate = computed(() => kind.value === 'airfields' ? auth.hasRole('ADMIN') : auth.hasRole('ADMIN', 'PILOT'))
const rows = ref<Row[]>([])
const pilots = ref<PilotResponse[]>([])
const models = ref<ModelResponse[]>([])
const airfields = ref<AirfieldResponse[]>([])
const batteries = ref<BatteryResponse[]>([])
const pilotNames = ref(new Map<number, string>())
const modelNames = ref(new Map<number, string>())
const airfieldNames = ref(new Map<number, string>())
const busy = ref(true)
const error = ref('')
const editorOpen = ref(false)
const page = ref(Math.max(0, Number(route.query.page) || 0))
const totalPages = ref(0)
const totalElements = ref(0)
const pageData = reactive({ totalElements: 0 })
const filters = reactive({ pilotId: '', modelId: '', airfieldId: '', batteryId: '', fromDate: '', toDate: '' })
const exportFormat = ref<'csv' | 'xlsx'>('csv')
const exportBom = ref(false)
const exportBusy = ref(false)
const exportError = ref('')
const exportStatus = ref('')
const importInvoker = ref<HTMLButtonElement | null>(null)
const importOpen = ref(false)
const importFormat = ref<'csv' | 'xlsx'>('csv')
const importFile = ref<File | null>(null)
const importBusy = ref(false)
const importPhase = ref<'preview' | 'import' | ''>('')
const importPreview = ref<Awaited<ReturnType<typeof flightlogApi.flightTransfers.previewImport>> | null>(null)
const importError = ref('')
const importSuccess = ref('')
const importGeneration = ref(0)
let exportGeneration = 0
let viewActive = true
const canImportFlights = computed(() => kind.value === 'flights' && auth.hasRole('ADMIN', 'PILOT'))

watch(() => route.fullPath, () => {
  exportGeneration++
  exportBusy.value = false
  exportError.value = ''
  exportStatus.value = ''
  invalidateFlightPreview()
})

watch(() => [auth.username, auth.role, auth.session?.userId], () => {
  invalidateFlightPreview()
  if (!canImportFlights.value) importOpen.value = false
})

onBeforeUnmount(() => {
  viewActive = false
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
  const allPages = async <T,>(loadPage: (page: number) => Promise<PageResponse<T>>): Promise<T[]> => {
    const first = await loadPage(0)
    const content = [...first.content]
    for (let nextPage = 1; nextPage < first.totalPages; nextPage++) {
      content.push(...(await loadPage(nextPage)).content)
    }
    return content
  }
  if (kind.value === 'flights') {
    const [allPilots, allModels, allFields, allBatteries] = await Promise.all([
      allPages((page) => flightlogApi.pilots.list(page)),
      allPages((page) => flightlogApi.models.list(page)),
      allPages((page) => flightlogApi.airfields.list(page)),
      allPages((page) => flightlogApi.batteries.list(page)),
    ])
    if (!isCurrent()) return
    pilots.value = allPilots
    models.value = allModels
    airfields.value = allFields
    batteries.value = allBatteries
    modelNames.value = new Map(models.value.map((model) => [model.id ?? 0, model.name ?? `Model #${model.id}`]))
    airfieldNames.value = new Map(airfields.value.map((field) => [field.id ?? 0, field.name ?? `Airfield #${field.id}`]))
  } else if (kind.value === 'models' || kind.value === 'batteries') {
    pilots.value = await allPages((page) => flightlogApi.pilots.list(page))
  } else {
    return
  }
  pilotNames.value = new Map(pilots.value.map((pilot) => [pilot.id ?? 0, pilot.name ?? `Pilot #${pilot.id}`]))
}

async function load(): Promise<void> {
  await loadListForVisit(() => true)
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
  } : { page: page.value || undefined }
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
  importBusy.value = true
  importPhase.value = 'preview'
  importError.value = ''
  try {
    const result = await flightlogApi.flightTransfers.previewImport(file, format)
    if (!viewActive || generation !== importGeneration.value || importFile.value !== file
      || importFormat.value !== format || !canImportFlights.value) return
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
  importBusy.value = true
  importPhase.value = 'import'
  importError.value = ''
  importSuccess.value = ''
  try {
    const result = await flightlogApi.flightTransfers.import(file, format, preview.previewToken)
    if (!viewActive || generation !== importGeneration.value || importFile.value !== file
      || importPreview.value !== preview || importFormat.value !== format || !canImportFlights.value) return
    importSuccess.value = `Import complete: ${result.flights.create} created, ${result.flights.update} updated, ${result.flights.noOp} unchanged.`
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
  importOpen.value = false
  void nextTick(() => importInvoker.value?.focus())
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
  if (kind.value === 'flights') return row.event ? String(row.event) : `Airfield · ${airfieldNames.value.get(Number(row.airfieldId)) ?? `#${row.airfieldId}`}`
  if (kind.value === 'batteries') return `${row.capacity ?? '—'} mAh · ${row.cRating ?? '—'}C`
  return ''
}

function modelLabel(row: Row): string {
  return modelNames.value.get(Number(row.modelId)) ?? `Model #${row.modelId ?? ''}`
}

function displayValue(row: Row, key: string): string {
  if (key === 'type') return humanize(String(row.type ?? 'OTHER'))
  if (key === 'pilots' && Array.isArray(row.pilots)) {
    return (row.pilots as Array<{ name?: string }>).map((pilot) => pilot.name ?? 'Unnamed pilot').join(', ')
  }
  if (key === 'pilotId') return pilotNames.value.get(Number(row[key])) ?? `Pilot #${row[key] ?? ''}`
  if (key === 'batteryIds') return Array.isArray(row[key]) ? `${(row[key] as unknown[]).length} packs` : '—'
  if (key === 'durationSeconds') {
    const seconds = Number(row[key] ?? 0)
    return seconds ? `${Math.floor(seconds / 60)}m ${String(seconds % 60).padStart(2, '0')}s` : '—'
  }
  return String(row[key] ?? '—')
}

function statusClass(value: string): string {
  if (value === 'RETIRED' || value === 'CRASHED') return 'status-danger'
  if (value === 'MAINTENANCE_NEEDED' || value === 'BUILDING') return 'status-warning'
  return value === 'ACTIVE' || value === 'READY' ? '' : 'status-neutral'
}

onMounted(() => {
  if (route.query.create === '1' && canCreate.value) editorOpen.value = true
  if (route.query.pilotId) filters.pilotId = String(route.query.pilotId)
  if (route.query.modelId) filters.modelId = String(route.query.modelId)
  if (route.query.airfieldId) filters.airfieldId = String(route.query.airfieldId)
  if (route.query.batteryId) filters.batteryId = String(route.query.batteryId)
  if (route.query.fromDate) filters.fromDate = String(route.query.fromDate)
  if (route.query.toDate) filters.toDate = String(route.query.toDate)
  load()
})
</script>

<style scoped>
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
.export-bom { display: inline-flex; align-items: center; gap: 5px; color: #637168; font-size: 11px; }
.export-error { flex-basis: 100%; margin: 0; color: #a23827; font-size: 12px; }
@media (max-width: 780px) { .filter-row { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); } .filter-select, .filter-input { min-width: 0; } }
</style>