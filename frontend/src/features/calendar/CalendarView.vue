<template>
  <div class="page-enter calendar-page">
    <header class="page-heading">
      <div>
        <span class="eyebrow">FLIGHT OPERATIONS / CALENDAR</span>
        <h1>Calendar</h1>
        <p>Monthly flying-day summaries grouped by UTC takeoff date and airfield.</p>
      </div>
    </header>

    <p class="calendar-utc-note">Dates use UTC.</p>

    <div class="calendar-month-controls" role="group" aria-label="Calendar month controls">
      <button class="button button-secondary" type="button" @click="changeMonth(shiftMonth(displayedMonth, -1))">
        Previous month
      </button>
      <p class="calendar-month-label" aria-live="polite">{{ monthTitle }}</p>
      <button class="button button-secondary" type="button" @click="changeMonth(shiftMonth(displayedMonth, 1))">
        Next month
      </button>
      <button class="button button-secondary" type="button" @click="changeMonth(currentUtcMonth())">Today</button>
    </div>

    <p v-if="busy" class="calendar-loading" role="status">Loading calendar…</p>
    <div v-else-if="error" class="calendar-error" role="alert">
      <p>{{ error }}</p>
      <button class="button button-secondary" type="button" @click="retryActiveMonth">Retry</button>
    </div>

    <template v-if="loaded && !busy && !error">
      <div class="table-shell calendar-grid-shell">
        <table class="calendar-grid" role="grid" :aria-label="`Flight calendar for ${monthTitle}`">
          <thead>
            <tr>
              <th v-for="weekday in WEEKDAY_HEADINGS" :key="weekday" scope="col">{{ weekday }}</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(week, rowIndex) in weeks" :key="rowIndex">
              <template v-for="cell in week" :key="cell.key">
                <td v-if="cell.kind === 'blank'" class="calendar-blank-cell" aria-hidden="true"></td>
                <td
                  v-else
                  class="calendar-day-cell"
                  role="gridcell"
                  :aria-label="cell.accessibleName"
                  :data-date="cell.date"
                >
                  <RouterLink
                    v-if="cell.hasFlights"
                    class="calendar-day calendar-day-with-flights"
                    :to="{ name: 'flights', query: cell.linkQuery }"
                    :aria-label="cell.accessibleName"
                  >
                    <span class="calendar-day-number">{{ cell.day }}</span>
                    {{ ' ' }}
                    <span class="calendar-day-summary">{{ cell.flightCountLabel }} · {{ cell.duration }}</span>
                  </RouterLink>
                  <div v-else class="calendar-day calendar-day-no-flights">
                    <span class="calendar-day-number">{{ cell.day }}</span>
                  </div>
                </td>
              </template>
            </tr>
          </tbody>
        </table>
      </div>

      <p v-if="groups.length === 0" class="calendar-empty" role="status">{{ emptyMessage }}</p>

      <section v-else class="calendar-flying-days" aria-labelledby="flying-days-heading">
        <div class="section-band">
          <h2 id="flying-days-heading">Flying days</h2>
        </div>
        <ul class="flying-day-list">
          <li v-for="row in flyingRows" :key="row.key" class="flying-day-row">
            <RouterLink class="flying-day-link" :to="row.to">
              <span class="flying-day-date">{{ row.date }}</span>
              {{ ' ' }}
              <span class="flying-day-airfield">{{ row.airfieldLabel }}</span>
              {{ ' ' }}
              <span class="flying-day-count">{{ row.flightCountLabel }}</span>
              {{ ' ' }}
              <span class="flying-day-duration">{{ row.duration }}</span>
            </RouterLink>
          </li>
        </ul>
      </section>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { ApiError } from '../../api/client'
import { flightlogApi } from '../../services/flightlogApi'
import { fetchAllPages } from '../resources/resourcePaging'
import {
  WEEKDAY_HEADINGS,
  currentUtcMonth,
  emptyMonthMessage,
  flyingDayRows,
  formatMonthKey,
  monthBounds,
  monthGrid,
  monthLabel,
  parseMonth,
  sameMonth,
  shiftMonth,
  type CalendarDayGroup,
  type CalendarMonth,
} from './calendar'

const route = useRoute()
const router = useRouter()
const displayedMonth = ref<CalendarMonth>(initialMonth())
const groups = ref<CalendarDayGroup[]>([])
const busy = ref(true)
const loaded = ref(false)
const error = ref('')
let generation = 0
let active = true

function initialMonth(): CalendarMonth {
  return parseMonth(route.query.month) ?? currentUtcMonth()
}

async function loadMonth(month: CalendarMonth): Promise<void> {
  const requestGeneration = ++generation
  const isCurrent = () => active && requestGeneration === generation
  busy.value = true
  error.value = ''
  loaded.value = false
  groups.value = []
  const bounds = monthBounds(month)
  try {
    const result = await fetchAllPages((page) => flightlogApi.flightDays.list({
      page, fromDate: bounds.fromDate, toDate: bounds.toDate,
    }))
    if (!isCurrent()) return
    groups.value = result
    loaded.value = true
  } catch (cause) {
    if (!isCurrent()) return
    error.value = cause instanceof ApiError ? cause.message : 'Unable to load the calendar.'
  } finally {
    if (isCurrent()) busy.value = false
  }
}

function changeMonth(next: CalendarMonth): void {
  const key = formatMonthKey(next)
  if (!sameMonth(next, displayedMonth.value)) {
    displayedMonth.value = next
    void loadMonth(next)
  }
  void router.replace({ query: { month: key } })
}

function syncFromRoute(): void {
  const next = parseMonth(route.query.month) ?? currentUtcMonth()
  if (sameMonth(next, displayedMonth.value)) return
  displayedMonth.value = next
  void loadMonth(next)
}

function retryActiveMonth(): void {
  void loadMonth(displayedMonth.value)
}

const monthTitle = computed(() => monthLabel(displayedMonth.value))
const weeks = computed(() => monthGrid(displayedMonth.value, groups.value))
const flyingRows = computed(() => flyingDayRows(groups.value))
const emptyMessage = computed(() => emptyMonthMessage(displayedMonth.value))

onMounted(() => {
  void loadMonth(displayedMonth.value)
})

onBeforeUnmount(() => {
  active = false
  generation++
})

watch(() => route.query.month, () => {
  syncFromRoute()
})
</script>

<style scoped>
.calendar-page { min-width: 0; }
.calendar-utc-note { margin: -14px 0 16px; color: var(--c-7d8980); font-size: 12px; }
.calendar-month-controls { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; margin-bottom: 16px; min-width: 0; }
.calendar-month-label { flex: 1; min-width: 140px; margin: 0; color: var(--c-35443a); font-family: 'Barlow Condensed', sans-serif; font-size: 24px; font-weight: 600; text-align: center; }
.calendar-loading { margin: 0 0 14px; color: var(--c-637168); font-size: 12px; }
.calendar-empty { margin: 14px 0 0; color: var(--c-536158); font-size: 12px; }
.calendar-error { display: flex; flex-wrap: wrap; align-items: center; gap: 12px; margin: 0 0 14px; padding: 12px 14px; color: var(--c-a34938); background: var(--surface); border: 1px solid var(--c-dfe4dc); border-radius: 4px; font-size: 12px; }
.calendar-error p { margin: 0; }
.calendar-grid-shell { max-width: 100%; min-width: 0; overflow: hidden; }
.calendar-grid { width: 100%; max-width: 100%; table-layout: fixed; border-collapse: collapse; background: var(--surface); }
.calendar-grid th { padding: 8px 4px; color: var(--c-88958b); background: var(--c-fafbf9); border-bottom: 1px solid var(--c-e8ebe6); font-family: 'DM Mono', monospace; font-size: 9px; font-weight: 500; text-transform: uppercase; overflow-wrap: anywhere; }
.calendar-grid td { height: 64px; min-width: 0; padding: 6px; vertical-align: top; color: var(--c-28362d); border: 1px solid var(--c-edf0ec); font-size: 10px; overflow-wrap: anywhere; }
.calendar-blank-cell { background: var(--c-fafbf9); }
.calendar-day { display: grid; min-width: 0; gap: 4px; }
.calendar-day-number { color: var(--c-28362d); font-family: 'Barlow Condensed', sans-serif; font-size: 18px; font-weight: 600; line-height: 1; }
.calendar-day-summary { color: var(--c-536158); font-size: 10px; line-height: 1.35; }
.calendar-day-with-flights { padding: 4px; color: var(--c-2f4637); background: var(--surface); border: 1px solid var(--c-bdc8be); border-radius: 3px; }
.calendar-day-with-flights:hover { text-decoration: underline; text-underline-offset: 3px; }
.calendar-flying-days { display: grid; min-width: 0; gap: 10px; margin-top: 22px; }
.calendar-flying-days .section-band { margin: 0; }
.calendar-flying-days h2 { margin: 0; color: var(--c-35443a); font-family: 'Barlow Condensed', sans-serif; font-size: 24px; font-weight: 600; }
.flying-day-list { display: grid; margin: 0; padding: 0; gap: 8px; list-style: none; min-width: 0; }
.flying-day-row { min-width: 0; background: var(--surface); border: 1px solid var(--c-dfe4dc); border-radius: 4px; }
.flying-day-link { display: flex; flex-wrap: wrap; align-items: center; gap: 6px 14px; min-width: 0; padding: 10px 14px; color: var(--c-2f4637); font-size: 12px; }
.flying-day-link:hover { text-decoration: underline; text-underline-offset: 3px; }
.flying-day-date { color: var(--c-536158); font-family: 'DM Mono', monospace; font-size: 11px; }
.flying-day-airfield { color: var(--c-28362d); font-weight: 700; }
.flying-day-count, .flying-day-duration { color: var(--c-536158); }

@media (max-width: 680px) {
  .calendar-utc-note { margin: -8px 0 10px; }
  .calendar-month-controls { gap: 6px; margin-bottom: 10px; }
  .calendar-month-label { min-width: 100px; font-size: 20px; }
  .calendar-grid th { padding: 5px 2px; font-size: 8px; }
  .calendar-grid td { height: 50px; padding: 3px; }
  .calendar-day-number { font-size: 15px; }
  .calendar-day-summary { font-size: 8px; line-height: 1.2; }
  .calendar-day-with-flights { padding: 2px; }
  .calendar-flying-days { gap: 6px; margin-top: 14px; }
  .calendar-flying-days h2 { font-size: 20px; }
  .flying-day-list { gap: 6px; }
  .flying-day-link { gap: 4px 8px; padding: 6px 10px; font-size: 11px; }
}
</style>
