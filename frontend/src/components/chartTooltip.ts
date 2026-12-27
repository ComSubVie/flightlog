import { computed, ref, shallowRef, type ComputedRef, type Ref } from 'vue'

export interface ChartTooltipRow {
  label: string
  value: string
}

export interface ChartTooltipContent {
  heading: string
  rows: ChartTooltipRow[]
}

export interface ChartTooltipActive {
  owner: string
  key: string
  content: ChartTooltipContent
  anchor: Element
}

const activeChartTooltip = shallowRef<ChartTooltipActive | null>(null)

export function chartTooltipAriaLabel(content: ChartTooltipContent): string {
  const rows = content.rows.map((row) => `${row.label}: ${row.value}`)
  return [content.heading, ...rows].filter((part) => part.length > 0).join(', ')
}

export function barTooltipContent(label: string, series: string, value: string): ChartTooltipContent {
  return {
    heading: label,
    rows: series ? [{ label: series, value }] : [],
  }
}

export function heatmapTooltipContent(dateLabel: string, flights: string): ChartTooltipContent {
  return {
    heading: dateLabel,
    rows: [{ label: 'Flights', value: flights }],
  }
}

export function scatterTooltipContent(
  series: string,
  xLabel: string,
  xValue: string,
  yLabel: string,
  yValue: string,
): ChartTooltipContent {
  return {
    heading: series,
    rows: [
      { label: xLabel, value: xValue },
      { label: yLabel, value: yValue },
    ],
  }
}

export function boxTooltipContent(
  series: string,
  values: { min: string; q1: string; median: string; q3: string; max: string },
): ChartTooltipContent {
  return {
    heading: series,
    rows: [
      { label: 'Minimum', value: values.min },
      { label: 'Q1', value: values.q1 },
      { label: 'Median', value: values.median },
      { label: 'Q3', value: values.q3 },
      { label: 'Maximum', value: values.max },
    ],
  }
}

export interface ChartTooltipPositionInput {
  canvas: { width: number; height: number }
  anchor: { left: number; top: number; width: number; height: number }
  tooltip: { width: number; height: number }
  gap?: number
  padding?: number
}

export function positionChartTooltip(input: ChartTooltipPositionInput): { left: number; top: number } {
  const gap = input.gap ?? 8
  const padding = input.padding ?? 4
  const maxLeft = Math.max(0, input.canvas.width - input.tooltip.width)
  const maxTop = Math.max(0, input.canvas.height - input.tooltip.height)
  const minLeft = Math.min(padding, maxLeft)
  const minTop = Math.min(padding, maxTop)
  const anchorCenterX = input.anchor.left + input.anchor.width / 2
  const centeredLeft = anchorCenterX - input.tooltip.width / 2
  const left = Math.min(Math.max(centeredLeft, minLeft), maxLeft)
  let top = input.anchor.top - input.tooltip.height - gap
  if (top < minTop) top = input.anchor.top + input.anchor.height + gap
  const clampedTop = Math.min(Math.max(top, minTop), maxTop)
  return { left, top: clampedTop }
}

export interface ChartTooltipController {
  active: ComputedRef<ChartTooltipActive | null>
  content: ComputedRef<ChartTooltipContent | null>
  anchor: ComputedRef<Element | null>
  hoverKey: Ref<string | null>
  focusKey: Ref<string | null>
  pointerEnter: (key: string, content: ChartTooltipContent, anchor: Element) => void
  pointerLeave: (key: string) => void
  focus: (key: string, content: ChartTooltipContent, anchor: Element) => void
  blur: (key: string) => void
  refresh: (key: string, content: ChartTooltipContent, anchor: Element) => void
  dismiss: () => void
  reset: () => void
}

export function useChartTooltip(owner: string): ChartTooltipController {
  const hoverKey = ref<string | null>(null)
  const focusKey = ref<string | null>(null)
  const active = computed(() => (activeChartTooltip.value?.owner === owner
    ? activeChartTooltip.value
    : null))
  const content = computed(() => active.value?.content ?? null)
  const anchor = computed(() => active.value?.anchor ?? null)

  function show(key: string, nextContent: ChartTooltipContent, nextAnchor: Element) {
    activeChartTooltip.value = { owner, key, content: nextContent, anchor: nextAnchor }
  }

  function pointerEnter(key: string, nextContent: ChartTooltipContent, nextAnchor: Element) {
    hoverKey.value = key
    show(key, nextContent, nextAnchor)
  }

  function pointerLeave(key: string) {
    if (hoverKey.value === key) hoverKey.value = null
    if (activeChartTooltip.value?.owner === owner && activeChartTooltip.value.key === key) {
      activeChartTooltip.value = null
    }
  }

  function focus(key: string, nextContent: ChartTooltipContent, nextAnchor: Element) {
    focusKey.value = key
    show(key, nextContent, nextAnchor)
  }

  function blur(key: string) {
    if (focusKey.value === key) focusKey.value = null
    if (activeChartTooltip.value?.owner === owner && activeChartTooltip.value.key === key) {
      activeChartTooltip.value = null
    }
  }

  function refresh(key: string, nextContent: ChartTooltipContent, nextAnchor: Element) {
    if (activeChartTooltip.value?.owner === owner && activeChartTooltip.value.key === key) {
      activeChartTooltip.value = { owner, key, content: nextContent, anchor: nextAnchor }
    }
  }

  function dismiss() {
    if (activeChartTooltip.value?.owner === owner) activeChartTooltip.value = null
  }

  function reset() {
    hoverKey.value = null
    focusKey.value = null
    dismiss()
  }

  return {
    active,
    content,
    anchor,
    hoverKey,
    focusKey,
    pointerEnter,
    pointerLeave,
    focus,
    blur,
    refresh,
    dismiss,
    reset,
  }
}
