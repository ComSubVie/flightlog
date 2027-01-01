import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../api/client'
import type { BatteryHealthBatteryResponse, BatteryHealthResponse } from '../../api/types'
import {
  BATTERY_HEALTH_BOX_PATTERN_COUNT,
  BATTERY_HEALTH_CHART_TITLES,
  BATTERY_HEALTH_DARK_SERIES_COLORS,
  BATTERY_HEALTH_DASH_PATTERNS,
  BATTERY_HEALTH_MARKER_SHAPES,
  BATTERY_HEALTH_SERIES_COLORS,
  batteryHealthVisualIdentity,
} from './batteryHealth'

const mocks = vi.hoisted(() => ({
  health: vi.fn(),
}))

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    batteries: { health: mocks.health },
  },
}))

import BatteryHealthChart from './BatteryHealthChart.vue'
import BatteryHealthView from './BatteryHealthView.vue'

const mounted: Array<{ unmount: () => void }> = []

function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (reason?: unknown) => void
  const promise = new Promise<T>((done, fail) => {
    resolve = done
    reject = fail
  })
  return { promise, resolve, reject }
}

function track<T extends { unmount: () => void }>(wrapper: T): T {
  mounted.push(wrapper)
  return wrapper
}

function mountView() {
  return track(mount(BatteryHealthView))
}

function mountAttachedView() {
  return track(mount(BatteryHealthView, { attachTo: document.body }))
}

const ALL_BATTERY_TITLES = [
  BATTERY_HEALTH_CHART_TITLES.preChargeVoltageByChargeLevel,
  BATTERY_HEALTH_CHART_TITLES.overallPreChargeVoltageTrend,
  BATTERY_HEALTH_CHART_TITLES.normalizedResistanceOverTime,
  BATTERY_HEALTH_CHART_TITLES.normalizedResistanceDistribution,
  BATTERY_HEALTH_CHART_TITLES.cellVoltageDifferenceOverTime,
  BATTERY_HEALTH_CHART_TITLES.cellVoltageDifferenceDistribution,
  BATTERY_HEALTH_CHART_TITLES.resistanceImbalanceOverTime,
  BATTERY_HEALTH_CHART_TITLES.healthScoreOverTime,
] as const

const MARKER_GLYPHS: Record<string, string> = {
  circle: '●',
  square: '■',
  triangle: '▲',
  diamond: '◆',
  cross: '✚',
}
const BOX_GLYPHS = ['▨', '▤', '▥', '▦', '▩']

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

function resolveSeriesColor(token: string, theme: 'light' | 'dark'): string {
  const match = /^var\((--battery-health-series-\d+)\)$/.exec(token)
  if (!match) throw new Error(`Unexpected battery series color token: ${token}`)
  const value = themeTokens[theme].get(match[1])
  if (!value) throw new Error(`Missing ${theme} value for ${token}`)
  return value
}

function tabs(wrapper: ReturnType<typeof mountView>) {
  return wrapper.findAll('[role="tab"]')
}

function panels(wrapper: ReturnType<typeof mountView>) {
  return wrapper.findAll('[role="tabpanel"]')
}

function activePanel(wrapper: ReturnType<typeof mountView>) {
  const visible = panels(wrapper).filter((panel) => !(panel.element as HTMLElement).hidden)
  expect(visible).toHaveLength(1)
  return visible[0]
}

function selectedFigure(wrapper: ReturnType<typeof mountView>) {
  const figures = activePanel(wrapper).findAll('figure.battery-chart')
  expect(figures).toHaveLength(1)
  return figures[0]
}

async function activateTab(wrapper: ReturnType<typeof mountView>, title: string) {
  const tab = tabs(wrapper).find((item) => item.text() === title)
  if (!tab) throw new Error(`Missing tab ${title}`)
  await tab.trigger('click')
  await flushPromises()
  return tab
}

function pointCenter(point: ReturnType<ReturnType<typeof selectedFigure>['find']>) {
  const shape = point.attributes('data-marker')
  if (shape === 'circle') {
    return {
      x: Number(point.attributes('cx')),
      y: Number(point.attributes('cy')),
    }
  }
  if (shape === 'square') {
    return {
      x: Number(point.attributes('x')) + 3,
      y: Number(point.attributes('y')) + 3,
    }
  }
  if (shape === 'triangle' || shape === 'diamond') {
    const first = point.attributes('points')!.split(' ')[0].split(',')
    return { x: Number(first[0]), y: Number(first[1]) + 4 }
  }
  const match = /^M([-\d.]+)\s+([-\d.]+)/.exec(point.attributes('d') ?? '')
  if (!match) throw new Error(`Unknown point shape ${shape}`)
  return { x: Number(match[1]) + 4, y: Number(match[2]) }
}

function battery(
  id: number,
  overrides: Partial<BatteryHealthBatteryResponse> = {},
): BatteryHealthBatteryResponse {
  return {
    id,
    name: `Synthetic battery ${id}`,
    cellCount: 3,
    capacity: 2200,
    cycles: 1,
    status: 'ACTIVE',
    pilots: [{ id: 1, name: 'Pilot One' }],
    charges: [],
    ...overrides,
  }
}

function dataset(): BatteryHealthBatteryResponse[] {
  return [
    battery(901, {
      name: 'Alpha 3s Active',
      cellCount: 3,
      capacity: 2200,
      pilots: [{ id: 1, name: 'Pilot One' }],
      charges: [
        {
          id: 501,
          batteryId: 901,
          chargedAt: '2026-01-02T10:00:00Z',
          capacityCharged: 1100,
          cellVoltages: [3.8, 3.7, 3.6],
          cellResistances: [10, 12, 14],
          healthScore: 84,
        },
        {
          id: 502,
          batteryId: 901,
          chargedAt: '2026-01-01T10:00:00Z',
          capacityCharged: 1650,
          cellVoltages: [3.9, 3.8, 3.7],
          cellResistances: null,
          healthScore: 78,
        },
      ],
    }),
    battery(902, {
      name: 'Beta 2s Active',
      cellCount: 2,
      capacity: 1500,
      pilots: [{ id: 1, name: 'Pilot One' }, { id: 2, name: 'Pilot Two' }],
      charges: [
        {
          id: 503,
          batteryId: 902,
          chargedAt: '2026-01-03T10:00:00Z',
          capacityCharged: 750,
          cellVoltages: [3.7, 3.8],
          cellResistances: [20, 22],
          healthScore: null,
        },
        {
          id: 504,
          batteryId: 902,
          chargedAt: '2026-01-03T11:00:00Z',
          capacityCharged: 1200,
          cellVoltages: [3.7, 3.8],
          cellResistances: [22, 24],
          healthScore: 70,
        },
      ],
    }),
    battery(903, {
      name: 'Gamma 4s Retired',
      cellCount: 4,
      capacity: 3000,
      status: 'RETIRED',
      pilots: [{ id: 1, name: 'Pilot One' }],
      charges: [{
        id: 505,
        batteryId: 903,
        chargedAt: '2026-01-05T10:00:00Z',
        capacityCharged: 1500,
        cellVoltages: [3.8, 3.7, 3.6, 3.5],
        cellResistances: [15, 16, 17, 18],
        healthScore: 81,
      }],
    }),
    battery(904, {
      name: 'Delta 3s Active',
      cellCount: 3,
      capacity: 2500,
      pilots: [{ id: 2, name: 'Pilot Two' }],
      charges: [],
    }),
    battery(905, {
      name: 'Epsilon 2s Active',
      cellCount: 2,
      capacity: 1800,
      pilots: [{ id: 1, name: 'Pilot One' }],
      charges: [
        {
          id: 506,
          batteryId: 905,
          chargedAt: '2026-01-04T10:00:00Z',
          capacityCharged: 900,
          cellVoltages: [3.7, 3.8],
          cellResistances: null,
          healthScore: 65,
        },
        {
          id: 507,
          batteryId: 905,
          chargedAt: '2026-01-04T10:00:00Z',
          capacityCharged: 1080,
          cellVoltages: [3.7, 3.8],
          cellResistances: null,
          healthScore: 72,
        },
      ],
    }),
    battery(906, {
      name: 'Twin Pack',
      cellCount: 3,
      capacity: 2000,
      pilots: [{ id: 1, name: 'Pilot One' }],
      charges: [],
    }),
    battery(907, {
      name: 'Twin Pack',
      cellCount: 3,
      capacity: 2000,
      pilots: [{ id: 1, name: 'Pilot One' }],
      charges: [],
    }),
    battery(908, {
      name: 'Context Pack',
      cellCount: 3,
      capacity: 2100,
      pilots: [{ id: 1, name: 'Pilot One' }],
      charges: [],
    }),
    battery(909, {
      name: 'Context Pack',
      cellCount: 4,
      capacity: 2100,
      pilots: [{ id: 2, name: 'Pilot Two' }],
      charges: [],
    }),
  ]
}

function chart(wrapper: ReturnType<typeof mountView>, title: string) {
  const figure = wrapper.findAll('figure.battery-chart')
    .find((item) => item.attributes('data-chart-title') === title)
  if (!figure) throw new Error(`Missing chart ${title}`)
  return figure
}

afterEach(() => {
  mounted.splice(0).forEach((wrapper) => wrapper.unmount())
  mocks.health.mockReset()
  vi.restoreAllMocks()
})

describe('battery health view states', () => {
  it('shows a loading state before data is ready, then renders the all-battery charts', async () => {
    const pending = deferred<BatteryHealthResponse>()
    mocks.health.mockReturnValueOnce(pending.promise)
    const wrapper = mountView()
    expect(mocks.health).toHaveBeenCalledTimes(1)
    expect(wrapper.get('[role="status"]').text()).toContain('Loading battery health charts')
    expect(wrapper.find('#battery-health-battery').exists()).toBe(false)
    expect(wrapper.find('.battery-selector-field').exists()).toBe(false)
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(0)

    expect(wrapper.findAll('[role="tablist"]')).toHaveLength(0)
    pending.resolve({ batteries: dataset() })
    await flushPromises()
    expect(wrapper.text()).not.toContain('Loading battery health charts')
    expect(wrapper.find('#battery-health-battery').exists()).toBe(false)
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(8)
    expect(wrapper.findAll('[role="tablist"]')).toHaveLength(1)
    expect(tabs(wrapper)).toHaveLength(8)
    expect(tabs(wrapper)[0].attributes('aria-selected')).toBe('true')
  })

  it('removes the selected-battery display and keeps eight all-battery charts across filters', async () => {
    mocks.health.mockResolvedValueOnce({ batteries: dataset() })
    const wrapper = mountView()
    await flushPromises()
    expect(wrapper.find('#battery-health-battery').exists()).toBe(false)
    expect(wrapper.find('.selected-battery-label').exists()).toBe(false)
    expect(wrapper.findAll('h3').map((heading) => heading.text())).toEqual(['All selected batteries'])
    expect(wrapper.text()).not.toContain('Selected battery')
    const figures = () => wrapper.findAll('figure.battery-chart')
    expect(figures()).toHaveLength(8)
    expect(figures().filter((figure) => figure.attributes('data-chart-title') === 'Per-cell resistance over time'))
      .toHaveLength(0)
    expect(figures().filter((figure) => figure.attributes('data-chart-title') === 'Per-cell voltage deviation over time'))
      .toHaveLength(0)
    expect(figures().filter((figure) => figure.attributes('data-chart-title') === 'Health score over time'))
      .toHaveLength(1)

    await wrapper.get('#battery-health-cell-count').setValue('2')
    await wrapper.get('#battery-health-name').setValue('Epsilon')
    await wrapper.get('#battery-health-name').setValue('')
    await wrapper.get('#battery-health-cell-count').setValue('ALL')
    expect(figures()).toHaveLength(8)
    expect(mocks.health).toHaveBeenCalledTimes(1)
  })

  it('shows the server error with retry, starts a new request, and ignores an obsolete response after a retry', async () => {
    mocks.health.mockRejectedValueOnce(new ApiError(503, 'Battery health service unavailable'))
    const wrapper = mountView()
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('Battery health service unavailable')
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(0)
    expect(wrapper.text()).not.toContain('No battery data is available')
    expect(wrapper.text()).not.toContain('Showing')
    const retryButton = wrapper.findAll('button').find((button) => button.text() === 'Retry')!
    expect(retryButton).toBeDefined()

    const first = deferred<BatteryHealthResponse>()
    const second = deferred<BatteryHealthResponse>()
    mocks.health.mockReset().mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise)
    await retryButton.trigger('click')
    expect(mocks.health).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('Loading battery health charts')
    await wrapper.findAll('button').find((button) => button.text() === 'Retry')!.trigger('click')
    expect(mocks.health).toHaveBeenCalledTimes(2)

    first.resolve({ batteries: [battery(990, { name: 'Obsolete stale battery' })] })
    await flushPromises()
    expect(wrapper.text()).not.toContain('Obsolete stale battery')
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(0)
    expect(wrapper.text()).toContain('Loading battery health charts')

    second.resolve({ batteries: dataset() })
    await flushPromises()
    expect(wrapper.text()).toContain('Alpha 3s Active')
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(8)
    expect(wrapper.findAll('[role="tablist"]')).toHaveLength(1)
    expect(tabs(wrapper).map((tab) => tab.text())).toEqual([...ALL_BATTERY_TITLES])
    expect(tabs(wrapper)[0].attributes('aria-selected')).toBe('true')
  })

  it('ignores a response that completes after the view is closed', async () => {
    const pending = deferred<BatteryHealthResponse>()
    mocks.health.mockReturnValueOnce(pending.promise)
    const wrapper = mountView()
    wrapper.unmount()
    pending.resolve({ batteries: dataset() })
    await flushPromises()
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(0)
    expect(mocks.health).toHaveBeenCalledTimes(1)
  })

  it('shows an empty-data state without charts', async () => {
    mocks.health.mockResolvedValueOnce({ batteries: [] })
    const wrapper = mountView()
    await flushPromises()
    expect(wrapper.text()).toContain('No battery data is available yet')
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(0)
    expect(wrapper.findAll('[role="tablist"]')).toHaveLength(0)
    expect(wrapper.find('#battery-health-battery').exists()).toBe(false)
  })

  it('never renders a failed request as an empty or successful chart view', async () => {
    mocks.health.mockRejectedValueOnce(new ApiError(500, 'Battery health failed'))
    const wrapper = mountView()
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('Battery health failed')
    expect(wrapper.text()).not.toContain('No battery data is available yet')
    expect(wrapper.text()).not.toContain('Showing')
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(0)
    expect(wrapper.findAll('[role="tablist"]')).toHaveLength(0)
    expect(wrapper.find('#battery-health-battery').exists()).toBe(false)
  })
})

describe('battery health view filters and charts', () => {
  async function loadedView() {
    mocks.health.mockResolvedValueOnce({ batteries: dataset() })
    const wrapper = mountView()
    await flushPromises()
    return wrapper
  }

  it('applies default active status and all filter types and resets invalid capacity input', async () => {
    const wrapper = await loadedView()
    expect(wrapper.text()).toContain('Showing 8 of 9 batteries')
    expect(chart(wrapper, BATTERY_HEALTH_CHART_TITLES.preChargeVoltageByChargeLevel).text())
      .toContain('Alpha 3s Active')
    expect(wrapper.text()).not.toContain('Gamma 4s Retired')
    const cellOptions = wrapper.get('#battery-health-cell-count').findAll('option')
    expect(cellOptions.map((option) => option.text())).toEqual(['All cell counts', '2s', '3s', '4s'])

    await wrapper.get('#battery-health-cell-count').setValue('3')
    expect(wrapper.text()).toContain('Showing 5 of 9 batteries')
    const preCharge = chart(wrapper, BATTERY_HEALTH_CHART_TITLES.preChargeVoltageByChargeLevel)
    expect(preCharge.text()).toContain('Alpha 3s Active')
    expect(preCharge.text()).not.toContain('Beta 2s Active')
    expect(preCharge.text()).not.toContain('Epsilon 2s Active')

    await wrapper.get('#battery-health-cell-count').setValue('ALL')
    await wrapper.get('#battery-health-min-capacity').setValue('2200')
    await wrapper.get('#battery-health-max-capacity').setValue('2200')
    expect(wrapper.text()).toContain('Showing 1 of 9 batteries')
    expect(chart(wrapper, BATTERY_HEALTH_CHART_TITLES.preChargeVoltageByChargeLevel).text())
      .toContain('Alpha 3s Active')

    await wrapper.get('#battery-health-min-capacity').setValue('')
    await wrapper.get('#battery-health-max-capacity').setValue('')
    await wrapper.get('#battery-health-name').setValue('  EPSILON ')
    expect(wrapper.text()).toContain('Showing 1 of 9 batteries')
    expect(chart(wrapper, BATTERY_HEALTH_CHART_TITLES.preChargeVoltageByChargeLevel).text())
      .toContain('Epsilon 2s Active')

    await wrapper.get('#battery-health-name').setValue('')
    await wrapper.get('#battery-health-status').setValue('RETIRED')
    expect(wrapper.text()).toContain('Showing 1 of 9 batteries')
    expect(chart(wrapper, BATTERY_HEALTH_CHART_TITLES.preChargeVoltageByChargeLevel).text())
      .toContain('Gamma 4s Retired')
    await wrapper.get('#battery-health-status').setValue('ALL')
    expect(wrapper.text()).toContain('Showing 9 of 9 batteries')

    await wrapper.get('#battery-health-status').setValue('ACTIVE')
    await wrapper.get('#battery-health-min-capacity').setValue('abc')
    expect(wrapper.get('#battery-health-min-capacity-error').text())
      .toContain('positive finite number')
    expect(wrapper.text()).toContain('Fix the capacity filters')
    expect(wrapper.text()).toContain('Showing 0 of 9 batteries')
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(0)

    await wrapper.get('#battery-health-min-capacity').setValue('2500')
    await wrapper.get('#battery-health-max-capacity').setValue('2000')
    expect(wrapper.get('[role="alert"]').text()).toContain('must not be greater than maximum')
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(0)

    await wrapper.findAll('button').find((button) => button.text() === 'Reset filters')!.trigger('click')
    expect((wrapper.get('#battery-health-status').element as HTMLSelectElement).value).toBe('ACTIVE')
    expect((wrapper.get('#battery-health-cell-count').element as HTMLSelectElement).value).toBe('ALL')
    expect((wrapper.get('#battery-health-min-capacity').element as HTMLInputElement).value).toBe('')
    expect((wrapper.get('#battery-health-max-capacity').element as HTMLInputElement).value).toBe('')
    expect((wrapper.get('#battery-health-name').element as HTMLInputElement).value).toBe('')
    expect(wrapper.find('#battery-health-min-capacity-error').exists()).toBe(false)
    expect(wrapper.text()).toContain('Showing 8 of 9 batteries')
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(8)
    expect(mocks.health).toHaveBeenCalledTimes(1)
  })

  it('shows the no-matching state with reset action', async () => {
    const wrapper = await loadedView()
    await wrapper.get('#battery-health-name').setValue('No such battery')
    expect(wrapper.text()).toContain('Showing 0 of 9 batteries')
    expect(wrapper.text()).toContain('No batteries match the current filters')
    expect(wrapper.find('#battery-health-battery').exists()).toBe(false)
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(0)
    await wrapper.findAll('button').filter((button) => button.text() === 'Reset filters')[1].trigger('click')
    expect(wrapper.text()).toContain('Showing 8 of 9 batteries')
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(8)
  })

  it('renders every all-battery chart with accessible names, legends, and data tables', async () => {
    const wrapper = await loadedView()
    expect(tabs(wrapper).map((tab) => tab.text())).toEqual([...ALL_BATTERY_TITLES])
    for (const title of ALL_BATTERY_TITLES) {
      await activateTab(wrapper, title)
      const figure = selectedFigure(wrapper)
      expect(figure.attributes('data-chart-title')).toBe(title)
      expect(figure.get('figcaption').text()).toBe(title)
      const captionId = figure.attributes('aria-labelledby')!
      expect(figure.find(`#${captionId}`).exists()).toBe(true)
      const svg = figure.get('svg')
      expect(svg.attributes('role')).toBe('img')
      const labelledBy = svg.attributes('aria-labelledby')!.split(' ')
      expect(labelledBy).toHaveLength(2)
      expect(svg.find(`#${labelledBy[0]}`).text()).toBe(title)
      expect(svg.find(`#${labelledBy[1]}`).text().length).toBeGreaterThan(10)
      expect(figure.find('.chart-empty').exists()).toBe(false)
      expect(figure.find('.chart-legend').text().length).toBeGreaterThan(0)
      const table = figure.get('table')
      expect(table.find('caption').text()).toContain(title)
      expect(table.findAll('thead th').length).toBeGreaterThanOrEqual(3)
      expect(table.findAll('tbody tr').length).toBeGreaterThan(0)
      for (const value of figure.html().match(/-?\d+(?:\.\d+)?/g) ?? []) {
        expect(Number.isFinite(Number(value))).toBe(true)
      }
      expect(figure.html()).not.toMatch(/NaN|Infinity/)
    }
    await activateTab(wrapper, BATTERY_HEALTH_CHART_TITLES.preChargeVoltageByChargeLevel)
    const preCharge = selectedFigure(wrapper)
    expect(preCharge.get('table').text()).toContain('Alpha 3s Active')
    expect(preCharge.get('table').text()).toContain('75')
    expect(preCharge.get('table').text()).toContain('3.8')
    await activateTab(wrapper, BATTERY_HEALTH_CHART_TITLES.normalizedResistanceOverTime)
    const resistanceOverTime = selectedFigure(wrapper)
    expect(resistanceOverTime.get('table').text()).toContain('2026-01-02')
    expect(resistanceOverTime.get('table').text()).toContain('26.4')
    expect(resistanceOverTime.get('table').text()).toContain('31.5')
  })

  it('plots health scores over time, skips null scores, and updates with filters', async () => {
    const wrapper = await loadedView()
    await activateTab(wrapper, BATTERY_HEALTH_CHART_TITLES.healthScoreOverTime)
    const visibleHealthFigure = () => {
      expect(activePanel(wrapper).findAll('figure.battery-chart')).toHaveLength(1)
      return selectedFigure(wrapper)
    }
    const chartRows = (figure: ReturnType<typeof selectedFigure>) => figure.findAll('tbody tr')
      .map((row) => row.findAll('th, td').map((cell) => cell.text()))
    expect(chartRows(visibleHealthFigure())).toEqual([
      ['Alpha 3s Active', '2026-01-01', '78'],
      ['Alpha 3s Active', '2026-01-02', '84'],
      ['Beta 2s Active', '2026-01-03', '70'],
      ['Epsilon 2s Active', '2026-01-04', '65'],
      ['Epsilon 2s Active', '2026-01-04', '72'],
    ])
    expect(chartRows(visibleHealthFigure()).some((row) => row[2] === '0')).toBe(false)
    expect(visibleHealthFigure().find('.chart-trendline').exists()).toBe(true)
    expect(visibleHealthFigure().html()).not.toMatch(/NaN|Infinity/)

    await wrapper.get('#battery-health-cell-count').setValue('2')
    expect(tabs(wrapper).find((tab) => tab.attributes('aria-selected') === 'true')!.text())
      .toBe(BATTERY_HEALTH_CHART_TITLES.healthScoreOverTime)
    expect(chartRows(visibleHealthFigure())).toEqual([
      ['Beta 2s Active', '2026-01-03', '70'],
      ['Epsilon 2s Active', '2026-01-04', '65'],
      ['Epsilon 2s Active', '2026-01-04', '72'],
    ])
    expect(visibleHealthFigure().find('.chart-trendline').exists()).toBe(false)
    expect(mocks.health).toHaveBeenCalledTimes(1)

    await wrapper.get('#battery-health-cell-count').setValue('ALL')
    await wrapper.get('#battery-health-name').setValue('Epsilon')
    expect(chartRows(visibleHealthFigure())).toEqual([
      ['Epsilon 2s Active', '2026-01-04', '65'],
      ['Epsilon 2s Active', '2026-01-04', '72'],
    ])
    expect(mocks.health).toHaveBeenCalledTimes(1)
  })

  it('draws known scatter and trendline geometry and omits trendlines without two distinct x values', async () => {
    const wrapper = await loadedView()
    await activateTab(wrapper, BATTERY_HEALTH_CHART_TITLES.preChargeVoltageByChargeLevel)
    const preCharge = selectedFigure(wrapper)
    const alphaPoints = preCharge.findAll('.chart-point[data-series="Alpha 3s Active"]')
    expect(alphaPoints).toHaveLength(2)
    const firstCenter = pointCenter(alphaPoints[0])
    const secondCenter = pointCenter(alphaPoints[1])
    expect(firstCenter.x).toBeCloseTo(524, 9)
    expect(firstCenter.y).toBeCloseTo(24, 9)
    expect(secondCenter.x).toBeCloseTo(64, 9)
    expect(secondCenter.y).toBeCloseTo(242, 9)
    const alphaTrend = preCharge.get('.chart-trendline[data-series="Alpha 3s Active"]')
    expect(Number(alphaTrend.attributes('x1'))).toBeCloseTo(64, 9)
    expect(Number(alphaTrend.attributes('y1'))).toBeCloseTo(242, 9)
    expect(Number(alphaTrend.attributes('x2'))).toBeCloseTo(524, 9)
    expect(Number(alphaTrend.attributes('y2'))).toBeCloseTo(24, 9)

    await activateTab(wrapper, BATTERY_HEALTH_CHART_TITLES.overallPreChargeVoltageTrend)
    const overall = selectedFigure(wrapper)
    expect(overall.findAll('.chart-trendline')).toHaveLength(0)
    expect(overall.findAll('.chart-overall-trendline')).toHaveLength(1)
    expect(overall.get('.chart-overall-trendline').attributes('data-series')).toBe('Overall trend')

    await activateTab(wrapper, BATTERY_HEALTH_CHART_TITLES.cellVoltageDifferenceOverTime)
    const voltageDifference = selectedFigure(wrapper)
    expect(voltageDifference.findAll('.chart-trendline[data-series="Alpha 3s Active"]')).toHaveLength(1)
    expect(voltageDifference.findAll('.chart-point[data-series="Epsilon 2s Active"]')).toHaveLength(2)
    expect(voltageDifference.findAll('.chart-trendline[data-series="Epsilon 2s Active"]')).toHaveLength(0)

    await activateTab(wrapper, BATTERY_HEALTH_CHART_TITLES.normalizedResistanceDistribution)
    const distribution = selectedFigure(wrapper)
    const boxes = distribution.findAll('.chart-box')
    expect(boxes).toHaveLength(2)
    expect(boxes.every((box) => Number.isFinite(Number(box.attributes('y')))
      && Number.isFinite(Number(box.attributes('height'))))).toBe(true)
    expect(distribution.findAll('.chart-whisker').length).toBe(2)
    expect(distribution.findAll('.chart-box-median').length).toBe(2)

    await activateTab(wrapper, BATTERY_HEALTH_CHART_TITLES.preChargeVoltageByChargeLevel)
    const preChargeAgain = selectedFigure(wrapper)
    const markers = preChargeAgain.findAll('.chart-point')
    const markerShapes = new Set(markers.map((marker) => marker.attributes('data-marker')))
    expect(markerShapes.size).toBeGreaterThan(1)
    const legendItems = preChargeAgain.findAll('.chart-legend-item')
    expect(new Set(legendItems.map((item) => item.get('.legend-marker').text())).size).toBeGreaterThan(1)
    expect(preChargeAgain.get('.chart-legend').text()).toContain('Alpha 3s Active')
    expect(preChargeAgain.get('.chart-legend').text()).toContain('Beta 2s Active')
  })

  it('shows missing-resistance empty states only on resistance charts', async () => {
    const wrapper = await loadedView()
    await wrapper.get('#battery-health-name').setValue('Epsilon')
    for (const title of [
      BATTERY_HEALTH_CHART_TITLES.normalizedResistanceOverTime,
      BATTERY_HEALTH_CHART_TITLES.normalizedResistanceDistribution,
      BATTERY_HEALTH_CHART_TITLES.resistanceImbalanceOverTime,
    ]) {
      await activateTab(wrapper, title)
      const figure = selectedFigure(wrapper)
      expect(figure.get('.chart-empty').text()).toContain('No values are available')
      expect(figure.findAll('.chart-point')).toHaveLength(0)
      expect(figure.findAll('.chart-box')).toHaveLength(0)
      expect(figure.findAll('.chart-trendline')).toHaveLength(0)
    }
    for (const title of [
      BATTERY_HEALTH_CHART_TITLES.preChargeVoltageByChargeLevel,
      BATTERY_HEALTH_CHART_TITLES.cellVoltageDifferenceOverTime,
      BATTERY_HEALTH_CHART_TITLES.cellVoltageDifferenceDistribution,
    ]) {
      await activateTab(wrapper, title)
      expect(selectedFigure(wrapper).find('.chart-empty').exists()).toBe(false)
    }
  })

  it('draws exact box plot geometry for known values', () => {
    const wrapper = track(mount(BatteryHealthChart, {
      props: {
        title: 'Known box chart',
        description: 'Known box geometry sample.',
        kind: 'box',
        xLabel: 'Battery',
        yLabel: 'Value',
        boxes: [{ name: 'Box A', stats: { min: 0, q1: 2.5, median: 5, q3: 7.5, max: 10, count: 5 } }],
      },
    }))
    const box = wrapper.get('.chart-box')
    expect(Number(box.attributes('x'))).toBeCloseTo(316, 9)
    expect(Number(box.attributes('width'))).toBeCloseTo(48, 9)
    expect(Number(box.attributes('y'))).toBeCloseTo(78.5, 9)
    expect(Number(box.attributes('height'))).toBeCloseTo(109, 9)
    const median = wrapper.get('.chart-box-median')
    expect(Number(median.attributes('y1'))).toBeCloseTo(133, 9)
    expect(Number(median.attributes('y2'))).toBeCloseTo(133, 9)
    const whiskers = wrapper.findAll('.chart-whisker')
    expect(whiskers).toHaveLength(1)
    expect(Number(whiskers[0].attributes('y1'))).toBeCloseTo(242, 9)
    expect(Number(whiskers[0].attributes('y2'))).toBeCloseTo(24, 9)
    const caps = wrapper.findAll('.chart-whisker-cap')
    expect(caps.map((cap) => Number(cap.attributes('y1'))).sort((a, b) => a - b))
      .toEqual([24, 242])
    expect(wrapper.html()).not.toMatch(/NaN|Infinity/)
  })

  it('formats integer health score ticks and table values without decimals', () => {
    const wrapper = track(mount(BatteryHealthChart, {
      props: {
        title: 'Health score over time',
        description: 'Integer health score chart sample.',
        xLabel: 'Charge date (UTC)',
        yLabel: 'Health score',
        xTime: true,
        yInteger: true,
        series: [{
          name: 'Score battery',
          points: [
            { x: Date.UTC(2026, 0, 2), y: 67, label: '2026-01-02' },
            { x: Date.UTC(2026, 0, 3), y: 87, label: '2026-01-03' },
          ],
          trendline: null,
        }],
      },
    }))
    expect(wrapper.findAll('.chart-tick-label').map((tick) => tick.text()).slice(0, 3))
      .toEqual(['67', '77', '87'])
    expect(wrapper.findAll('tbody th, tbody td').map((cell) => cell.text()))
      .toEqual(['Score battery', '2026-01-02', '67', 'Score battery', '2026-01-03', '87'])
  })

  it('renders a single-value box with equal box and whisker positions', () => {
    const wrapper = track(mount(BatteryHealthChart, {
      props: {
        title: 'Single value box',
        description: 'Single value box geometry sample.',
        kind: 'box',
        boxes: [{ name: 'Single', stats: { min: 5, q1: 5, median: 5, q3: 5, max: 5, count: 1 } }],
      },
    }))
    const box = wrapper.get('.chart-box')
    const y = Number(box.attributes('y'))
    expect(y).toBeCloseTo(133, 9)
    expect(Number(box.attributes('height'))).toBe(0)
    expect(wrapper.findAll('.chart-whisker').every((line) =>
      Number(line.attributes('y1')) === y && Number(line.attributes('y2')) === y)).toBe(true)
    expect(Number(wrapper.get('.chart-box-median').attributes('y1'))).toBeCloseTo(y, 9)
    expect(wrapper.html()).not.toMatch(/NaN|Infinity/)
  })
})


describe('battery health tabs', () => {
  async function loadedAttachedView() {
    mocks.health.mockResolvedValueOnce({ batteries: dataset() })
    const wrapper = mountAttachedView()
    await flushPromises()
    return wrapper
  }

  it('renders one accessible tab list with eight ordered tabs and exposes only the selected chart panel', async () => {
    const wrapper = await loadedAttachedView()
    const tablists = wrapper.findAll('[role="tablist"]')
    expect(tablists).toHaveLength(1)
    expect(tablists[0].attributes('aria-label')).toBe('All selected batteries charts')
    const tabItems = tablists[0].findAll('[role="tab"]')
    expect(tabItems).toHaveLength(8)
    expect(tabItems.map((tab) => tab.text())).toEqual([...ALL_BATTERY_TITLES])
    const panelItems = panels(wrapper)
    expect(panelItems).toHaveLength(8)
    tabItems.forEach((tab, index) => {
      expect(tab.attributes('role')).toBe('tab')
      expect(tab.attributes('aria-selected')).toBe(index === 0 ? 'true' : 'false')
      expect(tab.attributes('tabindex')).toBe(index === 0 ? '0' : '-1')
      const panelId = tab.attributes('aria-controls')
      expect(panelId).toBeTruthy()
      const panel = wrapper.find(`#${panelId}`)
      expect(panel.exists()).toBe(true)
      expect(panel.attributes('role')).toBe('tabpanel')
      expect(panel.attributes('aria-labelledby')).toBe(tab.attributes('id'))
      expect(panel.attributes('hidden')).toBe(index === 0 ? undefined : '')
      expect((panel.element as HTMLElement).hidden).toBe(index !== 0)
      expect((panel.element as HTMLElement).style.display).toBe(index === 0 ? '' : 'none')
      expect(panel.attributes('tabindex')).toBe(index === 0 ? '0' : '-1')
      expect(panel.findAll('figure.battery-chart')).toHaveLength(1)
    })
    expect(activePanel(wrapper).find('figure.battery-chart').attributes('data-chart-title'))
      .toBe(ALL_BATTERY_TITLES[0])
    expect(selectedFigure(wrapper).find('.chart-legend').text()).toContain('Alpha 3s Active')
    expect(selectedFigure(wrapper).findAll('tbody tr').length).toBeGreaterThan(0)
  })

  it('selects tabs by pointer and keyboard with roving focus and wrapping', async () => {
    const wrapper = await loadedAttachedView()
    const assertSelected = (index: number) => {
      const tabItems = tabs(wrapper)
      tabItems.forEach((tab, tabIndex) => {
        expect(tab.attributes('aria-selected')).toBe(tabIndex === index ? 'true' : 'false')
        expect(tab.attributes('tabindex')).toBe(tabIndex === index ? '0' : '-1')
      })
      panels(wrapper).forEach((panel, panelIndex) => {
        expect((panel.element as HTMLElement).hidden).toBe(panelIndex !== index)
        expect((panel.element as HTMLElement).style.display).toBe(panelIndex === index ? '' : 'none')
      })
      expect(selectedFigure(wrapper).attributes('data-chart-title')).toBe(ALL_BATTERY_TITLES[index])
      expect(document.activeElement).toBe(tabItems[index].element)
    }

    await tabs(wrapper)[3].trigger('click')
    await flushPromises()
    assertSelected(3)

    const press = async (key: string) => {
      const active = document.activeElement as HTMLElement
      expect(active.getAttribute('role')).toBe('tab')
      await active.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }))
      await flushPromises()
    }

    await tabs(wrapper)[3].trigger('click')
    await flushPromises()
    await press('ArrowRight')
    assertSelected(4)
    await press('End')
    assertSelected(7)
    await press('ArrowRight')
    assertSelected(0)
    await press('ArrowLeft')
    assertSelected(7)
    await press('Home')
    assertSelected(0)
    await press('ArrowRight')
    assertSelected(1)
    await press('ArrowLeft')
    assertSelected(0)
    expect(panels(wrapper)[0].attributes('tabindex')).toBe('0')
    expect(panels(wrapper).filter((panel) => panel.attributes('tabindex') === '-1')).toHaveLength(7)
  })

  it('keeps the selected tab across filters, reset, invalid, and no-match states', async () => {
    const wrapper = await loadedAttachedView()
    const selectedTitle = BATTERY_HEALTH_CHART_TITLES.cellVoltageDifferenceOverTime
    const assertSelected = () => {
      expect(tabs(wrapper).find((tab) => tab.attributes('aria-selected') === 'true')!.text())
        .toBe(selectedTitle)
      expect(selectedFigure(wrapper).attributes('data-chart-title')).toBe(selectedTitle)
    }
    await activateTab(wrapper, selectedTitle)
    assertSelected()

    await wrapper.get('#battery-health-cell-count').setValue('3')
    assertSelected()
    expect(selectedFigure(wrapper).get('table').text()).toContain('Alpha 3s Active')
    expect(selectedFigure(wrapper).get('table').text()).not.toContain('Beta 2s Active')
    expect(selectedFigure(wrapper).get('table').text()).not.toContain('Epsilon 2s Active')

    await wrapper.findAll('button').find((button) => button.text() === 'Reset filters')!.trigger('click')
    assertSelected()
    expect(selectedFigure(wrapper).get('table').text()).toContain('Beta 2s Active')
    expect(selectedFigure(wrapper).get('table').text()).toContain('Epsilon 2s Active')

    await wrapper.get('#battery-health-min-capacity').setValue('abc')
    expect(wrapper.get('#battery-health-min-capacity-error').text())
      .toContain('positive finite number')
    expect(wrapper.findAll('[role="tablist"]')).toHaveLength(0)
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(0)
    await wrapper.get('#battery-health-min-capacity').setValue('')
    assertSelected()

    await wrapper.get('#battery-health-name').setValue('No such battery')
    expect(wrapper.text()).toContain('No batteries match the current filters')
    expect(wrapper.findAll('[role="tablist"]')).toHaveLength(0)
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(0)
    const noMatchReset = wrapper.findAll('.inline-state button')
      .find((button) => button.text() === 'Reset filters')!
    await noMatchReset.trigger('click')
    expect(wrapper.text()).toContain('Showing 8 of 9 batteries')
    assertSelected()
    expect(mocks.health).toHaveBeenCalledTimes(1)
  })
})

describe('battery health series identity', () => {
  async function loadedViewWithIdentity() {
    mocks.health.mockResolvedValueOnce({ batteries: dataset() })
    const wrapper = mountView()
    await flushPromises()
    return wrapper
  }

  it('maps deterministic battery identities from battery IDs and cycles the palette', () => {
    expect(BATTERY_HEALTH_SERIES_COLORS).toEqual([
      '#1d4ed8',
      '#b91c1c',
      '#15803d',
      '#7e22ce',
      '#a16207',
      '#0e7490',
      '#be185d',
      '#4d7c0f',
    ])
    expect(new Set(BATTERY_HEALTH_SERIES_COLORS).size)
      .toBe(BATTERY_HEALTH_SERIES_COLORS.length)
    expect(BATTERY_HEALTH_DARK_SERIES_COLORS.length).toBeGreaterThanOrEqual(8)
    expect(new Set(BATTERY_HEALTH_DARK_SERIES_COLORS).size)
      .toBe(BATTERY_HEALTH_DARK_SERIES_COLORS.length)
    const alpha = batteryHealthVisualIdentity(901)
    expect(batteryHealthVisualIdentity(901)).toEqual(alpha)
    expect(alpha.color).toBe('var(--battery-health-series-6)')
    expect(resolveSeriesColor(alpha.color, 'light'))
      .toBe(BATTERY_HEALTH_SERIES_COLORS[901 % BATTERY_HEALTH_SERIES_COLORS.length])
    expect(resolveSeriesColor(alpha.color, 'dark'))
      .toBe(BATTERY_HEALTH_DARK_SERIES_COLORS[901 % BATTERY_HEALTH_DARK_SERIES_COLORS.length])
    expect(alpha.shape).toBe(BATTERY_HEALTH_MARKER_SHAPES[901 % BATTERY_HEALTH_MARKER_SHAPES.length])
    expect(alpha.dash).toBe(BATTERY_HEALTH_DASH_PATTERNS[901 % BATTERY_HEALTH_DASH_PATTERNS.length])
    expect(alpha.boxPatternIndex).toBe(901 % BATTERY_HEALTH_BOX_PATTERN_COUNT)
    const beta = batteryHealthVisualIdentity(902)
    expect(beta).not.toEqual(alpha)
    expect(alpha.color).not.toBe(beta.color)
    expect(alpha.shape).not.toBe(beta.shape)
    expect(alpha.dash).not.toBe(beta.dash)
    expect(alpha.boxPatternIndex).not.toBe(beta.boxPatternIndex)
    const cycleLength = BATTERY_HEALTH_SERIES_COLORS.length
    expect(batteryHealthVisualIdentity(0).color).toBe('var(--battery-health-series-1)')
    expect(batteryHealthVisualIdentity(Number.NaN).color)
      .toBe(batteryHealthVisualIdentity(0).color)
    expect(batteryHealthVisualIdentity(1).color)
      .toBe(batteryHealthVisualIdentity(1 + cycleLength).color)
  })

  it('keeps one battery identity across tabs, legends, skips, and filters while keeping non-color clues', async () => {
    const wrapper = await loadedViewWithIdentity()
    const alpha = batteryHealthVisualIdentity(901)
    const beta = batteryHealthVisualIdentity(902)
    const epsilon = batteryHealthVisualIdentity(905)
    const alphaName = 'Alpha 3s Active'
    const betaName = 'Beta 2s Active'
    const epsilonName = 'Epsilon 2s Active'
    const boxTitles = new Set<string>([
      BATTERY_HEALTH_CHART_TITLES.normalizedResistanceDistribution,
      BATTERY_HEALTH_CHART_TITLES.cellVoltageDifferenceDistribution,
    ])
    const resistanceTitles = new Set<string>([
      BATTERY_HEALTH_CHART_TITLES.normalizedResistanceOverTime,
      BATTERY_HEALTH_CHART_TITLES.normalizedResistanceDistribution,
      BATTERY_HEALTH_CHART_TITLES.resistanceImbalanceOverTime,
    ])

    for (const title of ALL_BATTERY_TITLES) {
      await activateTab(wrapper, title)
      const figure = selectedFigure(wrapper)
      const alphaLegend = figure.findAll('.chart-legend-item')
        .find((item) => item.text().includes(alphaName))!
      const alphaMarker = alphaLegend.get('.legend-marker')
      expect((alphaMarker.element as HTMLElement).style.color).toBe(alpha.color)
      expect(resolveSeriesColor(alpha.color, 'light')).toBe(BATTERY_HEALTH_SERIES_COLORS[alpha.colorIndex])
      expect(resolveSeriesColor(alpha.color, 'dark')).toBe(BATTERY_HEALTH_DARK_SERIES_COLORS[alpha.colorIndex])
      expect(resolveSeriesColor(alpha.color, 'dark')).not.toBe(resolveSeriesColor(alpha.color, 'light'))
      if (boxTitles.has(title)) {
        expect(alphaMarker.text()).toBe(BOX_GLYPHS[alpha.boxPatternIndex])
        const alphaBox = figure.findAll('.chart-box')
          .find((box) => box.attributes('data-series') === alphaName)!
        expect(alphaBox).toBeDefined()
        expect((alphaBox.element as SVGElement).style.stroke).toBe(alpha.color)
        expect(alphaBox.attributes('data-pattern')).toBe(String(alpha.boxPatternIndex))
        const patternId = /url\(#(.+)\)/.exec(alphaBox.attributes('fill') ?? '')![1]
        const pattern = figure.find(`#${patternId}`)
        expect((pattern.find('.box-pattern-line').element as SVGElement).style.stroke).toBe(alpha.color)
        expect((pattern.find('rect').element as SVGElement).style.fill).toBe(alpha.color)
        const betaBox = figure.findAll('.chart-box')
          .find((box) => box.attributes('data-series') === betaName)!
        expect(betaBox).toBeDefined()
        expect((betaBox.element as SVGElement).style.stroke).toBe(beta.color)
        expect(betaBox.attributes('data-pattern')).toBe(String(beta.boxPatternIndex))
        expect(alphaBox.attributes('data-pattern')).not.toBe(betaBox.attributes('data-pattern'))
      } else {
        expect(alphaMarker.text()).toBe(MARKER_GLYPHS[alpha.shape])
        const alphaPoints = figure.findAll(`.chart-point[data-series="${alphaName}"]`)
        expect(alphaPoints.length).toBeGreaterThan(0)
        for (const point of alphaPoints) {
          expect(point.attributes('data-marker')).toBe(alpha.shape)
          expect((point.element as SVGElement).style.stroke).toBe(alpha.color)
          if (alpha.shape === 'cross') {
            expect((point.element as SVGElement).style.fill).toBe('none')
          } else {
            expect((point.element as SVGElement).style.fill).toBe(alpha.color)
          }
        }
        const alphaTrendline = figure.findAll('.chart-trendline')
          .find((line) => line.attributes('data-series') === alphaName)
        if (alphaTrendline) {
          expect((alphaTrendline.element as SVGElement).style.stroke).toBe(alpha.color)
          expect(alphaTrendline.attributes('stroke-dasharray')).toBe(alpha.dash || undefined)
        }
        const betaLegend = figure.findAll('.chart-legend-item')
          .find((item) => item.text().includes(betaName))
        if (betaLegend) {
          expect((betaLegend.get('.legend-marker').element as HTMLElement).style.color).toBe(beta.color)
          const betaPoints = figure.findAll(`.chart-point[data-series="${betaName}"]`)
          if (betaPoints.length > 0) {
            expect(betaPoints[0].attributes('data-marker')).toBe(beta.shape)
            expect(betaPoints[0].attributes('data-marker')).not.toBe(alpha.shape)
          }
        }
      }
      if (resistanceTitles.has(title)) {
        expect(figure.get('.chart-legend').text()).not.toContain(epsilonName)
      } else if (title !== BATTERY_HEALTH_CHART_TITLES.overallPreChargeVoltageTrend) {
        const epsilonLegend = figure.findAll('.chart-legend-item')
          .find((item) => item.text().includes(epsilonName))
        expect(epsilonLegend).toBeDefined()
        expect((epsilonLegend!.get('.legend-marker').element as HTMLElement).style.color).toBe(epsilon.color)
      }
      expect(figure.get('table').text()).toContain(alphaName)
      expect(figure.html()).not.toMatch(/NaN|Infinity/)
    }

    await activateTab(wrapper, BATTERY_HEALTH_CHART_TITLES.overallPreChargeVoltageTrend)
    const overall = selectedFigure(wrapper)
    expect(overall.findAll('.chart-trendline')).toHaveLength(0)
    const overallLine = overall.get('.chart-overall-trendline')
    expect(overallLine.attributes('data-series')).toBe('Overall trend')
    expect(overallLine.attributes('stroke-dasharray')).toBe('8 4')
    expect((overallLine.element as SVGElement).style.stroke).not.toMatch(/rgb\(/)
    expect((overallLine.element as SVGElement).style.stroke).not.toBe(alpha.color)
    expect(overall.get('.chart-legend').text()).toContain(alphaName)

    await activateTab(wrapper, BATTERY_HEALTH_CHART_TITLES.preChargeVoltageByChargeLevel)
    const preCharge = selectedFigure(wrapper)
    const preChargeLegendItems = preCharge.findAll('.chart-legend-item')
    expect(preChargeLegendItems.map((item) => item.get('.legend-marker').text()).filter(
      (glyph, index, all) => all.indexOf(glyph) === index,
    ).length).toBeGreaterThan(1)
    const preChargeShapes = new Set(preCharge.findAll('.chart-point')
      .map((point) => `${point.attributes('data-series')}:${point.attributes('data-marker')}`))
    expect([...preChargeShapes].some((entry) => entry.startsWith(`${alphaName}:${alpha.shape}`))).toBe(true)
    expect([...preChargeShapes].some((entry) => entry.startsWith(`${betaName}:${beta.shape}`))).toBe(true)
    expect(preCharge.get('table').text()).toContain(alphaName)
    expect(preCharge.get('table').text()).toContain(betaName)

    const snapshotIdentity = async () => {
      await activateTab(wrapper, BATTERY_HEALTH_CHART_TITLES.preChargeVoltageByChargeLevel)
      const preChargeFigure = selectedFigure(wrapper)
      const legendMarker = preChargeFigure.findAll('.chart-legend-item')
        .find((item) => item.text().includes(alphaName))!
        .get('.legend-marker')
      const point = preChargeFigure.findAll(`.chart-point[data-series="${alphaName}"]`)[0]
      await activateTab(wrapper, BATTERY_HEALTH_CHART_TITLES.normalizedResistanceDistribution)
      const boxFigure = selectedFigure(wrapper)
      const box = boxFigure.findAll('.chart-box')
        .find((item) => item.attributes('data-series') === alphaName)!
      const boxLegendMarker = boxFigure.findAll('.chart-legend-item')
        .find((item) => item.text().includes(alphaName))!
        .get('.legend-marker')
      return {
        legendGlyph: legendMarker.text(),
        legendColor: (legendMarker.element as HTMLElement).style.color,
        pointShape: point.attributes('data-marker'),
        pointColor: (point.element as SVGElement).style.fill,
        boxPattern: box.attributes('data-pattern'),
        boxStroke: (box.element as SVGElement).style.stroke,
        boxGlyph: boxLegendMarker.text(),
        boxLegendColor: (boxLegendMarker.element as HTMLElement).style.color,
      }
    }

    const initial = await snapshotIdentity()
    expect(initial.pointShape).toBe(alpha.shape)
    expect(initial.pointColor).toBe(alpha.color)
    expect(initial.boxPattern).toBe(String(alpha.boxPatternIndex))
    expect(initial.boxStroke).toBe(alpha.color)

    await wrapper.get('#battery-health-cell-count').setValue('3')
    expect(await snapshotIdentity()).toEqual(initial)
    await wrapper.get('#battery-health-cell-count').setValue('ALL')
    await wrapper.get('#battery-health-name').setValue('Alpha')
    expect(await snapshotIdentity()).toEqual(initial)
    expect(wrapper.findAll('[role="tab"]').map((tab) => tab.text())).toEqual([...ALL_BATTERY_TITLES])
    expect(mocks.health).toHaveBeenCalledTimes(1)
  })
})
