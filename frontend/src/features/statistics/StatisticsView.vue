<template>
  <div class="page-enter statistics-page">
    <header class="page-heading">
      <div>
        <span class="eyebrow">FLIGHT OPERATIONS / ANALYSIS</span>
        <h1>Statistics</h1>
        <p>Aggregated flight activity over time, duration, time patterns, resources, batteries, and years.</p>
      </div>
    </header>

    <form class="filter-row statistics-filters" role="search" aria-label="Filter statistics"
      @submit.prevent="applyFilters">
      <div class="statistics-filter-field">
        <label class="field-label" for="statistics-pilot">Pilot</label>
        <select id="statistics-pilot" v-model="filters.pilotId" class="filter-select">
          <option value="">All pilots</option>
          <option v-for="pilot in pilots" :key="pilot.id" :value="String(pilot.id)">
            {{ pilot.name ?? `Pilot #${pilot.id}` }}
          </option>
        </select>
      </div>
      <div class="statistics-filter-field">
        <label class="field-label" for="statistics-model">Model</label>
        <select id="statistics-model" v-model="filters.modelId" class="filter-select">
          <option value="">All models</option>
          <option v-for="model in models" :key="model.id" :value="String(model.id)">
            {{ model.name ?? `Model #${model.id}` }}
          </option>
        </select>
      </div>
      <div class="statistics-filter-field">
        <label class="field-label" for="statistics-airfield">Airfield</label>
        <select id="statistics-airfield" v-model="filters.airfieldId" class="filter-select">
          <option value="">All airfields</option>
          <option v-for="airfield in airfields" :key="airfield.id" :value="String(airfield.id)">
            {{ airfield.name ?? `Airfield #${airfield.id}` }}
          </option>
        </select>
      </div>
      <div class="statistics-filter-field">
        <label class="field-label" for="statistics-battery">Battery</label>
        <select id="statistics-battery" v-model="filters.batteryId" class="filter-select">
          <option value="">All batteries</option>
          <option v-for="battery in batteries" :key="battery.id" :value="String(battery.id)">
            {{ battery.name ?? `Battery #${battery.id}` }}
          </option>
        </select>
      </div>
      <div class="statistics-filter-field">
        <label class="field-label" for="statistics-from-date">Takeoff on or after</label>
        <input id="statistics-from-date" v-model="filters.fromDate" class="filter-input" type="date" />
      </div>
      <div class="statistics-filter-field">
        <label class="field-label" for="statistics-to-date">Takeoff on or before</label>
        <input id="statistics-to-date" v-model="filters.toDate" class="filter-input" type="date" />
      </div>
      <div class="statistics-filter-actions">
        <button class="button button-primary" type="submit">Apply</button>
        <button class="button button-secondary" type="button" @click="resetFilters">Reset filters</button>
      </div>
    </form>

    <div v-if="referencesError" class="inline-state state-error" role="alert">
      <p>{{ referencesError }}</p>
      <button class="button button-secondary" type="button" @click="loadReferences">Retry</button>
    </div>

    <p v-if="busy" class="statistics-loading inline-state" role="status">Loading flight statistics…</p>
    <div v-else-if="error" class="inline-state state-error" role="alert">
      <p>{{ error }}</p>
      <button class="button button-secondary" type="button" @click="retryStatistics">Retry</button>
    </div>

    <template v-if="statistics && !busy && !error">
      <section class="statistics-section" aria-labelledby="statistics-headline">
        <div class="section-band"><div><h2 id="statistics-headline">{{ FLIGHT_STATISTICS_SECTION_TITLES.headlineTotals }}</h2></div></div>
        <dl class="statistics-metrics">
          <div><dt>Flights</dt><dd>{{ formatPlainInteger(statistics.summary.flightCount) }}</dd></div>
          <div><dt>Total flight time</dt><dd>{{ formatDuration(statistics.summary.totalDurationSeconds) }}</dd></div>
          <div><dt>Average duration</dt><dd>{{ formatDuration(statistics.summary.averageDurationSeconds) }}</dd></div>
          <div><dt>Median duration</dt><dd>{{ formatDuration(statistics.summary.medianDurationSeconds) }}</dd></div>
          <div>
            <dt>Takeoffs and landings</dt>
            <dd>{{ formatPlainInteger(statistics.summary.totalTakeoffs) }} takeoffs and
              {{ formatPlainInteger(statistics.summary.totalLandings) }} landings</dd>
          </div>
        </dl>
      </section>

      <section class="statistics-section" aria-labelledby="statistics-timeline">
        <div class="section-band"><div><h2 id="statistics-timeline">{{ FLIGHT_STATISTICS_SECTION_TITLES.flightTimeline }}</h2></div></div>
        <FlightTimeline :timeline="statistics.timeline" />
      </section>

      <section class="statistics-section" aria-labelledby="statistics-duration">
        <div class="section-band"><div><h2 id="statistics-duration">{{ FLIGHT_STATISTICS_SECTION_TITLES.durationDistribution }}</h2></div></div>
        <StatisticsBarChart
          :title="FLIGHT_STATISTICS_CHART_TITLES.durationDistribution"
          :description="FLIGHT_STATISTICS_CHART_DESCRIPTIONS.durationDistribution"
          :legend="FLIGHT_STATISTICS_LEGENDS.flights"
          :y-label="FLIGHT_STATISTICS_LEGENDS.flights"
          :bars="durationBars"
          :columns="durationColumns"
          :rows="durationRows"
        />
        <dl class="statistics-metrics">
          <div><dt>Shortest</dt><dd>{{ formatDuration(statistics.durationDistribution.shortestDurationSeconds) }}</dd></div>
          <div><dt>Longest</dt><dd>{{ formatDuration(statistics.durationDistribution.longestDurationSeconds) }}</dd></div>
          <div><dt>10th percentile</dt><dd>{{ formatDuration(statistics.durationDistribution.p10Seconds) }}</dd></div>
          <div><dt>25th percentile</dt><dd>{{ formatDuration(statistics.durationDistribution.p25Seconds) }}</dd></div>
          <div><dt>50th percentile</dt><dd>{{ formatDuration(statistics.durationDistribution.p50Seconds) }}</dd></div>
          <div><dt>75th percentile</dt><dd>{{ formatDuration(statistics.durationDistribution.p75Seconds) }}</dd></div>
          <div><dt>90th percentile</dt><dd>{{ formatDuration(statistics.durationDistribution.p90Seconds) }}</dd></div>
        </dl>
      </section>

      <section class="statistics-section" aria-labelledby="statistics-patterns">
        <div class="section-band"><div><h2 id="statistics-patterns">{{ FLIGHT_STATISTICS_SECTION_TITLES.timePatterns }}</h2></div></div>
        <div class="statistics-chart-grid">
          <StatisticsBarChart
            :title="FLIGHT_STATISTICS_CHART_TITLES.weekdayFlights"
            :description="FLIGHT_STATISTICS_CHART_DESCRIPTIONS.weekdayFlights"
            :legend="FLIGHT_STATISTICS_LEGENDS.flights"
            :y-label="FLIGHT_STATISTICS_LEGENDS.flights"
            :x-label="FLIGHT_STATISTICS_AXIS_LABELS.weekdayUtc"
            :bars="weekdayBars"
            :columns="periodColumns('Weekday')"
            :rows="weekdayRows"
          />
          <StatisticsBarChart
            :title="FLIGHT_STATISTICS_CHART_TITLES.hourFlights"
            :description="FLIGHT_STATISTICS_CHART_DESCRIPTIONS.hourFlights"
            :legend="FLIGHT_STATISTICS_LEGENDS.flights"
            :y-label="FLIGHT_STATISTICS_LEGENDS.flights"
            :x-label="FLIGHT_STATISTICS_AXIS_LABELS.hourUtc"
            :bars="hourBars"
            :columns="periodColumns('Hour (UTC)')"
            :rows="hourRows"
          />
          <StatisticsBarChart
            :title="FLIGHT_STATISTICS_CHART_TITLES.monthFlights"
            :description="FLIGHT_STATISTICS_CHART_DESCRIPTIONS.monthFlights"
            :legend="FLIGHT_STATISTICS_LEGENDS.flights"
            :y-label="FLIGHT_STATISTICS_LEGENDS.flights"
            :x-label="FLIGHT_STATISTICS_AXIS_LABELS.monthUtc"
            :bars="monthBars"
            :columns="periodColumns('Month (UTC)')"
            :rows="monthRows"
          />
        </div>
      </section>

      <section class="statistics-section" aria-labelledby="statistics-rankings">
        <div class="section-band statistics-rank-band">
          <div><h2 id="statistics-rankings">{{ FLIGHT_STATISTICS_SECTION_TITLES.rankings }}</h2></div>
          <div class="statistics-rank-control">
            <label class="field-label" for="statistics-rank-by">Rank by</label>
            <select id="statistics-rank-by" v-model="rankingBasis" class="filter-select">
              <option value="flights">Flights</option>
              <option value="flightTime">Flight time</option>
            </select>
          </div>
        </div>
        <div class="statistics-ranking-grid">
          <div v-for="table in rankingTables" :key="table.key" class="table-shell statistics-ranking-card">
            <h3>{{ table.title }}</h3>
            <p v-if="table.more" class="statistics-rank-more">Showing top {{ FLIGHT_STATISTICS_TOP_LIMIT }} of
              {{ table.total }}</p>
            <div class="table-scroll">
              <table class="data-table" :aria-label="table.title">
                <thead>
                  <tr><th>Rank</th><th>Name</th><th>Flights</th><th>Flight time</th></tr>
                </thead>
                <tbody>
                  <tr v-for="(row, index) in table.rows" :key="`${table.key}-${index}`">
                    <td>{{ index + 1 }}</td>
                    <td>{{ rankingName(row) }}</td>
                    <td>{{ formatPlainInteger(row.flights) }}</td>
                    <td>{{ formatDuration(row.totalDurationSeconds) }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </section>

      <section class="statistics-section" aria-labelledby="statistics-battery-usage">
        <div class="section-band"><div><h2 id="statistics-battery-usage">{{ FLIGHT_STATISTICS_SECTION_TITLES.batteryUsage }}</h2></div></div>
        <dl class="statistics-metrics">
          <div><dt>Average battery packs per flight</dt><dd>{{ formatBatteryAverage(statistics.batteryUsage.averageBatteryPacksPerFlight) }}</dd></div>
          <div><dt>Total battery packs used</dt><dd>{{ formatPlainInteger(statistics.batteryUsage.totalBatteryPacks) }}</dd></div>
        </dl>
        <p v-if="statistics.batteryUsage.batteries.length === 0" class="inline-state">No batteries were used by the matching flights.</p>
        <div v-else class="table-shell">
          <h3 class="statistics-table-title">Batteries</h3>
          <div class="table-scroll">
            <table class="data-table" aria-label="Batteries">
              <thead><tr><th>Battery</th><th>Flights</th><th>Flight time</th></tr></thead>
              <tbody>
                <tr v-for="battery in statistics.batteryUsage.batteries" :key="battery.batteryId">
                  <td>{{ battery.name }}</td>
                  <td>{{ formatPlainInteger(battery.flights) }}</td>
                  <td>{{ formatDuration(battery.totalDurationSeconds) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </section>

      <section class="statistics-section" aria-labelledby="statistics-year-over-year">
        <div class="section-band"><div><h2 id="statistics-year-over-year">{{ FLIGHT_STATISTICS_SECTION_TITLES.yearOverYear }}</h2></div></div>
        <div class="statistics-year-grid">
          <div class="table-shell">
            <h3 class="statistics-table-title">Yearly totals</h3>
            <div class="table-scroll">
              <table class="data-table" aria-label="Yearly totals">
                <thead><tr><th>Year</th><th>Flights</th><th>Flight time</th></tr></thead>
                <tbody>
                  <tr v-for="year in statistics.yearOverYear.years" :key="year.year">
                    <td>{{ formatPlainInteger(year.year) }}</td>
                    <td>{{ formatPlainInteger(year.flights) }}</td>
                    <td>{{ formatFlightHours(year.totalDurationSeconds) }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
          <div class="table-shell">
            <h3 class="statistics-table-title">Monthly totals</h3>
            <div class="table-scroll">
              <table class="data-table" aria-label="Monthly totals">
                <thead><tr><th>Month</th><th>Flights</th><th>Flight time</th></tr></thead>
                <tbody>
                  <tr v-for="month in monthlyTotals" :key="`${month.year}-${month.month}`">
                    <td>{{ utcMonthLabel(month.year, month.month) }}</td>
                    <td>{{ formatPlainInteger(month.flights) }}</td>
                    <td>{{ formatFlightHours(month.totalDurationSeconds) }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </section>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError } from '../../api/client'
import type {
  AirfieldResponse, BatteryResponse, FlightStatisticsQuery, FlightStatisticsResponse, ModelResponse,
  PilotResponse,
} from '../../api/types'
import { flightlogApi } from '../../services/flightlogApi'
import { fetchAllPages } from '../resources/resourcePaging'
import FlightTimeline from './FlightTimeline.vue'
import StatisticsBarChart from './StatisticsBarChart.vue'
import {
  FLIGHT_STATISTICS_AXIS_LABELS,
  FLIGHT_STATISTICS_CHART_DESCRIPTIONS,
  FLIGHT_STATISTICS_CHART_TITLES,
  FLIGHT_STATISTICS_LEGENDS,
  FLIGHT_STATISTICS_SECTION_TITLES,
  FLIGHT_STATISTICS_TOP_LIMIT,
  airfieldRankingRows,
  durationBucketBars,
  durationBucketTable,
  formatBatteryAverage,
  formatDuration,
  formatFlightHours,
  formatPlainInteger,
  hasMoreRankings,
  hourLabel,
  monthLabel,
  rankingName,
  rankingRows,
  shareInflightStatistics,
  sortRankings,
  topRankings,
  utcMonthLabel,
  weekdayLabel,
  type RankingBasis,
} from './flightStatistics'

const FILTER_KEYS = ['pilotId', 'modelId', 'airfieldId', 'batteryId', 'fromDate', 'toDate'] as const
type FilterKey = (typeof FILTER_KEYS)[number]

const route = useRoute()
const router = useRouter()
const filters = reactive<Record<FilterKey, string>>({
  pilotId: '', modelId: '', airfieldId: '', batteryId: '', fromDate: '', toDate: '',
})
const pilots = ref<PilotResponse[]>([])
const models = ref<ModelResponse[]>([])
const airfields = ref<AirfieldResponse[]>([])
const batteries = ref<BatteryResponse[]>([])
const referencesBusy = ref(false)
const referencesError = ref('')
const busy = ref(true)
const error = ref('')
const statistics = ref<FlightStatisticsResponse | null>(null)
const rankingBasis = ref<RankingBasis>('flights')
let statisticsGeneration = 0
let referencesGeneration = 0
let active = true
let lastParams: Record<string, string> = {}

function routeParams(): Record<string, string> {
  const params: Record<string, string> = {}
  for (const key of FILTER_KEYS) {
    const value = route.query[key]
    if (typeof value !== 'string') {
      filters[key] = ''
      continue
    }
    const trimmed = value.trim()
    filters[key] = trimmed
    if (trimmed !== '') params[key] = trimmed
  }
  return params
}

function buildParams(): Record<string, string> {
  const params: Record<string, string> = {}
  for (const key of FILTER_KEYS) {
    const raw: unknown = filters[key]
    const trimmed = typeof raw === 'string' ? raw.trim() : ''
    filters[key] = trimmed
    if (trimmed !== '') params[key] = trimmed
  }
  return params
}

function sameParams(left: Record<string, string>, right: Record<string, string>): boolean {
  const leftKeys = Object.keys(left)
  return leftKeys.length === Object.keys(right).length
    && leftKeys.every((key) => left[key] === right[key])
}

function asQuery(params: Record<string, string>): FlightStatisticsQuery {
  // Route text that is not a valid number or date is sent unchanged so the server returns its standard 400.
  return params as unknown as FlightStatisticsQuery
}

function statisticsKey(params: Record<string, string>): string {
  return FILTER_KEYS.map((key) => `${key}=${params[key] ?? ''}`).join('&')
}

async function loadStatistics(params: Record<string, string>): Promise<void> {
  lastParams = { ...params }
  const generation = ++statisticsGeneration
  const isCurrent = () => active && generation === statisticsGeneration
  busy.value = true
  error.value = ''
  statistics.value = null
  // The layout remounts this view for a changed route query, so share an in-flight request for the same filters.
  let request: Promise<FlightStatisticsResponse>
  try {
    request = shareInflightStatistics(router, statisticsKey(params),
      () => flightlogApi.statistics.get(asQuery(params)))
  } catch (cause) {
    if (isCurrent()) {
      error.value = cause instanceof ApiError ? cause.message : 'Unable to load flight statistics.'
      busy.value = false
    }
    return
  }
  try {
    const result = await request
    if (!isCurrent()) return
    statistics.value = result
  } catch (cause) {
    if (!isCurrent()) return
    error.value = cause instanceof ApiError ? cause.message : 'Unable to load flight statistics.'
  } finally {
    if (isCurrent()) busy.value = false
  }
}

async function loadReferences(): Promise<void> {
  const generation = ++referencesGeneration
  const isCurrent = () => active && generation === referencesGeneration
  referencesBusy.value = true
  referencesError.value = ''
  try {
    const [allPilots, allModels, allAirfields, allBatteries] = await Promise.all([
      fetchAllPages((page) => flightlogApi.pilots.list(page)),
      fetchAllPages((page) => flightlogApi.models.list(page)),
      fetchAllPages((page) => flightlogApi.airfields.list(page)),
      fetchAllPages((page) => flightlogApi.batteries.list(page)),
    ])
    if (!isCurrent()) return
    pilots.value = allPilots
    models.value = allModels
    airfields.value = allAirfields
    batteries.value = allBatteries
  } catch (cause) {
    if (!isCurrent()) return
    referencesError.value = cause instanceof ApiError ? cause.message : 'Unable to load filter options.'
  } finally {
    if (isCurrent()) referencesBusy.value = false
  }
}

function applyFilters(): void {
  const params = buildParams()
  void router.replace({ query: params })
  void loadStatistics(params)
}

function resetFilters(): void {
  for (const key of FILTER_KEYS) filters[key] = ''
  void router.replace({ query: {} })
  void loadStatistics({})
}

function retryStatistics(): void {
  void loadStatistics(lastParams)
}

const durationBars = computed(() => durationBucketBars(statistics.value?.durationDistribution.histogram ?? []))
const durationTable = computed(() => durationBucketTable(statistics.value?.durationDistribution.histogram ?? []))
const durationColumns = computed(() => durationTable.value.columns)
const durationRows = computed(() => durationTable.value.rows)

function periodColumns(label: string) {
  return [
    { key: 'period', label },
    { key: 'flights', label: 'Flights' },
    { key: 'time', label: 'Flight time' },
  ]
}

function periodBars(entries: FlightStatisticsResponse['timePatterns']['weekdays'], labelFor: (key: string) => string) {
  return entries.map((entry) => ({
    key: entry.key,
    label: labelFor(entry.key),
    value: entry.flights,
    displayValue: formatPlainInteger(entry.flights),
  }))
}

function periodRows(entries: FlightStatisticsResponse['timePatterns']['weekdays'], labelFor: (key: string) => string) {
  return entries.map((entry) => ({
    key: entry.key,
    label: labelFor(entry.key),
    values: [formatPlainInteger(entry.flights), formatDuration(entry.totalDurationSeconds)],
  }))
}

const weekdayBars = computed(() => periodBars(statistics.value?.timePatterns.weekdays ?? [], weekdayLabel))
const weekdayRows = computed(() => periodRows(statistics.value?.timePatterns.weekdays ?? [], weekdayLabel))
const hourBars = computed(() => periodBars(statistics.value?.timePatterns.hours ?? [], hourLabel))
const hourRows = computed(() => periodRows(statistics.value?.timePatterns.hours ?? [], hourLabel))
const monthBars = computed(() => periodBars(statistics.value?.timePatterns.months ?? [], monthLabel))
const monthRows = computed(() => periodRows(statistics.value?.timePatterns.months ?? [], monthLabel))

const rankingTables = computed(() => {
  const rankings = statistics.value?.rankings
  const definitions = [
    { key: 'pilots', title: 'Top pilots', rows: rankingRows(rankings?.pilots ?? []) },
    { key: 'models', title: 'Top models', rows: rankingRows(rankings?.models ?? []) },
    { key: 'airfields', title: 'Top airfields', rows: airfieldRankingRows(rankings?.airfields ?? []) },
  ]
  return definitions.map((definition) => {
    const sorted = sortRankings(definition.rows, rankingBasis.value)
    return {
      key: definition.key,
      title: definition.title,
      rows: topRankings(sorted, FLIGHT_STATISTICS_TOP_LIMIT),
      total: sorted.length,
      more: hasMoreRankings(sorted, FLIGHT_STATISTICS_TOP_LIMIT),
    }
  })
})

const monthlyTotals = computed(() => (statistics.value?.yearOverYear.years ?? [])
  .flatMap((year) => year.months))

onMounted(() => {
  const params = routeParams()
  void loadReferences()
  void loadStatistics(params)
})

onBeforeUnmount(() => {
  active = false
  statisticsGeneration++
  referencesGeneration++
})

watch(() => route.query, (query) => {
  if (query === undefined) return
  const params = routeParams()
  // Apply and Reset filters load directly, so skip the route watcher's duplicate load for the same active filters.
  if (sameParams(params, lastParams)) return
  void loadStatistics(params)
}, { deep: true })
</script>

<style scoped>
.statistics-page { min-width: 0; }
.statistics-filters { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(170px, 100%), 1fr)); align-items: end; gap: 10px; margin-bottom: 18px; }
.statistics-filter-field { display: grid; min-width: 0; gap: 5px; }
.statistics-filter-field .filter-select, .statistics-filter-field .filter-input { box-sizing: border-box; width: 100%; min-width: 0; }
.statistics-filter-actions { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; }
.statistics-section { display: grid; min-width: 0; gap: 10px; margin-bottom: 22px; }
.statistics-section h2 { margin: 0; color: #35443a; font-family: 'Barlow Condensed', sans-serif; font-size: 24px; font-weight: 600; }
.statistics-section h3 { margin: 0; color: #35443a; font-size: 15px; font-weight: 600; }
.statistics-metrics { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(170px, 100%), 1fr)); gap: 10px; margin: 0; }
.statistics-metrics > div { display: grid; min-width: 0; gap: 4px; padding: 12px 14px; background: #fff; border: 1px solid #dfe4dc; border-radius: 4px; }
.statistics-metrics dt { color: #819087; font-size: 10px; font-weight: 700; letter-spacing: .04em; text-transform: uppercase; }
.statistics-metrics dd { margin: 0; color: #28362d; font-family: 'Barlow Condensed', sans-serif; font-size: 24px; font-weight: 600; }
.statistics-chart-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(280px, 100%), 1fr)); gap: 12px; min-width: 0; }
.statistics-chart-grid > * { min-width: 0; }
.statistics-rank-band { flex-wrap: wrap; }
.statistics-rank-control { display: flex; align-items: center; gap: 8px; }
.statistics-ranking-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(260px, 100%), 1fr)); gap: 12px; min-width: 0; }
.statistics-ranking-card { display: grid; min-width: 0; gap: 8px; padding: 12px 14px; }
.statistics-ranking-card .data-table th, .statistics-ranking-card .data-table td { padding-right: 8px; padding-left: 8px; }
.statistics-rank-more { margin: 0; color: #819087; font-size: 10px; }
.statistics-table-title { padding: 12px 14px 0; }
.statistics-year-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(280px, 100%), 1fr)); gap: 12px; min-width: 0; }
.table-scroll { max-width: 100%; min-width: 0; overflow-x: auto; }
.statistics-table-title + .table-scroll .data-table th { padding-left: 14px; }
.statistics-empty { margin: 0; color: #819087; font-size: 11px; }
@media (max-width: 680px) {
  .statistics-filters { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; margin-bottom: 12px; }
  .statistics-section { gap: 8px; margin-bottom: 16px; }
  .statistics-section .section-band { margin: 14px 0 8px; }
  .statistics-metrics { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 6px; }
  .statistics-metrics > div { gap: 2px; padding: 8px 10px; }
  .statistics-metrics dd { font-size: 20px; }
}
</style>
