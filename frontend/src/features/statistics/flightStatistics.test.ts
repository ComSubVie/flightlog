import { describe, expect, it } from 'vitest'
import {
  CALENDAR_CELL_SIZE,
  DURATION_BUCKET_LABELS,
  FLIGHT_STATISTICS_CHART_TITLES,
  FLIGHT_STATISTICS_DASHBOARD_RANKING_LIMIT,
  FLIGHT_STATISTICS_EMPTY_CHART,
  FLIGHT_STATISTICS_SECTION_TITLES,
  FLIGHT_STATISTICS_TOP_LIMIT,
  HIDDEN_AIRFIELD_LABEL,
  HOUR_KEYS,
  MONTH_KEYS,
  STATISTICS_CHART_LAYOUT,
  WEEKDAY_KEYS,
  airfieldRankingRows,
  barChartGeometry,
  calendarHeatmapGeometry,
  chartMaximum,
  chartScale,
  chartTickLabel,
  durationBucketBars,
  durationBucketTable,
  formatBatteryAverage,
  formatDuration,
  formatFlightHours,
  formatPlainInteger,
  hasMoreRankings,
  hourLabel,
  monthLabel,
  rankingName,
  rankingRows,
  sortRankings,
  topRankings,
  utcDateLabel,
  utcMonthLabel,
  weekdayLabel,
  type StatisticsDurationBucket,
  type StatisticsRankingRow,
} from './flightStatistics'

function expectAllFinite(values: number[], label: string) {
  expect(values.length, `${label} must contain numbers`).toBeGreaterThan(0)
  for (const value of values) {
    expect(Number.isFinite(value), `${label} must be finite but was ${value}`).toBe(true)
  }
}

function bucket(label: string, minimumSeconds: number, maximumSeconds: number | null, flights: number,
): StatisticsDurationBucket {
  return { label, minimumSeconds, maximumSeconds, flights }
}

describe('flight statistics titles and labels', () => {
  it('defines the exact seven section titles', () => {
    expect(FLIGHT_STATISTICS_SECTION_TITLES).toEqual({
      headlineTotals: 'Headline totals',
      flightTimeline: 'Flight timeline',
      durationDistribution: 'Duration distribution',
      timePatterns: 'Time patterns',
      rankings: 'Rankings',
      batteryUsage: 'Battery usage',
      yearOverYear: 'Year-over-year',
    })
  })

  it('defines the exact seven chart titles', () => {
    expect(FLIGHT_STATISTICS_CHART_TITLES).toEqual({
      calendarHeatmap: 'Flight calendar heatmap',
      monthlyFlights: 'Monthly flights',
      monthlyFlightHours: 'Monthly flight hours',
      durationDistribution: 'Flight duration distribution',
      weekdayFlights: 'Flights by weekday',
      hourFlights: 'Flights by hour of day',
      monthFlights: 'Flights by month',
    })
  })

  it('keeps the exact duration histogram labels and bucket order', () => {
    expect([...DURATION_BUCKET_LABELS]).toEqual([
      'Under 1 min', '1 to under 2 min', '2 to under 5 min', '5 to under 10 min',
      '10 to under 15 min', '15 to under 30 min', '30 to under 60 min', '60 min or more',
    ])
    const buckets = DURATION_BUCKET_LABELS.map((label, index) => bucket(label, index * 60,
      index === DURATION_BUCKET_LABELS.length - 1 ? null : (index + 1) * 60, index))
    expect(durationBucketBars(buckets).map((bar) => bar.label)).toEqual([...DURATION_BUCKET_LABELS])
    const table = durationBucketTable(buckets)
    expect(table.columns.map((column) => column.label)).toEqual([
      'Duration', 'Minimum seconds', 'Maximum seconds', 'Flights',
    ])
    expect(table.rows.map((row) => row.label)).toEqual([...DURATION_BUCKET_LABELS])
    expect(table.rows[0].values).toEqual(['0', '60', '0'])
    expect(table.rows[7].values).toEqual(['420', '—', '7'])
  })

  it('defines the fixed weekday, hour, and month labels and key order', () => {
    expect([...WEEKDAY_KEYS]).toEqual([
      'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY',
    ])
    expect(WEEKDAY_KEYS.map(weekdayLabel)).toEqual([
      'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday',
    ])
    expect(HOUR_KEYS).toHaveLength(24)
    expect(HOUR_KEYS).toEqual(Array.from({ length: 24 }, (_, index) => String(index)))
    expect(HOUR_KEYS.map(hourLabel)).toEqual(HOUR_KEYS)
    expect(MONTH_KEYS).toEqual(['1', '2', '3', '4', '5', '6', '7', '8', '9', '10', '11', '12'])
    expect(MONTH_KEYS.map(monthLabel)).toEqual([
      'Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec',
    ])
    expect(utcDateLabel('2025-01-08')).toBe('2025-01-08')
    expect(utcMonthLabel(2025, 1)).toBe('2025-01')
    expect(utcMonthLabel(2024, 12)).toBe('2024-12')
  })
})

describe('flight statistics formatting helpers', () => {
  it('reuses the existing duration presentation', () => {
    expect(formatDuration(0)).toBe('—')
    expect(formatDuration(undefined)).toBe('—')
    expect(formatDuration(null)).toBe('—')
    expect(formatDuration(45)).toBe('0m 45s')
    expect(formatDuration(3725)).toBe('62m 05s')
    expect(formatDuration(3600)).toBe('60m 00s')
  })

  it('formats flight hours rounded half up to one decimal place', () => {
    expect(formatFlightHours(0)).toBe('0.0 h')
    expect(formatFlightHours(undefined)).toBe('0.0 h')
    expect(formatFlightHours(3600)).toBe('1.0 h')
    expect(formatFlightHours(540)).toBe('0.2 h')
    expect(formatFlightHours(5579)).toBe('1.5 h')
    expect(formatFlightHours(5580)).toBe('1.6 h')
    expect(formatFlightHours(5400)).toBe('1.5 h')
    expect(formatFlightHours(3725)).toBe('1.0 h')
  })

  it('formats plain integers and two-decimal battery averages', () => {
    expect(formatPlainInteger(12345)).toBe('12345')
    expect(formatPlainInteger(Number.NaN)).toBe('0')
    expect(formatBatteryAverage(0)).toBe('0.00')
    expect(formatBatteryAverage(0.625)).toBe('0.63')
    expect(formatBatteryAverage(2)).toBe('2.00')
  })
})

describe('flight statistics ranking helpers', () => {
  const rows: StatisticsRankingRow[] = [
    { id: 3, name: 'Charlie', flights: 5, totalDurationSeconds: 100 },
    { id: 1, name: 'Alpha', flights: 5, totalDurationSeconds: 200 },
    { id: 2, name: 'Bravo', flights: 5, totalDurationSeconds: 200 },
    { id: null, name: null, flights: 5, totalDurationSeconds: 200 },
    { id: 4, name: 'Delta', flights: 2, totalDurationSeconds: 999 },
  ]

  it('sorts by flights, time, and id with the hidden entry last on ties', () => {
    expect(sortRankings(rows, 'flights').map((row) => row.id)).toEqual([1, 2, null, 3, 4])
  })

  it('sorts flight time by time, flights, and id with the hidden entry last on ties', () => {
    expect(sortRankings(rows, 'flightTime').map((row) => row.id)).toEqual([4, 1, 2, null, 3])
  })

  it('keeps the hidden entry last when only flights tie', () => {
    const tied: StatisticsRankingRow[] = [
      { id: 9, name: 'Readable', flights: 1, totalDurationSeconds: 100 },
      { id: null, name: null, flights: 1, totalDurationSeconds: 100 },
    ]
    expect(sortRankings(tied, 'flights').map((row) => row.id)).toEqual([9, null])
    expect(sortRankings(tied, 'flightTime').map((row) => row.id)).toEqual([9, null])
  })

  it('slices the top ten and top three entries and reports when more exist', () => {
    const twelve: StatisticsRankingRow[] = Array.from({ length: 12 }, (_, index) => ({
      id: index + 1, name: `Pilot ${index + 1}`, flights: 12 - index, totalDurationSeconds: 100 + index,
    }))
    expect(FLIGHT_STATISTICS_TOP_LIMIT).toBe(10)
    expect(FLIGHT_STATISTICS_DASHBOARD_RANKING_LIMIT).toBe(3)
    expect(topRankings(twelve, FLIGHT_STATISTICS_TOP_LIMIT)).toHaveLength(10)
    expect(topRankings(twelve, FLIGHT_STATISTICS_TOP_LIMIT)[0].id).toBe(1)
    expect(topRankings(twelve, FLIGHT_STATISTICS_TOP_LIMIT)[9].id).toBe(10)
    expect(hasMoreRankings(twelve, FLIGHT_STATISTICS_TOP_LIMIT)).toBe(true)
    expect(hasMoreRankings(twelve, 12)).toBe(false)
    expect(topRankings(twelve, FLIGHT_STATISTICS_DASHBOARD_RANKING_LIMIT)).toHaveLength(3)
    expect(hasMoreRankings(twelve, FLIGHT_STATISTICS_DASHBOARD_RANKING_LIMIT)).toBe(true)
    expect(hasMoreRankings(rows, FLIGHT_STATISTICS_TOP_LIMIT)).toBe(false)
  })

  it('maps ranking entries and labels the hidden airfield', () => {
    expect(rankingRows([{ id: 7, name: 'Alpha', flights: 2, totalDurationSeconds: 40 }])).toEqual([
      { id: 7, name: 'Alpha', flights: 2, totalDurationSeconds: 40 },
    ])
    expect(airfieldRankingRows([
      { airfieldId: 4, name: 'Public field', flights: 3, totalDurationSeconds: 60 },
      { airfieldId: null, name: null, flights: 1, totalDurationSeconds: 20 },
    ])).toEqual([
      { id: 4, name: 'Public field', flights: 3, totalDurationSeconds: 60 },
      { id: null, name: null, flights: 1, totalDurationSeconds: 20 },
    ])
    expect(rankingName({ id: null, name: null, flights: 1, totalDurationSeconds: 20 }))
      .toBe(HIDDEN_AIRFIELD_LABEL)
    expect(rankingName({ id: 4, name: 'Public field', flights: 3, totalDurationSeconds: 60 }))
      .toBe('Public field')
  })
})

describe('flight statistics chart geometry', () => {
  it('keeps finite bar geometry for empty, zero, one-point, and equal-range data', () => {
    const empty = barChartGeometry([])
    expect(empty.bars).toEqual([])
    expectAllFinite(empty.ticks.flatMap((tick) => [tick.y, tick.value]), 'empty ticks')
    expect(Number.isFinite(empty.baseline)).toBe(true)

    const zero = barChartGeometry([0, 0, 0])
    expect(zero.bars).toHaveLength(3)
    expectAllFinite(zero.bars.flatMap((bar) => [bar.x, bar.y, bar.width, bar.height]), 'zero bars')
    expect(zero.bars.every((bar) => bar.height === 0)).toBe(true)

    const single = barChartGeometry([9])
    expect(single.bars).toHaveLength(1)
    expectAllFinite(single.bars.flatMap((bar) => [bar.x, bar.y, bar.width, bar.height]), 'single bar')
    expect(single.bars[0].y + single.bars[0].height).toBe(single.baseline)
    expect(single.bars[0].height).toBe(STATISTICS_CHART_LAYOUT.height - STATISTICS_CHART_LAYOUT.top
      - STATISTICS_CHART_LAYOUT.bottom)

    const equal = barChartGeometry([4, 4, 4])
    expectAllFinite(equal.bars.flatMap((bar) => [bar.x, bar.y, bar.width, bar.height]), 'equal bars')
    expect(new Set(equal.bars.map((bar) => bar.height)).size).toBe(1)
    expect(equal.bars.every((bar) => bar.height > 0)).toBe(true)
    expectAllFinite(equal.ticks.flatMap((tick) => [tick.y, tick.value]), 'equal ticks')
  })

  it('sanitizes non-finite scale inputs', () => {
    expect(chartMaximum([])).toBe(1)
    expect(chartMaximum([0, 0])).toBe(1)
    expect(chartMaximum([Number.NaN, Number.POSITIVE_INFINITY, -3])).toBe(1)
    expect(chartScale(Number.NaN, 5, 100)).toBe(0)
    expect(chartScale(5, Number.NaN, 100)).toBeLessThanOrEqual(100)
    expect(chartScale(10, 5, 100)).toBe(100)
    expect(chartTickLabel(Number.NaN)).toBe('0')
    expect(chartTickLabel(2.5)).toBe('2.5')
    expect(chartTickLabel(2)).toBe('2')
    const sanitized = barChartGeometry([Number.NaN, Number.POSITIVE_INFINITY, -4])
    expectAllFinite(sanitized.bars.flatMap((bar) => [bar.x, bar.y, bar.width, bar.height]), 'sanitized bars')
    expect(sanitized.bars.every((bar) => bar.height === 0)).toBe(true)
  })

  it('keeps finite calendar heatmap geometry for empty, single-day, and equal-range data', () => {
    const empty = calendarHeatmapGeometry([])
    expect(empty.cells).toEqual([])
    expect(Number.isFinite(empty.width)).toBe(true)
    expect(Number.isFinite(empty.height)).toBe(true)

    const single = calendarHeatmapGeometry([{ date: '2025-01-08', flights: 3 }])
    expect(single.cells).toHaveLength(1)
    expectAllFinite([single.width, single.height, single.cells[0].x, single.cells[0].y,
      single.cells[0].level], 'single day heatmap')
    expect(single.cells[0].level).toBe(4)

    const equal = calendarHeatmapGeometry([
      { date: '2025-01-06', flights: 2 },
      { date: '2025-01-07', flights: 0 },
      { date: '2025-01-08', flights: 2 },
    ])
    expect(equal.cells).toHaveLength(3)
    expectAllFinite(equal.cells.flatMap((cell) => [cell.x, cell.y, cell.flights, cell.level]),
      'equal heatmap cells')
    expect(equal.cells.map((cell) => cell.level)).toEqual([4, 0, 4])
    expect(equal.cells[0].y).toBe(equal.cells[0].y)
    expect(CALENDAR_CELL_SIZE).toBe(14)
    expect(FLIGHT_STATISTICS_EMPTY_CHART).toBe('No values are available for this chart.')
  })
})
