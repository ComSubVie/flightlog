import type { BatteryResponse, PilotResponse, UserRole } from '../../api/types'

export function pilotsUserCanManage(pilots: PilotResponse[], userId: number | undefined, role: UserRole | null): PilotResponse[] {
  if (role === 'ADMIN') return pilots
  if (role !== 'PILOT' || userId === undefined) return []
  return pilots.filter((pilot) => pilot.managerIds?.includes(userId))
}

export function activeBatteriesForPilot(batteries: BatteryResponse[], pilotId: number): BatteryResponse[] {
  return batteries.filter((battery) =>
    battery.pilots?.some((pilot) => pilot.id === pilotId) && battery.status === 'ACTIVE')
}

export function toBatteryIds(selectedIds: string[]): number[] {
  return [...new Set(selectedIds.map(Number).filter((id) => Number.isInteger(id) && id > 0))]
}