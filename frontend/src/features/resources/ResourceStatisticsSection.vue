<template>
  <section class="detail-section detail-statistics" :class="`detail-statistics-${kind}`"
    aria-labelledby="detail-statistics-title">
    <div class="section-band">
      <div>
        <span>{{ DETAIL_STATISTICS_EYEBROW }}</span>
        <h2 id="detail-statistics-title">{{ DETAIL_STATISTICS_SECTION_TITLE }}</h2>
      </div>
      <RouterLink class="detail-statistics-link" :to="statisticsTarget">{{ DETAIL_STATISTICS_OPEN_LINK }}</RouterLink>
    </div>

    <div v-if="loading" class="inline-state detail-statistics-loading" role="status">
      <p>{{ kind === 'pilots' ? 'Loading pilot statistics…' : 'Loading model statistics…' }}</p>
    </div>
    <div v-else-if="error" class="inline-state state-error" role="alert">
      <p>{{ error }}</p>
      <button class="button button-secondary" type="button" @click="load">Retry statistics</button>
    </div>
    <template v-else-if="pilotStats">
      <h3 id="detail-statistics-summary">{{ DETAIL_STATISTICS_SUBSECTION_TITLES.summary }}</h3>
      <div class="statistics-grid">
        <div class="statistics-cell">
          <span>Average duration</span>
          <strong>{{ formatDuration(pilotStats.summary.averageDurationSeconds) }}</strong>
        </div>
        <div class="statistics-cell">
          <span>First flight</span>
          <strong>{{ formatIsoDate(pilotStats.summary.firstFlightDate) }}</strong>
        </div>
        <div class="statistics-cell">
          <span>Last flight</span>
          <strong>{{ formatIsoDate(pilotStats.summary.lastFlightDate) }}</strong>
        </div>
        <div class="statistics-cell">
          <span>Flights in {{ pilotStats.summary.currentYear }}</span>
          <strong>{{ formatPlainInteger(pilotStats.summary.currentYearFlightCount) }}</strong>
        </div>
      </div>

      <h3 id="detail-statistics-activity">{{ DETAIL_STATISTICS_SUBSECTION_TITLES.activity }}</h3>
      <FlightTimeline :timeline="{ daily: pilotStats.activity.daily, monthly: pilotStats.activity.monthly }" />
      <div class="statistics-grid statistics-activity-grid">
        <div class="statistics-cell">
          <span>Longest daily streak</span>
          <strong>{{ formatStreakDays(pilotStats.activity.longestStreakDays) }}</strong>
        </div>
        <div class="statistics-cell">
          <span>Latest daily streak</span>
          <strong>{{ formatStreakDays(pilotStats.activity.latestStreakDays) }}</strong>
        </div>
        <div class="statistics-cell">
          <span>Busiest day</span>
          <strong>{{ formatBusiestDay(pilotStats.activity.busiestDay) }}</strong>
        </div>
      </div>

      <h3 id="detail-statistics-footprint">{{ DETAIL_STATISTICS_SUBSECTION_TITLES.footprint }}</h3>
      <div class="statistics-grid">
        <div class="statistics-cell">
          <span>Distinct models</span>
          <strong>{{ formatPlainInteger(pilotStats.footprint.distinctModelCount) }}</strong>
        </div>
        <div class="statistics-cell">
          <span>Distinct airfields</span>
          <strong>{{ formatPlainInteger(pilotStats.footprint.distinctAirfieldCount) }}</strong>
        </div>
        <div class="statistics-cell">
          <span>Most-used model</span>
          <strong>{{ formatMostUsedModel(pilotStats.footprint.mostUsedModel) }}</strong>
        </div>
        <div class="statistics-cell">
          <span>Most-used airfield</span>
          <strong>{{ formatMostUsedAirfield(pilotStats.footprint.mostUsedAirfield) }}</strong>
        </div>
        <div class="statistics-cell">
          <span>Total takeoffs</span>
          <strong>{{ formatPlainInteger(pilotStats.footprint.totalTakeoffs) }}</strong>
        </div>
        <div class="statistics-cell">
          <span>Total landings</span>
          <strong>{{ formatPlainInteger(pilotStats.footprint.totalLandings) }}</strong>
        </div>
      </div>
    </template>
    <template v-else-if="modelStats">
      <h3 id="detail-statistics-summary">{{ DETAIL_STATISTICS_SUBSECTION_TITLES.summary }}</h3>
      <div class="model-summary-layout">
        <div class="statistics-grid">
          <div class="statistics-cell">
            <span>Average duration</span>
            <strong>{{ formatDuration(modelStats.summary.averageDurationSeconds) }}</strong>
          </div>
          <div class="statistics-cell">
            <span>First flight</span>
            <strong>{{ formatIsoDate(modelStats.summary.firstFlightDate) }}</strong>
          </div>
          <div class="statistics-cell">
            <span>Last flight</span>
            <strong>{{ formatIsoDate(modelStats.summary.lastFlightDate) }}</strong>
          </div>
        </div>
        <div v-if="modelStats.summary.pilotFlights.length > 0" class="statistics-table-wrap">
          <table class="data-table" aria-label="Flights per pilot">
            <thead>
              <tr><th scope="col">Pilot</th><th scope="col">Flights</th></tr>
            </thead>
            <tbody>
              <tr v-for="row in modelStats.summary.pilotFlights" :key="row.pilotId">
                <td>{{ row.name }}</td>
                <td>{{ formatPlainInteger(row.flights) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="statistics-empty">—</p>
      </div>

      <h3 id="detail-statistics-activity">{{ DETAIL_STATISTICS_SUBSECTION_TITLES.activity }}</h3>
      <div class="statistics-chart-grid">
        <StatisticsBarChart
          :title="FLIGHT_STATISTICS_CHART_TITLES.monthlyFlights"
          :description="FLIGHT_STATISTICS_CHART_DESCRIPTIONS.monthlyFlights"
          :legend="FLIGHT_STATISTICS_LEGENDS.flights"
          :y-label="FLIGHT_STATISTICS_LEGENDS.flights"
          :x-label="FLIGHT_STATISTICS_AXIS_LABELS.monthUtc"
          :bars="monthlyFlightBars(modelStats.activity.monthly)"
          :columns="MONTHLY_FLIGHT_COLUMNS"
          :rows="monthlyFlightRows(modelStats.activity.monthly)"
        />
        <StatisticsBarChart
          :title="FLIGHT_STATISTICS_CHART_TITLES.monthlyFlightHours"
          :description="FLIGHT_STATISTICS_CHART_DESCRIPTIONS.monthlyFlightHours"
          :legend="FLIGHT_STATISTICS_LEGENDS.flightHours"
          :y-label="FLIGHT_STATISTICS_LEGENDS.flightHours"
          :x-label="FLIGHT_STATISTICS_AXIS_LABELS.monthUtc"
          :bars="monthlyHourBars(modelStats.activity.monthly)"
          :columns="MONTHLY_HOUR_COLUMNS"
          :rows="monthlyHourRows(modelStats.activity.monthly)"
        />
      </div>
      <div class="statistics-grid statistics-activity-grid">
        <div class="statistics-cell">
          <span>Last maintenance</span>
          <strong>{{ formatIsoDate(modelStats.activity.lastMaintenanceDate) }}</strong>
        </div>
        <div class="statistics-cell">
          <span>Flights since last maintenance</span>
          <strong>{{ modelStats.activity.lastMaintenanceDate == null
            ? 'No maintenance recorded'
            : formatPlainInteger(modelStats.activity.flightsSinceLastMaintenance) }}</strong>
        </div>
      </div>

      <h3 id="detail-statistics-footprint">{{ DETAIL_STATISTICS_SUBSECTION_TITLES.footprint }}</h3>
      <div class="statistics-grid">
        <div class="statistics-cell">
          <span>Average battery packs per flight</span>
          <strong>{{ formatHalfUpTwoDecimals(modelStats.footprint.averageBatteryPacksPerFlight) }}</strong>
        </div>
        <div class="statistics-cell">
          <span>Takeoffs per flight</span>
          <strong>{{ formatHalfUpTwoDecimals(modelStats.footprint.averageTakeoffsPerFlight) }}</strong>
        </div>
        <div class="statistics-cell">
          <span>Landings per flight</span>
          <strong>{{ formatHalfUpTwoDecimals(modelStats.footprint.averageLandingsPerFlight) }}</strong>
        </div>
      </div>
      <template v-if="topAirfieldRows.length > 0">
        <div class="statistics-table-wrap">
          <table class="data-table" aria-label="Top airfields">
            <thead>
              <tr>
                <th scope="col">Rank</th>
                <th scope="col">Airfield</th>
                <th scope="col">Flights</th>
                <th scope="col">Flight time</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(row, index) in visibleAirfieldRows" :key="`${row.id ?? 'hidden'}-${index}`">
                <td>{{ index + 1 }}</td>
                <td>{{ rankingName(row) }}</td>
                <td>{{ formatPlainInteger(row.flights) }}</td>
                <td>{{ formatDuration(row.totalDurationSeconds) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-if="hasMoreRankings(topAirfieldRows, DETAIL_STATISTICS_TOP_AIRFIELDS_LIMIT)" class="statistics-more">
          Showing top {{ DETAIL_STATISTICS_TOP_AIRFIELDS_LIMIT }} of {{ topAirfieldRows.length }}
        </p>
      </template>
      <p v-else class="statistics-empty">No airfields were used by the recorded flights.</p>
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { ApiError } from '../../api/client'
import type {
  ModelStatisticsResponse, PilotStatisticsResponse,
} from '../../api/types'
import { flightlogApi } from '../../services/flightlogApi'
import FlightTimeline from '../statistics/FlightTimeline.vue'
import StatisticsBarChart from '../statistics/StatisticsBarChart.vue'
import {
  DETAIL_STATISTICS_EYEBROW,
  DETAIL_STATISTICS_OPEN_LINK,
  DETAIL_STATISTICS_SECTION_TITLE,
  DETAIL_STATISTICS_SUBSECTION_TITLES,
  DETAIL_STATISTICS_TOP_AIRFIELDS_LIMIT,
  FLIGHT_STATISTICS_AXIS_LABELS,
  FLIGHT_STATISTICS_CHART_DESCRIPTIONS,
  FLIGHT_STATISTICS_CHART_TITLES,
  FLIGHT_STATISTICS_LEGENDS,
  MONTHLY_FLIGHT_COLUMNS,
  MONTHLY_HOUR_COLUMNS,
  airfieldRankingRows,
  formatBusiestDay,
  formatDuration,
  formatHalfUpTwoDecimals,
  formatIsoDate,
  formatMostUsedAirfield,
  formatMostUsedModel,
  formatPlainInteger,
  formatStreakDays,
  hasMoreRankings,
  monthlyFlightBars,
  monthlyFlightRows,
  monthlyHourBars,
  monthlyHourRows,
  rankingName,
  topRankings,
} from '../statistics/flightStatistics'

const props = defineProps<{
  kind: 'pilots' | 'models'
  recordId: number
}>()

const stats = ref<PilotStatisticsResponse | ModelStatisticsResponse | null>(null)
const loading = ref(true)
const error = ref('')
let generation = 0
let active = true

const pilotStats = computed<PilotStatisticsResponse | null>(() =>
  (props.kind === 'pilots' ? stats.value as PilotStatisticsResponse | null : null))
const modelStats = computed<ModelStatisticsResponse | null>(() =>
  (props.kind === 'models' ? stats.value as ModelStatisticsResponse | null : null))

const statisticsTarget = computed(() => ({
  name: 'statistics',
  query: props.kind === 'pilots'
    ? { pilotId: String(props.recordId) }
    : { modelId: String(props.recordId) },
}))

const topAirfieldRows = computed(() =>
  airfieldRankingRows(modelStats.value?.footprint.airfields ?? []))
const visibleAirfieldRows = computed(() =>
  topRankings(topAirfieldRows.value, DETAIL_STATISTICS_TOP_AIRFIELDS_LIMIT))

async function load(): Promise<void> {
  const visit = ++generation
  loading.value = true
  error.value = ''
  stats.value = null
  const kind = props.kind
  const recordId = props.recordId
  try {
    const result = kind === 'pilots'
      ? await flightlogApi.pilots.statistics(recordId)
      : await flightlogApi.models.statistics(recordId)
    if (!active || visit !== generation) return
    stats.value = result
  } catch (cause) {
    if (!active || visit !== generation) return
    error.value = cause instanceof ApiError ? cause.message : 'Unable to load statistics.'
  } finally {
    if (active && visit === generation) loading.value = false
  }
}

watch(() => [props.kind, props.recordId], () => { void load() })
onMounted(() => { void load() })
onBeforeUnmount(() => {
  active = false
  generation++
})
</script>

<style scoped>
.detail-statistics { display: grid; min-width: 0; gap: 0; }
.detail-statistics h3 { margin: 18px 0 8px; color: #35443a; font-family: 'Barlow Condensed', sans-serif; font-size: 18px; font-weight: 600; }
.detail-statistics-link { flex: 0 0 auto; color: #425b49; font-size: 12px; font-weight: 600; text-decoration: underline; }
.statistics-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; min-width: 0; margin-bottom: 12px; }
.statistics-cell { display: grid; box-sizing: border-box; min-width: 0; min-height: 73px; align-content: center; gap: 7px; padding: 12px; background: #fff; border: 1px solid #e3e8e1; border-radius: 4px; }
.statistics-cell span { color: #8b978d; font-family: 'DM Mono', monospace; font-size: 9px; text-transform: uppercase; }
.statistics-cell strong { overflow-wrap: anywhere; color: #314036; font-size: 12px; }
.statistics-activity-grid { margin-top: 12px; }
.statistics-chart-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; min-width: 0; }
.statistics-chart-grid > * { min-width: 0; }
.statistics-table-wrap { position: relative; max-width: 100%; overflow-x: auto; margin-bottom: 12px; }
.statistics-empty, .statistics-more { margin: 6px 0 10px; color: #637168; font-size: 11px; }
.detail-statistics-loading p, .detail-statistics .inline-state p { margin: 0; }
.detail-statistics .inline-state { display: flex; flex-wrap: wrap; align-items: center; gap: 12px; }

.model-summary-layout { display: grid; grid-template-columns: minmax(0, 2fr) minmax(0, 1fr); gap: 10px; align-items: start; min-width: 0; margin-bottom: 12px; }
.model-summary-layout .statistics-grid { margin-bottom: 0; }
.model-summary-layout .statistics-table-wrap { margin-bottom: 0; }
.detail-statistics-models h3 { margin: 7px 0 3px; }
.detail-statistics-models .statistics-grid { margin-bottom: 8px; }
.detail-statistics-models .statistics-cell { min-height: 50px; padding: 6px 12px; gap: 3px; }
.detail-statistics-models .statistics-chart-grid { max-width: 560px; }
.detail-statistics-models :deep(.statistics-chart) { padding: 10px; gap: 6px; }
.detail-statistics-models .statistics-table-wrap { margin-bottom: 6px; }
.detail-statistics-models .statistics-table-wrap th,
.detail-statistics-models .statistics-table-wrap td { padding: 2px 8px; }
@media (max-width: 900px) { .model-summary-layout { grid-template-columns: 1fr; } }
@media (max-width: 900px) {
  .statistics-chart-grid { grid-template-columns: 1fr; }
}
@media (max-width: 560px) {
  .statistics-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .statistics-chart-grid { grid-template-columns: 1fr; }
}
</style>
