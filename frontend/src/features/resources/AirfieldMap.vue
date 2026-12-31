<template>
  <section class="airfield-map" :aria-label="label">
    <div class="map-toolbar">
      <div class="map-zoom-controls" aria-label="Map controls">
        <button class="map-control" type="button" aria-label="Zoom in" :disabled="zoom >= MAX_MAP_ZOOM" @click="changeZoom(1)">+</button>
        <button class="map-control" type="button" aria-label="Zoom out" :disabled="zoom <= MIN_MAP_ZOOM" @click="changeZoom(-1)">−</button>
        <button class="map-control map-pan" type="button" aria-label="Pan map north" @click="pan(0, -80)">↑</button>
        <button class="map-control map-pan" type="button" aria-label="Pan map west" @click="pan(-80, 0)">←</button>
        <button class="map-control map-pan" type="button" aria-label="Pan map east" @click="pan(80, 0)">→</button>
        <button class="map-control map-pan" type="button" aria-label="Pan map south" @click="pan(0, 80)">↓</button>
      </div>
      <p class="map-state" role="status" aria-live="polite">{{ stateMessage }}</p>
      <button v-if="hasTileError" class="button button-secondary map-retry" type="button" @click="retryTiles">Retry map imagery</button>
    </div>

    <div ref="viewportElement" class="map-viewport" :class="{ 'map-viewport-picker': picker }"
      role="region" :aria-label="`${label}. Use arrow keys to pan and plus or minus to zoom.`" tabindex="0"
      @keydown="onKeydown" @pointerdown="onPointerDown" @pointermove="onPointerMove"
      @pointerup="onPointerUp" @pointercancel="onPointerCancel" @lostpointercapture="onPointerCancel">
      <div class="map-tile-layer" aria-hidden="true">
        <img v-for="tile in tiles" :key="`${retryGeneration}:${tile.url}:${tile.left}:${tile.top}`" class="map-tile"
          :src="tile.url" alt="" draggable="false" referrerpolicy="origin"
          :style="{ left: `${tile.left}px`, top: `${tile.top}px` }"
          @load="markTile(tile.url, true)" @error="markTile(tile.url, false)">
      </div>
      <template v-for="point in visiblePoints" :key="point.id">
        <button v-if="interactiveMarkers" class="map-marker" type="button"
          :aria-label="`Airfield ${point.name}, ${point.latitude}, ${point.longitude}, record ${point.id}`"
          :title="`${point.name} · ${point.latitude}, ${point.longitude}`"
          :style="markerStyle(point.latitude, point.longitude)" @pointerdown.stop
          @click.stop="emit('open-point', point)">
          <span class="sr-only">{{ point.name }} record {{ point.id }}</span>
        </button>
        <div v-else class="map-marker map-marker-static" role="img"
          :aria-label="`Airfield ${point.name} at ${point.latitude}, ${point.longitude}`"
          :style="markerStyle(point.latitude, point.longitude)" />
      </template>
      <div v-if="candidate && isMapLatitude(candidate.latitude)" class="map-candidate"
        aria-label="Selected candidate location" :style="markerStyle(candidate.latitude, candidate.longitude)">
        <span class="sr-only">Selected map candidate at {{ candidate.latitude }}, {{ candidate.longitude }}</span>
      </div>
      <div v-if="!hasTiles" class="map-loading-overlay" aria-hidden="true">Preparing map viewport…</div>
    </div>

    <div class="map-footer">
      <p v-if="picker" class="map-coordinate-readout" role="status">
        <template v-if="candidate">Candidate: {{ candidate.latitude }}, {{ candidate.longitude }}</template>
        <template v-else>No location selected</template>
      </p>
      <p class="map-privacy-notice">This map loads external imagery. OpenStreetMap receives the viewed tile area and ordinary browser request metadata.</p>
      <a class="map-attribution" href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener noreferrer">© OpenStreetMap contributors</a>
    </div>
    <div v-if="picker" class="map-picker-actions">
      <button class="button button-secondary" type="button" :disabled="!centerTileLoaded" @click="selectMapCenter">Select map center</button>
      <slot name="actions" />
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import {
  clampZoom, fitMapToPoints, isMapLatitude, MAX_MAP_ZOOM, MIN_MAP_ZOOM,
  projectToViewport, tileAtViewportPoint, unprojectFromViewport, visibleTiles,
  type MapCenter, type MapPoint,
} from './airfieldMapGeometry'

const props = withDefaults(defineProps<{
  points?: MapPoint[]
  initialCenter?: MapCenter
  initialZoom?: number
  autoFit?: boolean
  picker?: boolean
  interactiveMarkers?: boolean
  candidate?: MapCenter | null
  label?: string
}>(), {
  points: () => [],
  initialCenter: () => ({ latitude: 20, longitude: 0 }),
  initialZoom: 1,
  autoFit: false,
  picker: false,
  interactiveMarkers: true,
  candidate: null,
  label: 'Airfield map',
})

const emit = defineEmits<{
  'open-point': [point: MapPoint]
  'select-point': [point: MapCenter]
}>()

const viewportElement = ref<HTMLDivElement | null>(null)
const viewportSize = ref({ width: 0, height: 0 })
const center = ref<MapCenter>({ ...props.initialCenter })
const zoom = ref(clampZoom(props.initialZoom))
const tileStates = ref(new Map<string, 'loaded' | 'error'>())
const retryGeneration = ref(0)
const active = ref(true)
let resizeObserver: ResizeObserver | null = null
let resizeListener: (() => void) | null = null
let fitSignature = ''
let pointerStart: { id: number; x: number; y: number; moved: boolean } | null = null

const pointsSignature = computed(() => props.points
  .map((point) => `${point.id}:${point.latitude}:${point.longitude}`).join('|'))
const tiles = computed(() => visibleTiles(center.value, zoom.value, viewportSize.value.width, viewportSize.value.height))
const hasTiles = computed(() => tiles.value.length > 0)
const visiblePoints = computed(() => props.points.filter((point) => isMapLatitude(point.latitude)))
const loadedTileCount = computed(() => tiles.value.filter((tile) => tileStates.value.get(tile.url) === 'loaded').length)
const hasTileError = computed(() => tiles.value.some((tile) => tileStates.value.get(tile.url) === 'error'))
const allTilesLoaded = computed(() => tiles.value.length > 0 && loadedTileCount.value === tiles.value.length)
const stateMessage = computed(() => hasTileError.value
  ? `Map imagery failed for ${tiles.value.filter((tile) => tileStates.value.get(tile.url) === 'error').length} visible tile(s).`
  : allTilesLoaded.value ? 'Map imagery loaded.' : 'Loading OpenStreetMap imagery…')
const centerTileLoaded = computed(() => {
  const { url } = tileAtViewportPoint(viewportSize.value.width / 2, viewportSize.value.height / 2,
    center.value, zoom.value, viewportSize.value.width, viewportSize.value.height)
  return tileStates.value.get(url) === 'loaded'
})

watch(() => [props.initialCenter.latitude, props.initialCenter.longitude, props.initialZoom], () => {
  if (props.autoFit) return
  center.value = { ...props.initialCenter }
  zoom.value = clampZoom(props.initialZoom)
})

watch([pointsSignature, () => props.autoFit, () => viewportSize.value.width, () => viewportSize.value.height], () => {
  if (!props.autoFit || viewportSize.value.width <= 0 || viewportSize.value.height <= 0) return
  const signature = `${pointsSignature.value}:${viewportSize.value.width}:${viewportSize.value.height}`
  if (signature === fitSignature) return
  fitSignature = signature
  const fitted = fitMapToPoints(props.points, viewportSize.value.width, viewportSize.value.height)
  center.value = fitted.center
  zoom.value = fitted.zoom
}, { immediate: true })

function markerStyle(latitude: number, longitude: number): Record<string, string> {
  const position = projectToViewport(latitude, longitude, center.value, zoom.value,
    viewportSize.value.width, viewportSize.value.height)
  return { left: `${position.x}px`, top: `${position.y}px` }
}

function markTile(url: string, loaded: boolean): void {
  if (!active.value || !tiles.value.some((tile) => tile.url === url)) return
  const next = new Map(tileStates.value)
  next.set(url, loaded ? 'loaded' : 'error')
  tileStates.value = next
}

function retryTiles(): void {
  const next = new Map(tileStates.value)
  for (const tile of tiles.value) next.delete(tile.url)
  tileStates.value = next
  retryGeneration.value++
}

function changeZoom(delta: number): void {
  const nextZoom = clampZoom(zoom.value + delta)
  if (nextZoom === zoom.value) return
  const projectedCenter = center.value
  zoom.value = nextZoom
  center.value = projectedCenter
}

function pan(dx: number, dy: number): void {
  center.value = unprojectFromViewport(
    viewportSize.value.width / 2 - dx,
    viewportSize.value.height / 2 - dy,
    center.value,
    zoom.value,
    viewportSize.value.width,
    viewportSize.value.height,
  )
}

function onKeydown(event: KeyboardEvent): void {
  const pans: Record<string, [number, number]> = {
    ArrowUp: [0, -80], ArrowDown: [0, 80], ArrowLeft: [-80, 0], ArrowRight: [80, 0],
  }
  if (event.key in pans) {
    event.preventDefault()
    const [dx, dy] = pans[event.key]
    pan(dx, dy)
  } else if (event.key === '+' || event.key === '=') {
    event.preventDefault()
    changeZoom(1)
  } else if (event.key === '-') {
    event.preventDefault()
    changeZoom(-1)
  } else if (event.key === 'Enter' && props.picker) {
    event.preventDefault()
    selectMapCenter()
  }
}

function onPointerDown(event: PointerEvent): void {
  if (event.button !== 0 || !viewportElement.value) return
  pointerStart = { id: event.pointerId, x: event.clientX, y: event.clientY, moved: false }
  try {
    viewportElement.value.setPointerCapture(event.pointerId)
  } catch {
    // Synthetic pointer events do not have a browser-managed capture target.
  }
}

function onPointerMove(event: PointerEvent): void {
  if (!pointerStart || pointerStart.id !== event.pointerId || !viewportElement.value) return
  const dx = event.clientX - pointerStart.x
  const dy = event.clientY - pointerStart.y
  if (Math.abs(dx) > 4 || Math.abs(dy) > 4) pointerStart.moved = true
  if (pointerStart.moved) {
    pan(dx, dy)
    pointerStart.x = event.clientX
    pointerStart.y = event.clientY
  }
}

function onPointerUp(event: PointerEvent): void {
  if (!pointerStart || pointerStart.id !== event.pointerId || !viewportElement.value) return
  const moved = pointerStart.moved
  pointerStart = null
  if (viewportElement.value.hasPointerCapture(event.pointerId)) {
    viewportElement.value.releasePointerCapture(event.pointerId)
  }
  if (!props.picker || moved) return
  const bounds = viewportElement.value.getBoundingClientRect()
  const x = event.clientX - bounds.left
  const y = event.clientY - bounds.top
  const tile = tileAtViewportPoint(x, y, center.value, zoom.value,
    viewportSize.value.width, viewportSize.value.height)
  if (tileStates.value.get(tile.url) !== 'loaded') return
  const candidate = unprojectFromViewport(x, y, center.value, zoom.value,
    viewportSize.value.width, viewportSize.value.height)
  if (Number.isFinite(candidate.latitude) && Number.isFinite(candidate.longitude)
    && isMapLatitude(candidate.latitude)) emit('select-point', candidate)
}

function onPointerCancel(): void {
  pointerStart = null
}

function selectMapCenter(): void {
  if (!props.picker || !centerTileLoaded.value) return
  const candidate = unprojectFromViewport(viewportSize.value.width / 2, viewportSize.value.height / 2,
    center.value, zoom.value, viewportSize.value.width, viewportSize.value.height)
  if (Number.isFinite(candidate.latitude) && Number.isFinite(candidate.longitude)
    && isMapLatitude(candidate.latitude)) emit('select-point', candidate)
}

onMounted(() => {
  const element = viewportElement.value
  if (!element) return
  const updateSize = () => {
    if (!active.value) return
    const bounds = element.getBoundingClientRect()
    viewportSize.value = { width: Math.round(bounds.width), height: Math.round(bounds.height) }
  }
  updateSize()
  if (typeof ResizeObserver !== 'undefined') {
    resizeObserver = new ResizeObserver(updateSize)
    resizeObserver.observe(element)
  }
  resizeListener = updateSize
  window.addEventListener('resize', resizeListener)
})

onBeforeUnmount(() => {
  active.value = false
  resizeObserver?.disconnect()
  resizeObserver = null
  if (resizeListener) window.removeEventListener('resize', resizeListener)
  resizeListener = null
})
</script>

<style scoped>
.airfield-map { min-width: 0; color: var(--c-435248); }
.map-toolbar { display: flex; min-height: 38px; align-items: center; gap: 8px; flex-wrap: wrap; margin-bottom: 7px; }
.map-zoom-controls { display: flex; gap: 4px; }
.map-control { display: inline-grid; width: 32px; height: 32px; place-items: center; padding: 0; color: var(--c-435248); background: var(--surface); border: 1px solid var(--c-cfd9d0); border-radius: 4px; font-size: 19px; line-height: 1; cursor: pointer; }
.map-control:focus-visible, .map-viewport:focus-visible, .map-marker:focus-visible { outline: 3px solid var(--c-d45d3d); outline-offset: 2px; }
.map-control:disabled { opacity: .5; cursor: not-allowed; }
.map-pan { font-size: 15px; }
.map-state { flex: 1; min-width: 140px; margin: 0; color: var(--c-637168); font-size: 11px; }
.map-retry { min-height: 32px; padding: 0 9px; font-size: 10px; }
.map-viewport { position: relative; width: 100%; height: clamp(300px, 48vh, 500px); overflow: hidden; background: var(--c-e7ece8); border: 1px solid var(--c-d6dfd7); border-radius: 5px; cursor: grab; touch-action: none; user-select: none; }
.map-viewport-picker { cursor: crosshair; }
.map-viewport:active { cursor: grabbing; }
.map-tile-layer, .map-tile { position: absolute; inset: 0 auto auto 0; }
.map-tile-layer { pointer-events: none; }
.map-tile { width: 256px; height: 256px; max-width: none; }
.map-marker, .map-candidate { position: absolute; z-index: 2; width: 18px; height: 18px; padding: 0; border: 2px solid var(--marker-border); border-radius: 50% 50% 50% 0; background: var(--c-b94d32); box-shadow: 0 1px 5px var(--c-14271a80); transform: translate(-50%, -50%) rotate(-45deg); }
.map-marker { cursor: pointer; }
.map-marker:hover, .map-marker:focus-visible { background: var(--c-793b2d); z-index: 4; }
.map-candidate { z-index: 3; width: 22px; height: 22px; background: var(--c-176f50); border-radius: 50%; transform: translate(-50%, -50%); }
.map-loading-overlay { position: absolute; inset: 0; display: grid; place-items: center; color: var(--c-526357); background: var(--c-e7ece8cc); font-size: 12px; pointer-events: none; }
.map-footer { display: flex; align-items: flex-start; gap: 7px 16px; flex-wrap: wrap; padding: 8px 0; }
.map-coordinate-readout, .map-privacy-notice { margin: 0; font-size: 11px; }
.map-coordinate-readout { flex-basis: 100%; color: var(--c-344b3b); font-family: 'DM Mono', monospace; }
.map-privacy-notice { flex: 1; color: var(--c-718076); }
.map-attribution { color: var(--c-425b49); font-size: 11px; text-decoration: underline; }
.map-picker-actions { display: flex; align-items: center; justify-content: flex-end; gap: 8px; flex-wrap: wrap; }
@media (max-width: 560px) {
  .map-viewport { height: min(24vh, 220px); min-height: 180px; }
  .map-toolbar { align-items: flex-start; }
  .map-state { flex-basis: 100%; order: 2; }
  .map-privacy-notice { flex-basis: 100%; }
}
@media (max-height: 480px) {
  .map-viewport-picker { height: min(55vh, 200px); min-height: 160px; }
}
</style>
