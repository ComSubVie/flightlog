export function createCellVoltageDraft(cellCount: number): string[] {
  return Array.from({ length: Math.max(0, cellCount) }, () => '')
}

export function validateCellVoltages(voltages: Array<string | number>, cellCount: number): string | null {
  if (voltages.length !== cellCount) return 'Enter a pre-charge voltage for every cell.'
  if (voltages.some((value) => String(value).trim() === '')) return 'Enter a pre-charge voltage for every cell.'
  if (voltages.some((value) => !Number.isFinite(Number(value)) || Number(value) <= 0)) {
    return 'Each cell voltage must be greater than zero.'
  }
  return null
}

export function createCellResistanceDraft(cellCount: number): string[] {
  return Array.from({ length: Math.max(0, cellCount) }, () => '')
}

export function validateCellResistances(resistances: Array<string | number>, cellCount: number): string | null {
  if (resistances.length !== cellCount) return 'Enter resistance for every cell or leave every cell blank.'
  const entered = resistances.map((value) => String(value).trim() !== '')
  if (entered.every((value) => !value)) return null
  if (entered.some((value) => !value)) return 'Enter resistance for every cell or leave every cell blank.'
  if (resistances.some((value) => !Number.isFinite(Number(value)) || Number(value) <= 0)) {
    return 'Each cell resistance must be greater than zero.'
  }
  return null
}

export function cellResistanceValues(resistances: Array<string | number>): number[] | null {
  if (resistances.every((value) => String(value).trim() === '')) return null
  return resistances.map(Number)
}
