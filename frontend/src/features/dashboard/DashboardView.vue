<template>
  <div class="page-enter">
    <section class="dashboard-banner">
      <div>
        <p class="eyebrow">FLIGHT OPERATIONS / DAILY LOG</p>
        <h1>Good flying, {{ firstName }}.</h1>
        <p class="dashboard-lede">A clear view of the aircraft, airfields and flights in your club log.</p>
      </div>
      <RouterLink v-if="canRecord" class="button button-primary" :to="{ name: 'flights', query: { create: '1' } }">
        <Plus :size="16" /> Log a flight <ArrowUpRight :size="15" />
      </RouterLink>
      <span v-else class="read-only-mark"><Eye :size="15" /> READ ONLY</span>
    </section>

    <AsyncState :busy="busy" :error="error" @retry="load">
      <section class="stat-grid" aria-label="Flight log summary">
        <article class="stat-card stat-card-accent">
          <div class="stat-top"><span class="stat-label">TOTAL FLIGHTS</span><Plane :size="17" /></div>
          <strong class="stat-value">{{ flightPage?.totalElements ?? 0 }}</strong>
          <span class="stat-foot"><span class="stat-mark">↗</span> {{ monthlyFlightCount }} logged this month</span>
        </article>
        <article class="stat-card">
          <div class="stat-top"><span class="stat-label">AIRCRAFT IN REGISTER</span><Plane :size="17" /></div>
          <strong class="stat-value">{{ modelPage?.totalElements ?? 0 }}</strong>
          <span class="stat-foot">{{ readyModels }} ready to fly</span>
        </article>
        <article class="stat-card">
          <div class="stat-top"><span class="stat-label">ACTIVE BATTERIES</span><BatteryCharging :size="17" /></div>
          <strong class="stat-value">{{ activeBatteries }}</strong>
          <span class="stat-foot">{{ retiredBatteries }} retired in history</span>
        </article>
        <article class="stat-card stat-card-coordinate">
          <div class="stat-top"><span class="stat-label">PILOT PROFILES</span><MapPinned :size="17" /></div>
          <strong class="stat-value">{{ pilotPage?.totalElements ?? 0 }}</strong>
          <span class="stat-foot">Across {{ airfieldCount }} shared airfield{{ airfieldCount === 1 ? '' : 's' }}</span>
        </article>
        <template v-if="statistics">
          <article class="stat-card">
            <div class="stat-top"><span class="stat-label">TOTAL FLIGHT TIME</span><ChartColumn :size="17" /></div>
            <strong class="stat-value">{{ formatDuration(statistics.summary.totalDurationSeconds) }}</strong>
            <span class="stat-foot">Across {{ formatPlainInteger(statistics.summary.flightCount) }} recorded flights</span>
          </article>
          <article class="stat-card">
            <div class="stat-top"><span class="stat-label">AVERAGE FLIGHT DURATION</span><ChartColumn :size="17" /></div>
            <strong class="stat-value">{{ formatDuration(statistics.summary.averageDurationSeconds) }}</strong>
            <span class="stat-foot">Median {{ formatDuration(statistics.summary.medianDurationSeconds) }}</span>
          </article>
        </template>
      </section>

      <div class="dashboard-columns">
        <section class="dashboard-section">
          <div class="section-band dashboard-section-head">
            <div><p class="eyebrow">RECENT ACTIVITY</p><h2>Latest flights</h2></div>
            <RouterLink class="text-link" :to="{ name: 'flights' }">View flight log <ArrowUpRight :size="14" /></RouterLink>
          </div>
          <div class="table-shell">
            <AsyncState :empty="!recentFlights.length" empty-title="No flights recorded"
              empty-message="Create the first entry to start the club flight log.">
              <div class="table-scroll">
                <table class="data-table">
                  <thead><tr><th>FLIGHT</th><th>TAKEOFF</th><th>DURATION</th><th>TAKEOFFS / LANDINGS</th><th>BATTERIES</th></tr></thead>
                  <tbody>
                    <tr v-for="flight in recentFlights" :key="flight.id">
                      <td><RouterLink class="table-primary table-link" :to="{ name: 'flight-detail', params: { id: flight.id } }">
                        {{ pilotNames.get(flight.pilotId ?? 0) ?? `Pilot #${flight.pilotId}` }}
                        <span class="table-secondary">{{ modelNames.get(flight.modelId ?? 0) ?? `Model #${flight.modelId}` }}</span>
                      </RouterLink></td>
                      <td><span class="mono">{{ formatDateTime(flight.takeoffAt) }}</span></td>
                      <td>{{ formatDuration(flight.durationSeconds) }}</td>
                      <td>{{ flight.takeoffLandingCount }} takeoffs and {{ flight.takeoffLandingCount }} landings</td>
                      <td><span class="battery-count"><BatteryCharging :size="14" /> {{ flight.batteryIds?.length ?? 0 }}</span></td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </AsyncState>
          </div>
        </section>

        <aside class="dashboard-aside">
          <div class="section-band dashboard-section-head">
            <div><p class="eyebrow">FLEET SNAPSHOT</p><h2>Ready room</h2></div>
          </div>
          <div class="fleet-list">
            <RouterLink v-for="model in readyList" :key="model.id" class="fleet-row" :to="{ name: 'model-detail', params: { id: model.id } }">
              <span class="fleet-icon"><Plane :size="16" /></span>
              <span class="fleet-info"><strong>{{ model.name }}</strong><small>{{ model.pilots.map((pilot) => pilot.name).join(', ') }}</small></span>
              <span class="status-chip">READY</span>
            </RouterLink>
            <div v-if="readyList.length === 0" class="fleet-empty">No models currently marked ready.</div>
          </div>
          <RouterLink class="aside-link" :to="{ name: 'models' }">Open model register <ArrowUpRight :size="14" /></RouterLink>

          <div class="flight-note">
            <div class="note-icon"><ShieldCheck :size="17" /></div>
            <div><strong>Flight cycle accounting</strong><p>Flights never change battery cycles. A recorded charge adds one cycle.</p></div>
          </div>
        </aside>
      </div>

      <template v-if="statistics">
        <section class="dashboard-section dashboard-timeline" aria-labelledby="dashboard-timeline-title">
          <div class="section-band dashboard-section-head">
            <div><p class="eyebrow">FLIGHT ACTIVITY</p><h2 id="dashboard-timeline-title">Flight timeline</h2></div>
            <RouterLink class="text-link" to="/statistics">Open statistics <ArrowUpRight :size="14" /></RouterLink>
          </div>
          <FlightTimeline :timeline="statistics.timeline" />
        </section>

        <section class="dashboard-section dashboard-rankings" aria-labelledby="dashboard-rankings-title">
          <div class="section-band dashboard-section-head">
            <div><p class="eyebrow">TOP RESOURCES</p><h2 id="dashboard-rankings-title">Top rankings</h2></div>
          </div>
          <p v-if="statistics.summary.flightCount === 0" class="inline-state">No flight statistics are available yet.</p>
          <div v-else class="dashboard-ranking-grid">
            <div v-for="ranking in dashboardRankings" :key="ranking.key" class="table-shell dashboard-ranking-card">
              <h3>{{ ranking.title }}</h3>
              <div class="table-scroll">
                <table class="data-table" :aria-label="ranking.title">
                  <thead><tr><th>Name</th><th>Flights</th><th>Flight time</th></tr></thead>
                  <tbody>
                    <tr v-for="(row, index) in ranking.rows" :key="`${ranking.key}-${index}`">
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
      </template>
    </AsyncState>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { ArrowUpRight, BatteryCharging, ChartColumn, Eye, MapPinned, Plane, Plus, ShieldCheck } from '@lucide/vue'
import AsyncState from '../../components/AsyncState.vue'
import { ApiError } from '../../api/client'
import type {
  PageResponse, BatteryResponse, FlightResponse, FlightStatisticsResponse, ModelResponse, PilotResponse,
} from '../../api/types'
import { flightlogApi } from '../../services/flightlogApi'
import { useAuthStore } from '../../stores/auth'
import FlightTimeline from '../statistics/FlightTimeline.vue'
import {
  FLIGHT_STATISTICS_DASHBOARD_RANKING_LIMIT,
  airfieldRankingRows,
  formatDuration,
  formatPlainInteger,
  rankingName,
  rankingRows,
  sortRankings,
  topRankings,
} from '../statistics/flightStatistics'

const auth = useAuthStore()
const busy = ref(true)
const error = ref('')
const flightPage = ref<PageResponse<FlightResponse>>()
const modelPage = ref<PageResponse<ModelResponse>>()
const pilotPage = ref<PageResponse<PilotResponse>>()
const batteryPage = ref<PageResponse<BatteryResponse>>()
const statistics = ref<FlightStatisticsResponse>()
const monthlyFlightCount = ref(0)
const airfieldCount = ref(0)
const recentFlights = computed(() => flightPage.value?.content ?? [])
const readyList = computed(() => (modelPage.value?.content ?? []).filter((model) => model.status === 'READY').slice(0, 4))
const readyModels = computed(() => (modelPage.value?.content ?? []).filter((model) => model.status === 'READY').length)
const activeBatteries = computed(() => (batteryPage.value?.content ?? []).filter((battery) => battery.status === 'ACTIVE').length)
const retiredBatteries = computed(() => (batteryPage.value?.content ?? []).filter((battery) => battery.status === 'RETIRED').length)
const pilotNames = ref(new Map<number, string>())
const modelNames = ref(new Map<number, string>())
const firstName = computed(() => auth.username.split(/[._-]/)[0] || 'pilot')
const canRecord = computed(() => auth.hasRole('ADMIN', 'PILOT'))

function formatDateTime(value?: string): string {
  if (!value) return '—'
  return new Intl.DateTimeFormat('en', { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' }).format(new Date(value))
}

const dashboardRankings = computed(() => {
  const rankings = statistics.value?.rankings
  return [
    {
      key: 'pilots',
      title: 'Top pilots',
      rows: topRankings(sortRankings(rankingRows(rankings?.pilots ?? []), 'flights'),
        FLIGHT_STATISTICS_DASHBOARD_RANKING_LIMIT),
    },
    {
      key: 'models',
      title: 'Top models',
      rows: topRankings(sortRankings(rankingRows(rankings?.models ?? []), 'flights'),
        FLIGHT_STATISTICS_DASHBOARD_RANKING_LIMIT),
    },
    {
      key: 'airfields',
      title: 'Top airfields',
      rows: topRankings(sortRankings(airfieldRankingRows(rankings?.airfields ?? []), 'flights'),
        FLIGHT_STATISTICS_DASHBOARD_RANKING_LIMIT),
    },
  ]
})

let loadGeneration = 0
let viewActive = true

async function load(): Promise<void> {
  const generation = ++loadGeneration
  const isCurrent = () => viewActive && generation === loadGeneration
  busy.value = true
  error.value = ''
  statistics.value = undefined
  try {
    const now = new Date()
    const monthStart = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-01`
    const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
    const [flights, models, pilots, batteries, airfields, monthlyFlights, flightStatistics] = await Promise.all([
      flightlogApi.flights.list({ page: 0, size: 6 }), flightlogApi.models.list(0, 100), flightlogApi.pilots.list(),
      flightlogApi.batteries.list(0, 100), flightlogApi.airfields.list(),
      flightlogApi.flights.list({ fromDate: monthStart, toDate: today, page: 0, size: 1 }),
      flightlogApi.statistics.get(),
    ])
    if (!isCurrent()) return
    flightPage.value = flights
    modelPage.value = models
    pilotPage.value = pilots
    batteryPage.value = batteries
    monthlyFlightCount.value = monthlyFlights.totalElements
    airfieldCount.value = airfields.totalElements
    statistics.value = flightStatistics
    pilotNames.value = new Map(pilots.content.map((pilot) => [pilot.id ?? 0, pilot.name ?? 'Unnamed pilot']))
    modelNames.value = new Map(models.content.map((model) => [model.id ?? 0, model.name ?? 'Unnamed model']))
  } catch (cause) {
    if (!isCurrent()) return
    error.value = cause instanceof ApiError ? cause.message : 'Unable to reach the flight log.'
  } finally {
    if (isCurrent()) busy.value = false
  }
}

onMounted(load)
onBeforeUnmount(() => {
  viewActive = false
  loadGeneration++
})
</script>

<style scoped>
.dashboard-banner { position: relative; display: flex; min-height: 158px; align-items: center; justify-content: space-between; gap: 22px; overflow: hidden; margin-bottom: 19px; padding: 25px 28px; color: var(--c-f2f1e8); background: var(--c-30443a); border: 1px solid var(--c-40574a); border-radius: 5px; }
.dashboard-banner::after { position: absolute; top: -70px; right: 125px; width: 300px; height: 220px; content: ''; border: 1px solid var(--c-rgba-rgb22423822111); border-radius: 50%; transform: rotate(-19deg); }
.dashboard-banner > * { position: relative; z-index: 1; }
.dashboard-banner .eyebrow { color: var(--c-a8b8aa); }
.dashboard-banner h1 { margin: 7px 0 0; color: var(--c-f5f4ea); font-family: 'Barlow Condensed', sans-serif; font-size: 39px; font-weight: 600; line-height: 1; }
.dashboard-lede { margin: 9px 0 0; color: var(--c-b7c3b8); font-size: 11px; }
.dashboard-banner .button { color: var(--c-28372e); background: var(--c-f2a17d); }
.dashboard-banner .button:hover { background: var(--c-f5b093); }
.stat-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 11px; margin-bottom: 26px; }
.stat-card { display: grid; min-height: 119px; align-content: space-between; gap: 9px; padding: 15px 16px 13px; background: var(--surface); border: 1px solid var(--c-dfe4dc); border-radius: 4px; animation: reveal .35s ease-out both; }
.stat-card:nth-child(2) { animation-delay: 30ms; }.stat-card:nth-child(3) { animation-delay: 60ms; }.stat-card:nth-child(4) { animation-delay: 90ms; }
.stat-card-accent { border-top: 2px solid var(--c-e86a45); }
.stat-top { display: flex; align-items: center; justify-content: space-between; color: var(--c-819087); }
.stat-label { font-size: 9px; }
.stat-value { color: var(--c-28362d); font-family: 'Barlow Condensed', sans-serif; font-size: 37px; font-weight: 600; line-height: .95; }
.stat-foot { color: var(--c-869289); font-size: 10px; }
.stat-mark { color: var(--c-e46b49); font-family: 'DM Mono', monospace; }
.dashboard-columns { display: grid; grid-template-columns: minmax(0, 1.65fr) minmax(270px, .9fr); gap: 19px; }
.dashboard-columns > * { min-width: 0; }
.dashboard-section { min-width: 0; }
.dashboard-section-head { min-height: 52px; align-items: flex-end; margin: 0 0 10px; }
.dashboard-section-head .eyebrow { margin: 0; font-size: 9px; }
.dashboard-section-head h2 { margin-top: 4px; font-size: 24px; }
.text-link, .aside-link { display: inline-flex; align-items: center; gap: 5px; color: var(--c-6e8473); font-size: 10px; font-weight: 700; }
.text-link:hover, .aside-link:hover { color: var(--c-d85c3c); }
.battery-count { display: inline-flex; align-items: center; gap: 6px; color: var(--c-6d8172); font-family: 'DM Mono', monospace; font-size: 10px; }
.fleet-list { padding: 0 14px; background: var(--surface); border: 1px solid var(--c-dfe4dc); border-radius: 5px; }
.fleet-row { display: flex; min-height: 57px; align-items: center; gap: 10px; border-bottom: 1px solid var(--c-edf0ec); }
.fleet-row:last-child { border-bottom: 0; }
.fleet-icon { display: grid; width: 30px; height: 30px; flex: 0 0 30px; place-items: center; color: var(--c-6e8574); background: var(--c-edf2ec); border-radius: 4px; }
.fleet-info { display: grid; min-width: 0; gap: 2px; flex: 1; }
.fleet-info strong { overflow: hidden; color: var(--c-35443a); font-size: 10px; text-overflow: ellipsis; white-space: nowrap; }
.fleet-info small { color: var(--c-99a39b); font-size: 9px; }
.fleet-row .status-chip { min-height: 20px; padding: 0 6px; font-size: 8px; }
.fleet-empty { padding: 18px 4px; color: var(--c-96a097); font-size: 10px; }
.aside-link { margin: 11px 2px 0; }
.flight-note { display: flex; gap: 11px; margin-top: 25px; padding: 14px; background: var(--c-ecefe9); border-left: 2px solid var(--c-78937a); }
.note-icon { color: var(--c-67816d); }
.flight-note strong { color: var(--c-45574a); font-size: 10px; }
.flight-note p { margin: 5px 0 0; color: var(--c-819087); font-size: 10px; line-height: 1.55; }
.dashboard-timeline, .dashboard-rankings { margin-top: 24px; min-width: 0; }
.dashboard-ranking-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(240px, 100%), 1fr)); gap: 12px; min-width: 0; }
.dashboard-ranking-card { display: grid; min-width: 0; gap: 8px; padding: 12px 14px; }
.dashboard-ranking-card h3 { margin: 0; color: var(--c-35443a); font-size: 15px; font-weight: 600; }
.dashboard-ranking-card .data-table th, .dashboard-ranking-card .data-table td { padding-right: 8px; padding-left: 8px; }
.table-scroll { max-width: 100%; min-width: 0; overflow-x: auto; }
.read-only-mark { display: flex; align-items: center; gap: 7px; color: var(--c-d2dfd2); font-family: 'DM Mono', monospace; font-size: 9px; }
@media (max-width: 1000px) { .stat-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } .dashboard-columns { grid-template-columns: 1fr; } }
@media (max-width: 560px) { .dashboard-banner { min-height: 182px; align-items: flex-start; flex-direction: column; padding: 22px 19px; } .dashboard-banner h1 { font-size: 34px; } .dashboard-banner::after { right: -90px; } .stat-grid { gap: 8px; } .stat-card { min-height: 110px; padding: 12px; } .stat-value { font-size: 32px; } .dashboard-section-head { align-items: flex-start; flex-direction: column; } }
</style>