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
      <div class="chart-canvas">
        <svg class="chart-svg" :viewBox="`0 0 ${heatmap.width} ${heatmap.height}`" role="img"
          :aria-labelledby="`${titleId} ${descriptionId}`" preserveAspectRatio="xMidYMid meet">
          <title :id="titleId">{{ FLIGHT_STATISTICS_CHART_TITLES.calendarHeatmap }}</title>
          <desc :id="descriptionId">{{ FLIGHT_STATISTICS_CHART_DESCRIPTIONS.calendarHeatmap }}</desc>
          <g v-if="!empty">
            <rect v-for="cell in heatmap.cells" :key="cell.date" class="heatmap-cell" :data-date="cell.date"
              :data-flights="cell.flights" :data-level="cell.level" :x="cell.x" :y="cell.y"
              :width="CALENDAR_CELL_SIZE" :height="CALENDAR_CELL_SIZE" :fill="HEATMAP_FILLS[cell.level]">
              <title>{{ utcDateLabel(cell.date) }}: {{ formatPlainInteger(cell.flights) }}</title>
            </rect>
          </g>
        </svg>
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
import { computed, useId } from 'vue'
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
  type StatisticsTimeline,
} from './flightStatistics'

const props = defineProps<{ timeline: StatisticsTimeline }>()

const HEATMAP_FILLS = ['#edf0ec', '#d4e0d2', '#98c17c', '#527360', '#2f4637']

const uid = useId()
const titleId = `flight-timeline-title-${uid}`
const descriptionId = `flight-timeline-description-${uid}`
const captionId = `flight-timeline-caption-${uid}`

const heatmap = computed(() => calendarHeatmapGeometry(props.timeline.daily))
const empty = computed(() => heatmap.value.cells.length === 0
  || heatmap.value.cells.every((cell) => cell.flights === 0))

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
  color: #35443a;
  background: #fff;
  border: 1px solid #dfe4dc;
  border-radius: 5px;
}
.chart-caption {
  color: #35443a;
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
  color: #516057;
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
  color: #2f4637;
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
.chart-empty {
  margin: 10px 0 0;
  color: #637168;
  font-size: 11px;
}
.chart-data {
  min-width: 0;
  color: #536158;
  font-size: 11px;
}
.chart-data summary {
  color: #2f4637;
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
  color: #637168;
  font-size: 10px;
  text-align: left;
}
.chart-table th,
.chart-table td {
  padding: 6px 8px;
  border-bottom: 1px solid #edf0ec;
  overflow-wrap: anywhere;
  font-size: 10px;
}
.chart-table thead th {
  color: #516057;
  background: #fafbf9;
  font-family: 'DM Mono', monospace;
  font-weight: 500;
}
@media (max-width: 900px) {
  .flight-timeline { grid-template-columns: 1fr; }
}
</style>
