import { describe, expect, it } from 'vitest'
import {
  fitMapToPoints, isMapLatitude, MAX_MAP_LATITUDE, projectCoordinates, projectToViewport,
  tileUrl, unprojectCoordinates, unprojectFromViewport, visibleTiles,
} from './airfieldMapGeometry'

function independentWorldProjection(latitude: number, longitude: number, zoom: number) {
  const size = 256 * 2 ** zoom
  const radians = latitude * Math.PI / 180
  return {
    x: (longitude + 180) / 360 * size,
    y: (1 - Math.log(Math.tan(Math.PI / 4 + radians / 2)) / Math.PI) / 2 * size,
  }
}

describe('airfield map geometry', () => {
  it('matches independently calculated Web Mercator points and CSS viewport positions', () => {
    const expectedWorld = independentWorldProjection(45, -90, 3)
    const actualWorld = projectCoordinates(45, -90, 3)
    expect(actualWorld.longitude).toBeCloseTo(512, 10)
    expect(actualWorld.latitude).toBeCloseTo(736.7168756023398, 8)
    expect(actualWorld.longitude).toBeCloseTo(expectedWorld.x, 8)
    expect(actualWorld.latitude).toBeCloseTo(expectedWorld.y, 8)

    const center = { latitude: 0, longitude: 179.9 }
    const point = projectToViewport(-0, -179.9, center, 2, 800, 420)
    const centerWorld = independentWorldProjection(0, 179.9, 2)
    const pointWorld = independentWorldProjection(0, -179.9, 2)
    const wrappedPointX = pointWorld.x + 1024
    expect(point.x).toBeCloseTo(400 + wrappedPointX - centerWorld.x, 8)
    expect(point.y).toBe(210)
    expect(point.x).toBeCloseTo(400.5688888888889, 6)
  })

  it('round-trips pointer positions in CSS pixels after view transforms and resizing', () => {
    const center = { latitude: 12.5, longitude: 179.4 }
    const fixtures = [
      { zoom: 7, width: 640, height: 360, x: 521, y: 167, dpr: 1 },
      { zoom: 11, width: 391, height: 690, x: 179, y: 501, dpr: 2 },
      { zoom: 4, width: 1024, height: 512, x: 700, y: 270, dpr: 3 },
    ]
    for (const fixture of fixtures) {
      const expectedCenter = independentWorldProjection(center.latitude, center.longitude, fixture.zoom)
      const expectedX = expectedCenter.x + fixture.x - fixture.width / 2
      const expectedY = expectedCenter.y + fixture.y - fixture.height / 2
      const size = 256 * 2 ** fixture.zoom
      const expectedLongitude = ((expectedX % size + size) % size) / size * 360 - 180
      const expectedLatitude = Math.atan(Math.sinh(Math.PI * (1 - 2 * expectedY / size))) * 180 / Math.PI
      const selected = unprojectFromViewport(fixture.x, fixture.y, center, fixture.zoom,
        fixture.width, fixture.height)
      expect(selected.latitude).toBeCloseTo(expectedLatitude, 9)
      expect(selected.longitude).toBeCloseTo(expectedLongitude, 9)
      const marker = projectToViewport(selected.latitude, selected.longitude, center, fixture.zoom,
        fixture.width, fixture.height)
      expect(marker.x).toBeCloseTo(fixture.x, 8)
      expect(marker.y).toBeCloseTo(fixture.y, 8)
      expect(fixture.dpr).toBeGreaterThan(0)
    }

    const analytical = unprojectCoordinates(512, 512, 2)
    expect(analytical).toEqual({ latitude: 0, longitude: 0 })
  })

  it('fits the short antimeridian arc and wraps only visual tile coordinates', () => {
    const fitted = fitMapToPoints([
      { latitude: 12, longitude: 179 },
      { latitude: 14, longitude: -179 },
      { latitude: -9, longitude: 178.5 },
    ], 900, 480)
    expect(Math.abs(Math.abs(fitted.center.longitude) - 180)).toBeLessThan(1)
    expect(fitted.zoom).toBeGreaterThan(0)
    const tiles = visibleTiles({ latitude: 0, longitude: 180 }, 2, 720, 420)
    expect(tiles.length).toBeGreaterThan(0)
    expect(tiles.every((tile) => /^https:\/\/tile\.openstreetmap\.org\/2\/[0-3]\/\d+\.png$/.test(tile.url))).toBe(true)
    expect(tiles.some((tile) => tile.url.includes('?'))).toBe(false)
    expect(tileUrl(25, -1, 0)).toBe('https://tile.openstreetmap.org/19/524287/0.png')
    const eastern = projectToViewport(0, 180, { latitude: 0, longitude: 179.9 }, 8, 600, 400)
    const western = projectToViewport(0, -180, { latitude: 0, longitude: 179.9 }, 8, 600, 400)
    expect(eastern.x).toBeCloseTo(western.x, 8)
  })

  it('keeps the imagery coverage boundary distinct from the full accepted coordinate domain', () => {
    expect(isMapLatitude(MAX_MAP_LATITUDE)).toBe(true)
    expect(isMapLatitude(85.05112877)).toBe(true)
    expect(isMapLatitude(85.0512)).toBe(false)
    expect(isMapLatitude(-90)).toBe(false)
    expect(projectCoordinates(90, 0, 4).latitude).toBeCloseTo(0, 6)
  })
})
