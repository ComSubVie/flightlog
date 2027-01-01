<template>
  <figure class="battery-chart" :aria-labelledby="captionId" :data-chart-title="title">
    <figcaption :id="captionId" class="chart-caption">{{ title }}</figcaption>

    <ul v-if="legendItems.length > 0" class="chart-legend" :aria-label="`Legend for ${title}`">
      <li v-for="item in legendItems" :key="item.name" class="chart-legend-item" :data-series="item.name">
        <span class="legend-marker" aria-hidden="true" :style="item.color ? { color: item.color } : undefined">{{ item.glyph }}</span>
        <span>{{ item.name }}</span>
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

        <g v-if="kind === 'scatter' && scatterGeometry">
          <line class="chart-axis" :x1="LAYOUT.left" :y1="LAYOUT.top" :x2="LAYOUT.left" :y2="bottomY" />
          <line class="chart-axis" :x1="LAYOUT.left" :y1="bottomY" :x2="plotRight" :y2="bottomY" />

          <g v-for="tick in scatterGeometry.yTicks" :key="`y-${tick.label}-${tick.position}`">
            <line class="chart-tick-line" :x1="LAYOUT.left - 4" :y1="tick.position" :x2="LAYOUT.left" :y2="tick.position" />
            <text class="chart-tick-label" :x="LAYOUT.left - 8" :y="tick.position + 3" text-anchor="end">{{ tick.label }}</text>
          </g>
          <g v-for="tick in scatterGeometry.xTicks" :key="`x-${tick.label}-${tick.position}`">
            <line class="chart-tick-line" :x1="tick.position" :y1="bottomY" :x2="tick.position" :y2="bottomY + 4" />
            <text class="chart-tick-label" :x="tick.position" :y="bottomY + 17" text-anchor="middle">{{ tick.label }}</text>
          </g>

          <text class="chart-axis-label" :x="LAYOUT.left + plotWidth / 2" :y="LAYOUT.height - 12" text-anchor="middle">{{ xLabel }}</text>
          <text class="chart-axis-label" :x="16" :y="LAYOUT.top + plotHeight / 2" text-anchor="middle"
            :transform="`rotate(-90 16 ${LAYOUT.top + plotHeight / 2})`">{{ yLabel }}</text>

          <g v-for="marker in scatterGeometry.markers" :key="marker.name">
            <line v-if="marker.trendline" class="chart-trendline" :data-series="marker.name"
              :x1="marker.trendline.x1" :y1="marker.trendline.y1"
              :x2="marker.trendline.x2" :y2="marker.trendline.y2"
              :stroke-dasharray="marker.trendline.dash || undefined"
              :style="marker.color ? { stroke: marker.color } : undefined" />
            <g v-for="point in marker.points" :key="point.markKey" class="chart-point-mark"
              tabindex="0" role="img" :aria-label="point.ariaLabel"
              @pointerenter="handleMarkPointerEnter(point, $event)" @pointerleave="handleMarkPointerLeave(point)"
              @focus="handleMarkFocus(point, $event)" @blur="handleMarkBlur(point)">
              <circle v-if="point.shape === 'circle'" class="chart-point" :data-series="marker.name"
                :data-marker="point.shape" :cx="point.x" :cy="point.y" r="3.5"
                :style="marker.color ? { stroke: marker.color, fill: marker.color } : undefined" />
              <rect v-else-if="point.shape === 'square'" class="chart-point" :data-series="marker.name"
                :data-marker="point.shape" :x="point.x - 3" :y="point.y - 3" width="6" height="6"
                :style="marker.color ? { stroke: marker.color, fill: marker.color } : undefined" />
              <polygon v-else-if="point.shape === 'triangle'" class="chart-point" :data-series="marker.name"
                :data-marker="point.shape"
                :points="`${point.x},${point.y - 4} ${point.x + 4},${point.y + 3} ${point.x - 4},${point.y + 3}`"
                :style="marker.color ? { stroke: marker.color, fill: marker.color } : undefined" />
              <polygon v-else-if="point.shape === 'diamond'" class="chart-point" :data-series="marker.name"
                :data-marker="point.shape"
                :points="`${point.x},${point.y - 4} ${point.x + 4},${point.y} ${point.x},${point.y + 4} ${point.x - 4},${point.y}`"
                :style="marker.color ? { stroke: marker.color, fill: marker.color } : undefined" />
              <path v-else class="chart-point" :data-series="marker.name" :data-marker="point.shape"
                :d="`M${point.x - 4} ${point.y} L${point.x + 4} ${point.y} M${point.x} ${point.y - 4} L${point.x} ${point.y + 4}`"
                :style="marker.color ? { stroke: marker.color, fill: 'none' } : undefined" />
              <circle v-if="tooltipFocusKey === point.markKey" class="chart-focus-ring"
                :cx="point.x" :cy="point.y" r="6" />
            </g>
          </g>

          <line v-if="scatterGeometry.overallLine" class="chart-overall-trendline" data-series="Overall trend"
            :x1="scatterGeometry.overallLine.x1" :y1="scatterGeometry.overallLine.y1"
            :x2="scatterGeometry.overallLine.x2" :y2="scatterGeometry.overallLine.y2"
            stroke-dasharray="8 4" />
        </g>

        <g v-if="kind === 'box' && boxGeometry">
          <defs>
            <pattern v-for="box in boxGeometry.boxes" :key="box.patternId" :id="box.patternId"
              patternUnits="userSpaceOnUse" width="8" height="8">
              <rect v-if="box.color" width="8" height="8"
                :style="{ fill: box.color }" fill-opacity="0.12" />
              <path class="box-pattern-line" :d="box.patternPath"
                :style="box.color ? { stroke: box.color } : undefined" />
            </pattern>
          </defs>

          <line class="chart-axis" :x1="LAYOUT.left" :y1="LAYOUT.top" :x2="LAYOUT.left" :y2="bottomY" />
          <line class="chart-axis" :x1="LAYOUT.left" :y1="bottomY" :x2="plotRight" :y2="bottomY" />

          <g v-for="tick in boxGeometry.yTicks" :key="`y-${tick.label}-${tick.position}`">
            <line class="chart-tick-line" :x1="LAYOUT.left - 4" :y1="tick.position" :x2="LAYOUT.left" :y2="tick.position" />
            <text class="chart-tick-label" :x="LAYOUT.left - 8" :y="tick.position + 3" text-anchor="end">{{ tick.label }}</text>
          </g>
          <text class="chart-axis-label" :x="16" :y="LAYOUT.top + plotHeight / 2" text-anchor="middle"
            :transform="`rotate(-90 16 ${LAYOUT.top + plotHeight / 2})`">{{ yLabel }}</text>
          <text class="chart-axis-label" :x="LAYOUT.left + plotWidth / 2" :y="LAYOUT.height - 12" text-anchor="middle">{{ xLabel }}</text>

          <g v-for="box in boxGeometry.boxes" :key="box.name" :data-series="box.name" class="chart-box-mark"
            tabindex="0" role="img" :aria-label="box.ariaLabel"
            @pointerenter="handleMarkPointerEnter(box, $event)" @pointerleave="handleMarkPointerLeave(box)"
            @focus="handleMarkFocus(box, $event)" @blur="handleMarkBlur(box)">
            <line class="chart-whisker" :x1="box.centerX" :y1="box.minY" :x2="box.centerX" :y2="box.maxY"
              :style="box.color ? { stroke: box.color } : undefined" />
            <line class="chart-whisker-cap" :x1="box.centerX - box.width / 2" :y1="box.minY"
              :x2="box.centerX + box.width / 2" :y2="box.minY"
              :style="box.color ? { stroke: box.color } : undefined" />
            <line class="chart-whisker-cap" :x1="box.centerX - box.width / 2" :y1="box.maxY"
              :x2="box.centerX + box.width / 2" :y2="box.maxY"
              :style="box.color ? { stroke: box.color } : undefined" />
            <rect class="chart-box" :data-series="box.name" :x="box.left" :y="box.top"
              :width="box.width" :height="box.height" :fill="`url(#${box.patternId})`"
              :data-pattern="box.patternIndex" :style="box.color ? { stroke: box.color } : undefined" />
            <line class="chart-box-median" :x1="box.left" :y1="box.medianY"
              :x2="box.left + box.width" :y2="box.medianY"
              :style="box.color ? { stroke: box.color } : undefined" />
            <text class="chart-tick-label" :x="box.centerX" :y="bottomY + 17" text-anchor="middle">{{ box.name }}</text>
            <rect v-if="tooltipFocusKey === box.markKey" class="chart-focus-ring" :x="box.left - 3"
              :y="Math.min(box.minY, box.maxY) - 3" :width="box.width + 6"
              :height="Math.abs(box.maxY - box.minY) + 6" />
          </g>
        </g>
      </svg>
      <ChartTooltip :content="tooltipContent" :anchor="tooltipAnchor" />
      <p v-if="isEmpty" class="chart-empty" role="status">No values are available for this chart.</p>
    </div>

    <details class="chart-data">
      <summary>Show data table for {{ title }}</summary>
      <div class="chart-table-wrap">
        <table class="chart-table" :aria-label="`${title} data table`">
          <caption>{{ title }} data</caption>
          <thead v-if="kind === 'box'">
            <tr>
              <th scope="col">Series</th>
              <th scope="col">Minimum</th>
              <th scope="col">Q1</th>
              <th scope="col">Median</th>
              <th scope="col">Q3</th>
              <th scope="col">Maximum</th>
            </tr>
          </thead>
          <thead v-else>
            <tr>
              <th scope="col">Series</th>
              <th scope="col">{{ xLabel }}</th>
              <th scope="col">{{ yLabel }}</th>
            </tr>
          </thead>
          <tbody v-if="kind === 'box'">
            <tr v-for="row in boxRows" :key="row.key">
              <th scope="row">{{ row.series }}</th>
              <td>{{ row.min }}</td>
              <td>{{ row.q1 }}</td>
              <td>{{ row.median }}</td>
              <td>{{ row.q3 }}</td>
              <td>{{ row.max }}</td>
            </tr>
          </tbody>
          <tbody v-else>
            <tr v-for="row in scatterRows" :key="row.key">
              <th scope="row">{{ row.series }}</th>
              <td>{{ row.x }}</td>
              <td>{{ row.y }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </details>
  </figure>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, useId } from 'vue'
import ChartTooltip from '../../components/ChartTooltip.vue'
import {
  boxTooltipContent,
  chartTooltipAriaLabel,
  scatterTooltipContent,
  useChartTooltip,
  type ChartTooltipContent,
} from '../../components/chartTooltip'
import {
  BATTERY_HEALTH_BOX_PATTERN_COUNT,
  BATTERY_HEALTH_CHART_LAYOUT as LAYOUT,
  BATTERY_HEALTH_DASH_PATTERNS,
  BATTERY_HEALTH_MARKER_SHAPES,
  batteryHealthVisualIdentity,
  chartDomain,
  formatChartNumber,
  scaleChartValue,
  utcDateLabelFromMs,
  type ChartBox,
  type ChartDomain,
  type ChartSeries,
  type LinearTrendline,
} from './batteryHealth'

const props = withDefaults(defineProps<{
  title: string
  description: string
  kind?: 'scatter' | 'box'
  xLabel?: string
  yLabel?: string
  series?: ChartSeries[]
  boxes?: ChartBox[]
  overallTrendline?: LinearTrendline | null
  showSeriesTrendlines?: boolean
  xTime?: boolean
  yInteger?: boolean
  useBatteryIdentity?: boolean
}>(), {
  kind: 'scatter',
  xLabel: '',
  yLabel: '',
  series: () => [],
  boxes: () => [],
  overallTrendline: null,
  showSeriesTrendlines: true,
  xTime: false,
  yInteger: false,
  useBatteryIdentity: false,
})

const LABEL_RENDERED_CSS_PIXELS = 12

const uid = useId()
const titleId = `battery-chart-title-${uid}`
const descriptionId = `battery-chart-description-${uid}`
const captionId = `battery-chart-caption-${uid}`

const {
  content: tooltipContent,
  anchor: tooltipAnchor,
  focusKey: tooltipFocusKey,
  pointerEnter: tooltipPointerEnter,
  pointerLeave: tooltipPointerLeave,
  focus: tooltipFocus,
  blur: tooltipBlur,
  dismiss: tooltipDismiss,
  reset: tooltipReset,
} = useChartTooltip(`battery-health-chart-${uid}`)

const plotWidth = LAYOUT.width - LAYOUT.left - LAYOUT.right
const plotHeight = LAYOUT.height - LAYOUT.top - LAYOUT.bottom
const plotRight = LAYOUT.width - LAYOUT.right
const bottomY = LAYOUT.height - LAYOUT.bottom

const MARKER_GLYPHS: Record<string, string> = {
  circle: '●',
  square: '■',
  triangle: '▲',
  diamond: '◆',
  cross: '✚',
}
const BOX_GLYPHS = ['▨', '▤', '▥', '▦', '▩']
const BOX_PATTERN_PATHS = [
  'M0 8 L8 0 M-2 2 L2 -2 M6 10 L10 6',
  'M2 0 V8 M6 0 V8',
  'M0 2 H8 M0 6 H8',
  'M0 0 L8 8 M8 0 L0 8',
  'M0 0 H8 V8 H0 Z M2 2 H6 V6 H2 Z',
]

function seriesVisualStyle(series: ChartSeries, seriesIndex: number) {
  const identity = props.useBatteryIdentity && series.batteryId !== undefined
    ? batteryHealthVisualIdentity(series.batteryId)
    : null
  return {
    shape: identity
      ? identity.shape
      : BATTERY_HEALTH_MARKER_SHAPES[seriesIndex % BATTERY_HEALTH_MARKER_SHAPES.length],
    dash: identity
      ? identity.dash
      : BATTERY_HEALTH_DASH_PATTERNS[seriesIndex % BATTERY_HEALTH_DASH_PATTERNS.length],
    color: identity?.color ?? null,
  }
}

function boxVisualStyle(box: ChartBox, boxIndex: number) {
  const identity = props.useBatteryIdentity && box.batteryId !== undefined
    ? batteryHealthVisualIdentity(box.batteryId)
    : null
  const patternIndex = identity
    ? identity.boxPatternIndex
    : boxIndex % BATTERY_HEALTH_BOX_PATTERN_COUNT
  return {
    patternIndex: patternIndex % BOX_PATTERN_PATHS.length,
    color: identity?.color ?? null,
  }
}

function axisTicks(domain: ChartDomain, map: (value: number) => number, time: boolean, integer = false) {
  const middle = (domain.min + domain.max) / 2
  return [domain.min, middle, domain.max].map((value) => ({
    position: map(value),
    label: time ? utcDateLabelFromMs(value) : integer ? String(Math.round(value)) : formatChartNumber(value),
  }))
}

const plottedSeries = computed(() => props.series.filter((series) => series.points.length > 0))
const plottedBoxes = computed(() => props.boxes.filter((box) => [
  box.stats.min, box.stats.q1, box.stats.median, box.stats.q3, box.stats.max,
].every(Number.isFinite)))

function formatScatterY(value: number): string {
  return props.yInteger ? String(Math.round(value)) : formatChartNumber(value)
}

function formatBoxValues(stats: ChartBox['stats']) {
  return {
    min: formatChartNumber(stats.min),
    q1: formatChartNumber(stats.q1),
    median: formatChartNumber(stats.median),
    q3: formatChartNumber(stats.q3),
    max: props.yInteger ? String(Math.round(stats.max)) : formatChartNumber(stats.max),
  }
}

const scatterGeometry = computed(() => {
  const allPoints = plottedSeries.value.flatMap((series) => series.points)
  if (allPoints.length === 0) return null
  const xDomain = chartDomain(allPoints.map((point) => point.x))
  const yDomain = chartDomain(allPoints.map((point) => point.y))
  const mapX = (value: number) => scaleChartValue(value, xDomain, LAYOUT.left, plotRight)
  const mapY = (value: number) => bottomY - scaleChartValue(value, yDomain, 0, plotHeight)
  const markers = plottedSeries.value.map((series, seriesIndex) => {
    const style = seriesVisualStyle(series, seriesIndex)
    const points = series.points.map((point, pointIndex) => {
      const content = scatterTooltipContent(
        series.name,
        props.xLabel,
        point.label,
        props.yLabel,
        formatScatterY(point.y),
      )
      return {
        x: mapX(point.x),
        y: mapY(point.y),
        label: point.label,
        pointIndex,
        shape: style.shape,
        markKey: `scatter-${seriesIndex}-${pointIndex}`,
        content,
        ariaLabel: chartTooltipAriaLabel(content),
      }
    })
    const trendline = props.showSeriesTrendlines ? series.trendline : null
    const line = trendline
      ? {
          x1: mapX(trendline.start.x),
          y1: mapY(trendline.start.y),
          x2: mapX(trendline.end.x),
          y2: mapY(trendline.end.y),
          dash: style.dash,
        }
      : null
    return {
      name: series.name,
      shape: style.shape,
      color: style.color,
      points,
      trendline: line,
    }
  })
  const overallLine = props.overallTrendline
    ? {
        x1: mapX(props.overallTrendline.start.x),
        y1: mapY(props.overallTrendline.start.y),
        x2: mapX(props.overallTrendline.end.x),
        y2: mapY(props.overallTrendline.end.y),
      }
    : null
  return {
    markers,
    overallLine,
    xTicks: axisTicks(xDomain, mapX, props.xTime),
    yTicks: axisTicks(yDomain, mapY, false, props.yInteger),
  }
})

const boxGeometry = computed(() => {
  const boxes = plottedBoxes.value
  if (boxes.length === 0) return null
  const values = boxes.flatMap((box) => [
    box.stats.min, box.stats.q1, box.stats.median, box.stats.q3, box.stats.max,
  ])
  const yDomain = chartDomain(values)
  const mapY = (value: number) => bottomY - scaleChartValue(value, yDomain, 0, plotHeight)
  const slot = plotWidth / boxes.length
  const width = Math.min(48, Math.max(8, slot * 0.6))
  const geometryBoxes = boxes.map((box, index) => {
    const centerX = LAYOUT.left + (index + 0.5) * slot
    const q1Y = mapY(box.stats.q1)
    const q3Y = mapY(box.stats.q3)
    const style = boxVisualStyle(box, index)
    const content = boxTooltipContent(box.name, formatBoxValues(box.stats))
    return {
      name: box.name,
      index,
      markKey: `box-${index}`,
      centerX,
      width,
      left: centerX - width / 2,
      top: Math.min(q1Y, q3Y),
      height: Math.abs(q1Y - q3Y),
      minY: mapY(box.stats.min),
      maxY: mapY(box.stats.max),
      medianY: mapY(box.stats.median),
      patternId: `battery-health-box-pattern-${uid}-${index}`,
      patternIndex: style.patternIndex,
      patternPath: BOX_PATTERN_PATHS[style.patternIndex],
      color: style.color,
      content,
      ariaLabel: chartTooltipAriaLabel(content),
    }
  })
  return { boxes: geometryBoxes, yTicks: axisTicks(yDomain, mapY, false, props.yInteger) }
})

const isEmpty = computed(() => (props.kind === 'box' ? boxGeometry.value === null : scatterGeometry.value === null))

const legendItems = computed(() => {
  if (props.kind === 'box') {
    return plottedBoxes.value.map((box, index) => {
      const style = boxVisualStyle(box, index)
      return {
        name: box.name,
        glyph: BOX_GLYPHS[style.patternIndex % BOX_GLYPHS.length],
        color: style.color,
      }
    })
  }
  return plottedSeries.value.map((series, index) => {
    const style = seriesVisualStyle(series, index)
    return {
      name: series.name,
      glyph: MARKER_GLYPHS[style.shape],
      color: style.color,
    }
  })
})

const scatterRows = computed(() => props.series.flatMap((series) => series.points.map((point, index) => ({
  key: `${series.name}-${index}`,
  series: series.name,
  x: point.label,
  y: formatScatterY(point.y),
}))))

const boxRows = computed(() => props.boxes.map((box, index) => {
  const values = formatBoxValues(box.stats)
  return {
    key: `${box.name}-${index}`,
    series: box.name,
    ...values,
  }
}))

const svgElement = ref<SVGSVGElement | null>(null)
const svgScale = ref<number | null>(null)
let svgResizeObserver: ResizeObserver | null = null

function handleMarkPointerEnter(
  mark: { markKey: string; content: ChartTooltipContent },
  event: PointerEvent,
) {
  if (event.currentTarget instanceof Element) {
    tooltipPointerEnter(mark.markKey, mark.content, event.currentTarget)
  }
}

function handleMarkPointerLeave(mark: { markKey: string }) {
  tooltipPointerLeave(mark.markKey)
}

function handleMarkFocus(
  mark: { markKey: string; content: ChartTooltipContent },
  event: FocusEvent,
) {
  if (event.currentTarget instanceof Element) {
    tooltipFocus(mark.markKey, mark.content, event.currentTarget)
  }
}

function handleMarkBlur(mark: { markKey: string }) {
  tooltipBlur(mark.markKey)
}

function handleDocumentKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape') tooltipDismiss()
}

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

onMounted(() => {
  document.addEventListener('keydown', handleDocumentKeydown)
})

onBeforeUnmount(() => {
  document.removeEventListener('keydown', handleDocumentKeydown)
  tooltipReset()
})
</script>

<style scoped>
.battery-chart {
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
  box-sizing: border-box;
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
.chart-axis,
.chart-whisker,
.chart-whisker-cap,
.chart-box-median,
.chart-tick-line,
.chart-trendline,
.chart-overall-trendline,
.chart-point {
  stroke: var(--c-516057);
  stroke-width: 1.2;
  fill: none;
}
.chart-point {
  fill: var(--c-527360);
}
.chart-point-mark,
.chart-box-mark {
  outline: none;
}
.chart-focus-ring {
  fill: none;
  stroke: var(--c-e86a45);
  stroke-width: 2;
  pointer-events: none;
}
.chart-trendline {
  stroke: var(--c-849188);
  stroke-width: 1.4;
}
.chart-overall-trendline {
  stroke: var(--c-e86a45);
  stroke-width: 1.8;
}
.chart-box {
  stroke: var(--c-516057);
  stroke-width: 1.2;
}
.chart-box-median {
  stroke-width: 2;
}
.box-pattern-line {
  fill: none;
  stroke: var(--c-849188);
  stroke-width: 1;
}
.chart-tick-label,
.chart-axis-label {
  fill: var(--c-637168);
  font-family: 'DM Mono', monospace;
  font-size: var(--chart-label-size, 12px);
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
</style>
