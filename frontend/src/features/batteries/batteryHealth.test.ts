import { describe, expect, it } from 'vitest'
import type { BatteryHealthBatteryResponse, ChargeResponse } from '../../api/types'
import {
  BATTERY_HEALTH_BOX_PATTERN_COUNT,
  BATTERY_HEALTH_DARK_SERIES_COLORS,
  BATTERY_HEALTH_DASH_PATTERNS,
  BATTERY_HEALTH_MARKER_SHAPES,
  BATTERY_HEALTH_SERIES_COLORS,
  batteryHealthBoxSeries,
  batteryHealthCellCountOptions,
  batteryHealthChargeMetrics,
  batteryHealthScoreSeries,
  batteryHealthScoreText,
  batteryHealthSeries,
  batteryHealthSeriesColorVariable,
  batteryHealthSeriesColors,
  batteryHealthStatusClass,
  batteryHealthStatusText,
  batteryHealthTrendKey,
  batteryHealthTrendLabel,
  batteryHealthVisualIdentity,
  boxStatistics,
  chartDomain,
  computeBatteryChargeMetrics,
  createChartScale,
  defaultBatteryHealthFilters,
  filterBatteryHealthBatteries,
  hasBatteryHealthFilterErrors,
  isBatteryHealthKnown,
  linearTrendline,
  overallLinearTrendline,
  perCellResistanceSeries,
  perCellVoltageDeviationSeries,
  scaleChartValue,
  utcDateLabel,
  validateBatteryHealthFilters,
} from './batteryHealth'

function charge(
  id: number,
  chargedAt: string,
  capacityCharged: number,
  cellVoltages: number[],
  cellResistances: number[] | null = null,
  healthScore: number | null = null,
): ChargeResponse {
  return { id, batteryId: 1, chargedAt, capacityCharged, cellVoltages, cellResistances, healthScore }
}

function battery(
  id: number,
  overrides: Partial<BatteryHealthBatteryResponse> = {},
): BatteryHealthBatteryResponse {
  return {
    id,
    name: `Battery ${id}`,
    cellCount: 3,
    capacity: 2200,
    cycles: 1,
    status: 'ACTIVE',
    pilots: [{ id: 7, name: 'Synthetic pilot' }],
    charges: [],
    ...overrides,
  }
}

describe('battery health metrics', () => {
  it('computes exact voltage, charge level, difference, deviation, and resistance metrics', () => {
    const pack = battery(11, { cellCount: 3, capacity: 2200 })
    const metrics = computeBatteryChargeMetrics(pack, charge(
      21,
      '2026-01-01T10:00:00Z',
      1650,
      [3.8, 3.7, 3.6],
      [10, 12, 14],
    ))
    expect(metrics.averagePreChargeCellVoltage).toBeCloseTo(3.7, 12)
    expect(metrics.chargeLevelPercent).toBeCloseTo(75, 12)
    expect(metrics.voltageDifference).toBeCloseTo(0.2, 12)
    expect(metrics.cellVoltageDeviation).toHaveLength(3)
    expect(metrics.cellVoltageDeviation[0]).toBeCloseTo(0.1, 12)
    expect(metrics.cellVoltageDeviation[1]).toBeCloseTo(0, 12)
    expect(metrics.cellVoltageDeviation[2]).toBeCloseTo(-0.1, 12)
    expect(metrics.normalizedResistance).toBeCloseTo(26.4, 12)
    expect(metrics.resistanceImbalancePercent).toBeCloseTo(33.33333333333333, 10)
  })

  it('uses decimal charge values and keeps UTC calendar dates', () => {
    const pack = battery(12, { capacity: 2200 })
    const metrics = computeBatteryChargeMetrics(pack, charge(
      22,
      '2026-01-01T23:30:00-02:00',
      1800.25,
      [3.85, 3.725, 3.655],
    ))
    expect(metrics.chargeLevelPercent).toBeCloseTo(1800.25 / 2200 * 100, 12)
    expect(metrics.averagePreChargeCellVoltage).toBeCloseTo((3.85 + 3.725 + 3.655) / 3, 12)
    expect(metrics.voltageDifference).toBeCloseTo(0.195, 12)
    expect(metrics.cellVoltageDeviation).toHaveLength(3)
    expect(metrics.dateLabel).toBe('2026-01-02')
    expect(utcDateLabel('2026-01-01T00:00:00Z')).toBe('2026-01-01')
  })

  it('treats missing resistances as unavailable values rather than zero', () => {
    const metrics = computeBatteryChargeMetrics(
      battery(13),
      charge(23, '2026-01-01T10:00:00Z', 1000, [3.7, 3.7, 3.7], null),
    )
    expect(metrics.normalizedResistance).toBeNull()
    expect(metrics.resistanceImbalancePercent).toBeNull()
    expect(metrics.averagePreChargeCellVoltage).toBeCloseTo(3.7, 12)
    expect(metrics.voltageDifference).toBe(0)
  })

  it('orders charges by chargedAt ascending and ties by id ascending', () => {
    const pack = battery(14, {
      cellCount: 2,
      capacity: 1000,
      charges: [
        charge(3, '2026-01-02T10:00:00Z', 600, [3.7, 3.8]),
        charge(2, '2026-01-01T10:00:00Z', 500, [3.6, 3.7]),
        charge(1, '2026-01-01T10:00:00Z', 400, [3.5, 3.6]),
      ],
    })
    expect(batteryHealthChargeMetrics(pack).map((item) => item.chargeId)).toEqual([1, 2, 3])
  })
})

describe('battery health trends and boxes', () => {
  it('computes ordinary least squares linear trendlines and omits invalid series', () => {
    expect(linearTrendline([
      { x: 0, y: 1 },
      { x: 1, y: 2 },
      { x: 2, y: 3 },
    ])).toEqual({
      slope: 1,
      intercept: 1,
      start: { x: 0, y: 1 },
      end: { x: 2, y: 3 },
    })
    const uneven = linearTrendline([
      { x: 0, y: 1 },
      { x: 1, y: 3 },
      { x: 2, y: 2 },
    ])
    expect(uneven).not.toBeNull()
    expect(uneven!.slope).toBeCloseTo(0.5, 12)
    expect(uneven!.intercept).toBeCloseTo(1.5, 12)
    expect(uneven!.start).toEqual({ x: 0, y: 1.5 })
    expect(uneven!.end).toEqual({ x: 2, y: 2.5 })
    expect(linearTrendline([{ x: 1, y: 4 }])).toBeNull()
    expect(linearTrendline([])).toBeNull()
    expect(linearTrendline([{ x: 1, y: 2 }, { x: 1, y: 5 }])).toBeNull()
    expect(linearTrendline([
      { x: 1, y: Number.NaN },
      { x: 2, y: 3 },
    ])).toBeNull()
  })

  it('computes stable trendlines for closely spaced epoch time series', () => {
    const base = Date.parse('2026-03-01T12:00:00Z')
    for (const delta of [60_000, 1_000, 1]) {
      const trendline = linearTrendline([
        { x: base, y: 10 },
        { x: base + delta, y: 12 },
      ])
      expect(trendline).not.toBeNull()
      expect(trendline!.slope).toBeCloseTo(2 / delta, 9)
      expect(trendline!.start.x).toBe(base)
      expect(trendline!.start.y).toBeCloseTo(10, 9)
      expect(trendline!.end.x).toBe(base + delta)
      expect(trendline!.end.y).toBeCloseTo(12, 9)
    }
    expect(linearTrendline([
      { x: base, y: 10 },
      { x: base, y: 12 },
    ])).toBeNull()
  })

  it('computes quartile box statistics with linear interpolation and min/max whiskers', () => {
    expect(boxStatistics([5, 1, 3, 2, 4])).toEqual({
      min: 1, q1: 2, median: 3, q3: 4, max: 5, count: 5,
    })
    expect(boxStatistics([4, 1, 3, 2])).toEqual({
      min: 1, q1: 1.75, median: 2.5, q3: 3.25, max: 4, count: 4,
    })
    expect(boxStatistics([7])).toEqual({
      min: 7, q1: 7, median: 7, q3: 7, max: 7, count: 1,
    })
    expect(boxStatistics([])).toBeNull()
  })

  it('builds per-battery series, overall trend, boxes, and per-cell series', () => {
    const packA = battery(1, {
      name: 'Pack A',
      cellCount: 2,
      capacity: 1000,
      charges: [
        charge(10, '2026-01-01T10:00:00Z', 500, [3.7, 3.8], [10, 12]),
        charge(11, '2026-01-02T10:00:00Z', 750, [3.6, 3.8], null),
      ],
    })
    const packB = battery(2, {
      name: 'Pack B',
      cellCount: 2,
      capacity: 2000,
      charges: [
        charge(12, '2026-01-01T10:00:00Z', 1000, [3.9, 3.9], [20, 22]),
      ],
    })
    const resistanceSeries = batteryHealthSeries([packB, packA], {
      x: 'time',
      y: 'normalizedResistance',
    })
    expect(resistanceSeries.map((series) => series.name)).toEqual(['Pack A', 'Pack B'])
    expect(resistanceSeries[0].points).toHaveLength(1)
    expect(resistanceSeries[0].points[0].y).toBeCloseTo((10 + 12) * 1000 / 1000 / 2, 12)
    expect(resistanceSeries[0].trendline).toBeNull()
    expect(resistanceSeries[1].points[0].y).toBeCloseTo((20 + 22) * 2000 / 1000 / 2, 12)
    expect(resistanceSeries.every((series) => series.points.every((point) => point.y > 0))).toBe(true)

    const voltageSeries = batteryHealthSeries([packA, packB], {
      x: 'chargeLevel',
      y: 'averagePreChargeCellVoltage',
    })
    expect(voltageSeries[0].points.map((point) => point.x)).toEqual([50, 75])
    expect(voltageSeries[0].points[0].label).toBe('50')
    expect(overallLinearTrendline(voltageSeries)).not.toBeNull()

    const boxes = batteryHealthBoxSeries([packA, packB], 'normalizedResistance')
    expect(boxes.map((box) => box.name)).toEqual(['Pack A', 'Pack B'])
    expect(boxes[0].stats).toEqual({
      min: 11, q1: 11, median: 11, q3: 11, max: 11, count: 1,
    })

    const perCell = perCellResistanceSeries(packA)
    expect(perCell.map((series) => series.name)).toEqual(['Cell 1', 'Cell 2'])
    expect(perCell[0].points).toHaveLength(1)
    expect(perCell[0].points[0]).toMatchObject({ y: 10, label: '2026-01-01' })
    expect(perCell[1].points[0]).toMatchObject({ y: 12, label: '2026-01-01' })
    expect(perCell[0].trendline).toBeNull()

    const deviations = perCellVoltageDeviationSeries(packA)
    expect(deviations.map((series) => series.name)).toEqual(['Cell 1', 'Cell 2'])
    expect(deviations[0].points).toHaveLength(2)
    expect(deviations[0].points[0].y).toBeCloseTo(-0.05, 12)
    expect(deviations[0].points[1].y).toBeCloseTo(-0.1, 12)
    expect(deviations[0].trendline).not.toBeNull()
    expect(perCellResistanceSeries(battery(3, { cellCount: 2, charges: [charge(20, '2026-01-01T10:00:00Z', 100, [3.7, 3.7])] }))).toEqual([])
  })
})

describe('battery health score trend series', () => {
  it('plots only non-null health scores by charge time with per-battery series and qualifying trendlines', () => {
    const packA = battery(1, {
      name: 'Pack A',
      charges: [
        charge(11, '2026-01-02T10:00:00Z', 750, [3.7, 3.8], null, 86),
        charge(10, '2026-01-01T10:00:00Z', 500, [3.7, 3.8], null, 80),
        charge(12, '2026-01-03T10:00:00Z', 750, [3.7, 3.8], null, null),
      ],
    })
    const packB = battery(2, {
      name: 'Pack B',
      charges: [
        charge(20, '2026-01-01T10:00:00Z', 500, [3.7, 3.8], null, 60),
        charge(21, '2026-01-02T10:00:00Z', 500, [3.7, 3.8], null, null),
      ],
    })
    const empty = battery(3, { name: 'Empty pack', charges: [] })
    const series = batteryHealthScoreSeries([packB, packA, empty])
    expect(series.map((item) => item.name)).toEqual(['Pack A', 'Pack B'])
    expect(series[0].points.map((point) => point.y)).toEqual([80, 86])
    expect(series[0].points.map((point) => point.label)).toEqual(['2026-01-01', '2026-01-02'])
    expect(series[0].points.map((point) => point.x)).toEqual([
      Date.parse('2026-01-01T10:00:00Z'), Date.parse('2026-01-02T10:00:00Z'),
    ])
    expect(series[0].trendline).not.toBeNull()
    expect(series[0].trendline!.slope).toBeGreaterThan(0)
    expect(series[1].points.map((point) => point.y)).toEqual([60])
    expect(series[1].trendline).toBeNull()
    expect(series[1].points.some((point) => point.y === 0)).toBe(false)

    const single = batteryHealthScoreSeries([packA])
    expect(single).toHaveLength(1)
    expect(single[0].name).toBe('Pack A')
    expect(single[0].points).toHaveLength(2)
    expect(batteryHealthScoreSeries([battery(4, { charges: [
      charge(30, '2026-01-01T10:00:00Z', 500, [3.7, 3.8], null, null),
    ] })])).toEqual([])
  })

  it('exposes healthScore in computed charge metrics and treats missing values as unavailable', () => {
    const metrics = computeBatteryChargeMetrics(battery(5), charge(
      40, '2026-01-01T10:00:00Z', 500, [3.7, 3.8], null, 86,
    ))
    expect(metrics.healthScore).toBe(86)
    const missing = computeBatteryChargeMetrics(battery(5), charge(
      41, '2026-01-01T10:00:00Z', 500, [3.7, 3.8], null, null,
    ))
    expect(missing.healthScore).toBeNull()
  })
})

describe('battery health chart scales', () => {
  it('maps values over a finite domain and handles single or equal values', () => {
    expect(chartDomain([5])).toEqual({ min: 4, max: 6 })
    expect(chartDomain([2, 2, 2])).toEqual({ min: 1, max: 3 })
    expect(chartDomain([])).toEqual({ min: 0, max: 1 })
    expect(scaleChartValue(5, { min: 4, max: 6 }, 0, 100)).toBe(50)
    expect(scaleChartValue(4, { min: 4, max: 6 }, 0, 100)).toBe(0)
    expect(scaleChartValue(6, { min: 4, max: 6 }, 0, 100)).toBe(100)
    const scale = createChartScale([3, 3], 20, 220)
    expect(scale.map(3)).toBe(120)
    expect(scale.map(3)).toBeGreaterThanOrEqual(20)
    expect(scale.map(3)).toBeLessThanOrEqual(220)
    for (const value of [
      scaleChartValue(Number.NaN, { min: 0, max: 1 }, 0, 100),
      scaleChartValue(1, { min: 0, max: 0 }, 0, 100),
      scaleChartValue(Number.POSITIVE_INFINITY, { min: 0, max: 1 }, 0, 100),
    ]) {
      expect(Number.isFinite(value)).toBe(true)
    }
  })
})

describe('battery health summary presentation', () => {
  it('matches the register health cell text, badge tone, and accessible trend names', () => {
    expect(isBatteryHealthKnown({ score: 86, status: 'GOOD', trend: 'STABLE' })).toBe(true)
    expect(isBatteryHealthKnown({ score: 0, status: 'POOR', trend: 'IMPROVING' })).toBe(true)
    expect(isBatteryHealthKnown({ score: 65, status: 'FAIR', trend: 'DECLINING' })).toBe(true)
    expect(isBatteryHealthKnown({ score: 90, status: 'GOOD', trend: 'UNKNOWN' })).toBe(true)
    expect(isBatteryHealthKnown({ score: null, status: 'UNKNOWN', trend: 'UNKNOWN' })).toBe(false)
    expect(isBatteryHealthKnown({ score: null, status: 'GOOD', trend: 'STABLE' })).toBe(false)
    expect(isBatteryHealthKnown({ score: 50, status: 'UNKNOWN', trend: 'STABLE' })).toBe(false)
    expect(isBatteryHealthKnown({ score: 50, status: null, trend: 'STABLE' })).toBe(false)
    expect(isBatteryHealthKnown(undefined)).toBe(false)
    expect(isBatteryHealthKnown(null)).toBe(false)

    expect(batteryHealthStatusText({ score: 86, status: 'GOOD', trend: 'STABLE' })).toBe('Good')
    expect(batteryHealthStatusText({ score: 65, status: 'FAIR', trend: 'DECLINING' })).toBe('Fair')
    expect(batteryHealthStatusText({ score: 0, status: 'POOR', trend: 'IMPROVING' })).toBe('Poor')
    expect(batteryHealthStatusText({ score: null, status: 'UNKNOWN', trend: 'UNKNOWN' })).toBe('Unknown')
    expect(batteryHealthStatusClass({ score: 86, status: 'GOOD', trend: 'STABLE' })).toBe('')
    expect(batteryHealthStatusClass({ score: 65, status: 'FAIR', trend: 'DECLINING' })).toBe('status-warning')
    expect(batteryHealthStatusClass({ score: 0, status: 'POOR', trend: 'IMPROVING' })).toBe('status-danger')
    expect(batteryHealthStatusClass({ score: null, status: 'UNKNOWN', trend: 'UNKNOWN' })).toBe('')
    expect(batteryHealthScoreText({ score: 86, status: 'GOOD', trend: 'STABLE' })).toBe('86')
    expect(batteryHealthScoreText({ score: 0, status: 'POOR', trend: 'IMPROVING' })).toBe('0')
    expect(batteryHealthScoreText({ score: null, status: 'UNKNOWN', trend: 'UNKNOWN' })).toBe('')
    expect(batteryHealthTrendKey({ score: 86, status: 'GOOD', trend: 'STABLE' })).toBe('STABLE')
    expect(batteryHealthTrendKey({ score: 86, status: 'GOOD', trend: 'IMPROVING' })).toBe('IMPROVING')
    expect(batteryHealthTrendKey({ score: 86, status: 'GOOD', trend: 'DECLINING' })).toBe('DECLINING')
    expect(batteryHealthTrendKey({ score: 86, status: 'GOOD', trend: 'UNKNOWN' })).toBe('UNKNOWN')
    expect(batteryHealthTrendKey({ score: 86, status: 'GOOD', trend: 'SIDEWAYS' })).toBe('UNKNOWN')
    expect(batteryHealthTrendLabel({ score: 86, status: 'GOOD', trend: 'STABLE' })).toBe('Trend: Stable')
    expect(batteryHealthTrendLabel({ score: 86, status: 'GOOD', trend: 'IMPROVING' })).toBe('Trend: Improving')
    expect(batteryHealthTrendLabel({ score: 86, status: 'GOOD', trend: 'DECLINING' })).toBe('Trend: Declining')
    expect(batteryHealthTrendLabel({ score: 90, status: 'GOOD', trend: 'UNKNOWN' })).toBe('Trend: Unknown')
  })
})

describe('battery health filters', () => {
  const packs = [
    battery(5, { name: 'Trail Pack', cellCount: 2, capacity: 1500, status: 'ACTIVE' }),
    battery(2, { name: 'Race Pack', cellCount: 3, capacity: 2200, status: 'ACTIVE' }),
    battery(9, { name: 'Old Race Pack', cellCount: 4, capacity: 2200, status: 'RETIRED' }),
    battery(7, { name: 'Big Pack', cellCount: 4, capacity: 3000, status: 'ACTIVE' }),
  ]

  it('defaults to active batteries and offers distinct sorted cell counts', () => {
    const defaults = defaultBatteryHealthFilters()
    expect(defaults).toEqual({
      status: 'ACTIVE',
      cellCount: 'ALL',
      minCapacity: '',
      maxCapacity: '',
      name: '',
    })
    expect(batteryHealthCellCountOptions(packs)).toEqual([2, 3, 4])
    expect(filterBatteryHealthBatteries(packs, defaults).matching.map((item) => item.id))
      .toEqual([2, 5, 7])
  })

  it('applies status, exact cell count, inclusive capacity, trimmed case-insensitive name, and combined filters', () => {
    const filters = defaultBatteryHealthFilters()
    filters.status = 'RETIRED'
    expect(filterBatteryHealthBatteries(packs, filters).matching.map((item) => item.id)).toEqual([9])
    filters.status = 'ALL'
    expect(filterBatteryHealthBatteries(packs, filters).matching.map((item) => item.id))
      .toEqual([2, 5, 7, 9])

    filters.cellCount = '3'
    expect(filterBatteryHealthBatteries(packs, filters).matching.map((item) => item.id)).toEqual([2])
    filters.cellCount = 'ALL'
    filters.minCapacity = '2200'
    filters.maxCapacity = '2200'
    expect(filterBatteryHealthBatteries(packs, filters).matching.map((item) => item.id)).toEqual([2, 9])
    filters.minCapacity = '2200.01'
    filters.maxCapacity = ''
    expect(filterBatteryHealthBatteries(packs, filters).matching.map((item) => item.id)).toEqual([7])
    filters.minCapacity = ''
    filters.maxCapacity = '1499.99'
    expect(filterBatteryHealthBatteries(packs, filters).matching).toEqual([])

    filters.minCapacity = ''
    filters.maxCapacity = ''
    filters.name = '  pack  '
    expect(filterBatteryHealthBatteries(packs, filters).matching.map((item) => item.id))
      .toEqual([2, 5, 7, 9])
    filters.name = '  RACE '
    expect(filterBatteryHealthBatteries(packs, filters).matching.map((item) => item.id)).toEqual([2, 9])
    filters.status = 'ACTIVE'
    filters.cellCount = '2'
    filters.minCapacity = '1500'
    filters.maxCapacity = '1500'
    filters.name = ' trail '
    expect(filterBatteryHealthBatteries(packs, filters).matching.map((item) => item.id)).toEqual([5])
  })

  it('detects invalid capacities and invalid ranges and clears matching data', () => {
    const filters = defaultBatteryHealthFilters()
    for (const invalid of ['abc', '0', '-5', 'Infinity']) {
      filters.minCapacity = invalid
      expect(validateBatteryHealthFilters(filters).minCapacity).toBeTruthy()
      expect(filterBatteryHealthBatteries(packs, filters).matching).toEqual([])
      filters.minCapacity = ''
      filters.maxCapacity = invalid
      expect(validateBatteryHealthFilters(filters).maxCapacity).toBeTruthy()
      filters.maxCapacity = ''
    }
    filters.minCapacity = '2500'
    filters.maxCapacity = '2000'
    const errors = validateBatteryHealthFilters(filters)
    expect(errors.range).toBeTruthy()
    expect(hasBatteryHealthFilterErrors(errors)).toBe(true)
    expect(filterBatteryHealthBatteries(packs, filters).matching).toEqual([])
    filters.minCapacity = '2000'
    filters.maxCapacity = '2000'
    expect(validateBatteryHealthFilters(filters)).toEqual({})
    expect(hasBatteryHealthFilterErrors(validateBatteryHealthFilters(filters))).toBe(false)

    const reset = { ...filters, ...defaultBatteryHealthFilters() }
    expect(reset).toEqual(defaultBatteryHealthFilters())
    expect(hasBatteryHealthFilterErrors(validateBatteryHealthFilters(reset))).toBe(false)
  })
})


function relativeLuminance(hex: string): number {
  const channels = [1, 3, 5].map((start) => Number.parseInt(hex.slice(start, start + 2), 16) / 255)
  const [red, green, blue] = channels.map((channel) =>
    channel <= 0.03928 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4)
  return 0.2126 * red + 0.7152 * green + 0.0722 * blue
}

function contrastRatio(foreground: string, background: string): number {
  const brighter = Math.max(relativeLuminance(foreground), relativeLuminance(background))
  const darker = Math.min(relativeLuminance(foreground), relativeLuminance(background))
  return (brighter + 0.05) / (darker + 0.05)
}

describe('battery visual identity', () => {
  it('derives a stable color, marker, dash, and box pattern from the battery ID', () => {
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
    const alpha = batteryHealthVisualIdentity(901)
    expect(batteryHealthVisualIdentity(901)).toEqual(alpha)
    expect(alpha.color).toBe(batteryHealthSeriesColorVariable(901 % BATTERY_HEALTH_SERIES_COLORS.length))
    expect(alpha.color).toBe('var(--battery-health-series-6)')
    expect(alpha.shape).toBe(BATTERY_HEALTH_MARKER_SHAPES[901 % BATTERY_HEALTH_MARKER_SHAPES.length])
    expect(alpha.dash).toBe(BATTERY_HEALTH_DASH_PATTERNS[901 % BATTERY_HEALTH_DASH_PATTERNS.length])
    expect(alpha.boxPatternIndex).toBe(901 % BATTERY_HEALTH_BOX_PATTERN_COUNT)

    const beta = batteryHealthVisualIdentity(902)
    expect(beta).not.toEqual(alpha)
    expect(alpha.color).not.toBe(beta.color)
    expect(alpha.shape).not.toBe(beta.shape)
    expect(alpha.dash).not.toBe(beta.dash)
    expect(alpha.boxPatternIndex).not.toBe(beta.boxPatternIndex)

    const cycle = BATTERY_HEALTH_SERIES_COLORS.length
    expect(batteryHealthSeriesColorVariable(0)).toBe('var(--battery-health-series-1)')
    expect(batteryHealthVisualIdentity(0).color).toBe('var(--battery-health-series-1)')
    expect(batteryHealthVisualIdentity(Number.NaN).color)
      .toBe(batteryHealthVisualIdentity(0).color)
    expect(batteryHealthVisualIdentity(1).color)
      .toBe(batteryHealthVisualIdentity(1 + cycle).color)
  })

  it('keeps a theme-derived dark palette with unique colors and legend contrast', () => {
    expect(BATTERY_HEALTH_DARK_SERIES_COLORS.length).toBeGreaterThanOrEqual(8)
    expect(new Set(BATTERY_HEALTH_DARK_SERIES_COLORS).size)
      .toBe(BATTERY_HEALTH_DARK_SERIES_COLORS.length)
    expect(batteryHealthSeriesColors('light')).toEqual(BATTERY_HEALTH_SERIES_COLORS)
    expect(batteryHealthSeriesColors('dark')).toEqual(BATTERY_HEALTH_DARK_SERIES_COLORS)
    const cycle = BATTERY_HEALTH_SERIES_COLORS.length
    for (const [index, color] of BATTERY_HEALTH_DARK_SERIES_COLORS.entries()) {
      expect(color).toMatch(/^#[0-9a-f]{6}$/)
      expect(contrastRatio(color, '#18231d')).toBeGreaterThanOrEqual(4.5)
      expect(color).not.toBe(BATTERY_HEALTH_SERIES_COLORS[index % cycle])
    }
  })

  it('keeps battery ID metadata on plotted series and boxes when batteries are skipped', () => {
    const noResistance = battery(901, {
      name: 'No resistance',
      cellCount: 2,
      capacity: 1000,
      charges: [charge(1, '2026-01-01T10:00:00Z', 500, [3.7, 3.8], null, 84)],
    })
    const nullScore = battery(902, {
      name: 'Null score',
      cellCount: 2,
      capacity: 1000,
      charges: [
        charge(2, '2026-01-02T10:00:00Z', 600, [3.7, 3.8], [10, 12], null),
        charge(3, '2026-01-03T10:00:00Z', 700, [3.7, 3.8], [11, 13], 72),
      ],
    })
    const resistanceSeries = batteryHealthSeries([noResistance, nullScore], {
      x: 'time',
      y: 'normalizedResistance',
    })
    expect(resistanceSeries.map((item) => item.name)).toEqual(['Null score'])
    expect(resistanceSeries[0].batteryId).toBe(902)
    const resistanceBoxes = batteryHealthBoxSeries([noResistance, nullScore], 'normalizedResistance')
    expect(resistanceBoxes.map((item) => item.name)).toEqual(['Null score'])
    expect(resistanceBoxes[0].batteryId).toBe(902)
    const scoreSeries = batteryHealthScoreSeries([noResistance, nullScore])
    expect(scoreSeries.map((item) => item.name)).toEqual(['No resistance', 'Null score'])
    expect(scoreSeries.map((item) => item.batteryId)).toEqual([901, 902])
    expect(scoreSeries[1].points.map((point) => point.y)).toEqual([72])
    expect(scoreSeries[1].points.some((point) => point.y === 0)).toBe(false)
  })
})
