import { describe, expect, it } from 'vitest'
import {
  cellResistanceValues, createCellResistanceDraft, createCellVoltageDraft, validateCellResistances,
  validateCellVoltages,
} from './chargeDraft'

describe('battery charge voltage draft', () => {
  it('creates exactly one empty voltage control per battery cell', () => {
    expect(createCellVoltageDraft(4)).toEqual(['', '', '', ''])
  })

  describe('battery charge resistance draft', () => {
    it('creates one optional empty resistance control per battery cell', () => {
      expect(createCellResistanceDraft(3)).toEqual(['', '', ''])
    })

    it('maps all-blank input to no readings and accepts complete positive ordered values', () => {
      expect(cellResistanceValues(['', ' ', ''])).toBeNull()
      const readings = ['8.25', '9.5', '10.75']
      expect(validateCellResistances(readings, 3)).toBeNull()
      expect(cellResistanceValues(readings)).toEqual([8.25, 9.5, 10.75])
    })

    it('rejects partial, zero, negative, and non-finite resistance readings', () => {
      expect(validateCellResistances(['8.25', '', '10.75'], 3)).toContain('every cell')
      expect(validateCellResistances(['8.25', '0', '10.75'], 3)).toContain('greater than zero')
      expect(validateCellResistances(['8.25', '-1', '10.75'], 3)).toContain('greater than zero')
      expect(validateCellResistances(['8.25', 'Infinity', '10.75'], 3)).toContain('greater than zero')
    })
  })

  it('requires every cell voltage to be positive before submission', () => {
    expect(validateCellVoltages(['3.72', '3.71'], 3)).toContain('every cell')
    expect(validateCellVoltages(['3.72', '', '3.73'], 3)).toContain('every cell')
    expect(validateCellVoltages(['3.72', '0', '3.73'], 3)).toContain('greater than zero')
    expect(validateCellVoltages(['3.72', '3.71', '3.73'], 3)).toBeNull()
    expect(validateCellVoltages([3.72, 3.71, 3.73], 3)).toBeNull()
  })
})