export const MAP_TILE_SIZE = 256
export const MAX_MAP_LATITUDE = 85.0511287798066
export const MIN_MAP_ZOOM = 0
export const MAX_MAP_ZOOM = 19

export type MapCenter = { latitude: number; longitude: number }
export type MapPoint = MapCenter & { id: number; name: string }
export type TilePosition = { x: number; y: number; url: string; left: number; top: number }

export function isMapLatitude(latitude: number): boolean {
  return Number.isFinite(latitude) && Math.abs(latitude) <= MAX_MAP_LATITUDE
}

export function clampZoom(zoom: number): number {
  return Math.min(MAX_MAP_ZOOM, Math.max(MIN_MAP_ZOOM, Math.round(zoom)))
}

export function wrapLongitude(longitude: number): number {
  const wrapped = ((longitude + 180) % 360 + 360) % 360 - 180
  return wrapped === -180 && longitude > 0 ? 180 : wrapped
}

export function worldSize(zoom: number): number {
  return MAP_TILE_SIZE * 2 ** clampZoom(zoom)
}

export function projectCoordinates(latitude: number, longitude: number, zoom: number): MapCenter {
  const size = worldSize(zoom)
  const safeLatitude = Math.max(-MAX_MAP_LATITUDE, Math.min(MAX_MAP_LATITUDE, latitude))
  const radians = safeLatitude * Math.PI / 180
  return {
    longitude: (wrapLongitude(longitude) + 180) / 360 * size,
    latitude: (1 - Math.asinh(Math.tan(radians)) / Math.PI) / 2 * size,
  }
}

export function unprojectCoordinates(x: number, y: number, zoom: number): MapCenter {
  const size = worldSize(zoom)
  const wrappedX = ((x % size) + size) % size
  const latitude = Math.atan(Math.sinh(Math.PI * (1 - 2 * y / size))) * 180 / Math.PI
  return { latitude, longitude: wrappedX / size * 360 - 180 }
}

function nearestWorldCopy(x: number, centerX: number, size: number): number {
  return x + Math.round((centerX - x) / size) * size
}

export function projectToViewport(
  latitude: number,
  longitude: number,
  center: MapCenter,
  zoom: number,
  width: number,
  height: number,
): { x: number; y: number } {
  const projectedCenter = projectCoordinates(center.latitude, center.longitude, zoom)
  const point = projectCoordinates(latitude, longitude, zoom)
  const x = nearestWorldCopy(point.longitude, projectedCenter.longitude, worldSize(zoom))
  return {
    x: width / 2 + x - projectedCenter.longitude,
    y: height / 2 + point.latitude - projectedCenter.latitude,
  }
}

export function unprojectFromViewport(
  x: number,
  y: number,
  center: MapCenter,
  zoom: number,
  width: number,
  height: number,
): MapCenter {
  const projectedCenter = projectCoordinates(center.latitude, center.longitude, zoom)
  return unprojectCoordinates(
    projectedCenter.longitude + x - width / 2,
    projectedCenter.latitude + y - height / 2,
    zoom,
  )
}

export function tileAtViewportPoint(
  x: number,
  y: number,
  center: MapCenter,
  zoom: number,
  width: number,
  height: number,
): { x: number; y: number; url: string } {
  const projected = unprojectFromViewport(x, y, center, zoom, width, height)
  const count = 2 ** clampZoom(zoom)
  const world = projectCoordinates(projected.latitude, projected.longitude, zoom)
  const tileX = Math.floor(world.longitude / MAP_TILE_SIZE) % count
  const tileY = Math.max(0, Math.min(count - 1, Math.floor(world.latitude / MAP_TILE_SIZE)))
  return { x: tileX, y: tileY, url: tileUrl(clampZoom(zoom), tileX, tileY) }
}

export function tileUrl(zoom: number, x: number, y: number): string {
  const level = clampZoom(zoom)
  const count = 2 ** level
  const wrappedX = ((x % count) + count) % count
  return `https://tile.openstreetmap.org/${level}/${wrappedX}/${y}.png`
}

export function visibleTiles(
  center: MapCenter,
  zoom: number,
  width: number,
  height: number,
): TilePosition[] {
  if (width <= 0 || height <= 0) return []
  const level = clampZoom(zoom)
  const projected = projectCoordinates(center.latitude, center.longitude, level)
  const centerX = projected.longitude
  const centerY = projected.latitude
  const left = centerX - width / 2
  const top = centerY - height / 2
  const firstX = Math.floor(left / MAP_TILE_SIZE)
  const lastX = Math.floor((left + width - Number.EPSILON) / MAP_TILE_SIZE)
  const firstY = Math.max(0, Math.floor(top / MAP_TILE_SIZE))
  const lastY = Math.min(2 ** level - 1, Math.floor((top + height - Number.EPSILON) / MAP_TILE_SIZE))
  const tiles: TilePosition[] = []
  for (let tileY = firstY; tileY <= lastY; tileY++) {
    for (let tileX = firstX; tileX <= lastX; tileX++) {
      const wrappedX = ((tileX % 2 ** level) + 2 ** level) % 2 ** level
      tiles.push({
        x: wrappedX,
        y: tileY,
        url: tileUrl(level, wrappedX, tileY),
        left: tileX * MAP_TILE_SIZE - left,
        top: tileY * MAP_TILE_SIZE - top,
      })
    }
  }
  return tiles
}

export function fitMapToPoints(
  points: MapCenter[],
  width: number,
  height: number,
  padding = 48,
): { center: MapCenter; zoom: number } {
  const representable = points.filter((point) => isMapLatitude(point.latitude))
  if (representable.length === 0) return { center: { latitude: 20, longitude: 0 }, zoom: 1 }
  const sortedLongitudes = representable
    .map((point) => ((wrapLongitude(point.longitude) + 360) % 360))
    .sort((left, right) => left - right)
  let largestGap = -1
  let gapEnd = 0
  for (let index = 0; index < sortedLongitudes.length; index++) {
    const current = sortedLongitudes[index]
    const next = index === sortedLongitudes.length - 1 ? sortedLongitudes[0] + 360 : sortedLongitudes[index + 1]
    if (next - current > largestGap) {
      largestGap = next - current
      gapEnd = next
    }
  }
  let longitudeSpan = 360 - largestGap
  let longitudeCenter = wrapLongitude(gapEnd + longitudeSpan / 2)
  if (representable.length === 1) {
    longitudeCenter = wrapLongitude(representable[0].longitude)
    longitudeSpan = 0
  }

  const top = Math.min(...representable.map((point) => projectCoordinates(point.latitude, 0, MAX_MAP_ZOOM).latitude))
  const bottom = Math.max(...representable.map((point) => projectCoordinates(point.latitude, 0, MAX_MAP_ZOOM).latitude))
  const zoomFor = (span: number, available: number) => span <= 0 ? MAX_MAP_ZOOM
    : Math.log2(Math.max(1, available) / (span / 2 ** MAX_MAP_ZOOM))
  const horizontalZoom = longitudeSpan === 0 ? MAX_MAP_ZOOM
    : zoomFor(longitudeSpan / 360 * worldSize(MAX_MAP_ZOOM), Math.max(1, width - padding * 2))
  const verticalZoom = bottom === top ? MAX_MAP_ZOOM
    : zoomFor(bottom - top, Math.max(1, height - padding * 2))
  let zoom = Math.min(MAX_MAP_ZOOM, Math.max(MIN_MAP_ZOOM, Math.floor(Math.min(horizontalZoom, verticalZoom))))
  if (longitudeSpan === 0 && bottom === top) zoom = Math.min(zoom, 12)
  const centerY = (top + bottom) / 2 / worldSize(MAX_MAP_ZOOM) * worldSize(zoom)
  const centerX = ((longitudeCenter + 180) / 360) * worldSize(zoom)
  const center = unprojectCoordinates(centerX, centerY, zoom)
  return { center: { latitude: center.latitude, longitude: longitudeCenter }, zoom }
}
