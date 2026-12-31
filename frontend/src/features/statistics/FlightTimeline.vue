<template>
  <div class="flight-timeline">
    <figure class="statistics-chart flight-heatmap" :aria-labelledby="captionId"
      :data-chart-title="FLIGHT_STATISTICS_CHART_TITLES.calendarHeatmap">
      <figcaption :id="captionId" class="chart-caption">{{ FLIGHT_STATISTICS_CHART_TITLES.calendarHeatmap }}</figcaption>
      <ul class="chart-legend" :aria-label="`Legend for ${FLIGHT_STATISTICS_CHART_TITLES.calendarHeatmap}`">
        <li class="chart-legend-item" :data-series="FLIGHT_STATISTICS_LEGENDS.flightsPerDay">
          <span class="legend-marker" aria-hidden="true">■</span>
          <span>{{ FLIGHT_STATISTICS_LEGENDS.flightsPerDay }}</span>
        </li>
      </ul>
      <div class="chart-canvas" :style="heatmapCanvasStyle">
        <svg class="chart-svg" :viewBox="`0 0 ${heatmap.width} ${heatmap.height}`" role="img"
          :aria-labelledby="`${titleId} ${descriptionId}`" preserveAspectRatio="xMidYMid meet">
          <title :id="titleId">{{ FLIGHT_STATISTICS_CHART_TITLES.calendarHeatmap }}</title>
          <desc :id="descriptionId">{{ FLIGHT_STATISTICS_CHART_DESCRIPTIONS.calendarHeatmap }}</desc>
          <g v-if="!empty" class="heatmap-grid" tabindex="0" role="img" :aria-label="gridAriaLabel"
            @focus="handleGridFocus" @blur="handleGridBlur" @keydown="handleGridKeydown">
            <rect v-for="cell in heatmap.cells" :key="cell.date" class="heatmap-cell" :data-date="cell.date"
              :data-flights="cell.flights" :data-level="cell.level" :x="cell.x" :y="cell.y"
              :width="CALENDAR_CELL_SIZE" :height="CALENDAR_CELL_SIZE" :style="{ fill: HEATMAP_FILLS[cell.level] }"
              @pointerenter="handleCellPointerEnter(cell, $event)" @pointerleave="handleCellPointerLeave(cell)" />
            <rect v-if="gridFocused && inspectedCell" class="chart-focus-ring" :x="inspectedCell.x - 1"
              :y="inspectedCell.y - 1" :width="CALENDAR_CELL_SIZE + 2" :height="CALENDAR_CELL_SIZE + 2" />
          </g>
        </svg>
        <ChartTooltip :content="tooltipContent" :anchor="tooltipAnchor" />
        <p v-if="empty" class="chart-empty" role="status">No values are available for this chart.</p>
      </div>
      <details class="chart-data">
        <summary>Show data table for {{ FLIGHT_STATISTICS_CHART_TITLES.calendarHeatmap }}</summary>
        <div class="chart-table-wrap">
          <table class="chart-table" :aria-label="`${FLIGHT_STATISTICS_CHART_TITLES.calendarHeatmap} data table`">
            <caption>{{ FLIGHT_STATISTICS_CHART_TITLES.calendarHeatmap }} data</caption>
            <thead>
              <tr>
                <th scope="col">Date</th>
                <th scope="col">Flights</th>
              </tr>
            </thead>
            <tbody v-if="!empty">
              <tr v-for="entry in timeline.daily" :key="entry.date">
                <th scope="row">{{ utcDateLabel(entry.date) }}</th>
                <td>{{ formatPlainInteger(entry.flights) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </details>
    </figure>

    <StatisticsBarChart
      :title="FLIGHT_STATISTICS_CHART_TITLES.monthlyFlights"
      :description="FLIGHT_STATISTICS_CHART_DESCRIPTIONS.monthlyFlights"
      :legend="FLIGHT_STATISTICS_LEGENDS.flights"
      :y-label="FLIGHT_STATISTICS_LEGENDS.flights"
      :x-label="FLIGHT_STATISTICS_AXIS_LABELS.monthUtc"
      :bars="monthlyFlightBars"
      :columns="monthlyFlightColumns"
      :rows="monthlyFlightRows"
    />

    <StatisticsBarChart
      :title="FLIGHT_STATISTICS_CHART_TITLES.monthlyFlightHours"
      :description="FLIGHT_STATISTICS_CHART_DESCRIPTIONS.monthlyFlightHours"
      :legend="FLIGHT_STATISTICS_LEGENDS.flightHours"
      :y-label="FLIGHT_STATISTICS_LEGENDS.flightHours"
      :x-label="FLIGHT_STATISTICS_AXIS_LABELS.monthUtc"
      :bars="monthlyHourBars"
      :columns="monthlyHourColumns"
      :rows="monthlyHourRows"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, useId } from 'vue'
import ChartTooltip from '../../components/ChartTooltip.vue'
import {
  chartTooltipAriaLabel,
  heatmapTooltipContent,
  useChartTooltip,
  type ChartTooltipContent,
} from '../../components/chartTooltip'
import StatisticsBarChart from './StatisticsBarChart.vue'
import {
  CALENDAR_CELL_SIZE,
  FLIGHT_STATISTICS_AXIS_LABELS,
  FLIGHT_STATISTICS_CHART_DESCRIPTIONS,
  FLIGHT_STATISTICS_CHART_TITLES,
  FLIGHT_STATISTICS_LEGENDS,
  calendarHeatmapGeometry,
  formatDuration,
  formatFlightHours,
  formatPlainInteger,
  utcDateLabel,
  utcMonthLabel,
  type CalendarCellGeometry,
  type StatisticsTimeline,
} from './flightStatistics'

const props = defineProps<{ timeline: StatisticsTimeline }>()

const HEATMAP_FILLS = ['var(--heatmap-level-0)', 'var(--heatmap-level-1)', 'var(--heatmap-level-2)', 'var(--heatmap-level-3)', 'var(--heatmap-level-4)']
// The widest calendar heatmap can scale its SVG shorter than the tooltip.
// Keep the canvas tall enough for the tooltip heading and one row.
const heatmapCanvasStyle = { minHeight: '52px' }

const uid = useId()
const titleId = `flight-timeline-title-${uid}`
const descriptionId = `flight-timeline-description-${uid}`
const captionId = `flight-timeline-caption-${uid}`

const heatmap = computed(() => calendarHeatmapGeometry(props.timeline.daily))
const empty = computed(() => heatmap.value.cells.length === 0
  || heatmap.value.cells.every((cell) => cell.flights === 0))

const {
  content: tooltipContent,
  anchor: tooltipAnchor,
  pointerEnter: tooltipPointerEnter,
  pointerLeave: tooltipPointerLeave,
  focus: tooltipFocus,
  blur: tooltipBlur,
  refresh: tooltipRefresh,
  dismiss: tooltipDismiss,
  reset: tooltipReset,
} = useChartTooltip(`flight-timeline-${uid}`)

const inspectedIndex = ref(0)
const gridFocused = ref(false)
const safeInspectedIndex = computed(() => (heatmap.value.cells.length === 0
  ? 0
  : Math.min(inspectedIndex.value, heatmap.value.cells.length - 1)))
const inspectedCell = computed(() => heatmap.value.cells[safeInspectedIndex.value] ?? null)
const inspectedContent = computed<ChartTooltipContent | null>(() => {
  const cell = inspectedCell.value
  if (!cell) return null
  return heatmapTooltipContent(utcDateLabel(cell.date), formatPlainInteger(cell.flights))
})
const gridAriaLabel = computed(() => (inspectedContent.value
  ? chartTooltipAriaLabel(inspectedContent.value)
  : ''))
const cellIndexByDate = computed(() => {
  const map = new Map<string, number>()
  heatmap.value.cells.forEach((cell, index) => map.set(cell.date, index))
  return map
})

function shiftUtcDate(date: string, days: number): string | null {
  const parsed = Date.parse(`${date}T00:00:00Z`)
  if (Number.isNaN(parsed)) return null
  return new Date(parsed + days * 86_400_000).toISOString().slice(0, 10)
}

function gridCellElement(grid: Element, cell: CalendarCellGeometry | null): Element {
  if (!cell) return grid
  return grid.querySelector(`rect.heatmap-cell[data-date="${cell.date}"]`) ?? grid
}

function cellContent(cell: CalendarCellGeometry): ChartTooltipContent {
  return heatmapTooltipContent(utcDateLabel(cell.date), formatPlainInteger(cell.flights))
}

function handleGridFocus(event: FocusEvent) {
  if (empty.value || heatmap.value.cells.length === 0) return
  inspectedIndex.value = 0
  const content = inspectedContent.value
  if (content && event.currentTarget instanceof Element) {
    gridFocused.value = true
    tooltipFocus('grid', content, gridCellElement(event.currentTarget, inspectedCell.value))
  }
}

function handleGridBlur() {
  gridFocused.value = false
  tooltipBlur('grid')
}

function handleGridKeydown(event: KeyboardEvent) {
  const cell = inspectedCell.value
  if (!cell || empty.value) return
  let nextIndex: number | null = null
  if (event.key === 'ArrowRight') {
    if (safeInspectedIndex.value + 1 < heatmap.value.cells.length) {
      nextIndex = safeInspectedIndex.value + 1
    }
  } else if (event.key === 'ArrowLeft') {
    if (safeInspectedIndex.value > 0) nextIndex = safeInspectedIndex.value - 1
  } else if (event.key === 'ArrowUp' || event.key === 'ArrowDown') {
    const targetDate = shiftUtcDate(cell.date, event.key === 'ArrowDown' ? 7 : -7)
    if (targetDate) {
      const targetIndex = cellIndexByDate.value.get(targetDate)
      if (targetIndex !== undefined) nextIndex = targetIndex
    }
  }
  if (nextIndex === null) return
  event.preventDefault()
  inspectedIndex.value = nextIndex
  const content = inspectedContent.value
  if (content && event.currentTarget instanceof Element) {
    tooltipRefresh('grid', content, gridCellElement(event.currentTarget, inspectedCell.value))
  }
}

function handleCellPointerEnter(cell: CalendarCellGeometry, event: PointerEvent) {
  if (event.currentTarget instanceof Element) {
    tooltipPointerEnter(`cell-${cell.date}`, cellContent(cell), event.currentTarget)
  }
}

function handleCellPointerLeave(cell: CalendarCellGeometry) {
  tooltipPointerLeave(`cell-${cell.date}`)
}

function handleDocumentKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape') tooltipDismiss()
}

onMounted(() => {
  document.addEventListener('keydown', handleDocumentKeydown)
})

onBeforeUnmount(() => {
  document.removeEventListener('keydown', handleDocumentKeydown)
  tooltipReset()
})

const monthlyFlightColumns = [
  { key: 'month', label: 'Month' },
  { key: 'flights', label: 'Flights' },
  { key: 'time', label: 'Flight time' },
]
const monthlyHourColumns = [
  { key: 'month', label: 'Month' },
  { key: 'flights', label: 'Flights' },
  { key: 'hours', label: 'Flight hours' },
]

const monthlyFlightBars = computed(() => props.timeline.monthly.map((entry) => ({
  key: utcMonthLabel(entry.year, entry.month),
  label: utcMonthLabel(entry.year, entry.month),
  value: entry.flights,
  displayValue: formatPlainInteger(entry.flights),
})))

const monthlyHourBars = computed(() => props.timeline.monthly.map((entry) => ({
  key: utcMonthLabel(entry.year, entry.month),
  label: utcMonthLabel(entry.year, entry.month),
  value: Number.isFinite(entry.totalDurationSeconds) ? entry.totalDurationSeconds / 3600 : 0,
  displayValue: formatFlightHours(entry.totalDurationSeconds),
})))

const monthlyFlightRows = computed(() => props.timeline.monthly.map((entry) => ({
  key: utcMonthLabel(entry.year, entry.month),
  label: utcMonthLabel(entry.year, entry.month),
  values: [formatPlainInteger(entry.flights), formatDuration(entry.totalDurationSeconds)],
})))

const monthlyHourRows = computed(() => props.timeline.monthly.map((entry) => ({
  key: utcMonthLabel(entry.year, entry.month),
  label: utcMonthLabel(entry.year, entry.month),
  values: [formatPlainInteger(entry.flights), formatFlightHours(entry.totalDurationSeconds)],
})))
</script>

<style scoped>
.flight-timeline {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  min-width: 0;
}
.flight-timeline > * {
  min-width: 0;
}
.flight-heatmap {
  grid-column: 1 / -1;
}
.statistics-chart {
  display: grid;
  box-sizing: border-box;
  width: 100%;
  min-width: 0;
  gap: 10px;
  padding: 14px;
  color: var(--c-35443a);
  background: var(--surface);
  border: 1px solid var(--c-dfe4dc);
  border-radius: 5px;
}
.chart-caption {
  color: var(--c-35443a);
  font-family: 'Barlow Condensed', sans-serif;
  font-size: 20px;
  font-weight: 600;
}
.chart-legend {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 14px;
  margin: 0;
  padding: 0;
  color: var(--c-516057);
  font-size: 11px;
  list-style: none;
}
.chart-legend-item {
  display: inline-flex;
  min-width: 0;
  align-items: center;
  gap: 6px;
  overflow-wrap: anywhere;
}
.legend-marker {
  color: var(--c-2f4637);
  font-family: 'DM Mono', monospace;
  font-size: 13px;
}
.chart-canvas {
  position: relative;
  min-width: 0;
}
.chart-svg {
  display: block;
  width: 100%;
  height: auto;
  overflow: hidden;
}
.heatmap-grid {
  outline: none;
}
.heatmap-cell {
  cursor: default;
}
.chart-focus-ring {
  fill: none;
  stroke: var(--c-e86a45);
  stroke-width: 2;
  pointer-events: none;
}
.chart-empty {
  margin: 10px 0 0;
  color: var(--c-637168);
  font-size: 11px;
}
.chart-data {
  min-width: 0;
  color: var(--c-536158);
  font-size: 11px;
}
.chart-data summary {
  color: var(--c-2f4637);
  cursor: pointer;
  font-weight: 700;
}
.chart-table-wrap {
  max-width: 100%;
  margin-top: 8px;
  overflow-x: auto;
}
.chart-table {
  width: 100%;
  border-collapse: collapse;
  text-align: left;
}
.chart-table caption {
  padding-bottom: 6px;
  color: var(--c-637168);
  font-size: 10px;
  text-align: left;
}
.chart-table th,
.chart-table td {
  padding: 6px 8px;
  border-bottom: 1px solid var(--c-edf0ec);
  overflow-wrap: anywhere;
  font-size: 10px;
}
.chart-table thead th {
  color: var(--c-516057);
  background: var(--c-fafbf9);
  font-family: 'DM Mono', monospace;
  font-weight: 500;
}
@media (max-width: 900px) {
  .flight-timeline { grid-template-columns: 1fr; }
}
</style>
