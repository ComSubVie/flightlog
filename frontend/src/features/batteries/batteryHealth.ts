import type {
  BatteryHealthBatteryResponse,
  ChargeResponse,
} from '../../api/types'

export type BatteryHealthBattery = BatteryHealthBatteryResponse

export const BATTERY_HEALTH_CHART_TITLES = {
  preChargeVoltageByChargeLevel: 'Pre-charge voltage by charge level',
  overallPreChargeVoltageTrend: 'Overall pre-charge voltage trend',
  normalizedResistanceOverTime: 'Normalized resistance over time',
  normalizedResistanceDistribution: 'Normalized resistance distribution',
  cellVoltageDifferenceOverTime: 'Cell voltage difference over time',
  cellVoltageDifferenceDistribution: 'Cell voltage difference distribution',
  resistanceImbalanceOverTime: 'Resistance imbalance over time',
  perCellResistanceOverTime: 'Per-cell resistance over time',
  perCellVoltageDeviationOverTime: 'Per-cell voltage deviation over time',
  healthScoreOverTime: 'Health score over time',
} as const

export const BATTERY_HEALTH_CHART_LAYOUT = {
  width: 640,
  height: 300,
  left: 64,
  right: 24,
  top: 24,
  bottom: 58,
} as const

export const BATTERY_HEALTH_SERIES_COLORS = [
  '#1d4ed8',
  '#b91c1c',
  '#15803d',
  '#7e22ce',
  '#a16207',
  '#0e7490',
  '#be185d',
  '#4d7c0f',
] as const

export const BATTERY_HEALTH_DARK_SERIES_COLORS = [
  '#8ab4f8',
  '#f28b82',
  '#7ddc8a',
  '#c58af9',
  '#f2c46b',
  '#6fd6d6',
  '#f59ac2',
  '#b9d96a',
] as const

export type BatteryHealthTheme = 'light' | 'dark'

export function batteryHealthSeriesColors(theme: BatteryHealthTheme): readonly string[] {
  return theme === 'dark' ? BATTERY_HEALTH_DARK_SERIES_COLORS : BATTERY_HEALTH_SERIES_COLORS
}

export function batteryHealthSeriesColorVariable(colorIndex: number): string {
  return `var(--battery-health-series-${colorIndex + 1})`
}

export const BATTERY_HEALTH_MARKER_SHAPES = [
  'circle',
  'square',
  'triangle',
  'diamond',
  'cross',
] as const
export type BatteryHealthMarkerShape = typeof BATTERY_HEALTH_MARKER_SHAPES[number]

export const BATTERY_HEALTH_DASH_PATTERNS = ['', '6 4', '2 3', '10 3 2 3', '1 4'] as const

export const BATTERY_HEALTH_BOX_PATTERN_COUNT = 5

export interface BatteryHealthVisualIdentity {
  batteryId: number
  color: string
  colorIndex: number
  shape: BatteryHealthMarkerShape
  shapeIndex: number
  dash: string
  dashIndex: number
  boxPatternIndex: number
}

export function batteryHealthVisualIdentity(batteryId: number): BatteryHealthVisualIdentity {
  const index = Number.isFinite(batteryId) ? Math.abs(Math.trunc(batteryId)) : 0
  const colorIndex = index % BATTERY_HEALTH_SERIES_COLORS.length
  const shapeIndex = index % BATTERY_HEALTH_MARKER_SHAPES.length
  const dashIndex = index % BATTERY_HEALTH_DASH_PATTERNS.length
  return {
    batteryId,
    color: batteryHealthSeriesColorVariable(colorIndex),
    colorIndex,
    shape: BATTERY_HEALTH_MARKER_SHAPES[shapeIndex],
    shapeIndex,
    dash: BATTERY_HEALTH_DASH_PATTERNS[dashIndex],
    dashIndex,
    boxPatternIndex: index % BATTERY_HEALTH_BOX_PATTERN_COUNT,
  }
}

export const BATTERY_HEALTH_STATUS_FILTERS = ['ACTIVE', 'RETIRED', 'ALL'] as const
export type BatteryHealthStatusFilter = typeof BATTERY_HEALTH_STATUS_FILTERS[number]

export interface BatteryHealthFilters {
  status: BatteryHealthStatusFilter
  cellCount: string
  minCapacity: string
  maxCapacity: string
  name: string
}

export function defaultBatteryHealthFilters(): BatteryHealthFilters {
  return {
    status: 'ACTIVE',
    cellCount: 'ALL',
    minCapacity: '',
    maxCapacity: '',
    name: '',
  }
}

export interface BatteryHealthFilterErrors {
  minCapacity?: string
  maxCapacity?: string
  range?: string
}

function capacityValue(raw: string): { value: number | null; invalid: boolean } {
  const trimmed = raw.trim()
  if (trimmed === '') return { value: null, invalid: false }
  const parsed = Number(trimmed)
  if (!Number.isFinite(parsed) || parsed <= 0) return { value: null, invalid: true }
  return { value: parsed, invalid: false }
}

export function validateBatteryHealthFilters(filters: BatteryHealthFilters): BatteryHealthFilterErrors {
  const errors: BatteryHealthFilterErrors = {}
  const minimum = capacityValue(filters.minCapacity)
  const maximum = capacityValue(filters.maxCapacity)
  if (minimum.invalid) errors.minCapacity = 'Minimum capacity must be a positive finite number.'
  if (maximum.invalid) errors.maxCapacity = 'Maximum capacity must be a positive finite number.'
  if (!minimum.invalid && !maximum.invalid && minimum.value !== null && maximum.value !== null
    && minimum.value > maximum.value) {
    errors.range = 'Minimum capacity must not be greater than maximum capacity.'
  }
  return errors
}

export function hasBatteryHealthFilterErrors(errors: BatteryHealthFilterErrors): boolean {
  return Boolean(errors.minCapacity || errors.maxCapacity || errors.range)
}

export interface BatteryHealthFilterResult {
  errors: BatteryHealthFilterErrors
  matching: BatteryHealthBattery[]
}

export function filterBatteryHealthBatteries(
  batteries: BatteryHealthBattery[],
  filters: BatteryHealthFilters,
): BatteryHealthFilterResult {
  const errors = validateBatteryHealthFilters(filters)
  if (hasBatteryHealthFilterErrors(errors)) return { errors, matching: [] }
  const minimum = capacityValue(filters.minCapacity).value
  const maximum = capacityValue(filters.maxCapacity).value
  const query = filters.name.trim().toLowerCase()
  const cellCount = filters.cellCount === 'ALL' ? null : Number(filters.cellCount)
  const matching = batteries
    .filter((battery) => {
      if (filters.status !== 'ALL' && battery.status !== filters.status) return false
      if (cellCount !== null && (!Number.isInteger(cellCount) || battery.cellCount !== cellCount)) return false
      if (minimum !== null && battery.capacity < minimum) return false
      if (maximum !== null && battery.capacity > maximum) return false
      if (query && !battery.name.trim().toLowerCase().includes(query)) return false
      return true
    })
    .sort((left, right) => left.id - right.id)
  return { errors, matching }
}

export function batteryHealthCellCountOptions(batteries: BatteryHealthBattery[]): number[] {
  const counts = new Set<number>()
  for (const battery of batteries) {
    if (Number.isInteger(battery.cellCount) && battery.cellCount > 0) counts.add(battery.cellCount)
  }
  return [...counts].sort((left, right) => left - right)
}

export interface BatteryHealthSummaryData {
  score?: unknown
  status?: unknown
  trend?: unknown
}

export function batteryHealthSummary(value: unknown): BatteryHealthSummaryData | null {
  return value != null && typeof value === 'object' ? value as BatteryHealthSummaryData : null
}

export function isBatteryHealthKnown(value: unknown): boolean {
  const health = batteryHealthSummary(value)
  return health != null && health.status != null && health.status !== 'UNKNOWN' && health.score != null
}

export function batteryHealthStatusClass(value: unknown): string {
  const status = batteryHealthSummary(value)?.status
  if (status === 'FAIR') return 'status-warning'
  if (status === 'POOR') return 'status-danger'
  return ''
}

export function batteryHealthStatusText(value: unknown): string {
  const status = batteryHealthSummary(value)?.status
  if (status === 'GOOD') return 'Good'
  if (status === 'FAIR') return 'Fair'
  if (status === 'POOR') return 'Poor'
  return 'Unknown'
}

export function batteryHealthScoreText(value: unknown): string {
  const score = batteryHealthSummary(value)?.score
  return score == null ? '' : String(score)
}

export type BatteryHealthTrendKey = 'IMPROVING' | 'DECLINING' | 'STABLE' | 'UNKNOWN'

export function batteryHealthTrendKey(value: unknown): BatteryHealthTrendKey {
  const trend = batteryHealthSummary(value)?.trend
  return trend === 'IMPROVING' || trend === 'DECLINING' || trend === 'STABLE' ? trend : 'UNKNOWN'
}

export function batteryHealthTrendLabel(value: unknown): string {
  const key = batteryHealthTrendKey(value)
  if (key === 'IMPROVING') return 'Trend: Improving'
  if (key === 'DECLINING') return 'Trend: Declining'
  if (key === 'STABLE') return 'Trend: Stable'
  return 'Trend: Unknown'
}

function sum(values: number[]): number {
  return values.reduce((total, value) => total + value, 0)
}

function mean(values: number[]): number {
  return values.length === 0 ? 0 : sum(values) / values.length
}

export function utcDateLabelFromMs(milliseconds: number): string {
  const date = new Date(milliseconds)
  if (Number.isNaN(date.getTime())) return '—'
  return date.toISOString().slice(0, 10)
}

export function utcDateLabel(instant: string): string {
  const milliseconds = Date.parse(instant)
  return Number.isNaN(milliseconds) ? instant : utcDateLabelFromMs(milliseconds)
}

export function formatChartNumber(value: number): string {
  if (!Number.isFinite(value)) return '—'
  return Number.parseFloat(value.toFixed(6)).toString()
}

export interface BatteryChargeMetrics {
  chargeId: number
  chargedAt: string
  chargedAtMs: number
  dateLabel: string
  capacityCharged: number
  averagePreChargeCellVoltage: number
  chargeLevelPercent: number
  voltageDifference: number
  cellVoltageDeviation: number[]
  normalizedResistance: number | null
  resistanceImbalancePercent: number | null
  healthScore: number | null
}

export function computeBatteryChargeMetrics(
  battery: BatteryHealthBattery,
  charge: ChargeResponse,
): BatteryChargeMetrics {
  const voltages = charge.cellVoltages
  const average = mean(voltages)
  const voltageDifference = voltages.length === 0 ? 0 : Math.max(...voltages) - Math.min(...voltages)
  const cellVoltageDeviation = voltages.map((voltage) => voltage - average)
  let normalizedResistance: number | null = null
  let resistanceImbalancePercent: number | null = null
  const resistances = charge.cellResistances
  if (resistances && resistances.length > 0) {
    normalizedResistance = sum(resistances) * battery.capacity / 1000 / battery.cellCount
    const resistanceMean = mean(resistances)
    resistanceImbalancePercent = resistanceMean === 0
      ? null
      : (Math.max(...resistances) - Math.min(...resistances)) / resistanceMean * 100
  }
  return {
    chargeId: charge.id,
    chargedAt: charge.chargedAt,
    chargedAtMs: Date.parse(charge.chargedAt),
    dateLabel: utcDateLabel(charge.chargedAt),
    capacityCharged: charge.capacityCharged,
    averagePreChargeCellVoltage: average,
    chargeLevelPercent: charge.capacityCharged / battery.capacity * 100,
    voltageDifference,
    cellVoltageDeviation,
    normalizedResistance,
    resistanceImbalancePercent,
    healthScore: Number.isInteger(charge.healthScore) && Number.isFinite(charge.healthScore)
      ? charge.healthScore
      : null,
  }
}

export function batteryHealthChargeMetrics(battery: BatteryHealthBattery): BatteryChargeMetrics[] {
  return [...battery.charges]
    .sort((left, right) => Date.parse(left.chargedAt) - Date.parse(right.chargedAt) || left.id - right.id)
    .map((charge) => computeBatteryChargeMetrics(battery, charge))
}

export interface LinearTrendline {
  slope: number
  intercept: number
  start: { x: number; y: number }
  end: { x: number; y: number }
}

export interface ChartPoint {
  x: number
  y: number
  label: string
}

export interface ChartSeries {
  name: string
  batteryId?: number
  points: ChartPoint[]
  trendline: LinearTrendline | null
}

export interface BoxStatistics {
  min: number
  q1: number
  median: number
  q3: number
  max: number
  count: number
}

export interface ChartBox {
  name: string
  batteryId?: number
  stats: BoxStatistics
}

export function linearTrendline(points: Array<{ x: number; y: number }>): LinearTrendline | null {
  const finite = points.filter((point) => Number.isFinite(point.x) && Number.isFinite(point.y))
  if (finite.length < 2) return null
  if (new Set(finite.map((point) => point.x)).size < 2) return null
  const count = finite.length
  const meanX = finite.reduce((total, point) => total + point.x, 0) / count
  const meanY = finite.reduce((total, point) => total + point.y, 0) / count
  if (!Number.isFinite(meanX) || !Number.isFinite(meanY)) return null
  let sumXX = 0
  let sumXY = 0
  for (const point of finite) {
    const deltaX = point.x - meanX
    const deltaY = point.y - meanY
    sumXX += deltaX * deltaX
    sumXY += deltaX * deltaY
  }
  if (!Number.isFinite(sumXX) || !Number.isFinite(sumXY) || sumXX === 0) return null
  const slope = sumXY / sumXX
  const intercept = meanY - slope * meanX
  const minimumX = Math.min(...finite.map((point) => point.x))
  const maximumX = Math.max(...finite.map((point) => point.x))
  const start = { x: minimumX, y: meanY + slope * (minimumX - meanX) }
  const end = { x: maximumX, y: meanY + slope * (maximumX - meanX) }
  if (!Number.isFinite(slope) || !Number.isFinite(intercept)
    || !Number.isFinite(start.y) || !Number.isFinite(end.y)) {
    return null
  }
  return { slope, intercept, start, end }
}

export function boxStatistics(values: number[]): BoxStatistics | null {
  const sorted = values.filter(Number.isFinite).sort((left, right) => left - right)
  if (sorted.length === 0) return null
  const quantile = (probability: number) => {
    const index = (sorted.length - 1) * probability
    const lower = Math.floor(index)
    const upper = Math.ceil(index)
    const fraction = index - lower
    return sorted[lower] + (sorted[upper] - sorted[lower]) * fraction
  }
  return {
    min: sorted[0],
    q1: quantile(0.25),
    median: quantile(0.5),
    q3: quantile(0.75),
    max: sorted[sorted.length - 1],
    count: sorted.length,
  }
}

export interface ChartDomain {
  min: number
  max: number
}

export function chartDomain(values: number[]): ChartDomain {
  const finite = values.filter(Number.isFinite)
  if (finite.length === 0) return { min: 0, max: 1 }
  let minimum = Math.min(...finite)
  let maximum = Math.max(...finite)
  if (minimum === maximum) {
    minimum -= 1
    maximum += 1
  }
  return { min: minimum, max: maximum }
}

export function scaleChartValue(
  value: number,
  domain: ChartDomain,
  start: number,
  end: number,
): number {
  const midpoint = (start + end) / 2
  if (!Number.isFinite(value) || !Number.isFinite(domain.min) || !Number.isFinite(domain.max)) {
    return Number.isFinite(midpoint) ? midpoint : 0
  }
  const span = domain.max - domain.min
  if (!Number.isFinite(span) || span <= 0) return midpoint
  const mapped = start + ((value - domain.min) / span) * (end - start)
  return Number.isFinite(mapped) ? mapped : midpoint
}

export function createChartScale(values: number[], start: number, end: number) {
  const domain = chartDomain(values)
  return {
    domain,
    map: (value: number) => scaleChartValue(value, domain, start, end),
  }
}

type NumericMetric = 'normalizedResistance' | 'resistanceImbalancePercent'
  | 'voltageDifference' | 'averagePreChargeCellVoltage'

export function batteryHealthSeries(
  batteries: BatteryHealthBattery[],
  options: { x: 'time' | 'chargeLevel'; y: NumericMetric; includeTrendline?: boolean },
): ChartSeries[] {
  return [...batteries]
    .sort((left, right) => left.id - right.id)
    .map((battery) => {
      const points: ChartPoint[] = []
      for (const metrics of batteryHealthChargeMetrics(battery)) {
        const x = options.x === 'time' ? metrics.chargedAtMs : metrics.chargeLevelPercent
        const label = options.x === 'time' ? metrics.dateLabel : formatChartNumber(x)
        let y: number | null
        if (options.y === 'averagePreChargeCellVoltage') y = metrics.averagePreChargeCellVoltage
        else if (options.y === 'voltageDifference') y = metrics.voltageDifference
        else if (options.y === 'normalizedResistance') y = metrics.normalizedResistance
        else y = metrics.resistanceImbalancePercent
        if (y === null || !Number.isFinite(x) || !Number.isFinite(y)) continue
        points.push({ x, y, label })
      }
      return {
        name: battery.name,
        batteryId: battery.id,
        points,
        trendline: options.includeTrendline === false ? null : linearTrendline(points),
      }
    })
    .filter((series) => series.points.length > 0)
}

export function batteryHealthScoreSeries(batteries: BatteryHealthBattery[]): ChartSeries[] {
  return [...batteries]
    .sort((left, right) => left.id - right.id)
    .map((battery) => {
      const points: ChartPoint[] = []
      for (const metrics of batteryHealthChargeMetrics(battery)) {
        if (metrics.healthScore === null || !Number.isFinite(metrics.chargedAtMs)) continue
        points.push({
          x: metrics.chargedAtMs,
          y: metrics.healthScore,
          label: metrics.dateLabel,
        })
      }
      return {
        name: battery.name,
        batteryId: battery.id,
        points,
        trendline: linearTrendline(points),
      }
    })
    .filter((series) => series.points.length > 0)
}

export function overallLinearTrendline(series: ChartSeries[]): LinearTrendline | null {
  return linearTrendline(series.flatMap((item) => item.points))
}

export function batteryHealthBoxSeries(
  batteries: BatteryHealthBattery[],
  metric: 'normalizedResistance' | 'voltageDifference',
): ChartBox[] {
  return [...batteries]
    .sort((left, right) => left.id - right.id)
    .map((battery): ChartBox | null => {
      const values = batteryHealthChargeMetrics(battery)
        .map((metrics) => metric === 'normalizedResistance'
          ? metrics.normalizedResistance
          : metrics.voltageDifference)
        .filter((value): value is number => value !== null && Number.isFinite(value))
      const stats = boxStatistics(values)
      return stats ? { name: battery.name, batteryId: battery.id, stats } : null
    })
    .filter((box): box is ChartBox => box !== null)
}

function sortedCharges(battery: BatteryHealthBattery): ChargeResponse[] {
  return [...battery.charges]
    .sort((left, right) => Date.parse(left.chargedAt) - Date.parse(right.chargedAt) || left.id - right.id)
}

export function perCellResistanceSeries(battery: BatteryHealthBattery): ChartSeries[] {
  const cellCount = Math.max(0, battery.cellCount)
  const charges = sortedCharges(battery)
  return Array.from({ length: cellCount }, (_, cellIndex) => {
    const points: ChartPoint[] = []
    for (const charge of charges) {
      const resistances = charge.cellResistances
      if (!resistances || resistances.length <= cellIndex) continue
      const value = resistances[cellIndex]
      if (!Number.isFinite(value)) continue
      points.push({
        x: Date.parse(charge.chargedAt),
        y: value,
        label: utcDateLabel(charge.chargedAt),
      })
    }
    return {
      name: `Cell ${cellIndex + 1}`,
      points,
      trendline: linearTrendline(points),
    }
  }).filter((series) => series.points.length > 0)
}

export function perCellVoltageDeviationSeries(battery: BatteryHealthBattery): ChartSeries[] {
  const cellCount = Math.max(0, battery.cellCount)
  const metrics = batteryHealthChargeMetrics(battery)
  return Array.from({ length: cellCount }, (_, cellIndex) => {
    const points: ChartPoint[] = metrics
      .filter((item) => cellIndex < item.cellVoltageDeviation.length
        && Number.isFinite(item.cellVoltageDeviation[cellIndex]))
      .map((item) => ({
        x: item.chargedAtMs,
        y: item.cellVoltageDeviation[cellIndex],
        label: item.dateLabel,
      }))
    return {
      name: `Cell ${cellIndex + 1}`,
      points,
      trendline: linearTrendline(points),
    }
  }).filter((series) => series.points.length > 0)
}
