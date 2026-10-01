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
