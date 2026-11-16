export type ConnectionMode = 'SERIES' | 'PARALLEL' | null
export type CompatibilityStatus = 'COMPATIBLE' | 'INCOMPLETE' | 'INCOMPATIBLE' | 'UNKNOWN'

export interface CombinationBattery {
  id: number
  cellCount: number
  capacity: number
  weightGrams?: number | null
}

export interface BatteryGuide {
  minCells?: number | null
  maxCells?: number | null
  minCapacity?: number | null
  maxCapacity?: number | null
  minWeightGrams?: number | null
  maxWeightGrams?: number | null
}

export interface CombinationResult {
  status: CompatibilityStatus
  cells: number | null
  capacity: number | null
  capacityExact: string | null
  weightGrams: number | null
  weightGramsExact: string | null
  weightUnknown: boolean
  parallelCellMismatch: boolean
  upperBoundViolation: boolean
  reasons: string[]
}

interface ExactDecimal {
  coefficient: bigint
  scale: number
}

function exactDecimal(value: number): ExactDecimal {
  const text = value.toString()
  const match = /^(-?)(\d+)(?:\.(\d*))?(?:e([+-]?\d+))?$/iu.exec(text)
  if (!match) throw new RangeError(`Unsupported decimal value: ${text}`)
  const fraction = match[3] ?? ''
  const exponent = Number(match[4] ?? 0)
  let coefficient = BigInt(`${match[1]}${match[2]}${fraction}`)
  let scale = fraction.length - exponent
  if (scale < 0) {
    coefficient *= 10n ** BigInt(-scale)
    scale = 0
  }
  while (scale > 0 && coefficient % 10n === 0n) {
    coefficient /= 10n
    scale--
  }
  return { coefficient, scale }
}

function alignedDecimals(left: ExactDecimal, right: ExactDecimal): [bigint, bigint] {
  const scale = Math.max(left.scale, right.scale)
  return [
    left.coefficient * 10n ** BigInt(scale - left.scale),
    right.coefficient * 10n ** BigInt(scale - right.scale),
  ]
}

function compareExactDecimal(left: ExactDecimal, right: ExactDecimal): number {
  const [a, b] = alignedDecimals(left, right)
  return a < b ? -1 : a > b ? 1 : 0
}

function sumExactDecimals(values: number[]): ExactDecimal {
  const decimals = values.map(exactDecimal)
  const scale = Math.max(...decimals.map((decimal) => decimal.scale))
  const coefficient = decimals.reduce((sum, decimal) =>
    sum + decimal.coefficient * 10n ** BigInt(scale - decimal.scale), 0n)
  let normalizedCoefficient = coefficient
  let normalizedScale = scale
  while (normalizedScale > 0 && normalizedCoefficient % 10n === 0n) {
    normalizedCoefficient /= 10n
    normalizedScale--
  }
  return { coefficient: normalizedCoefficient, scale: normalizedScale }
}

function exactDecimalText(decimal: ExactDecimal): string {
  const negative = decimal.coefficient < 0n
  const digits = (negative ? -decimal.coefficient : decimal.coefficient)
    .toString().padStart(decimal.scale + 1, '0')
  const text = decimal.scale === 0 ? digits
    : `${digits.slice(0, -decimal.scale)}.${digits.slice(-decimal.scale)}`
  return `${negative ? '-' : ''}${text}`
}

function decimalNumber(decimal: ExactDecimal): number {
  return Number(exactDecimalText(decimal))
}

function compareDecimal(left: ExactDecimal, right: number): number {
  return compareExactDecimal(left, exactDecimal(right))
}

function sumDecimals(values: number[]): ExactDecimal {
  if (values.length === 0) return { coefficient: 0n, scale: 0 }
  return sumExactDecimals(values)
}

export function evaluateBatteryCombination(
  batteries: CombinationBattery[],
  mode: ConnectionMode,
  guide: BatteryGuide | null | undefined,
  final = false,
): CombinationResult {
  const count = batteries.length
  const parallelCellMismatch = mode === 'PARALLEL'
    && count > 1
    && batteries.some((battery) => battery.cellCount !== batteries[0].cellCount)
  const cells = count === 0 ? null
    : mode === 'SERIES' ? batteries.reduce((sum, battery) => sum + battery.cellCount, 0)
      : mode === 'PARALLEL' && !parallelCellMismatch ? batteries[0].cellCount
        : count === 1 ? batteries[0].cellCount : null
  const capacityDecimal = count === 0 ? null
    : mode === 'SERIES' ? exactDecimal(Math.min(...batteries.map((battery) => battery.capacity)))
      : mode === 'PARALLEL' ? sumDecimals(batteries.map((battery) => battery.capacity))
        : count === 1 ? exactDecimal(batteries[0].capacity) : null
  const capacity = capacityDecimal === null ? null : decimalNumber(capacityDecimal)
  const weightUnknown = count > 0 && batteries.some((battery) => battery.weightGrams == null)
  const weightDecimal = count > 0 && !weightUnknown
    ? sumDecimals(batteries.map((battery) => battery.weightGrams ?? 0))
    : null
  const weightGrams = weightDecimal === null ? null : decimalNumber(weightDecimal)
  const reasons: string[] = []
  if (count === 0) reasons.push('Select batteries if desired; no battery selection is permitted.')
  if (count > 1 && mode === null) reasons.push('Choose Series or Parallel for two or more batteries.')
  if (parallelCellMismatch) reasons.push('Parallel batteries must have the same cell count.')
  if (weightUnknown) reasons.push('Combined weight is unknown because at least one selected battery has no recorded weight.')

  const guideSet = Boolean(guide && Object.values(guide).some((bound) => bound != null))
  const upperBoundViolation = Boolean(guideSet && (
    (cells != null && guide?.maxCells != null && cells > guide.maxCells)
    || (capacityDecimal != null && guide?.maxCapacity != null
      && compareDecimal(capacityDecimal, guide.maxCapacity) > 0)
    || (!weightUnknown && weightDecimal != null && guide?.maxWeightGrams != null
      && compareDecimal(weightDecimal, guide.maxWeightGrams) > 0)
  ))
  const belowMinimum = Boolean(guideSet && (
    (cells != null && guide?.minCells != null && cells < guide.minCells)
    || (capacityDecimal != null && guide?.minCapacity != null
      && compareDecimal(capacityDecimal, guide.minCapacity) < 0)
    || (!weightUnknown && weightDecimal != null && guide?.minWeightGrams != null
      && compareDecimal(weightDecimal, guide.minWeightGrams) < 0)
  ))
  if (cells != null && guide?.minCells != null && cells < guide.minCells) reasons.push(`At least ${guide.minCells} cells are recommended.`)
  if (cells != null && guide?.maxCells != null && cells > guide.maxCells) reasons.push(`At most ${guide.maxCells} cells are recommended.`)
  if (capacityDecimal != null && guide?.minCapacity != null
      && compareDecimal(capacityDecimal, guide.minCapacity) < 0) reasons.push(`Capacity is below ${guide.minCapacity} mAh.`)
  if (capacityDecimal != null && guide?.maxCapacity != null
      && compareDecimal(capacityDecimal, guide.maxCapacity) > 0) reasons.push(`Capacity exceeds ${guide.maxCapacity} mAh.`)
  if (!weightUnknown && weightDecimal != null && guide?.minWeightGrams != null
      && compareDecimal(weightDecimal, guide.minWeightGrams) < 0) reasons.push(`Combined weight is below ${guide.minWeightGrams} g.`)
  if (!weightUnknown && weightDecimal != null && guide?.maxWeightGrams != null
      && compareDecimal(weightDecimal, guide.maxWeightGrams) > 0) reasons.push(`Combined weight exceeds ${guide.maxWeightGrams} g.`)
  if (weightUnknown && guide && (guide.minWeightGrams != null || guide.maxWeightGrams != null)) {
    reasons.push('The weight guide cannot be evaluated until every selected weight is known.')
  }

  let status: CompatibilityStatus
  if (parallelCellMismatch || upperBoundViolation || (final && belowMinimum)) status = 'INCOMPATIBLE'
  else if (count === 0 || (count > 1 && mode === null) || (!final && belowMinimum)) status = 'INCOMPLETE'
  else if (weightUnknown && guide && (guide.minWeightGrams != null || guide.maxWeightGrams != null)) status = 'UNKNOWN'
  else status = 'COMPATIBLE'
  return {
    status,
    cells,
    capacity,
    capacityExact: capacityDecimal === null ? null : exactDecimalText(capacityDecimal),
    weightGrams,
    weightGramsExact: weightDecimal === null ? null : exactDecimalText(weightDecimal),
    weightUnknown,
    parallelCellMismatch,
    upperBoundViolation,
    reasons,
  }
}
