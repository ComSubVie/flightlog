import type { ModelType } from '../../api/types'

export function modelSizeLabel(type: ModelType | '' | null | undefined,
  options: { includeUnit?: boolean } = {}): string {
  const label = type === 'HELICOPTER' ? 'Rotor diameter' : 'Wingspan'
  return options.includeUnit ? `${label} (mm)` : label
}
