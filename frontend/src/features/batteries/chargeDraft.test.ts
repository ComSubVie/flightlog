import { describe, expect, it } from 'vitest'
import { createCellVoltageDraft, validateCellVoltages } from './chargeDraft'

describe('battery charge voltage draft', () => {
  it('creates exactly one empty voltage control per battery cell', () => {
    expect(createCellVoltageDraft(4)).toEqual(['', '', '', ''])
  })

  it('requires every cell voltage to be positive before submission', () => {
    expect(validateCellVoltages(['3.72', '3.71'], 3)).toContain('every cell')
    expect(validateCellVoltages(['3.72', '', '3.73'], 3)).toContain('every cell')
    expect(validateCellVoltages(['3.72', '0', '3.73'], 3)).toContain('greater than zero')
    expect(validateCellVoltages(['3.72', '3.71', '3.73'], 3)).toBeNull()
    expect(validateCellVoltages([3.72, 3.71, 3.73], 3)).toBeNull()
  })
})