import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type {
  AirfieldResponse,
  BatteryResponse,
  FlightResponse,
  ModelResponse,
} from '../../api/types'
import { flightCopyValues, localDateTimeInputValue } from './flightCopy'

const fixedNow = new Date('2026-12-29T22:15:30.000Z')

function modelOption(id: number): ModelResponse {
  return {
    id, pilots: [{ id: 3, name: 'Sam Pilot' }], name: `Model ${id}`, buildDate: null,
    status: 'READY', type: 'PLANE', imageUrl: '', batteryCompatibility: null,
    wingspanMm: null, lengthMm: null, weightGrams: null, manufacturer: null,
    sourceUrl: null, notes: null, flightCount: 0, totalDurationSeconds: 0,
  }
}

function airfieldOption(id: number): AirfieldResponse {
  return {
    id, name: `Airfield ${id}`, latitude: 47.1, longitude: 15.4, elevationMeters: null,
    types: ['CONVENTIONAL'], websiteUrl: null, madbId: null, ownerPilotId: null,
    visibility: 'PUBLIC', canEdit: false, aeroclub: null, flightCount: 0, lastFlightDate: null,
  }
}

function batteryOption(
  id: number,
  status: BatteryResponse['status'],
  pilotIds: number[],
): BatteryResponse {
  return {
    id, pilots: pilotIds.map((pilotId) => ({ id: pilotId, name: `Pilot ${pilotId}` })),
    name: `Battery ${id}`, cellCount: 3, capacity: 2200, cRating: null,
    chargeCRating: null, maxDischargeCRating: null, manufacturer: null, batteryType: null,
    cycles: null, purchaseDate: null, status, weightGrams: null,
    health: { score: null, status: 'UNKNOWN', trend: 'UNKNOWN' },
  }
}

function sourceFlight(overrides: Partial<FlightResponse> = {}): FlightResponse {
  return {
    id: 50, pilotId: 3, airfieldId: 9, modelId: 7, modelImageUrl: '/api/models/7/image',
    batteryIds: [11, 12], takeoffAt: '2025-04-03T08:45:00Z', durationSeconds: 640,
    takeoffLandingCount: 3, event: 'Original incident', batteryConnectionMode: 'PARALLEL',
    purpose: 'TRAINING', weather: 'Clear skies', temperatureCelsius: 21.5,
    windSpeedKmh: 12.25, windGustKmh: 18.5, windDirectionDegrees: 270,
    airPressureHpa: 1013.25, humidityPercent: 55.5, sunDurationSeconds: 124, weatherCategory: 'CLOUDY',
    energyUsedWh: 45.5, fuelUsedMl: 12.25, motorRunTimeSeconds: 125,
    ...overrides,
  }
}

beforeEach(() => {
  vi.useFakeTimers()
  vi.setSystemTime(fixedNow)
})

afterEach(() => {
  vi.useRealTimers()
})

describe('flight-copy-helper', () => {
  it('copies every context field, duration, count, mode, model, airfield, and active associated batteries with a current takeoff time and empty event', () => {
    const result = flightCopyValues(sourceFlight(), {
      pilotId: 3,
      models: [modelOption(7), modelOption(99)],
      airfields: [airfieldOption(9)],
      batteries: [
        batteryOption(11, 'ACTIVE', [3]),
        batteryOption(12, 'ACTIVE', [3]),
        batteryOption(13, 'ACTIVE', [3]),
      ],
    })

    expect(result.values).toEqual({
      modelId: 7,
      airfieldId: 9,
      batteryIds: ['11', '12'],
      batteryConnectionMode: 'PARALLEL',
      takeoffAt: localDateTimeInputValue(fixedNow),
      durationSeconds: 640,
      takeoffLandingCount: 3,
      event: '',
      purpose: 'TRAINING',
      weather: 'Clear skies',
      temperatureCelsius: 21.5,
      windSpeedKmh: 12.25,
      windGustKmh: 18.5,
      windDirectionDegrees: 270,
      airPressureHpa: 1013.25,
      humidityPercent: 55.5,
      sunDurationSeconds: 124,
      weatherCategory: 'CLOUDY',
      energyUsedWh: 45.5,
      fuelUsedMl: 12.25,
      motorRunTimeSeconds: 125,
    })
    expect(result.values.takeoffAt).toMatch(/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}$/u)
    expect(result.values.takeoffAt).not.toBe('2025-04-03T08:45')
    expect(result.values.takeoffAt).toBe(
      new Date(fixedNow.valueOf() - fixedNow.getTimezoneOffset() * 60_000)
        .toISOString()
        .slice(0, 16),
    )
    expect(result.message).toBe('Copied the flight. Review the draft before saving.')
  })

  it('drops unavailable model and airfield choices and reports them', () => {
    const result = flightCopyValues(
      sourceFlight({ modelId: 88, airfieldId: 77, batteryIds: [] }),
      {
        pilotId: 3,
        models: [modelOption(7)],
        airfields: [airfieldOption(9)],
        batteries: [batteryOption(11, 'ACTIVE', [3])],
      },
    )

    expect(result.values.modelId).toBe(0)
    expect(result.values.airfieldId).toBe(0)
    expect(result.values.batteryIds).toEqual([])
    expect(result.message).toBe(
      'Copied the flight. Could not copy: model, airfield. Review the draft before saving.',
    )
  })

  it('drops a null or unavailable airfield and names only airfield', () => {
    const nullAirfield = flightCopyValues(
      sourceFlight({ airfieldId: null, batteryIds: [] }),
      {
        pilotId: 3,
        models: [modelOption(7)],
        airfields: [airfieldOption(9)],
        batteries: [],
      },
    )
    expect(nullAirfield.values.airfieldId).toBe(0)
    expect(nullAirfield.message).toBe(
      'Copied the flight. Could not copy: airfield. Review the draft before saving.',
    )

    const unavailableAirfield = flightCopyValues(
      sourceFlight({ airfieldId: 77, batteryIds: [] }),
      {
        pilotId: 3,
        models: [modelOption(7)],
        airfields: [airfieldOption(9)],
        batteries: [],
      },
    )
    expect(unavailableAirfield.values.airfieldId).toBe(0)
    expect(unavailableAirfield.message).toBe(
      'Copied the flight. Could not copy: airfield. Review the draft before saving.',
    )
  })

  it('drops inactive and unassociated batteries, keeps the remaining selection, and reports batteries', () => {
    const result = flightCopyValues(
      sourceFlight({ batteryIds: [11, 12, 13], batteryConnectionMode: 'SERIES' }),
      {
        pilotId: 3,
        models: [modelOption(7)],
        airfields: [airfieldOption(9)],
        batteries: [
          batteryOption(11, 'ACTIVE', [3]),
          batteryOption(12, 'RETIRED', [3]),
          batteryOption(13, 'ACTIVE', [4]),
        ],
      },
    )

    expect(result.values.batteryIds).toEqual(['11'])
    expect(result.values.batteryConnectionMode).toBe('')
    expect(result.message).toBe(
      'Copied the flight. Could not copy: batteries. Review the draft before saving.',
    )
  })

  it('drops the connection mode when fewer than two batteries remain selected and keeps it with two', () => {
    const oneRemaining = flightCopyValues(
      sourceFlight({ batteryIds: [11, 12], batteryConnectionMode: 'SERIES' }),
      {
        pilotId: 3,
        models: [modelOption(7)],
        airfields: [airfieldOption(9)],
        batteries: [
          batteryOption(11, 'ACTIVE', [3]),
          batteryOption(12, 'RETIRED', [3]),
        ],
      },
    )
    expect(oneRemaining.values.batteryIds).toEqual(['11'])
    expect(oneRemaining.values.batteryConnectionMode).toBe('')

    const singleSource = flightCopyValues(
      sourceFlight({ batteryIds: [11], batteryConnectionMode: 'PARALLEL' }),
      {
        pilotId: 3,
        models: [modelOption(7)],
        airfields: [airfieldOption(9)],
        batteries: [batteryOption(11, 'ACTIVE', [3])],
      },
    )
    expect(singleSource.values.batteryConnectionMode).toBe('')

    const twoRemaining = flightCopyValues(
      sourceFlight({ batteryIds: [11, 12], batteryConnectionMode: 'PARALLEL' }),
      {
        pilotId: 3,
        models: [modelOption(7)],
        airfields: [airfieldOption(9)],
        batteries: [
          batteryOption(11, 'ACTIVE', [3]),
          batteryOption(12, 'ACTIVE', [3]),
        ],
      },
    )
    expect(twoRemaining.values.batteryIds).toEqual(['11', '12'])
    expect(twoRemaining.values.batteryConnectionMode).toBe('PARALLEL')
    expect(twoRemaining.message).toBe('Copied the flight. Review the draft before saving.')
  })

  it('uses blank draft values for every null context value', () => {
    const result = flightCopyValues(
      sourceFlight({
        event: null,
        purpose: null,
        weather: null,
        temperatureCelsius: null,
        windSpeedKmh: null,
        windGustKmh: null,
        windDirectionDegrees: null,
        airPressureHpa: null,
        humidityPercent: null,
        sunDurationSeconds: null,
        weatherCategory: null,
        energyUsedWh: null,
        fuelUsedMl: null,
        motorRunTimeSeconds: null,
      }),
      {
        pilotId: 3,
        models: [modelOption(7)],
        airfields: [airfieldOption(9)],
        batteries: [
          batteryOption(11, 'ACTIVE', [3]),
          batteryOption(12, 'ACTIVE', [3]),
        ],
      },
    )

    expect(result.values.event).toBe('')
    expect(result.values.purpose).toBe('')
    expect(result.values.weather).toBe('')
    expect(result.values.temperatureCelsius).toBe('')
    expect(result.values.windSpeedKmh).toBe('')
    expect(result.values.windGustKmh).toBe('')
    expect(result.values.windDirectionDegrees).toBe('')
    expect(result.values.airPressureHpa).toBe('')
    expect(result.values.humidityPercent).toBe('')
    expect(result.values.sunDurationSeconds).toBe('')
    expect(result.values.weatherCategory).toBe('')
    expect(result.values.energyUsedWh).toBe('')
    expect(result.values.fuelUsedMl).toBe('')
    expect(result.values.motorRunTimeSeconds).toBe('')
  })
})
