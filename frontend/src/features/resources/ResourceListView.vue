<template>
  <div class="page-enter">
    <header class="page-heading">
      <div><span class="eyebrow">{{ resourceLabels[kind].eyebrow }}</span>
        <h1>{{ resourceLabels[kind].plural }}</h1>
        <p>{{ descriptions[kind] }}</p></div>
      <div class="page-heading-actions">
        <button v-if="canCreate && !batteryHealthMode" ref="addButton" class="button button-primary" type="button" @click="openEditor">
          <Plus :size="16" /> Add {{ resourceLabels[kind].singular }}
        </button>
        <button v-if="kind === 'flights' && isAdmin" ref="backfillButton" class="button button-secondary" type="button"
          :disabled="backfillPreviewPending" :aria-busy="backfillPreviewPending ? 'true' : undefined"
          @click="requestWeatherBackfill">{{ WEATHER_BACKFILL_BUTTON_LABEL }}</button>
      </div>
    </header>

    <p v-if="copyFromError" class="form-error copy-from-error" role="alert">{{ copyFromError }}</p>
    <p v-if="backfillAlertMessage" class="form-error weather-backfill-alert" role="alert">{{ backfillAlertMessage }}</p>
    <p v-if="backfillMessage" class="weather-backfill-status" role="status">{{ backfillMessage }}</p>

    <section v-if="kind === 'airfields'" class="airfield-view-controls" role="group" aria-label="Airfield views">
      <button class="button" :class="airfieldMapView ? 'button-secondary' : 'button-primary'" type="button"
        :aria-pressed="!airfieldMapView" @click="setAirfieldView(false)">List</button>
      <button class="button" :class="airfieldMapView ? 'button-primary' : 'button-secondary'" type="button"
        :aria-pressed="airfieldMapView" @click="setAirfieldView(true)">Map</button>
    </section>

    <section v-if="kind === 'batteries'" class="battery-view-controls" role="group" aria-label="Battery views">
      <button class="button" :class="batteryHealthView ? 'button-secondary' : 'button-primary'" type="button"
        :aria-pressed="!batteryHealthView" @click="setBatteryView(false)">List</button>
      <button class="button" :class="batteryHealthView ? 'button-primary' : 'button-secondary'" type="button"
        :aria-pressed="batteryHealthView" @click="setBatteryView(true)">Health</button>
    </section>

    <BatteryHealthView v-if="batteryHealthMode" />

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

    <div v-if="!batteryHealthMode" ref="tableShell" class="table-shell">
      <div class="table-toolbar" :class="{ 'models-register-toolbar': kind === 'models' }">
        <span class="table-toolbar-title">{{ pageData.totalElements }} RECORDS</span>
        <form v-if="kind === 'flights'" class="filter-row" role="search" aria-label="Filter flights"
          @submit.prevent="applyFilters">
          <select v-model="filters.pilotId" class="filter-select" aria-label="Filter by pilot"><option value="">All pilots</option><option v-for="pilot in pilots" :key="pilot.id" :value="String(pilot.id)">{{ pilot.name }}</option></select>
          <select v-model="filters.modelId" class="filter-select" aria-label="Filter by model"><option value="">All models</option><option v-for="model in models" :key="model.id" :value="String(model.id)">{{ model.name }}</option></select>
          <select v-model="filters.airfieldId" class="filter-select" aria-label="Filter by airfield"><option value="">All airfields</option><option v-for="field in airfields" :key="field.id" :value="String(field.id)">{{ field.name }}</option></select>
          <select v-model="filters.batteryId" class="filter-select" aria-label="Filter by battery"><option value="">All batteries</option><option v-for="battery in batteries" :key="battery.id" :value="String(battery.id)">{{ battery.name }}</option></select>
          <input v-model="filters.fromDate" class="filter-input" type="date" aria-label="Takeoff on or after" />
          <input v-model="filters.toDate" class="filter-input" type="date" aria-label="Takeoff on or before" />
          <input id="flight-search-input" v-model="searchInput" class="filter-input register-search-input" type="text" aria-label="Search flights" placeholder="Event, weather, pilot, model, airfield, or battery" />
          <button class="button button-secondary filter-apply" type="submit"><SlidersHorizontal :size="14" /> Apply</button>
        </form>
        <form v-else-if="kind === 'pilots'" class="filter-row register-search" role="search"
          aria-label="Search pilots" @submit.prevent="applyRegisterSearch">
          <label class="register-search-label" for="pilot-search-input">Search pilots</label>
          <input id="pilot-search-input" v-model="searchInput" class="filter-input register-search-input" type="text" placeholder="Name, registration, or description" />
          <button class="button button-secondary filter-apply" type="submit"><SlidersHorizontal :size="14" /> Apply</button>
        </form>
        <form v-else-if="kind === 'airfields' && !airfieldMapView" class="filter-row register-search" role="search"
          aria-label="Search airfields" @submit.prevent="applyRegisterSearch">
          <label class="register-search-label" for="airfield-search-input">Search airfields</label>
          <input id="airfield-search-input" v-model="searchInput" class="filter-input register-search-input" type="text" placeholder="Airfield name or MA-DB ID" />
          <button class="button button-secondary filter-apply" type="submit"><SlidersHorizontal :size="14" /> Apply</button>
        </form>
        <form v-else-if="kind === 'models'" class="filter-row model-filter-form" role="search"
          aria-label="Search and filter models" @submit.prevent="applyModelFilters">
          <div class="model-filter-field">
            <label class="field-label" for="model-filter-name">Model name</label>
            <input id="model-filter-name" v-model="modelFilters.name" class="filter-input" type="text" />
          </div>
          <div class="model-filter-field">
            <label class="field-label" for="model-filter-type">Type</label>
            <select id="model-filter-type" v-model="modelFilters.type" class="filter-select">
              <option value="">All types</option>
              <option value="PLANE">Plane</option>
              <option value="HELICOPTER">Helicopter</option>
              <option value="DRONE">Drone</option>
              <option value="OTHER">Other</option>
            </select>
          </div>
          <div class="model-filter-field">
            <label class="field-label" for="model-filter-status">Status</label>
            <select id="model-filter-status" v-model="modelFilters.status" class="filter-select">
              <option value="">All statuses</option>
              <option value="BUILDING">Building</option>
              <option value="READY">Ready</option>
              <option value="MAINTENANCE_NEEDED">Maintenance Needed</option>
              <option value="CRASHED">Crashed</option>
              <option value="RETIRED">Retired</option>
            </select>
          </div>
          <div class="model-filter-field">
            <label class="field-label" for="model-filter-min-size">Minimum size (mm)</label>
            <input id="model-filter-min-size" v-model="modelFilters.minSizeMm" class="filter-input" type="text" inputmode="numeric" />
          </div>
          <div class="model-filter-field">
            <label class="field-label" for="model-filter-max-size">Maximum size (mm)</label>
            <input id="model-filter-max-size" v-model="modelFilters.maxSizeMm" class="filter-input" type="text" inputmode="numeric" />
          </div>
          <div class="model-filter-field">
            <label class="field-label" for="model-filter-min-weight">Minimum weight (g)</label>
            <input id="model-filter-min-weight" v-model="modelFilters.minWeightGrams" class="filter-input" type="text" inputmode="decimal" />
          </div>
          <div class="model-filter-field">
            <label class="field-label" for="model-filter-max-weight">Maximum weight (g)</label>
            <input id="model-filter-max-weight" v-model="modelFilters.maxWeightGrams" class="filter-input" type="text" inputmode="decimal" />
          </div>
          <div class="model-filter-actions">
            <button class="button button-secondary filter-apply" type="submit" @click.prevent="applyModelFilters"><SlidersHorizontal :size="14" /> Apply</button>
          </div>
        </form>
        <form v-else-if="kind === 'batteries'" class="filter-row battery-search" role="search" aria-label="Search batteries"
          @submit.prevent="applyBatterySearch">
          <label class="battery-search-label" for="battery-search-input">Search batteries</label>
          <input id="battery-search-input" v-model="batterySearch" class="filter-input" type="text" placeholder="Battery name" />
          <button class="button button-secondary filter-apply" type="submit"><SlidersHorizontal :size="14" /> Apply</button>
        </form>
        <div v-if="hasSortControls" class="sort-controls" role="group" aria-label="Sort register">
          <div class="sort-field">
            <label class="field-label sort-label" for="register-sort-by">Sort by</label>
            <select id="register-sort-by" v-model="sortKey" class="filter-select sort-select"
              @change="onSortByChange">
              <option value="">Most recently added</option>
              <option value="flightCount">Flight count</option>
              <option value="totalDurationSeconds">Total flight time</option>
              <option value="averageDurationSeconds">Average duration</option>
              <option v-if="kind === 'pilots'" value="lastFlightDate">Last flight date</option>
              <option v-else value="usagePerPilot">Usage per pilot</option>
            </select>
          </div>
          <div class="sort-field">
            <label class="field-label sort-label" for="register-sort-direction">Sort direction</label>
            <select id="register-sort-direction" v-model="sortOrder" class="filter-select sort-select"
              :disabled="!sortKey" @change="onSortOrderChange">
              <option value="desc">Descending</option>
              <option value="asc">Ascending</option>
            </select>
          </div>
        </div>
        <span v-if="showToolbarNote" class="table-toolbar-note">Sorted by most recently added</span>
        <SavedViewsControl v-if="!batteryHealthMode && !(kind === 'airfields' && airfieldMapView)"
          :kind="savedViewKind" />
      </div>

      <AsyncState :busy="busy" :error="error" :empty="rows.length === 0" :empty-title="emptyTitle"
        :empty-message="`When a ${resourceLabels[kind].singular} is added, it will appear in this register.`" @retry="load">
        <template #empty-action><button v-if="canCreate" class="button button-primary" type="button" @click="openEditor"><Plus :size="15" /> Add first {{ resourceLabels[kind].singular }}</button></template>
        <div class="table-scroll" :class="{ 'battery-register-scroll': kind === 'batteries', 'models-register-scroll': kind === 'models' }">
          <table class="data-table">
            <thead>
              <tr>
                <th v-for="column in columns" :key="column.key" :aria-sort="ariaSort(column.key)">
                  <button v-if="sortHeaderKey(column.key)" type="button" class="sort-header-button"
                    :aria-label="`Sort by ${column.title}`"
                    @click="toggleHeaderSort(column.key)">{{ column.title }}</button>
                  <template v-else>{{ column.title }}</template>
                </th>
                <th><span class="sr-only">Open record</span></th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in rows" :key="String(row.id)">
                <td v-for="(column, index) in columns" :key="column.key">
                  <RouterLink v-if="index === 0" class="table-primary table-link" :to="detailTarget(row)">
                    <span v-if="kind === 'models' || kind === 'pilots'" class="cell-with-image">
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
                  <span v-else-if="kind === 'batteries' && column.key === 'health'" class="health-cell">
                    <template v-if="batteryHealthKnown(row.health)">
                      <span class="status-chip" :class="batteryHealthStatusClass(row.health)">{{ batteryHealthStatusText(row.health) }}</span>
                      <span class="health-score">{{ batteryHealthScoreText(row.health) }}</span>
                      <span class="health-trend" role="img" :aria-label="batteryHealthTrendLabel(row.health)">
                        <TrendingUp v-if="batteryHealthTrendKey(row.health) === 'IMPROVING'" :size="14" aria-hidden="true" />
                        <TrendingDown v-else-if="batteryHealthTrendKey(row.health) === 'DECLINING'" :size="14" aria-hidden="true" />
                        <Minus v-else-if="batteryHealthTrendKey(row.health) === 'STABLE'" :size="14" aria-hidden="true" />
                        <CircleHelp v-else :size="14" aria-hidden="true" />
                      </span>
                    </template>
                    <span v-else class="cell-text health-unknown">Unknown</span>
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

    <ResourceEditor v-if="!batteryHealthMode" :open="editorOpen" :kind="kind" :copy-source="copySource"
      @close="closeEditor" @saved="load" />

    <div v-if="backfillDialogOpen" class="modal-backdrop weather-backfill-backdrop" @click.self="cancelWeatherBackfill">
      <section ref="backfillDialog" class="modal-panel weather-backfill-dialog" role="alertdialog" aria-modal="true"
        aria-labelledby="weather-backfill-title" aria-describedby="weather-backfill-description"
        :aria-busy="backfillApplyPending ? 'true' : undefined"
        @keydown.esc.stop.prevent="cancelWeatherBackfill" @keydown.tab="trapBackfillFocus">
        <header class="modal-header"><div><p class="eyebrow">FLIGHTS / WEATHER</p><h2 id="weather-backfill-title">{{ WEATHER_BACKFILL_DIALOG_TITLE }}</h2></div></header>
        <div class="modal-body">
          <p id="weather-backfill-description">{{ weatherBackfillDialogDescription(backfillCandidateCount) }}</p>
          <p v-if="backfillDialogError" class="form-error" role="alert">{{ backfillDialogError }}</p>
          <div class="form-actions">
            <button ref="backfillCancelButton" class="button button-secondary" type="button" :disabled="backfillApplyPending" @click="cancelWeatherBackfill">{{ WEATHER_BACKFILL_CANCEL_LABEL }}</button>
            <button class="button button-primary" type="button" :disabled="backfillApplyPending" @click="confirmWeatherBackfill">{{ WEATHER_BACKFILL_CONFIRM_LABEL }}</button>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<script lang="ts">
let pendingSortHeaderLabel: string | null = null
let pendingFlightCopySource: unknown = null
</script>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter, type RouteLocationRaw } from 'vue-router'
import { ArrowUpRight, CircleHelp, Minus, Plus, SlidersHorizontal, TrendingDown, TrendingUp } from '@lucide/vue'
import AsyncState from '../../components/AsyncState.vue'
import ModelImage from '../../components/ModelImage.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import { ApiError } from '../../api/client'
import type {
  AirfieldResponse, BatteryResponse, FlightListSort, FlightResponse, ListSortOrder, ModelResponse, PilotResponse,
} from '../../api/types'
import { flightlogApi } from '../../services/flightlogApi'
import { useAuthStore } from '../../stores/auth'
import AirfieldMap from './AirfieldMap.vue'
import BatteryHealthView from '../batteries/BatteryHealthView.vue'
import SavedViewsControl from '../savedViews/SavedViewsControl.vue'
import { savedViewKindForResource } from '../savedViews/savedViews'
import { isMapLatitude, type MapPoint } from './airfieldMapGeometry'
import ResourceEditor from './ResourceEditor.vue'
import { detailRouteNames, resourceLabels, type ResourceKind } from './resourceTypes'
import { fetchAllPages } from './resourcePaging'
import {
  useWeatherBackfill, WEATHER_BACKFILL_BUTTON_LABEL, WEATHER_BACKFILL_CANCEL_LABEL,
  WEATHER_BACKFILL_CONFIRM_LABEL, WEATHER_BACKFILL_DIALOG_TITLE, weatherBackfillDialogDescription,
} from '../flights/weatherBackfill'
import {
  formatAverageDuration, formatDuration, formatIsoDate, formatPlainInteger, formatUsagePerPilot,
} from '../statistics/flightStatistics'

type Row = Record<string, unknown>
type Column = { key: string; title: string; mono?: boolean }
type ModelFilterKey = 'name' | 'type' | 'status' | 'minSizeMm' | 'maxSizeMm' | 'minWeightGrams' | 'maxWeightGrams'
type ModelFilterValues = Partial<Record<ModelFilterKey, string>>
type SortKey = 'flightCount' | 'totalDurationSeconds' | 'averageDurationSeconds' | 'lastFlightDate' | 'usagePerPilot'
  | 'pilotName' | 'modelName' | 'takeoffAt' | 'durationSeconds' | 'takeoffLandingCount'
  | 'name' | 'cellCount' | 'capacity' | 'cycles' | 'healthScore' | 'status'
  | 'latitude' | 'longitude' | 'elevationMeters' | 'visibility' | 'madbId'
const pilotSortKeys = new Set<SortKey>(['flightCount', 'totalDurationSeconds', 'averageDurationSeconds',
  'lastFlightDate'])
const modelSortKeys = new Set<SortKey>(['flightCount', 'totalDurationSeconds', 'averageDurationSeconds',
  'usagePerPilot'])
const flightSortKeys = new Set<SortKey>(['pilotName', 'modelName', 'takeoffAt', 'durationSeconds',
  'takeoffLandingCount'])
const batterySortKeys = new Set<SortKey>(['name', 'cellCount', 'capacity', 'cycles', 'healthScore', 'status'])
const airfieldSortKeys = new Set<SortKey>(['name', 'latitude', 'longitude', 'elevationMeters', 'visibility',
  'madbId', 'flightCount', 'lastFlightDate'])
const sortKeysByKind: Record<ResourceKind, Set<SortKey>> = {
  pilots: pilotSortKeys,
  models: modelSortKeys,
  flights: flightSortKeys,
  batteries: batterySortKeys,
  airfields: airfieldSortKeys,
}
const columnSortKeyMaps: Record<ResourceKind, Record<string, SortKey>> = {
  pilots: {
    flightCount: 'flightCount', totalDurationSeconds: 'totalDurationSeconds',
    averageDurationSeconds: 'averageDurationSeconds', lastFlightDate: 'lastFlightDate',
  },
  models: {
    flightCount: 'flightCount', totalDurationSeconds: 'totalDurationSeconds',
    averageDurationSeconds: 'averageDurationSeconds', usagePerPilot: 'usagePerPilot',
  },
  flights: {
    pilotId: 'pilotName', modelId: 'modelName', takeoffAt: 'takeoffAt',
    durationSeconds: 'durationSeconds', takeoffLandingCount: 'takeoffLandingCount',
  },
  batteries: {
    name: 'name', cellCount: 'cellCount', capacity: 'capacity', cycles: 'cycles',
    health: 'healthScore', status: 'status',
  },
  airfields: {
    name: 'name', latitude: 'latitude', longitude: 'longitude', elevationMeters: 'elevationMeters',
    visibility: 'visibility', madbId: 'madbId', flightCount: 'flightCount',
    lastFlightDate: 'lastFlightDate',
  },
}

const modelFilterKeys: ModelFilterKey[] = [
  'name', 'type', 'status', 'minSizeMm', 'maxSizeMm', 'minWeightGrams', 'maxWeightGrams',
]
const modelTypes = new Set(['PLANE', 'HELICOPTER', 'DRONE', 'OTHER'])
const modelStatuses = new Set(['BUILDING', 'READY', 'MAINTENANCE_NEEDED', 'CRASHED', 'RETIRED'])

function emptyModelFilters(): Record<ModelFilterKey, string> {
  return {
    name: '', type: '', status: '', minSizeMm: '', maxSizeMm: '', minWeightGrams: '', maxWeightGrams: '',
  }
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
  pilots: [{ key: 'name', title: 'PILOT' }, { key: 'registration', title: 'REGISTRATION', mono: true },
    { key: 'managerIds', title: 'MANAGERS' }, { key: 'flightCount', title: 'FLIGHTS' },
    { key: 'totalDurationSeconds', title: 'FLIGHT TIME' }, { key: 'averageDurationSeconds', title: 'AVG DURATION' },
    { key: 'lastFlightDate', title: 'LAST FLIGHT' }],
  models: [{ key: 'name', title: 'MODEL' }, { key: 'type', title: 'TYPE' }, { key: 'pilots', title: 'PILOTS' },
    { key: 'buildDate', title: 'BUILD DATE', mono: true }, { key: 'status', title: 'STATUS' },
    { key: 'flightCount', title: 'FLIGHTS' }, { key: 'totalDurationSeconds', title: 'FLIGHT TIME' },
    { key: 'averageDurationSeconds', title: 'AVG DURATION' }, { key: 'usagePerPilot', title: 'USAGE PER PILOT' }],
  airfields: [{ key: 'name', title: 'AIRFIELD' }, { key: 'latitude', title: 'LATITUDE', mono: true },
    { key: 'longitude', title: 'LONGITUDE', mono: true }, { key: 'elevationMeters', title: 'ELEVATION' },
    { key: 'types', title: 'FLYING TYPES' }, { key: 'visibility', title: 'VISIBILITY' },
    { key: 'websiteUrl', title: 'WEBSITE' }, { key: 'madbId', title: 'MADB' },
    { key: 'flightCount', title: 'FLIGHTS' }, { key: 'lastFlightDate', title: 'LAST FLIGHT' }],
  flights: [{ key: 'pilotId', title: 'PILOT' }, { key: 'modelId', title: 'MODEL' }, { key: 'takeoffAt', title: 'TAKEOFF', mono: true }, { key: 'durationSeconds', title: 'DURATION', mono: true }, { key: 'takeoffLandingCount', title: 'TAKEOFFS / LANDINGS', mono: true }, { key: 'batteryIds', title: 'BATTERIES' }],
  batteries: [{ key: 'name', title: 'BATTERY' }, { key: 'pilots', title: 'PILOTS' }, { key: 'cellCount', title: 'CELLS', mono: true }, { key: 'capacity', title: 'CAPACITY', mono: true }, { key: 'cycles', title: 'LIFETIME CYCLES', mono: true }, { key: 'health', title: 'HEALTH' }, { key: 'status', title: 'STATUS' }],
}

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const isAdmin = computed(() => auth.hasRole('ADMIN'))
const kind = computed(() => (route.meta.resource ?? 'pilots') as ResourceKind)
const savedViewKind = computed(() => savedViewKindForResource(kind.value))
const {
  previewPending: backfillPreviewPending, applyPending: backfillApplyPending, dialogOpen: backfillDialogOpen,
  candidateCount: backfillCandidateCount, message: backfillMessage, alertMessage: backfillAlertMessage,
  dialogError: backfillDialogError, preview: previewWeatherBackfill, apply: applyWeatherBackfill,
  cancel: cancelWeatherBackfillRequest, invalidate: invalidateWeatherBackfill,
} = useWeatherBackfill()
const batteryHealthView = ref(false)
const batteryHealthMode = computed(() => kind.value === 'batteries' && batteryHealthView.value)
const columns = computed(() => columnMap[kind.value])
const hasSortControls = computed(() => kind.value === 'pilots' || kind.value === 'models')
const showToolbarNote = computed(() => kind.value !== 'flights' && sortKey.value === '')
const canCreate = computed(() => auth.hasRole('ADMIN', 'PILOT'))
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
const copySource = ref<FlightResponse | null>(null)
const copyFromError = ref('')
const addButton = ref<HTMLButtonElement | null>(null)
const backfillButton = ref<HTMLButtonElement | null>(null)
const backfillDialog = ref<HTMLElement | null>(null)
const backfillCancelButton = ref<HTMLButtonElement | null>(null)
const tableShell = ref<HTMLElement | null>(null)
const airfieldMapView = ref(false)
const overviewData = ref<AirfieldResponse[]>([])
const overviewBusy = ref(false)
const overviewError = ref('')
const page = ref(Math.max(0, Number(route.query.page) || 0))
const totalPages = ref(0)
const totalElements = ref(0)
const pageData = reactive({ totalElements: 0 })
const filters = reactive({ pilotId: '', modelId: '', airfieldId: '', batteryId: '', fromDate: '', toDate: '' })
const modelFilters = reactive<Record<ModelFilterKey, string>>(emptyModelFilters())
const activeModelFilters = ref<ModelFilterValues>({})
const batterySearch = ref('')
const batteryQuery = ref('')
const searchInput = ref('')
const activeSearch = ref('')
const sortKey = ref<'' | SortKey>('')
const sortOrder = ref<'asc' | 'desc'>('desc')
let listGeneration = 0
let airfieldListGeneration = 0
let overviewGeneration = 0
let copyFromGeneration = 0
let viewActive = true
const emptyTitle = computed(() => {
  if (kind.value === 'batteries' && batteryQuery.value !== '') return 'No batteries match this search'
  if (kind.value === 'models' && Object.keys(activeModelFilters.value).length > 0) {
    return 'No models match this search'
  }
  if (activeSearch.value !== '' && ['pilots', 'airfields', 'flights'].includes(kind.value)) {
    return `No ${resourceLabels[kind.value].plural.toLowerCase()} match this search`
  }
  return `No ${resourceLabels[kind.value].plural.toLowerCase()} yet`
})
const overviewMapPoints = computed<MapPoint[]>(() => overviewData.value
  .filter((field) => field.id !== undefined && field.name !== undefined
    && Number.isFinite(field.latitude) && Number.isFinite(field.longitude)
    && isMapLatitude(field.latitude))
  .map((field) => ({ id: field.id, name: field.name, latitude: field.latitude, longitude: field.longitude })))
const overviewFallbackPoints = computed(() => overviewData.value
  .filter((field) => !isMapLatitude(field.latitude)))

function openEditor(): void {
  copySource.value = null
  editorOpen.value = true
}

async function closeEditor(): Promise<void> {
  editorOpen.value = false
  copySource.value = null
  await nextTick()
  addButton.value?.focus()
}

async function requestWeatherBackfill(): Promise<void> {
  await previewWeatherBackfill()
}

async function cancelWeatherBackfill(): Promise<void> {
  if (!cancelWeatherBackfillRequest()) return
  await nextTick()
  backfillButton.value?.focus()
}

async function confirmWeatherBackfill(): Promise<void> {
  const outcome = await applyWeatherBackfill()
  if (outcome === 'success') {
    await nextTick()
    backfillButton.value?.focus()
  } else if (outcome === 'error') {
    await nextTick()
    backfillCancelButton.value?.focus()
  }
}

function backfillFocusableElements(): HTMLElement[] {
  const root = backfillDialog.value
  if (!root) return []
  return [...root.querySelectorAll<HTMLElement>(
    'a[href], button, input, select, textarea, [tabindex]:not([tabindex="-1"])',
  )].filter((element) => !(element as HTMLButtonElement).disabled
    && element.getAttribute('aria-hidden') !== 'true'
    && (element as HTMLInputElement).type !== 'hidden')
}

function trapBackfillFocus(event: KeyboardEvent): void {
  if (event.key !== 'Tab') return
  const items = backfillFocusableElements()
  if (!items.length) {
    event.preventDefault()
    return
  }
  const first = items[0]
  const last = items[items.length - 1]
  const active = document.activeElement
  if (event.shiftKey) {
    if (active === first || !backfillDialog.value?.contains(active)) {
      event.preventDefault()
      last.focus()
    }
  } else if (active === last || !backfillDialog.value?.contains(active)) {
    event.preventDefault()
    first.focus()
  }
}

function handleBackfillDocumentKeydown(event: KeyboardEvent): void {
  if (event.key !== 'Escape' || event.defaultPrevented || !backfillDialogOpen.value) return
  event.preventDefault()
  void cancelWeatherBackfill()
}

async function focusBackfillCancel(): Promise<void> {
  await nextTick()
  if (!backfillDialogOpen.value) return
  const target = backfillCancelButton.value ?? backfillFocusableElements()[0]
  target?.focus()
}

watch(backfillDialogOpen, (open) => {
  if (open) {
    document.addEventListener('keydown', handleBackfillDocumentKeydown)
    void focusBackfillCancel()
  } else {
    document.removeEventListener('keydown', handleBackfillDocumentKeydown)
  }
})

watch(kind, (value) => {
  if (value !== 'flights') invalidateWeatherBackfill()
})

function copyFromId(): number | null {
  if (kind.value !== 'flights') return null
  const raw = route.query.copyFrom
  if (typeof raw !== 'string' || !/^[1-9]\d*$/u.test(raw)) return null
  const parsed = Number(raw)
  return Number.isSafeInteger(parsed) ? parsed : null
}

async function openCopiedFlight(): Promise<void> {
  const flightId = copyFromId()
  if (flightId === null) return
  copyFromError.value = ''
  const operation = ++copyFromGeneration
  let copiedFlight: FlightResponse | null = null
  try {
    const flight = await flightlogApi.flights.get(flightId)
    copiedFlight = flight
    if (!viewActive || operation !== copyFromGeneration || kind.value !== 'flights') return
    copySource.value = flight
    editorOpen.value = true
    pendingFlightCopySource = flight
    const query = { ...route.query }
    delete query.copyFrom
    await router.replace({ query })
    await nextTick()
    if (pendingFlightCopySource === flight) pendingFlightCopySource = null
  } catch (cause) {
    if (copiedFlight && pendingFlightCopySource === copiedFlight) pendingFlightCopySource = null
    if (!viewActive || operation !== copyFromGeneration || kind.value !== 'flights') return
    copySource.value = null
    copyFromError.value = cause instanceof ApiError ? cause.message : 'Unable to load the flight to copy.'
  }
}

function consumePendingFlightCopySource(): FlightResponse | null {
  const source = pendingFlightCopySource as FlightResponse | null
  pendingFlightCopySource = null
  return source
}

onBeforeUnmount(() => {
  viewActive = false
  listGeneration++
  airfieldListGeneration++
  overviewGeneration++
  copyFromGeneration++
  document.removeEventListener('keydown', handleBackfillDocumentKeydown)
  invalidateWeatherBackfill()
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
  } else if (kind.value === 'models' || kind.value === 'batteries') {
    pilots.value = await fetchAllPages((page) => flightlogApi.pilots.list(page))
  } else {
    return
  }
  pilotNames.value = new Map(pilots.value.map((pilot) => [pilot.id ?? 0, pilot.name ?? `Pilot #${pilot.id}`]))
}

async function restorePendingSortFocus(): Promise<void> {
  if (!pendingSortHeaderLabel || !viewActive) return
  const label = pendingSortHeaderLabel
  await nextTick()
  if (!viewActive) return
  pendingSortHeaderLabel = null
  const controls = tableShell.value?.querySelectorAll<HTMLButtonElement>('button.sort-header-button') ?? []
  const target = [...controls].find((control) => control.getAttribute('aria-label') === label)
  target?.focus()
}

async function load(): Promise<void> {
  const listVisit = ++listGeneration
  const isListCurrent = () => viewActive && listVisit === listGeneration
  if (kind.value !== 'airfields') {
    await loadListForVisit(isListCurrent)
    await restorePendingSortFocus()
    return
  }
  const generation = ++airfieldListGeneration
  const isCurrent = () => isListCurrent() && generation === airfieldListGeneration
    && kind.value === 'airfields'
  await Promise.all([
    loadListForVisit(isCurrent),
    airfieldMapView.value ? loadOverview() : Promise.resolve(),
  ])
  await restorePendingSortFocus()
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

function setBatteryView(health: boolean): void {
  if (kind.value !== 'batteries' || batteryHealthView.value === health) return
  batteryHealthView.value = health
  if (health) editorOpen.value = false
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
        const result = await flightlogApi.pilots.list(page.value, 20,
          { ...searchRouteQuery(), ...sortRouteQuery() })
        if (!isCurrent()) return
        rows.value = mapRows(result.content)
        setPageMeta(result)
        break
      }
      case 'models': {
        const result = await flightlogApi.models.list(page.value, 20, undefined, {
          ...activeModelFilters.value, ...sortRouteQuery(),
        })
        if (!isCurrent()) return
        rows.value = mapRows(result.content)
        setPageMeta(result)
        break
      }
      case 'airfields': {
        const filterQuery = { ...searchRouteQuery(), ...sortRouteQuery() }
        const result = Object.keys(filterQuery).length === 0
          ? await flightlogApi.airfields.list(page.value)
          : await flightlogApi.airfields.list(page.value, 20, undefined, filterQuery)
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
          ...searchRouteQuery(),
          ...flightSortQuery(),
        })
        if (!isCurrent()) return
        rows.value = mapRows(result.content)
        setPageMeta(result)
        break
      }
      case 'batteries': {
        const sortQuery = sortRouteQuery()
        const result = sortKey.value === ''
          ? await flightlogApi.batteries.list(page.value, 20, batteryQuery.value || undefined)
          : await flightlogApi.batteries.list(page.value, 20, batteryQuery.value || undefined, sortQuery)
        if (!isCurrent()) return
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

async function applyRegisterSearch(): Promise<void> {
  activeSearch.value = searchInput.value.trim()
  searchInput.value = activeSearch.value
  page.value = 0
  await saveFilters()
  if (!viewActive) return
  await load()
}

async function applyFilters(): Promise<void> {
  activeSearch.value = searchInput.value.trim()
  searchInput.value = activeSearch.value
  page.value = 0
  await saveFilters()
  if (!viewActive) return
  await load()
}

function clearModelFilters(): void {
  for (const key of modelFilterKeys) modelFilters[key] = ''
}

async function applyModelFilters(): Promise<void> {
  const active: ModelFilterValues = {}
  for (const key of modelFilterKeys) {
    const trimmed = modelFilters[key].trim()
    if (key === 'name') modelFilters.name = trimmed
    if (trimmed === '') continue
    if (key === 'type' && !modelTypes.has(trimmed)) continue
    if (key === 'status' && !modelStatuses.has(trimmed)) continue
    active[key] = trimmed
  }
  if (Object.keys(active).length === 0) clearModelFilters()
  activeModelFilters.value = active
  page.value = 0
  await saveFilters()
  if (!viewActive) return
  await load()
}

function restoreModelFilters(): void {
  const controls = emptyModelFilters()
  const active: ModelFilterValues = {}
  for (const key of modelFilterKeys) {
    const value = route.query[key]
    if (typeof value !== 'string') continue
    const trimmed = value.trim()
    if (trimmed === '') continue
    if (key === 'type' && !modelTypes.has(trimmed)) continue
    if (key === 'status' && !modelStatuses.has(trimmed)) continue
    controls[key] = trimmed
    active[key] = trimmed
  }
  Object.assign(modelFilters, controls)
  activeModelFilters.value = active
}

function modelFilterRouteQuery(): Record<string, string | undefined> {
  const query: Record<string, string | undefined> = {}
  for (const key of modelFilterKeys) {
    const value = activeModelFilters.value[key]
    if (value !== undefined && value !== '') query[key] = value
  }
  return query
}

async function applyBatterySearch(): Promise<void> {
  batteryQuery.value = batterySearch.value.trim()
  batterySearch.value = batteryQuery.value
  page.value = 0
  await saveFilters()
  if (!viewActive) return
  await load()
}

async function saveFilters(): Promise<void> {
  const query = kind.value === 'flights' ? {
    pilotId: filters.pilotId || undefined, modelId: filters.modelId || undefined,
    airfieldId: filters.airfieldId || undefined, batteryId: filters.batteryId || undefined,
    fromDate: filters.fromDate || undefined, toDate: filters.toDate || undefined,
    ...searchRouteQuery(),
    page: page.value || undefined,
    ...sortRouteQuery(),
  } : { page: page.value || undefined,
    ...(kind.value === 'models' ? modelFilterRouteQuery() : {}),
    ...(kind.value === 'batteries' && batteryQuery.value ? { name: batteryQuery.value } : {}),
    ...searchRouteQuery(),
    ...(kind.value === 'airfields' && airfieldMapView.value ? { view: 'map' } : {}),
    ...sortRouteQuery() }
  await router.replace({ query })
  await nextTick()
}

function searchRouteQuery(): Record<string, string | undefined> {
  return activeSearch.value === '' ? {} : { search: activeSearch.value }
}

function sortRouteQuery(): Record<string, string | undefined> {
  if (sortKey.value === '') return {}
  return { sort: sortKey.value, order: sortOrder.value }
}

function flightSortQuery(): { sort?: FlightListSort; order?: ListSortOrder } {
  const query = sortRouteQuery()
  if (query.sort === undefined) return {}
  return { sort: query.sort as FlightListSort, order: query.order as ListSortOrder }
}

function restoreSort(): void {
  const keys = sortKeysByKind[kind.value]
  const rawSort = route.query.sort
  const rawOrder = route.query.order
  const sortValue = typeof rawSort === 'string' ? rawSort.trim() : ''
  if (sortValue !== '' && keys.has(sortValue as SortKey)) {
    sortKey.value = sortValue as SortKey
    const orderValue = typeof rawOrder === 'string' ? rawOrder.trim() : ''
    sortOrder.value = orderValue === 'asc' ? 'asc' : 'desc'
  } else {
    sortKey.value = ''
    sortOrder.value = 'desc'
  }
}

function sortHeaderKey(columnKey: string): SortKey | null {
  return columnSortKeyMaps[kind.value][columnKey] ?? null
}

function ariaSort(columnKey: string): 'ascending' | 'descending' | 'none' | undefined {
  const key = sortHeaderKey(columnKey)
  if (key === null) return undefined
  if (sortKey.value !== key) return 'none'
  return sortOrder.value === 'desc' ? 'descending' : 'ascending'
}

async function applySortChange(): Promise<void> {
  page.value = 0
  await saveFilters()
  if (!viewActive) return
  await load()
}

function onSortByChange(): void {
  if (sortKey.value === '') sortOrder.value = 'desc'
  void applySortChange()
}

function onSortOrderChange(): void {
  void applySortChange()
}

function toggleHeaderSort(columnKey: string): void {
  const key = sortHeaderKey(columnKey)
  if (key === null) return
  if (sortKey.value === key) {
    sortOrder.value = sortOrder.value === 'desc' ? 'asc' : 'desc'
  } else {
    sortKey.value = key
    sortOrder.value = 'desc'
  }
  const title = columns.value.find((column) => column.key === columnKey)?.title
  if (title) pendingSortHeaderLabel = `Sort by ${title}`
  void applySortChange()
}

async function changePage(nextPage: number): Promise<void> {
  page.value = nextPage
  await saveFilters()
  if (!viewActive) return
  await load()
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
  if (kind.value === 'batteries') return `Manufacturer: ${row.manufacturer ?? 'Unknown'} · Type: ${row.batteryType ?? 'Unknown'} · Continuous discharge (C): ${row.cRating ?? 'Unknown'} · Charge (C): ${row.chargeCRating ?? 'Unknown'} · Maximum discharge (C): ${row.maxDischargeCRating ?? 'Unknown'} · Purchase date: ${row.purchaseDate ?? 'Unknown'} · Weight (g): ${row.weightGrams ?? 'Unknown'}`
  return ''
}

function modelLabel(row: Row): string {
  return modelNames.value.get(Number(row.modelId)) ?? `Model #${row.modelId ?? ''}`
}

type BatteryHealthData = { score?: unknown; status?: unknown; trend?: unknown }

function batteryHealth(value: unknown): BatteryHealthData | null {
  return value != null && typeof value === 'object' ? value as BatteryHealthData : null
}

function batteryHealthKnown(value: unknown): boolean {
  const health = batteryHealth(value)
  return health != null && health.status != null && health.status !== 'UNKNOWN' && health.score != null
}

function batteryHealthStatusClass(value: unknown): string {
  const status = batteryHealth(value)?.status
  if (status === 'FAIR') return 'status-warning'
  if (status === 'POOR') return 'status-danger'
  return ''
}

function batteryHealthStatusText(value: unknown): string {
  return humanize(String(batteryHealth(value)?.status ?? 'UNKNOWN'))
}

function batteryHealthScoreText(value: unknown): string {
  const score = batteryHealth(value)?.score
  return score == null ? '' : String(score)
}

function batteryHealthTrendKey(value: unknown): 'IMPROVING' | 'DECLINING' | 'STABLE' | 'UNKNOWN' {
  const trend = batteryHealth(value)?.trend
  return trend === 'IMPROVING' || trend === 'DECLINING' || trend === 'STABLE' ? trend : 'UNKNOWN'
}

function batteryHealthTrendLabel(value: unknown): string {
  return `Trend: ${humanize(batteryHealthTrendKey(value))}`
}

function displayValue(row: Row, key: string): string {
  if (key === 'flightCount') return formatPlainInteger(Number(row[key] ?? 0))
  if (key === 'totalDurationSeconds') return formatDuration(Number(row[key] ?? 0))
  if (key === 'averageDurationSeconds') {
    return formatAverageDuration(Number(row.flightCount ?? 0), Number(row.totalDurationSeconds ?? 0))
  }
  if (key === 'lastFlightDate') return formatIsoDate(row.lastFlightDate as string | null | undefined)
  if (key === 'usagePerPilot') {
    return formatUsagePerPilot(Number(row.flightCount ?? 0), Array.isArray(row.pilots) ? row.pilots.length : 0)
  }
  if (kind.value === 'batteries' && key === 'capacity') {
    return row.capacity == null || row.capacity === '' ? '—' : `${row.capacity} mAh`
  }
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
  if (key === 'durationSeconds') return formatDuration(Number(row[key] ?? 0))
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
  restoreSort()
  if (kind.value === 'models') restoreModelFilters()
  if (kind.value === 'batteries' && typeof route.query.name === 'string' && route.query.name.trim() !== '') {
    const restoredName = route.query.name.trim()
    batterySearch.value = restoredName
    batteryQuery.value = restoredName
  }
  if (['pilots', 'airfields', 'flights'].includes(kind.value)
    && typeof route.query.search === 'string' && route.query.search.trim() !== '') {
    const restoredSearch = route.query.search.trim()
    searchInput.value = restoredSearch
    activeSearch.value = restoredSearch
  }
  if (route.query.pilotId) filters.pilotId = String(route.query.pilotId)
  if (route.query.modelId) filters.modelId = String(route.query.modelId)
  if (route.query.airfieldId) filters.airfieldId = String(route.query.airfieldId)
  if (route.query.batteryId) filters.batteryId = String(route.query.batteryId)
  if (route.query.fromDate) filters.fromDate = String(route.query.fromDate)
  if (route.query.toDate) filters.toDate = String(route.query.toDate)
  if (kind.value === 'flights') {
    const pendingCopy = consumePendingFlightCopySource()
    if (pendingCopy) {
      copySource.value = pendingCopy
      editorOpen.value = true
    } else {
      void openCopiedFlight()
    }
  }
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
.page-heading-actions { display: flex; flex-wrap: wrap; align-items: center; justify-content: flex-end; gap: 8px; }
.weather-backfill-alert { margin: -8px 0 15px; }
.weather-backfill-status { margin: -8px 0 15px; padding: 10px 12px; color: var(--c-314036); background: var(--c-eef4ec); border: 1px solid var(--c-d5e1d3); border-radius: 4px; font-size: 11px; line-height: 1.5; }
.weather-backfill-dialog .form-error { margin: 0; }
.airfield-view-controls, .battery-view-controls { display: flex; gap: 7px; margin: -4px 0 15px; }
.airfield-overview { display: grid; gap: 8px; margin-bottom: 16px; }
.airfield-overview h2, .airfield-overview h3, .airfield-overview p { margin-top: 0; }
.airfield-overview .inline-state { margin: 0; }
.airfield-overview .state-error { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.airfield-overview .state-error p { margin: 0; }
.airfield-map-fallback, .airfield-map-locations { padding-top: 12px; border-top: 1px solid var(--c-e6ebe5); }
.airfield-map-fallback h3, .airfield-map-locations h3 { margin-bottom: 5px; font-size: 13px; }
.airfield-map-fallback p, .airfield-map-locations p { margin: 0 0 8px; color: var(--c-718076); font-size: 11px; }
.airfield-map-fallback ul, .airfield-map-locations ul { display: grid; gap: 5px; margin: 0; padding-left: 20px; }
.airfield-map-fallback a, .airfield-map-locations a { color: var(--c-425b49); font-size: 11px; text-decoration: underline; }
.row-open { width: 35px; padding: 0 12px !important; text-align: right; }
.row-open a { display: inline-grid; width: 27px; height: 27px; place-items: center; color: var(--c-8b998e); border-radius: 4px; }
.row-open a:hover { color: var(--c-d45d3d); background: var(--c-f8eee9); }
.cell-text { color: var(--c-637168); font-size: 11px; }
.cell-with-image { display: flex; align-items: center; gap: 10px; }
.cell-with-image-text { display: grid; gap: 3px; }
.battery-search-label { color: var(--c-405046); font-size: 11px; font-weight: 600; white-space: nowrap; }
.register-search { flex: 1 1 240px; }
.register-search-label { color: var(--c-405046); font-size: 11px; font-weight: 600; white-space: nowrap; }
.register-search-input { flex: 1 1 180px; min-width: 0; }
.battery-register-scroll { position: relative; }
.models-register-scroll { position: relative; }
.models-register-toolbar { flex-wrap: wrap; align-items: flex-start; }
.model-filter-form { display: grid; flex: 1 1 100%; min-width: 0; grid-template-columns: repeat(auto-fit, minmax(min(130px, 100%), 1fr)); align-items: start; gap: 8px; }
.model-filter-field { display: grid; grid-template-rows: subgrid; grid-row: span 3; min-width: 0; gap: 5px; }
.model-filter-field .filter-input, .model-filter-field .filter-select { width: 100%; min-width: 0; box-sizing: border-box; }
.model-filter-actions { display: grid; grid-template-rows: subgrid; grid-row: span 3; gap: 5px; align-items: start; }
.model-filter-actions .button { grid-row: 2; justify-self: start; }
.health-cell { display: grid; grid-template-columns: 74px 24px 16px; align-items: center; column-gap: 6px; min-height: 23px; }
.health-cell .status-chip { justify-content: center; }
.health-score { display: block; color: var(--c-2b382f); font-family: 'DM Mono', monospace; font-size: 11px; font-variant-numeric: tabular-nums; text-align: right; }
.health-trend { display: inline-grid; width: 16px; height: 16px; place-items: center; color: var(--c-536158); }
.health-unknown { grid-column: 1 / -1; }
@media (max-width: 780px) { .filter-row { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); } .filter-select, .filter-input { min-width: 0; } .battery-search { grid-template-columns: 1fr; } .register-search { grid-template-columns: 1fr; } .model-filter-form { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
.sort-controls { display: flex; flex-wrap: wrap; min-width: 0; align-items: center; gap: 8px 12px; }
.sort-field { display: flex; min-width: 0; align-items: center; gap: 6px; }
.sort-label { color: var(--c-405046); font-size: 11px; font-weight: 600; white-space: nowrap; }
.sort-select { min-height: 34px; padding: 6px 8px; font-size: 11px; }
.sort-header-button { padding: 0; color: inherit; font: inherit; letter-spacing: inherit; text-transform: inherit; background: none; border: 0; cursor: pointer; }
@media (max-width: 780px) { .sort-controls { width: 100%; } .sort-field { flex: 1 1 140px; } .sort-select { flex: 1; min-width: 0; } }
</style>