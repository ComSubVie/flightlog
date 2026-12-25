<template>
  <figure class="statistics-chart" :aria-labelledby="captionId" :data-chart-title="title">
    <figcaption :id="captionId" class="chart-caption">{{ title }}</figcaption>

    <ul class="chart-legend" :aria-label="`Legend for ${title}`">
      <li class="chart-legend-item" :data-series="legend">
        <span class="legend-marker" aria-hidden="true">■</span>
        <span>{{ legend }}</span>
      </li>
    </ul>

    <div class="chart-canvas">
      <svg
        ref="svgElement"
        class="chart-svg"
        :style="chartLabelStyle"
        :viewBox="`0 0 ${LAYOUT.width} ${LAYOUT.height}`"
        role="img"
        :aria-labelledby="`${titleId} ${descriptionId}`"
        preserveAspectRatio="xMidYMid meet"
      >
        <title :id="titleId">{{ title }}</title>
        <desc :id="descriptionId">{{ description }}</desc>

        <g v-if="!empty && geometry">
          <line class="chart-axis" :x1="LAYOUT.left" :y1="LAYOUT.top" :x2="LAYOUT.left" :y2="geometry.baseline" />
          <line class="chart-axis" :x1="LAYOUT.left" :y1="geometry.baseline" :x2="plotRight" :y2="geometry.baseline" />

          <g v-for="tick in geometry.ticks" :key="`y-${tick.value}-${tick.y}`">
            <line class="chart-tick-line" :x1="LAYOUT.left - 4" :y1="tick.y" :x2="LAYOUT.left" :y2="tick.y" />
            <text class="chart-tick-label" :x="LAYOUT.left - 8" :y="tick.y + 3" text-anchor="end">{{ tick.label }}</text>
          </g>

          <text class="chart-axis-label" :x="14" :y="LAYOUT.top + plotHeight / 2" text-anchor="middle"
            :transform="`rotate(-90 14 ${LAYOUT.top + plotHeight / 2})`">{{ yLabel }}</text>
          <text v-if="xLabel" class="chart-axis-label" :x="LAYOUT.left + plotWidth / 2"
            :y="LAYOUT.height - 10" text-anchor="middle">{{ xLabel }}</text>

          <g v-for="(bar, index) in geometry.bars" :key="bars[index].key">
            <rect class="chart-bar" :data-key="bars[index].key" :x="bar.x" :y="bar.y" :width="bar.width"
              :height="bar.height" />
            <text class="chart-tick-label" :x="bar.x + bar.width / 2" :y="geometry.baseline + 16"
              text-anchor="middle">{{ bars[index].label }}</text>
          </g>
        </g>
      </svg>
      <p v-if="empty" class="chart-empty" role="status">No values are available for this chart.</p>
    </div>

    <details class="chart-data">
      <summary>Show data table for {{ title }}</summary>
      <div class="chart-table-wrap">
        <table class="chart-table" :aria-label="`${title} data table`">
          <caption>{{ title }} data</caption>
          <thead>
            <tr>
              <th v-for="column in columns" :key="column.key" scope="col">{{ column.label }}</th>
            </tr>
          </thead>
          <tbody v-if="!empty">
            <tr v-for="row in rows" :key="row.key">
              <th scope="row">{{ row.label }}</th>
              <td v-for="(cell, index) in row.values" :key="index">{{ cell }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </details>
  </figure>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, useId } from 'vue'
import { STATISTICS_CHART_LAYOUT as LAYOUT, barChartGeometry } from './flightStatistics'

const LABEL_RENDERED_CSS_PIXELS = 12

const props = withDefaults(defineProps<{
  title: string
  description: string
  legend: string
  yLabel: string
  xLabel?: string
  bars: Array<{ key: string; label: string; value: number; displayValue: string }>
  columns: Array<{ key: string; label: string }>
  rows: Array<{ key: string; label: string; values: string[] }>
}>(), {
  xLabel: '',
})

const uid = useId()
const titleId = `statistics-chart-title-${uid}`
const descriptionId = `statistics-chart-description-${uid}`
const captionId = `statistics-chart-caption-${uid}`

const plotWidth = LAYOUT.width - LAYOUT.left - LAYOUT.right
const plotHeight = LAYOUT.height - LAYOUT.top - LAYOUT.bottom
const plotRight = LAYOUT.width - LAYOUT.right

const empty = computed(() => props.bars.length === 0
  || props.bars.every((bar) => !Number.isFinite(bar.value) || bar.value <= 0))
const geometry = computed(() => barChartGeometry(props.bars.map((bar) => bar.value)))

const svgElement = ref<SVGSVGElement | null>(null)
const svgScale = ref<number | null>(null)
let svgResizeObserver: ResizeObserver | null = null

const labelFontSize = computed(() => {
  const scale = svgScale.value
  return scale !== null && Number.isFinite(scale) && scale > 0
    ? LABEL_RENDERED_CSS_PIXELS / scale
    : LABEL_RENDERED_CSS_PIXELS
})
const chartLabelStyle = computed(() => ({ '--chart-label-size': `${labelFontSize.value}px` }))

function updateSvgScale(width: number) {
  const scale = width / LAYOUT.width
  svgScale.value = Number.isFinite(scale) && scale > 0 ? scale : null
}

onMounted(() => {
  const svg = svgElement.value
  if (!svg) return
  updateSvgScale(svg.getBoundingClientRect().width)
  if (typeof ResizeObserver === 'undefined') return
  svgResizeObserver = new ResizeObserver((entries) => {
    const entry = entries[entries.length - 1]
    if (entry) updateSvgScale(entry.contentRect.width)
  })
  svgResizeObserver.observe(svg)
})

onBeforeUnmount(() => {
  svgResizeObserver?.disconnect()
  svgResizeObserver = null
})
</script>

<style scoped>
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
  box-sizing: border-box;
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
.chart-axis,
.chart-tick-line {
  stroke: #516057;
  stroke-width: 1.2;
  fill: none;
}
.chart-bar {
  fill: #527360;
  stroke: #2f4637;
  stroke-width: 0.8;
}
.chart-tick-label,
.chart-axis-label {
  fill: #637168;
  font-family: 'DM Mono', monospace;
  font-size: var(--chart-label-size, 12px);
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
</style>
