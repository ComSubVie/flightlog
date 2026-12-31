<template>
  <div
    ref="tooltipElement"
    class="chart-tooltip"
    role="tooltip"
    data-chart-tooltip=""
    :hidden="!content"
    :style="tooltipStyle"
  >
    <template v-if="content">
      <p class="chart-tooltip-heading">{{ content.heading }}</p>
      <dl class="chart-tooltip-rows">
        <div v-for="(row, index) in content.rows" :key="`${row.label}-${index}`" class="chart-tooltip-row">
          <dt>{{ row.label }}</dt>
          <dd>{{ row.value }}</dd>
        </div>
      </dl>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { positionChartTooltip, type ChartTooltipContent } from './chartTooltip'

const props = defineProps<{
  content: ChartTooltipContent | null
  anchor: Element | null
}>()

const tooltipElement = ref<HTMLDivElement | null>(null)
const position = ref({ left: 0, top: 0 })

const tooltipStyle = computed(() => ({
  left: `${position.value.left}px`,
  top: `${position.value.top}px`,
  pointerEvents: 'none' as const,
}))

async function updatePosition() {
  await nextTick()
  const tooltip = tooltipElement.value
  const anchor = props.anchor
  const canvas = tooltip?.parentElement
  if (!tooltip || !anchor || !canvas || !props.content) return
  const canvasRect = canvas.getBoundingClientRect()
  const anchorRect = anchor.getBoundingClientRect()
  const tooltipRect = tooltip.getBoundingClientRect()
  const next = positionChartTooltip({
    canvas: { width: canvasRect.width, height: canvasRect.height },
    anchor: {
      left: anchorRect.left - canvasRect.left,
      top: anchorRect.top - canvasRect.top,
      width: anchorRect.width,
      height: anchorRect.height,
    },
    tooltip: { width: tooltipRect.width, height: tooltipRect.height },
  })
  position.value = next
}

watch(() => [props.content, props.anchor], () => { void updatePosition() }, { flush: 'post' })

onMounted(() => {
  window.addEventListener('resize', updatePosition)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', updatePosition)
})
</script>

<style scoped>
.chart-tooltip {
  position: absolute;
  z-index: 2;
  box-sizing: border-box;
  max-width: calc(100% - 8px);
  padding: 6px 8px;
  color: var(--c-f4f4ee);
  background: var(--c-24352d);
  border-radius: 4px;
  font-family: 'Manrope', sans-serif;
  font-size: 11px;
  line-height: 1.4;
  overflow-wrap: anywhere;
  pointer-events: none;
}
.chart-tooltip[hidden] {
  display: none;
}
.chart-tooltip-heading {
  margin: 0;
  font-weight: 700;
}
.chart-tooltip-rows {
  display: grid;
  gap: 2px;
  margin: 4px 0 0;
}
.chart-tooltip-row {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  gap: 6px;
}
.chart-tooltip-row dt {
  color: inherit;
}
.chart-tooltip-row dd {
  margin: 0;
  font-weight: 600;
  overflow-wrap: anywhere;
}
</style>
