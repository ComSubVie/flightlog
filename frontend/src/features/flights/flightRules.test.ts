import { describe, expect, it } from 'vitest'
import type { BatteryResponse } from '../../api/types'
import { activeBatteriesForPilot, pilotsUserCanManage, toBatteryIds } from './flightRules'

describe('flight entry selections', () => {
  it('limits pilot users to assigned profiles but lets administrators manage all', () => {
    const pilots = [
      { id: 4, managerIds: [9] },
      { id: 5, managerIds: [10] },
    ]

    expect(pilotsUserCanManage(pilots, 9, 'PILOT').map((pilot) => pilot.id)).toEqual([4])
    expect(pilotsUserCanManage(pilots, 9, 'ADMIN')).toHaveLength(2)
    expect(pilotsUserCanManage(pilots, 9, 'VIEWER')).toEqual([])
  })

  it('excludes retired packs and keeps multiple active selections', () => {
    const batteries: BatteryResponse[] = [
      { id: 3, pilotId: 4, status: 'ACTIVE' },
      { id: 4, pilotId: 4, status: 'RETIRED' },
      { id: 5, pilotId: 6, status: 'ACTIVE' },
    ]

    expect(activeBatteriesForPilot(batteries, 4).map((battery) => battery.id)).toEqual([3])
    expect(toBatteryIds(['3', '5', '3', 'invalid'])).toEqual([3, 5])
  })
})