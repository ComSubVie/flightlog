import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { mount } from '@vue/test-utils'
import { nextTick } from 'vue'
import { describe, expect, it } from 'vitest'
import BatteryHealthChart from './BatteryHealthChart.vue'
import {
  BATTERY_HEALTH_CHART_TITLES,
  BATTERY_HEALTH_DARK_SERIES_COLORS,
  BATTERY_HEALTH_SERIES_COLORS,
  batteryHealthVisualIdentity,
  type ChartBox,
  type ChartSeries,
} from './batteryHealth'

function readThemeTokenBlocks() {
  const stylesheet = readFileSync(resolve(process.cwd(), 'src/style.css'), 'utf8')
  const readBlock = (selector: string) => {
    const start = stylesheet.indexOf(`${selector} {`)
    if (start < 0) throw new Error(`Missing ${selector} block`)
    const bodyStart = stylesheet.indexOf('{', start) + 1
    const bodyEnd = stylesheet.indexOf('}', bodyStart)
    return new Map(
      stylesheet
        .slice(bodyStart, bodyEnd)
        .split(';')
        .map((entry) => entry.trim())
        .filter(Boolean)
        .map((entry) => {
          const separator = entry.indexOf(':')
          return [entry.slice(0, separator).trim(), entry.slice(separator + 1).trim()]
        }),
    )
  }
  return {
    light: readBlock(':root'),
    dark: readBlock(":root[data-theme='dark']"),
  }
}

const themeTokens = readThemeTokenBlocks()

function seriesTokenName(token: string): string {
  const match = /^var\((--battery-health-series-\d+)\)$/.exec(token)
  if (!match) throw new Error(`Unexpected battery series color token: ${token}`)
  return match[1]
}

function resolveSeriesColor(token: string, theme: 'light' | 'dark'): string {
  const value = themeTokens[theme].get(seriesTokenName(token))
  if (!value) throw new Error(`Missing ${theme} value for ${token}`)
  return value
}

const scatterSeries: ChartSeries[] = [
  {
    name: 'Battery A',
    batteryId: 0,
    points: [
      { x: 10, y: 3.4, label: '10' },
      { x: 20, y: 4.5, label: '20' },
    ],
    trendline: {
      slope: 0.11,
      intercept: 2.3,
      start: { x: 10, y: 3.4 },
      end: { x: 20, y: 4.5 },
    },
  },
  {
    name: 'Battery B',
    batteryId: 1,
    points: [
      { x: 15, y: 3.6, label: '15' },
      { x: 25, y: 4.9, label: '25' },
    ],
    trendline: {
      slope: 0.13,
      intercept: 1.65,
      start: { x: 15, y: 3.6 },
      end: { x: 25, y: 4.9 },
    },
  },
  { name: 'Battery C', batteryId: 2, points: [{ x: 10, y: 3.7, label: '10' }], trendline: null },
  { name: 'Battery D', batteryId: 3, points: [{ x: 12, y: 3.8, label: '12' }], trendline: null },
  { name: 'Battery E', batteryId: 4, points: [{ x: 14, y: 3.9, label: '14' }], trendline: null },
]

const boxes: ChartBox[] = [
  {
    name: 'Battery A',
    batteryId: 0,
    stats: { min: 1.2, q1: 2.3, median: 3.4, q3: 4.5, max: 5.6, count: 4 },
  },
  {
    name: 'Battery B',
    batteryId: 1,
    stats: { min: 2.0, q1: 3.0, median: 4.0, q3: 5.0, max: 6.4, count: 3 },
  },
]

function mountScatter(useBatteryIdentity = true) {
  return mount(BatteryHealthChart, {
    props: {
      title: BATTERY_HEALTH_CHART_TITLES.preChargeVoltageByChargeLevel,
      description: 'Scatter plot of charge level and average pre-charge cell voltage.',
      kind: 'scatter' as const,
      xLabel: 'Charge level',
      yLabel: 'Voltage',
      series: scatterSeries,
      yInteger: true,
      useBatteryIdentity,
    },
  })
}

function mountBox(useBatteryIdentity = true) {
  return mount(BatteryHealthChart, {
    props: {
      title: BATTERY_HEALTH_CHART_TITLES.normalizedResistanceDistribution,
      description: 'Box plots of normalized resistance for each selected battery.',
      kind: 'box' as const,
      xLabel: 'Battery',
      yLabel: 'Normalized resistance',
      boxes,
      yInteger: true,
      useBatteryIdentity,
    },
  })
}

function tableRows(figure: ReturnType<typeof mountScatter>) {
  return figure.findAll('tbody tr').map((row) =>
    [...row.findAll('th, td')].map((cell) => cell.text()))
}

function tooltipState(figure: ReturnType<typeof mountScatter>) {
  const tooltip = figure.get('.chart-tooltip')
  return {
    hidden: tooltip.attributes('hidden') !== undefined,
    heading: tooltip.find('.chart-tooltip-heading').exists() ? tooltip.get('.chart-tooltip-heading').text() : '',
    rows: tooltip.findAll('.chart-tooltip-row').map((row) => ({
      label: row.get('dt').text(),
      value: row.get('dd').text(),
    })),
  }
}

async function emitPointer(element: Element, type: 'pointerenter' | 'pointerleave') {
  element.dispatchEvent(new Event(type))
  await nextTick()
}

async function emitFocus(element: Element) {
  element.dispatchEvent(new FocusEvent('focus'))
  await nextTick()
}

async function emitBlur(element: Element) {
  element.dispatchEvent(new FocusEvent('blur'))
  await nextTick()
}

async function emitEscape() {
  document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }))
  await nextTick()
}

function assertChartContract(figure: ReturnType<typeof mountScatter>, title: string, legendNames: string[]) {
  expect(figure.get('figcaption').text()).toBe(title)
  expect(figure.attributes('data-chart-title')).toBe(title)
  const captionId = figure.attributes('aria-labelledby')
  expect(figure.get(`#${captionId}`).text()).toBe(title)
  expect(figure.get('.chart-legend').attributes('aria-label')).toBe(`Legend for ${title}`)
  expect(figure.findAll('.chart-legend-item').map((item) => item.attributes('data-series')))
    .toEqual(legendNames)
  const svg = figure.get('svg')
  expect(svg.attributes('role')).toBe('img')
  const labelledBy = (svg.attributes('aria-labelledby') ?? '').split(' ')
  expect(labelledBy).toHaveLength(2)
  expect(figure.get(`#${labelledBy[0]}`).text()).toBe(title)
  expect(figure.get(`#${labelledBy[1]}`).text().trim().length).toBeGreaterThan(0)
  expect(figure.get('details summary').text()).toBe(`Show data table for ${title}`)
  const table = figure.get('table')
  expect(table.attributes('aria-label')).toBe(`${title} data table`)
  expect(table.get('caption').text()).toBe(`${title} data`)
  expect(figure.html()).not.toMatch(/NaN|Infinity/)
}

describe('BatteryHealthChart tooltip behavior', () => {
  it('chart-tooltip-component-battery', async () => {
    const scatter = mountScatter()
    assertChartContract(scatter,
      BATTERY_HEALTH_CHART_TITLES.preChargeVoltageByChargeLevel,
      ['Battery A', 'Battery B', 'Battery C', 'Battery D', 'Battery E'])
    expect(tableRows(scatter)).toEqual([
      ['Battery A', '10', '3'],
      ['Battery A', '20', '5'],
      ['Battery B', '15', '4'],
      ['Battery B', '25', '5'],
      ['Battery C', '10', '4'],
      ['Battery D', '12', '4'],
      ['Battery E', '14', '4'],
    ])
    expect(scatter.findAll('svg title')).toHaveLength(1)
    expect(scatter.findAll('svg rect title, svg circle title, svg polygon title, svg path title'))
      .toHaveLength(0)

    const scatterTooltip = scatter.get('.chart-tooltip')
    expect(scatterTooltip.attributes('hidden')).toBeDefined()
    expect(scatterTooltip.attributes('style')).toContain('pointer-events: none')
    expect(scatterTooltip.findAll('button, input, select, textarea, a, [tabindex]')).toHaveLength(0)

    const pointMarks = scatter.findAll('.chart-point-mark')
    expect(pointMarks).toHaveLength(7)
    expect(new Set(scatter.findAll('.chart-point').map((point) => point.attributes('data-marker'))))
      .toEqual(new Set(['circle', 'square', 'triangle', 'diamond', 'cross']))
    expect(scatter.findAll('.chart-point').every((point) => point.attributes('tabindex') === undefined))
      .toBe(true)

    const rows = tableRows(scatter)
    for (const [index, mark] of pointMarks.entries()) {
      const row = rows[index]
      const label = `${row[0]}, Charge level: ${row[1]}, Voltage: ${row[2]}`
      expect(mark.attributes('tabindex')).toBe('0')
      expect(mark.attributes('role')).toBe('img')
      expect(mark.attributes('aria-label')).toBe(label)

      await emitPointer(mark.element, 'pointerenter')
      let content = tooltipState(scatter)
      expect(content.hidden).toBe(false)
      expect(content.heading).toBe(row[0])
      expect(content.rows).toEqual([
        { label: 'Charge level', value: row[1] },
        { label: 'Voltage', value: row[2] },
      ])
      await emitPointer(mark.element, 'pointerleave')
      expect(tooltipState(scatter).hidden).toBe(true)

      await emitFocus(mark.element)
      content = tooltipState(scatter)
      expect(content.hidden).toBe(false)
      expect(content.rows).toEqual([
        { label: 'Charge level', value: row[1] },
        { label: 'Voltage', value: row[2] },
      ])
      expect(scatter.find('.chart-focus-ring').exists()).toBe(true)
      await emitEscape()
      expect(tooltipState(scatter).hidden).toBe(true)
      expect(scatter.find('.chart-focus-ring').exists()).toBe(true)
      await emitBlur(mark.element)
      expect(scatter.find('.chart-focus-ring').exists()).toBe(false)
      expect(tooltipState(scatter).hidden).toBe(true)
    }

    for (const series of scatterSeries) {
      const identity = batteryHealthVisualIdentity(series.batteryId!)
      const legendMarker = scatter.findAll('.chart-legend-item')
        .find((item) => item.text().includes(series.name))!
        .get('.legend-marker')
      expect((legendMarker.element as HTMLElement).style.color).toBe(identity.color)
      const points = scatter.findAll(`.chart-point[data-series="${series.name}"]`)
      expect(points.length).toBe(series.points.length)
      for (const point of points) {
        expect(point.attributes('data-marker')).toBe(identity.shape)
        expect((point.element as SVGElement).style.stroke).toBe(identity.color)
        if (identity.shape === 'cross') {
          expect((point.element as SVGElement).style.fill).toBe('none')
        } else {
          expect((point.element as SVGElement).style.fill).toBe(identity.color)
        }
      }
      const trendline = scatter.findAll('.chart-trendline')
        .find((line) => line.attributes('data-series') === series.name)
      if (trendline && series.trendline) {
        expect((trendline.element as SVGElement).style.stroke).toBe(identity.color)
        expect(trendline.attributes('stroke-dasharray')).toBe(identity.dash || undefined)
      }
    }
    expect(scatter.findAll('.chart-trendline')
      .find((line) => line.attributes('data-series') === 'Battery B')!
      .attributes('stroke-dasharray')).toBe('6 4')

    const box = mountBox()
    assertChartContract(box,
      BATTERY_HEALTH_CHART_TITLES.normalizedResistanceDistribution,
      ['Battery A', 'Battery B'])
    const boxRows = tableRows(box)
    expect(boxRows).toEqual([
      ['Battery A', '1.2', '2.3', '3.4', '4.5', '6'],
      ['Battery B', '2', '3', '4', '5', '6'],
    ])
    const boxMarks = box.findAll('.chart-box-mark')
    expect(boxMarks).toHaveLength(2)
    expect(box.findAll('.chart-box-mark').every((mark) => mark.attributes('tabindex') === '0'
      && mark.attributes('role') === 'img')).toBe(true)
    expect(box.findAll('.chart-box-mark').every((mark) =>
      mark.findAll('.chart-whisker, .chart-whisker-cap, .chart-box, .chart-box-median')
        .every((part) => part.attributes('tabindex') === undefined))).toBe(true)
    expect(box.findAll('.chart-box-mark').every((mark) => mark.findAll('.chart-whisker').length === 1
      && mark.findAll('.chart-whisker-cap').length === 2
      && mark.findAll('.chart-box').length === 1
      && mark.findAll('.chart-box-median').length === 1)).toBe(true)

    for (const [index, mark] of boxMarks.entries()) {
      const row = boxRows[index]
      const label = `${row[0]}, Minimum: ${row[1]}, Q1: ${row[2]}, Median: ${row[3]}, Q3: ${row[4]}, Maximum: ${row[5]}`
      expect(mark.attributes('aria-label')).toBe(label)
      await emitPointer(mark.element, 'pointerenter')
      let content = tooltipState(box)
      expect(content.hidden).toBe(false)
      expect(content.heading).toBe(row[0])
      expect(content.rows).toEqual([
        { label: 'Minimum', value: row[1] },
        { label: 'Q1', value: row[2] },
        { label: 'Median', value: row[3] },
        { label: 'Q3', value: row[4] },
        { label: 'Maximum', value: row[5] },
      ])
      await emitPointer(mark.element, 'pointerleave')
      expect(tooltipState(box).hidden).toBe(true)

      await emitFocus(mark.element)
      content = tooltipState(box)
      expect(content.hidden).toBe(false)
      expect(content.rows).toEqual([
        { label: 'Minimum', value: row[1] },
        { label: 'Q1', value: row[2] },
        { label: 'Median', value: row[3] },
        { label: 'Q3', value: row[4] },
        { label: 'Maximum', value: row[5] },
      ])
      expect(box.find('.chart-focus-ring').exists()).toBe(true)
      await emitEscape()
      expect(tooltipState(box).hidden).toBe(true)
      expect(box.find('.chart-focus-ring').exists()).toBe(true)
      await emitBlur(mark.element)
      expect(box.find('.chart-focus-ring').exists()).toBe(false)
    }

    const combined = boxMarks[0]
    await emitPointer(combined.element, 'pointerenter')
    expect(tooltipState(box).hidden).toBe(false)
    await emitFocus(combined.element)
    expect(tooltipState(box).hidden).toBe(false)
    await emitPointer(combined.element, 'pointerleave')
    expect(tooltipState(box).hidden).toBe(true)
    expect(box.find('.chart-focus-ring').exists()).toBe(true)
    await emitPointer(combined.element, 'pointerenter')
    expect(tooltipState(box).hidden).toBe(false)
    await emitEscape()
    expect(tooltipState(box).hidden).toBe(true)
    expect(box.find('.chart-focus-ring').exists()).toBe(true)
    await emitPointer(combined.element, 'pointerenter')
    expect(tooltipState(box).hidden).toBe(false)
    await emitBlur(combined.element)
    expect(tooltipState(box).hidden).toBe(true)
    expect(box.find('.chart-focus-ring').exists()).toBe(false)

    await emitPointer(combined.element, 'pointerenter')
    expect(tooltipState(box).hidden).toBe(false)
    await emitEscape()
    expect(tooltipState(box).hidden).toBe(true)
    expect(box.find('.chart-focus-ring').exists()).toBe(false)
    await emitPointer(combined.element, 'pointerenter')
    expect(tooltipState(box).hidden).toBe(false)
    await emitPointer(combined.element, 'pointerleave')
    expect(tooltipState(box).hidden).toBe(true)

    for (const series of boxes) {
      const identity = batteryHealthVisualIdentity(series.batteryId!)
      const boxElement = box.findAll('.chart-box')
        .find((item) => item.attributes('data-series') === series.name)!
      expect((boxElement.element as SVGElement).style.stroke).toBe(identity.color)
      expect(boxElement.attributes('data-pattern')).toBe(String(identity.boxPatternIndex))
      const patternId = /url\(#(.+)\)/.exec(boxElement.attributes('fill') ?? '')![1]
      const pattern = box.find(`#${patternId}`)
      expect((pattern.find('.box-pattern-line').element as SVGElement).style.stroke)
        .toBe(identity.color)
      expect((pattern.get('rect').element as SVGElement).style.fill).toBe(identity.color)
    }

    const defaultScatter = mountScatter(false)
    expect(defaultScatter.findAll('.chart-point').every((point) => !point.attributes('style'))).toBe(true)
    expect(defaultScatter.findAll('.chart-trendline').every((line) => !line.attributes('style'))).toBe(true)
    expect(defaultScatter.findAll('.legend-marker').every((marker) => !marker.attributes('style'))).toBe(true)
    const defaultBox = mountBox(false)
    expect(defaultBox.findAll('.chart-box').every((item) => !item.attributes('style'))).toBe(true)
    expect(defaultBox.findAll('.box-pattern-line').every((line) => !line.attributes('style'))).toBe(true)
    expect(defaultBox.findAll('.legend-marker').every((marker) => !marker.attributes('style'))).toBe(true)

    const emptyScatter = mount(BatteryHealthChart, {
      props: {
        title: BATTERY_HEALTH_CHART_TITLES.preChargeVoltageByChargeLevel,
        description: 'Scatter plot of charge level and average pre-charge cell voltage.',
        kind: 'scatter' as const,
        xLabel: 'Charge level',
        yLabel: 'Voltage',
        series: [],
        useBatteryIdentity: true,
      },
    })
    expect(emptyScatter.findAll('svg [tabindex]')).toHaveLength(0)
    expect(tooltipState(emptyScatter).hidden).toBe(true)
    expect(emptyScatter.get('.chart-empty').text()).toBe('No values are available for this chart.')
    expect(emptyScatter.get('.chart-empty').attributes('role')).toBe('status')
    const emptyBox = mount(BatteryHealthChart, {
      props: {
        title: BATTERY_HEALTH_CHART_TITLES.normalizedResistanceDistribution,
        description: 'Box plots of normalized resistance for each selected battery.',
        kind: 'box' as const,
        xLabel: 'Battery',
        yLabel: 'Normalized resistance',
        boxes: [],
        useBatteryIdentity: true,
      },
    })
    expect(emptyBox.findAll('svg [tabindex]')).toHaveLength(0)
    expect(tooltipState(emptyBox).hidden).toBe(true)
    expect(emptyBox.get('.chart-empty').text()).toBe('No values are available for this chart.')
  })
})

const MARKER_GLYPHS: Record<string, string> = {
  circle: '●',
  square: '■',
  triangle: '▲',
  diamond: '◆',
  cross: '✚',
}

describe('BatteryHealthChart theme-derived series colors', () => {
  it('keeps the exact light and dark series tokens in the shared stylesheet', () => {
    expect(BATTERY_HEALTH_SERIES_COLORS).toHaveLength(8)
    expect(BATTERY_HEALTH_DARK_SERIES_COLORS).toHaveLength(8)
    for (const [index, color] of BATTERY_HEALTH_SERIES_COLORS.entries()) {
      expect(themeTokens.light.get(`--battery-health-series-${index + 1}`)).toBe(color)
    }
    for (const [index, color] of BATTERY_HEALTH_DARK_SERIES_COLORS.entries()) {
      expect(themeTokens.dark.get(`--battery-health-series-${index + 1}`)).toBe(color)
      expect(themeTokens.dark.get(`--battery-health-series-${index + 1}`))
        .not.toBe(BATTERY_HEALTH_SERIES_COLORS[index])
    }
  })

  it('resolves series marks from the theme tokens and keeps non-color identity clues', () => {
    const scatter = mountScatter()
    const box = mountBox()
    const snapshot = () => ({
      scatter: scatterSeries.map((series) => {
        const identity = batteryHealthVisualIdentity(series.batteryId!)
        const legendItem = scatter.findAll('.chart-legend-item')
          .find((item) => item.text().includes(series.name))!
        const marker = legendItem.get('.legend-marker')
        const point = scatter.findAll(`.chart-point[data-series="${series.name}"]`)[0]
        const trendline = scatter.findAll('.chart-trendline')
          .find((line) => line.attributes('data-series') === series.name)
        return {
          name: series.name,
          token: (marker.element as HTMLElement).style.color,
          glyph: marker.text(),
          shape: point.attributes('data-marker'),
          pointStroke: (point.element as SVGElement).style.stroke,
          pointFill: (point.element as SVGElement).style.fill,
          dash: trendline?.attributes('stroke-dasharray') ?? null,
          trendlineStroke: trendline
            ? (trendline.element as SVGElement).style.stroke
            : null,
          identity,
        }
      }),
      boxes: boxes.map((item) => {
        const identity = batteryHealthVisualIdentity(item.batteryId!)
        const mark = box.findAll('.chart-box-mark')
          .find((element) => element.attributes('data-series') === item.name)!
        const legendItem = box.findAll('.chart-legend-item')
          .find((entry) => entry.text().includes(item.name))!
        const boxElement = mark.get('.chart-box')
        const patternId = /url\(#(.+)\)/.exec(boxElement.attributes('fill') ?? '')![1]
        const pattern = box.find(`#${patternId}`)
        return {
          name: item.name,
          token: (legendItem.get('.legend-marker').element as HTMLElement).style.color,
          glyph: legendItem.get('.legend-marker').text(),
          pattern: boxElement.attributes('data-pattern'),
          patternPath: pattern.get('.box-pattern-line').attributes('d'),
          boxStroke: (boxElement.element as SVGElement).style.stroke,
          whiskerStroke: (mark.get('.chart-whisker').element as SVGElement).style.stroke,
          medianStroke: (mark.get('.chart-box-median').element as SVGElement).style.stroke,
          patternStroke: (pattern.get('.box-pattern-line').element as SVGElement).style.stroke,
          patternFill: (pattern.get('rect').element as SVGElement).style.fill,
          identity,
        }
      }),
    })

    document.documentElement.setAttribute('data-theme', 'light')
    const lightSnapshot = snapshot()
    document.documentElement.setAttribute('data-theme', 'dark')
    const darkSnapshot = snapshot()
    document.documentElement.removeAttribute('data-theme')

    expect(darkSnapshot).toEqual(lightSnapshot)

    for (const entry of lightSnapshot.scatter) {
      const { identity } = entry
      const index = identity.colorIndex
      expect(entry.token).toBe(identity.color)
      expect(entry.pointStroke).toBe(identity.color)
      expect(entry.pointFill).toBe(identity.shape === 'cross' ? 'none' : identity.color)
      expect(entry.glyph).toBe(MARKER_GLYPHS[identity.shape])
      expect(entry.shape).toBe(identity.shape)
      if (entry.trendlineStroke !== null) {
        expect(entry.trendlineStroke).toBe(identity.color)
        expect(entry.dash).toBe(identity.dash || null)
      } else {
        expect(entry.dash).toBeNull()
      }
      const lightColor = resolveSeriesColor(entry.token, 'light')
      const darkColor = resolveSeriesColor(entry.token, 'dark')
      expect(lightColor).toBe(BATTERY_HEALTH_SERIES_COLORS[index])
      expect(darkColor).toBe(BATTERY_HEALTH_DARK_SERIES_COLORS[index])
      expect(darkColor).not.toBe(lightColor)
    }

    for (const entry of lightSnapshot.boxes) {
      const { identity } = entry
      const index = identity.colorIndex
      expect(entry.token).toBe(identity.color)
      expect(entry.boxStroke).toBe(identity.color)
      expect(entry.whiskerStroke).toBe(identity.color)
      expect(entry.medianStroke).toBe(identity.color)
      expect(entry.patternStroke).toBe(identity.color)
      expect(entry.patternFill).toBe(identity.color)
      expect(entry.pattern).toBe(String(identity.boxPatternIndex))
      expect(entry.patternPath).toBeTruthy()
      expect(entry.glyph).toBeTruthy()
      const lightColor = resolveSeriesColor(entry.token, 'light')
      const darkColor = resolveSeriesColor(entry.token, 'dark')
      expect(lightColor).toBe(BATTERY_HEALTH_SERIES_COLORS[index])
      expect(darkColor).toBe(BATTERY_HEALTH_DARK_SERIES_COLORS[index])
      expect(darkColor).not.toBe(lightColor)
    }

    const defaultScatter = mountScatter(false)
    const defaultBox = mountBox(false)
    const defaultElements = defaultScatter.findAll(
      '.chart-point, .chart-trendline, .legend-marker',
    ).concat(defaultBox.findAll('.chart-box, .box-pattern-line, .legend-marker'))
    expect(defaultElements.length).toBeGreaterThan(0)
    expect(defaultElements.every((element) => !element.attributes('style'))).toBe(true)
  })
})
