import { describe, expect, it } from 'vitest'
import type { BatteryResponse, PilotResponse } from '../../api/types'
import { activeBatteriesForPilot, pilotsUserCanManage, toBatteryIds } from './flightRules'

const battery = (id: number, pilotId: number, status: BatteryResponse['status']): BatteryResponse => ({
  id,
  pilots: [{ id: pilotId, name: `Pilot ${pilotId}` }],
  name: `Pack ${id}`,
  cellCount: 4,
  capacity: 1500,
  cRating: 25,
  chargeCRating: null,
  maxDischargeCRating: null,
  manufacturer: null,
  batteryType: null,
  cycles: 0,
  purchaseDate: '2026-01-01',
  status,
  weightGrams: null,
  health: { score: null, status: 'UNKNOWN', trend: 'UNKNOWN' },
})

describe('flight entry selections', () => {
  it('limits pilot users to assigned profiles but lets administrators manage all', () => {
    const pilots: PilotResponse[] = [
      { id: 4, name: 'Ada', description: null, registration: null, managerIds: [9], imageUrl: '/api/pilots/4/image', flightCount: 0, totalDurationSeconds: 0, lastFlightDate: null },
      { id: 5, name: 'Bo', description: null, registration: null, managerIds: [10], imageUrl: '/api/pilots/5/image', flightCount: 3, totalDurationSeconds: 3725, lastFlightDate: '2025-02-03' },
    ]

    expect(pilotsUserCanManage(pilots, 9, 'PILOT').map((pilot) => pilot.id)).toEqual([4])
    expect(pilotsUserCanManage(pilots, 9, 'ADMIN')).toHaveLength(2)
    expect(pilotsUserCanManage(pilots, 9, 'VIEWER')).toEqual([])
  })

  it('excludes retired packs and keeps multiple active selections', () => {
    const batteries: BatteryResponse[] = [
      battery(3, 4, 'ACTIVE'),
      battery(4, 4, 'RETIRED'),
      battery(5, 6, 'ACTIVE'),
    ]

    const shared = { ...battery(6, 4, 'ACTIVE'), pilots: [{ id: 4, name: 'Pilot 4' }, { id: 6, name: 'Pilot 6' }] }
    expect(activeBatteriesForPilot([...batteries, shared], 4).map((battery) => battery.id)).toEqual([3, 6])
    expect(activeBatteriesForPilot([...batteries, shared], 6).map((battery) => battery.id)).toEqual([5, 6])
    expect(toBatteryIds(['3', '5', '3', 'invalid'])).toEqual([3, 5])
  })
})