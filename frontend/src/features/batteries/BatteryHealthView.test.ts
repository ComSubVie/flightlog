import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../api/client'
import type { BatteryHealthBatteryResponse, BatteryHealthResponse } from '../../api/types'
import { BATTERY_HEALTH_CHART_TITLES } from './batteryHealth'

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
  it('shows a loading state and selector before data is ready, then renders data', async () => {
    const pending = deferred<BatteryHealthResponse>()
    mocks.health.mockReturnValueOnce(pending.promise)
    const wrapper = mountView()
    expect(mocks.health).toHaveBeenCalledTimes(1)
    expect(wrapper.get('[role="status"]').text()).toContain('Loading battery health charts')
    const selector = wrapper.get('#battery-health-battery')
    expect(selector.attributes('disabled')).toBeDefined()
    expect(selector.findAll('option')).toHaveLength(1)
    expect(selector.text()).toContain('Loading batteries')

    pending.resolve({ batteries: dataset() })
    await flushPromises()
    expect(wrapper.text()).not.toContain('Loading battery health charts')
    expect(wrapper.get('#battery-health-battery').attributes('disabled')).toBeUndefined()
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(11)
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
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(11)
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
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(11)
  })

  it('shows the no-matching state with reset action and disables the selector', async () => {
    const wrapper = await loadedView()
    await wrapper.get('#battery-health-name').setValue('No such battery')
    expect(wrapper.text()).toContain('Showing 0 of 9 batteries')
    expect(wrapper.text()).toContain('No batteries match the current filters')
    expect(wrapper.get('#battery-health-battery').attributes('disabled')).toBeDefined()
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(0)
    await wrapper.findAll('button').filter((button) => button.text() === 'Reset filters')[1].trigger('click')
    expect(wrapper.text()).toContain('Showing 8 of 9 batteries')
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(11)
  })

  it('renders selector context labels without internal ids, disables ambiguous labels, and updates selection', async () => {
    const wrapper = await loadedView()
    const selector = wrapper.get('#battery-health-battery')
    const options = selector.findAll('option')
    expect(options).toHaveLength(8)
    expect(options.map((option) => option.attributes('value'))).toEqual([
      '901', '902', '904', '905', '906', '907', '908', '909',
    ])
    for (const option of options) {
      const label = option.text()
      expect(label).toMatch(/ · \d+s · \d+ mAh · (Active|Retired) · /)
      expect(label).not.toMatch(/\b(901|902|904|905|906|907|908|909)\b/)
    }
    expect(options[0].text()).toBe('Alpha 3s Active · 3s · 2200 mAh · Active · Pilot One')
    const twins = options.filter((option) => option.text().startsWith('Twin Pack'))
    expect(twins).toHaveLength(2)
    expect(twins.every((option) => option.attributes('disabled') !== undefined)).toBe(true)
    const contexts = options.filter((option) => option.text().startsWith('Context Pack'))
    expect(contexts).toHaveLength(2)
    expect(contexts[0].text()).not.toBe(contexts[1].text())
    expect(contexts.every((option) => option.attributes('disabled') === undefined)).toBe(true)

    await selector.setValue('902')
    expect((wrapper.get('#battery-health-battery').element as HTMLSelectElement).value).toBe('902')
    await wrapper.get('#battery-health-cell-count').setValue('2')
    expect((wrapper.get('#battery-health-battery').element as HTMLSelectElement).value).toBe('902')
    await wrapper.get('#battery-health-name').setValue('Epsilon')
    expect((wrapper.get('#battery-health-battery').element as HTMLSelectElement).value).toBe('905')
    expect(chart(wrapper, BATTERY_HEALTH_CHART_TITLES.perCellResistanceOverTime).text())
      .toContain('No values are available')
  })

  it('renders every all-battery and single-battery chart with accessible names, legends, and data tables', async () => {
    const wrapper = await loadedView()
    const titles = wrapper.findAll('figure.battery-chart')
      .map((figure) => figure.attributes('data-chart-title'))
    expect(titles).toEqual([
      BATTERY_HEALTH_CHART_TITLES.preChargeVoltageByChargeLevel,
      BATTERY_HEALTH_CHART_TITLES.overallPreChargeVoltageTrend,
      BATTERY_HEALTH_CHART_TITLES.normalizedResistanceOverTime,
      BATTERY_HEALTH_CHART_TITLES.normalizedResistanceDistribution,
      BATTERY_HEALTH_CHART_TITLES.cellVoltageDifferenceOverTime,
      BATTERY_HEALTH_CHART_TITLES.cellVoltageDifferenceDistribution,
      BATTERY_HEALTH_CHART_TITLES.resistanceImbalanceOverTime,
      BATTERY_HEALTH_CHART_TITLES.healthScoreOverTime,
      BATTERY_HEALTH_CHART_TITLES.perCellResistanceOverTime,
      BATTERY_HEALTH_CHART_TITLES.perCellVoltageDeviationOverTime,
      BATTERY_HEALTH_CHART_TITLES.healthScoreOverTime,
    ])
    for (const figure of wrapper.findAll('figure.battery-chart')) {
      const title = figure.attributes('data-chart-title')!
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
    const preCharge = chart(wrapper, BATTERY_HEALTH_CHART_TITLES.preChargeVoltageByChargeLevel)
    expect(preCharge.get('table').text()).toContain('Alpha 3s Active')
    expect(preCharge.get('table').text()).toContain('75')
    expect(preCharge.get('table').text()).toContain('3.8')
    const resistanceOverTime = chart(wrapper, BATTERY_HEALTH_CHART_TITLES.normalizedResistanceOverTime)
    expect(resistanceOverTime.get('table').text()).toContain('2026-01-02')
    expect(resistanceOverTime.get('table').text()).toContain('26.4')
    expect(resistanceOverTime.get('table').text()).toContain('31.5')
    const perCell = chart(wrapper, BATTERY_HEALTH_CHART_TITLES.perCellResistanceOverTime)
    expect(perCell.get('table').text()).toContain('Cell 1')
    expect(perCell.get('table').text()).toContain('10')
    const deviation = chart(wrapper, BATTERY_HEALTH_CHART_TITLES.perCellVoltageDeviationOverTime)
    expect(deviation.get('table').text()).toContain('Cell 3')
    expect(deviation.get('table').text()).toContain('-0.1')
  })

  it('plots health scores over time, skips null scores, and updates with filters', async () => {
    const wrapper = await loadedView()
    const healthFigures = () => wrapper.findAll('figure.battery-chart')
      .filter((figure) => figure.attributes('data-chart-title') === BATTERY_HEALTH_CHART_TITLES.healthScoreOverTime)
    expect(healthFigures()).toHaveLength(2)
    const chartRows = (figure: ReturnType<typeof healthFigures>[number]) => figure.findAll('tbody tr')
      .map((row) => row.findAll('th, td').map((cell) => cell.text()))
    expect(chartRows(healthFigures()[0])).toEqual([
      ['Alpha 3s Active', '2026-01-01', '78'],
      ['Alpha 3s Active', '2026-01-02', '84'],
      ['Beta 2s Active', '2026-01-03', '70'],
      ['Epsilon 2s Active', '2026-01-04', '65'],
      ['Epsilon 2s Active', '2026-01-04', '72'],
    ])
    expect(chartRows(healthFigures()[0]).some((row) => row[2] === '0')).toBe(false)
    expect(healthFigures()[0].find('.chart-trendline').exists()).toBe(true)
    expect(chartRows(healthFigures()[1])).toEqual([
      ['Alpha 3s Active', '2026-01-01', '78'],
      ['Alpha 3s Active', '2026-01-02', '84'],
    ])
    expect(healthFigures()[1].find('.chart-trendline').exists()).toBe(true)
    expect(healthFigures().every((figure) => !figure.html().match(/NaN|Infinity/))).toBe(true)

    await wrapper.get('#battery-health-cell-count').setValue('2')
    expect(chartRows(healthFigures()[0])).toEqual([
      ['Beta 2s Active', '2026-01-03', '70'],
      ['Epsilon 2s Active', '2026-01-04', '65'],
      ['Epsilon 2s Active', '2026-01-04', '72'],
    ])
    expect(chartRows(healthFigures()[1])).toEqual([
      ['Beta 2s Active', '2026-01-03', '70'],
    ])
    expect(healthFigures()[1].find('.chart-trendline').exists()).toBe(false)

    await wrapper.get('#battery-health-cell-count').setValue('ALL')
    await wrapper.get('#battery-health-name').setValue('Epsilon')
    expect(chartRows(healthFigures()[0])).toEqual([
      ['Epsilon 2s Active', '2026-01-04', '65'],
      ['Epsilon 2s Active', '2026-01-04', '72'],
    ])
    expect(chartRows(healthFigures()[1])).toEqual([
      ['Epsilon 2s Active', '2026-01-04', '65'],
      ['Epsilon 2s Active', '2026-01-04', '72'],
    ])
  })

  it('draws known scatter and trendline geometry and omits trendlines without two distinct x values', async () => {
    const wrapper = await loadedView()
    const preCharge = chart(wrapper, BATTERY_HEALTH_CHART_TITLES.preChargeVoltageByChargeLevel)
    const alphaCircles = preCharge.findAll('circle[data-series="Alpha 3s Active"]')
    expect(alphaCircles).toHaveLength(2)
    expect(Number(alphaCircles[0].attributes('cx'))).toBeCloseTo(524, 9)
    expect(Number(alphaCircles[0].attributes('cy'))).toBeCloseTo(24, 9)
    expect(Number(alphaCircles[1].attributes('cx'))).toBeCloseTo(64, 9)
    expect(Number(alphaCircles[1].attributes('cy'))).toBeCloseTo(242, 9)
    const alphaTrend = preCharge.get('.chart-trendline[data-series="Alpha 3s Active"]')
    expect(Number(alphaTrend.attributes('x1'))).toBeCloseTo(64, 9)
    expect(Number(alphaTrend.attributes('y1'))).toBeCloseTo(242, 9)
    expect(Number(alphaTrend.attributes('x2'))).toBeCloseTo(524, 9)
    expect(Number(alphaTrend.attributes('y2'))).toBeCloseTo(24, 9)

    const overall = chart(wrapper, BATTERY_HEALTH_CHART_TITLES.overallPreChargeVoltageTrend)
    expect(overall.findAll('.chart-trendline')).toHaveLength(0)
    expect(overall.findAll('.chart-overall-trendline')).toHaveLength(1)
    expect(overall.get('.chart-overall-trendline').attributes('data-series')).toBe('Overall trend')

    const voltageDifference = chart(wrapper, BATTERY_HEALTH_CHART_TITLES.cellVoltageDifferenceOverTime)
    expect(voltageDifference.findAll('.chart-trendline[data-series="Alpha 3s Active"]')).toHaveLength(1)
    expect(voltageDifference.findAll('.chart-point[data-series="Epsilon 2s Active"]')).toHaveLength(2)
    expect(voltageDifference.findAll('.chart-trendline[data-series="Epsilon 2s Active"]')).toHaveLength(0)

    const distribution = chart(wrapper, BATTERY_HEALTH_CHART_TITLES.normalizedResistanceDistribution)
    const boxes = distribution.findAll('.chart-box')
    expect(boxes).toHaveLength(2)
    expect(boxes.every((box) => Number.isFinite(Number(box.attributes('y')))
      && Number.isFinite(Number(box.attributes('height'))))).toBe(true)
    expect(distribution.findAll('.chart-whisker').length).toBe(2)
    expect(distribution.findAll('.chart-box-median').length).toBe(2)

    const markers = preCharge.findAll('.chart-point')
    const markerShapes = new Set(markers.map((marker) => marker.attributes('data-marker')))
    expect(markerShapes.size).toBeGreaterThan(1)
    const legendItems = preCharge.findAll('.chart-legend-item')
    expect(new Set(legendItems.map((item) => item.get('.legend-marker').text())).size).toBeGreaterThan(1)
    expect(preCharge.get('.chart-legend').text()).toContain('Alpha 3s Active')
    expect(preCharge.get('.chart-legend').text()).toContain('Beta 2s Active')
  })

  it('shows missing-resistance empty states only on resistance charts', async () => {
    const wrapper = await loadedView()
    await wrapper.get('#battery-health-name').setValue('Epsilon')
    for (const title of [
      BATTERY_HEALTH_CHART_TITLES.normalizedResistanceOverTime,
      BATTERY_HEALTH_CHART_TITLES.normalizedResistanceDistribution,
      BATTERY_HEALTH_CHART_TITLES.resistanceImbalanceOverTime,
      BATTERY_HEALTH_CHART_TITLES.perCellResistanceOverTime,
    ]) {
      const figure = chart(wrapper, title)
      expect(figure.get('.chart-empty').text()).toContain('No values are available')
      expect(figure.findAll('.chart-point')).toHaveLength(0)
      expect(figure.findAll('.chart-box')).toHaveLength(0)
      expect(figure.findAll('.chart-trendline')).toHaveLength(0)
    }
    for (const title of [
      BATTERY_HEALTH_CHART_TITLES.preChargeVoltageByChargeLevel,
      BATTERY_HEALTH_CHART_TITLES.cellVoltageDifferenceOverTime,
      BATTERY_HEALTH_CHART_TITLES.cellVoltageDifferenceDistribution,
      BATTERY_HEALTH_CHART_TITLES.perCellVoltageDeviationOverTime,
    ]) {
      expect(chart(wrapper, title).find('.chart-empty').exists()).toBe(false)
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
