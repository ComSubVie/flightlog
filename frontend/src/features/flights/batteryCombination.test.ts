import { describe, expect, it } from 'vitest'
import { evaluateBatteryCombination } from './batteryCombination'

const first = { id: 1, cellCount: 3, capacity: 2200, weightGrams: 180 }
const second = { id: 2, cellCount: 3, capacity: 2200, weightGrams: 190 }

describe('battery compatibility arithmetic', () => {
  it('calculates independent series and parallel values, including the minimum series capacity', () => {
    expect(evaluateBatteryCombination([first, { ...second, capacity: 1800 }], 'SERIES', null))
      .toMatchObject({ cells: 6, capacity: 1800, weightGrams: 370, status: 'COMPATIBLE' })
    expect(evaluateBatteryCombination([first, second], 'PARALLEL', null))
      .toMatchObject({ cells: 3, capacity: 4400, weightGrams: 370, status: 'COMPATIBLE' })
  })

  it('marks empty and partial assemblies incomplete but permits a single pack without a mode', () => {
    expect(evaluateBatteryCombination([], null, { minCells: 6 })).toMatchObject({ status: 'INCOMPLETE' })
    expect(evaluateBatteryCombination([first], null, { minCells: 6 })).toMatchObject({
      cells: 3, capacity: 2200, status: 'INCOMPLETE',
    })
    expect(evaluateBatteryCombination([first], null, null)).toMatchObject({
      cells: 3, capacity: 2200, status: 'COMPATIBLE',
    })
  })

  it('requires an explicit multi-pack mode and rejects unequal parallel cell counts', () => {
    expect(evaluateBatteryCombination([first, second], null, null).status).toBe('INCOMPLETE')
    expect(evaluateBatteryCombination([first, { ...second, cellCount: 4 }], 'PARALLEL', null))
      .toMatchObject({ status: 'INCOMPATIBLE', cells: null, parallelCellMismatch: true })
  })

  it('uses inclusive bounds and catches just-outside values in every dimension', () => {
    const guide = { minCells: 6, maxCells: 6, minCapacity: 4400, maxCapacity: 4400,
      minWeightGrams: 370, maxWeightGrams: 370 }
    expect(evaluateBatteryCombination([first, second], 'SERIES', guide, true).status).toBe('INCOMPATIBLE')
    expect(evaluateBatteryCombination([first, second], 'PARALLEL', guide, true).status).toBe('INCOMPATIBLE')
    expect(evaluateBatteryCombination([first, second], 'PARALLEL',
      { ...guide, minCells: 4 }, true).status).toBe('INCOMPATIBLE')
    expect(evaluateBatteryCombination([first, second], 'PARALLEL',
      { ...guide, maxCells: 2 }, true).upperBoundViolation).toBe(true)
    expect(evaluateBatteryCombination([first, second], 'PARALLEL',
      { ...guide, minCapacity: 4401 }, true).status).toBe('INCOMPATIBLE')
    expect(evaluateBatteryCombination([first, second], 'PARALLEL',
      { ...guide, maxCapacity: 4399 }, true).status).toBe('INCOMPATIBLE')
    expect(evaluateBatteryCombination([first, second], 'PARALLEL',
      { ...guide, minWeightGrams: 371 }, true).status).toBe('INCOMPATIBLE')
    expect(evaluateBatteryCombination([first, second], 'PARALLEL',
      { ...guide, maxWeightGrams: 369 }, true).status).toBe('INCOMPATIBLE')
  })

  it('treats each bound independently and accepts exact equality', () => {
    const parallel = [first, second]
    const exact = { minCells: 3, maxCells: 3, minCapacity: 4400, maxCapacity: 4400,
      minWeightGrams: 370, maxWeightGrams: 370 }
    expect(evaluateBatteryCombination(parallel, 'PARALLEL', exact, true))
      .toMatchObject({ status: 'COMPATIBLE', cells: 3, capacity: 4400, weightGrams: 370 })

    for (const guide of [
      { minCells: 3 }, { maxCells: 3 }, { minCapacity: 4400 }, { maxCapacity: 4400 },
      { minWeightGrams: 370 }, { maxWeightGrams: 370 },
    ]) {
      expect(evaluateBatteryCombination(parallel, 'PARALLEL', guide, true))
        .toMatchObject({ status: 'COMPATIBLE', cells: 3, capacity: 4400, weightGrams: 370 })
    }
    expect(evaluateBatteryCombination(parallel, 'PARALLEL', null, true))
      .toMatchObject({ status: 'COMPATIBLE', cells: 3, capacity: 4400 })
  })

  it('recomputes mode arithmetic without losing single- or zero-pack semantics', () => {
    expect(evaluateBatteryCombination([], 'SERIES', null, true))
      .toMatchObject({ status: 'INCOMPLETE', cells: null, capacity: null, weightGrams: null })
    expect(evaluateBatteryCombination([first], 'PARALLEL', null, true))
      .toMatchObject({ status: 'COMPATIBLE', cells: 3, capacity: 2200, weightGrams: 180 })
    expect(evaluateBatteryCombination([first, second], 'SERIES',
      { minCells: 6, minCapacity: 2200, minWeightGrams: 370 }, true))
      .toMatchObject({ status: 'COMPATIBLE', cells: 6, capacity: 2200, weightGrams: 370 })
    expect(evaluateBatteryCombination([first, second], 'PARALLEL',
      { minCells: 3, minCapacity: 4400, minWeightGrams: 370 }, true))
      .toMatchObject({ status: 'COMPATIBLE', cells: 3, capacity: 4400, weightGrams: 370 })
  })

  it('does not partially compare known weights when any selected weight is unknown', () => {
    const result = evaluateBatteryCombination([first, { ...second, weightGrams: null }], 'SERIES',
      { minWeightGrams: 1000, maxWeightGrams: 200 }, true)
    expect(result).toMatchObject({ status: 'UNKNOWN', weightUnknown: true, weightGrams: null,
      upperBoundViolation: false })
    expect(result.reasons.join(' ')).toContain('cannot be evaluated')
  })

  it('keeps cell and capacity failures visible when weight is unknown', () => {
    expect(evaluateBatteryCombination([first, { ...second, weightGrams: null }], 'PARALLEL',
      { maxCells: 2, maxCapacity: 4000, maxWeightGrams: 1 }, true).status).toBe('INCOMPATIBLE')
  })
})
