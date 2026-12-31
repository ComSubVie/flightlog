import type { FlightStatisticsResponse } from '../../api/types'

export type StatisticsTimeline = FlightStatisticsResponse['timeline']
export type StatisticsDailyEntry = StatisticsTimeline['daily'][number]
export type StatisticsDayEntry = StatisticsTimeline['daily'][number]
export type StatisticsMonthlyEntry = StatisticsTimeline['monthly'][number]
export type StatisticsPeriodEntry = FlightStatisticsResponse['timePatterns']['weekdays'][number]
export type StatisticsDurationBucket = FlightStatisticsResponse['durationDistribution']['histogram'][number]
export type StatisticsBatteryEntry = FlightStatisticsResponse['batteryUsage']['batteries'][number]
export type StatisticsYear = FlightStatisticsResponse['yearOverYear']['years'][number]

export const FLIGHT_STATISTICS_SECTION_TITLES = {
  headlineTotals: 'Headline totals',
  flightTimeline: 'Flight timeline',
  durationDistribution: 'Duration distribution',
  timePatterns: 'Time patterns',
  rankings: 'Rankings',
  batteryUsage: 'Battery usage',
  yearOverYear: 'Year-over-year',
} as const

export const FLIGHT_STATISTICS_CHART_TITLES = {
  calendarHeatmap: 'Flight calendar heatmap',
  monthlyFlights: 'Monthly flights',
  monthlyFlightHours: 'Monthly flight hours',
  durationDistribution: 'Flight duration distribution',
  weekdayFlights: 'Flights by weekday',
  hourFlights: 'Flights by hour of day',
  monthFlights: 'Flights by month',
} as const

export const FLIGHT_STATISTICS_CHART_DESCRIPTIONS = {
  calendarHeatmap: 'Flight counts per calendar day in your preferred timezone from the matching flights; intensity is supplementary and the data table lists every day.',
  monthlyFlights: 'Number of matching flights per calendar month in your preferred timezone; values are whole flight counts.',
  monthlyFlightHours: 'Flight hours per calendar month in your preferred timezone; values are totalDurationSeconds divided by 3600 to one decimal place.',
  durationDistribution: 'Number of matching flights in each fixed duration bucket in seconds.',
  weekdayFlights: 'Number of matching flights per weekday in your preferred timezone; values are whole flight counts.',
  hourFlights: 'Number of matching flights per takeoff hour in your preferred timezone; values are whole flight counts.',
  monthFlights: 'Number of matching flights per calendar month in your preferred timezone; values are whole flight counts.',
} as const

export const FLIGHT_STATISTICS_LEGENDS = {
  flightsPerDay: 'Flights per day',
  flights: 'Flights',
  flightHours: 'Flight hours',
} as const

export const FLIGHT_STATISTICS_AXIS_LABELS = {
  monthUtc: 'Month (preferred timezone)',
  weekdayUtc: 'Weekday (preferred timezone)',
  hourUtc: 'Hour (preferred timezone)',
} as const

export const DETAIL_STATISTICS_SECTION_TITLE = 'Flight statistics'
export const DETAIL_STATISTICS_EYEBROW = 'FLIGHT STATISTICS'
export const DETAIL_STATISTICS_OPEN_LINK = 'Open in Statistics'
export const DETAIL_STATISTICS_SUBSECTION_TITLES = {
  summary: 'Flight summary',
  activity: 'Flight activity',
  footprint: 'Flight footprint',
} as const
export const DETAIL_STATISTICS_TOP_AIRFIELDS_LIMIT = 5
export const FLIGHT_STATISTICS_EMPTY_CHART = 'No values are available for this chart.'
export const HIDDEN_AIRFIELD_LABEL = 'Hidden airfield'
export const DURATION_BUCKET_LABELS = [
  'Under 1 min',
  '1 to under 2 min',
  '2 to under 5 min',
  '5 to under 10 min',
  '10 to under 15 min',
  '15 to under 30 min',
  '30 to under 60 min',
  '60 min or more',
] as const
export const FLIGHT_STATISTICS_TOP_LIMIT = 10
export const FLIGHT_STATISTICS_DASHBOARD_RANKING_LIMIT = 3

export const WEEKDAY_KEYS = [
  'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY',
] as const
export const WEEKDAY_LABELS: Record<string, string> = {
  MONDAY: 'Monday',
  TUESDAY: 'Tuesday',
  WEDNESDAY: 'Wednesday',
  THURSDAY: 'Thursday',
  FRIDAY: 'Friday',
  SATURDAY: 'Saturday',
  SUNDAY: 'Sunday',
}
export const HOUR_KEYS = Array.from({ length: 24 }, (_, index) => String(index))
export const MONTH_KEYS = Array.from({ length: 12 }, (_, index) => String(index + 1))
export const MONTH_LABELS: Record<string, string> = {
  '1': 'Jan',
  '2': 'Feb',
  '3': 'Mar',
  '4': 'Apr',
  '5': 'May',
  '6': 'Jun',
  '7': 'Jul',
  '8': 'Aug',
  '9': 'Sep',
  '10': 'Oct',
  '11': 'Nov',
  '12': 'Dec',
}

export function weekdayLabel(key: string): string {
  return WEEKDAY_LABELS[key] ?? key
}

export function monthLabel(key: string): string {
  return MONTH_LABELS[key] ?? key
}

export function hourLabel(key: string): string {
  return key
}

export function utcDateLabel(date: string): string {
  return date
}

export function utcMonthLabel(year: number, month: number): string {
  return `${year}-${String(month).padStart(2, '0')}`
}

export function formatDuration(seconds?: number | null): string {
  if (seconds == null || !Number.isFinite(seconds) || seconds <= 0) return '—'
  const whole = Math.trunc(seconds)
  if (whole >= 3600) {
    const hours = Math.floor(whole / 3600)
    const minutes = Math.floor((whole % 3600) / 60)
    return `${hours}h ${String(minutes).padStart(2, '0')}m`
  }
  return `${Math.floor(whole / 60)}m ${String(whole % 60).padStart(2, '0')}s`
}

function nonNegativeInteger(value?: number | null): number {
  return value != null && Number.isFinite(value) ? Math.max(0, Math.trunc(value)) : 0
}

export function halfUpIntegerRatio(numerator?: number | null, denominator?: number | null): number {
  const top = nonNegativeInteger(numerator)
  const bottom = nonNegativeInteger(denominator)
  if (bottom <= 0) return 0
  return Math.floor((top * 2 + bottom) / (bottom * 2))
}

export function roundedAverageDurationSeconds(flightCount?: number | null,
  totalDurationSeconds?: number | null): number {
  return halfUpIntegerRatio(totalDurationSeconds, flightCount)
}

export function formatAverageDuration(flightCount?: number | null,
  totalDurationSeconds?: number | null): string {
  return formatDuration(roundedAverageDurationSeconds(flightCount, totalDurationSeconds))
}

export function formatHalfUpTwoDecimals(value?: number | null): string {
  if (value == null || !Number.isFinite(value)) return '0.00'
  return (Math.round((Math.max(0, value) + Number.EPSILON) * 100) / 100).toFixed(2)
}

export function formatUsagePerPilot(flightCount?: number | null, pilotCount?: number | null): string {
  const flights = nonNegativeInteger(flightCount)
  const pilots = nonNegativeInteger(pilotCount)
  if (pilots <= 0 || flights <= 0) return '0.00'
  const hundredths = Math.floor((flights * 200 + pilots) / (pilots * 2))
  return `${Math.floor(hundredths / 100)}.${String(hundredths % 100).padStart(2, '0')}`
}

export function formatFlightCountPhrase(count?: number | null): string {
  const flights = nonNegativeInteger(count)
  return `${flights} ${flights === 1 ? 'flight' : 'flights'}`
}

export function formatStreakDays(days?: number | null): string {
  const value = nonNegativeInteger(days)
  return `${value} ${value === 1 ? 'day' : 'days'}`
}

export function formatIsoDate(date?: string | null): string {
  return date == null || date === '' ? '—' : date
}

export function formatDayWithFlights(date: string, flights?: number | null): string {
  return `${date} · ${formatFlightCountPhrase(flights)}`
}

export function formatBusiestDay(day?: { date: string; flights: number } | null): string {
  return day == null ? '—' : formatDayWithFlights(day.date, day.flights)
}

export function formatNameWithFlights(name?: string | null, flights?: number | null): string {
  return `${name ?? HIDDEN_AIRFIELD_LABEL} · ${formatFlightCountPhrase(flights)}`
}

export function formatMostUsedModel(entry?: { name: string | null; flights: number } | null): string {
  return entry == null ? '—' : formatNameWithFlights(entry.name, entry.flights)
}

export function formatMostUsedAirfield(entry?: {
  airfieldId: number | null
  name: string | null
  flights: number
} | null): string {
  if (entry == null) return '—'
  const label = entry.airfieldId == null && entry.name == null
    ? HIDDEN_AIRFIELD_LABEL
    : entry.name ?? HIDDEN_AIRFIELD_LABEL
  return `${label} · ${formatFlightCountPhrase(entry.flights)}`
}

export const MONTHLY_FLIGHT_COLUMNS: Array<{ key: string; label: string }> = [
  { key: 'month', label: 'Month' },
  { key: 'flights', label: 'Flights' },
  { key: 'time', label: 'Flight time' },
]
export const MONTHLY_HOUR_COLUMNS: Array<{ key: string; label: string }> = [
  { key: 'month', label: 'Month' },
  { key: 'flights', label: 'Flights' },
  { key: 'hours', label: 'Flight hours' },
]

export function monthlyFlightBars(monthly: StatisticsMonthlyEntry[]) {
  return monthly.map((entry) => ({
    key: utcMonthLabel(entry.year, entry.month),
    label: utcMonthLabel(entry.year, entry.month),
    value: Number.isFinite(entry.flights) ? entry.flights : 0,
    displayValue: formatPlainInteger(entry.flights),
  }))
}

export function monthlyHourBars(monthly: StatisticsMonthlyEntry[]) {
  return monthly.map((entry) => ({
    key: utcMonthLabel(entry.year, entry.month),
    label: utcMonthLabel(entry.year, entry.month),
    value: Number.isFinite(entry.totalDurationSeconds) ? entry.totalDurationSeconds / 3600 : 0,
    displayValue: formatFlightHours(entry.totalDurationSeconds),
  }))
}

export function monthlyFlightRows(monthly: StatisticsMonthlyEntry[]) {
  return monthly.map((entry) => ({
    key: utcMonthLabel(entry.year, entry.month),
    label: utcMonthLabel(entry.year, entry.month),
    values: [formatPlainInteger(entry.flights), formatDuration(entry.totalDurationSeconds)],
  }))
}

export function monthlyHourRows(monthly: StatisticsMonthlyEntry[]) {
  return monthly.map((entry) => ({
    key: utcMonthLabel(entry.year, entry.month),
    label: utcMonthLabel(entry.year, entry.month),
    values: [formatPlainInteger(entry.flights), formatFlightHours(entry.totalDurationSeconds)],
  }))
}

export function formatFlightHours(seconds?: number | null): string {
  const value = seconds != null && Number.isFinite(seconds) && seconds > 0 ? seconds : 0
  const tenths = Math.floor((value * 10 + 1800) / 3600)
  return `${Math.floor(tenths / 10)}.${tenths % 10} h`
}

export function formatPlainInteger(value?: number | null): string {
  return value != null && Number.isFinite(value) ? String(Math.trunc(value)) : '0'
}

export function formatBatteryAverage(value?: number | null): string {
  return value != null && Number.isFinite(value) ? value.toFixed(2) : '0.00'
}

export function durationBucketBars(buckets: StatisticsDurationBucket[]) {
  return buckets.map((bucket) => ({
    key: bucket.label,
    label: bucket.label,
    value: bucket.flights,
    displayValue: formatPlainInteger(bucket.flights),
  }))
}

export function durationBucketTable(buckets: StatisticsDurationBucket[]) {
  return {
    columns: [
      { key: 'duration', label: 'Duration' },
      { key: 'minimumSeconds', label: 'Minimum seconds' },
      { key: 'maximumSeconds', label: 'Maximum seconds' },
      { key: 'flights', label: 'Flights' },
    ],
    rows: buckets.map((bucket) => ({
      key: bucket.label,
      label: bucket.label,
      values: [
        formatPlainInteger(bucket.minimumSeconds),
        bucket.maximumSeconds == null ? '—' : formatPlainInteger(bucket.maximumSeconds),
        formatPlainInteger(bucket.flights),
      ],
    })),
  }
}

export type StatisticsRankingRow = {
  id: number | null
  name: string | null
  flights: number
  totalDurationSeconds: number
}

export type RankingBasis = 'flights' | 'flightTime'

export function rankingRows(
  entries: Array<{
    id?: number | null
    airfieldId?: number | null
    name?: string | null
    flights: number
    totalDurationSeconds: number
  }>,
): StatisticsRankingRow[] {
  return entries.map((entry) => ({
    id: entry.id ?? entry.airfieldId ?? null,
    name: entry.name ?? null,
    flights: entry.flights,
    totalDurationSeconds: entry.totalDurationSeconds,
  }))
}

export function airfieldRankingRows(
  entries: FlightStatisticsResponse['rankings']['airfields'],
): StatisticsRankingRow[] {
  return entries.map((entry) => ({
    id: entry.airfieldId,
    name: entry.name,
    flights: entry.flights,
    totalDurationSeconds: entry.totalDurationSeconds,
  }))
}

export function sortRankings(rows: StatisticsRankingRow[], basis: RankingBasis): StatisticsRankingRow[] {
  return [...rows].sort((left, right) => {
    if (basis === 'flights') {
      if (left.flights !== right.flights) return right.flights - left.flights
      if (left.totalDurationSeconds !== right.totalDurationSeconds) {
        return right.totalDurationSeconds - left.totalDurationSeconds
      }
    } else {
      if (left.totalDurationSeconds !== right.totalDurationSeconds) {
        return right.totalDurationSeconds - left.totalDurationSeconds
      }
      if (left.flights !== right.flights) return right.flights - left.flights
    }
    if (left.id === right.id) return 0
    if (left.id === null) return 1
    if (right.id === null) return -1
    return left.id - right.id
  })
}

export function topRankings(rows: StatisticsRankingRow[], limit: number): StatisticsRankingRow[] {
  return rows.slice(0, limit)
}

export function rankingName(row: StatisticsRankingRow): string {
  return row.id === null || row.name === null ? HIDDEN_AIRFIELD_LABEL : row.name
}

export function hasMoreRankings(rows: StatisticsRankingRow[], limit: number): boolean {
  return rows.length > limit
}

export const STATISTICS_CHART_LAYOUT = {
  width: 640,
  height: 240,
  left: 52,
  right: 14,
  top: 18,
  bottom: 46,
} as const

export type ChartBarGeometry = { x: number; y: number; width: number; height: number }
export type ChartTick = { value: number; y: number; label: string }

export function chartMaximum(values: number[]): number {
  let maximum = 0
  for (const value of values) {
    if (Number.isFinite(value) && value > maximum) maximum = value
  }
  return maximum > 0 && Number.isFinite(maximum) ? maximum : 1
}

export function chartScale(value: number, maximum: number, height: number): number {
  const safeValue = Number.isFinite(value) ? Math.max(0, value) : 0
  const safeMaximum = Number.isFinite(maximum) && maximum > 0 ? maximum : 1
  return Math.min(1, safeValue / safeMaximum) * height
}

export function chartTickLabel(value: number): string {
  if (!Number.isFinite(value)) return '0'
  return Number.isInteger(value) ? String(value) : value.toFixed(1)
}

export function barChartGeometry(values: number[]): {
  bars: ChartBarGeometry[]
  ticks: ChartTick[]
  baseline: number
  maximum: number
} {
  const { width, height, left, right, top, bottom } = STATISTICS_CHART_LAYOUT
  const plotWidth = width - left - right
  const plotHeight = height - top - bottom
  const baseline = top + plotHeight
  const maximum = chartMaximum(values)
  const slot = values.length === 0 ? plotWidth : plotWidth / values.length
  const barWidth = Math.min(44, Math.max(4, slot * 0.62))
  const bars = values.map((value, index) => {
    const barHeight = chartScale(value, maximum, plotHeight)
    return {
      x: left + index * slot + (slot - barWidth) / 2,
      y: baseline - barHeight,
      width: barWidth,
      height: barHeight,
    }
  })
  const ticks = [0, maximum / 2, maximum].map((value) => ({
    value,
    y: baseline - chartScale(value, maximum, plotHeight),
    label: chartTickLabel(value),
  }))
  return { bars, ticks, baseline, maximum }
}

export const CALENDAR_CELL_SIZE = 14
export const CALENDAR_CELL_GAP = 2
export const CALENDAR_PADDING = 10
export const MINIMUM_HEATMAP_COLUMNS = 48

export type CalendarCellGeometry = { date: string; flights: number; x: number; y: number; level: number }

function weekdayOffset(date: string): number {
  const parsed = new Date(`${date}T00:00:00Z`)
  if (Number.isNaN(parsed.getTime())) return 0
  return (parsed.getUTCDay() + 6) % 7
}

export function calendarHeatmapGeometry(daily: StatisticsDailyEntry[]): {
  width: number
  height: number
  cells: CalendarCellGeometry[]
} {
  let maximum = 0
  for (const entry of daily) {
    if (Number.isFinite(entry.flights) && entry.flights > maximum) maximum = entry.flights
  }
  const offset = daily.length === 0 ? 0 : weekdayOffset(daily[0].date)
  const step = CALENDAR_CELL_SIZE + CALENDAR_CELL_GAP
  const columns = Math.max(MINIMUM_HEATMAP_COLUMNS, Math.ceil((offset + daily.length) / 7))
  const cells = daily.map((entry, index) => {
    const slot = offset + index
    const flights = Number.isFinite(entry.flights) ? Math.max(0, entry.flights) : 0
    const level = maximum === 0 || flights === 0 ? 0 : Math.min(4, Math.ceil((flights / maximum) * 4))
    return {
      date: entry.date,
      flights,
      x: CALENDAR_PADDING + Math.floor(slot / 7) * step,
      y: CALENDAR_PADDING + (slot % 7) * step,
      level,
    }
  })
  return {
    width: CALENDAR_PADDING * 2 + columns * step,
    height: CALENDAR_PADDING * 2 + 7 * step,
    cells,
  }
}
