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
  weightGrams: number | null
  weightUnknown: boolean
  parallelCellMismatch: boolean
  upperBoundViolation: boolean
  reasons: string[]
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
  const capacity = count === 0 ? null
    : mode === 'SERIES' ? Math.min(...batteries.map((battery) => battery.capacity))
      : mode === 'PARALLEL' ? batteries.reduce((sum, battery) => sum + battery.capacity, 0)
        : count === 1 ? batteries[0].capacity : null
  const weightUnknown = count > 0 && batteries.some((battery) => battery.weightGrams == null)
  const weightGrams = count > 0 && !weightUnknown
    ? batteries.reduce((sum, battery) => sum + (battery.weightGrams ?? 0), 0)
    : null
  const reasons: string[] = []
  if (count === 0) reasons.push('Select batteries if desired; no battery selection is permitted.')
  if (count > 1 && mode === null) reasons.push('Choose Series or Parallel for two or more batteries.')
  if (parallelCellMismatch) reasons.push('Parallel batteries must have the same cell count.')
  if (weightUnknown) reasons.push('Combined weight is unknown because at least one selected battery has no recorded weight.')

  const guideSet = Boolean(guide && Object.values(guide).some((bound) => bound != null))
  const upperBoundViolation = Boolean(guideSet && (
    (cells != null && guide?.maxCells != null && cells > guide.maxCells)
    || (capacity != null && guide?.maxCapacity != null && capacity > guide.maxCapacity)
    || (!weightUnknown && weightGrams != null && guide?.maxWeightGrams != null
      && weightGrams > guide.maxWeightGrams)
  ))
  const belowMinimum = Boolean(guideSet && (
    (cells != null && guide?.minCells != null && cells < guide.minCells)
    || (capacity != null && guide?.minCapacity != null && capacity < guide.minCapacity)
    || (!weightUnknown && weightGrams != null && guide?.minWeightGrams != null
      && weightGrams < guide.minWeightGrams)
  ))
  if (cells != null && guide?.minCells != null && cells < guide.minCells) reasons.push(`At least ${guide.minCells} cells are recommended.`)
  if (cells != null && guide?.maxCells != null && cells > guide.maxCells) reasons.push(`At most ${guide.maxCells} cells are recommended.`)
  if (capacity != null && guide?.minCapacity != null && capacity < guide.minCapacity) reasons.push(`Capacity is below ${guide.minCapacity} mAh.`)
  if (capacity != null && guide?.maxCapacity != null && capacity > guide.maxCapacity) reasons.push(`Capacity exceeds ${guide.maxCapacity} mAh.`)
  if (!weightUnknown && weightGrams != null && guide?.minWeightGrams != null && weightGrams < guide.minWeightGrams) reasons.push(`Combined weight is below ${guide.minWeightGrams} g.`)
  if (!weightUnknown && weightGrams != null && guide?.maxWeightGrams != null && weightGrams > guide.maxWeightGrams) reasons.push(`Combined weight exceeds ${guide.maxWeightGrams} g.`)
  if (weightUnknown && guide && (guide.minWeightGrams != null || guide.maxWeightGrams != null)) {
    reasons.push('The weight guide cannot be evaluated until every selected weight is known.')
  }

  let status: CompatibilityStatus
  if (parallelCellMismatch || upperBoundViolation || (final && belowMinimum)) status = 'INCOMPATIBLE'
  else if (count === 0 || (count > 1 && mode === null) || (!final && belowMinimum)) status = 'INCOMPLETE'
  else if (weightUnknown && guide && (guide.minWeightGrams != null || guide.maxWeightGrams != null)) status = 'UNKNOWN'
  else status = 'COMPATIBLE'
  return { status, cells, capacity, weightGrams, weightUnknown, parallelCellMismatch, upperBoundViolation, reasons }
}
