import type {
  AirfieldResponse,
  BatteryResponse,
  FlightResponse,
  ModelResponse,
} from '../../api/types'
import { activeBatteriesForPilot } from './flightRules'

export type FlightCopyBatteryConnectionMode = '' | 'SERIES' | 'PARALLEL'

export type FlightCopyValues = {
  modelId: number
  airfieldId: number
  batteryIds: string[]
  batteryConnectionMode: FlightCopyBatteryConnectionMode
  takeoffAt: string
  durationSeconds: number
  takeoffLandingCount: number
  event: string
  purpose: string
  weather: string
  temperatureCelsius: number | ''
  windSpeedKmh: number | ''
  windGustKmh: number | ''
  windDirectionDegrees: number | ''
  airPressureHpa: number | ''
  humidityPercent: number | ''
  sunDurationSeconds: number | ''
  weatherCategory: string
  energyUsedWh: number | ''
  fuelUsedMl: number | ''
  motorRunTimeSeconds: number | ''
}

export type FlightCopyOptions = {
  pilotId: number
  models: ModelResponse[]
  airfields: AirfieldResponse[]
  batteries: BatteryResponse[]
}

export type FlightCopyResult = {
  values: FlightCopyValues
  message: string
}

export function localDateTimeInputValue(now: Date = new Date()): string {
  return new Date(now.valueOf() - now.getTimezoneOffset() * 60_000)
    .toISOString()
    .slice(0, 16)
}

function contextNumber(value: number | null | undefined): number | '' {
  return value == null ? '' : value
}

export function flightCopyValues(
  source: FlightResponse,
  options: FlightCopyOptions,
): FlightCopyResult {
  const modelCopied = options.models.some((model) => model.id === source.modelId)
  const airfieldCopied = source.airfieldId != null
    && options.airfields.some((field) => field.id === source.airfieldId)
  const availableBatteryIds = new Set(
    activeBatteriesForPilot(options.batteries, options.pilotId).map((battery) => battery.id),
  )
  const sourceBatteryIds = Array.isArray(source.batteryIds)
    ? [...new Set(source.batteryIds)]
    : []
  const batteryIds = sourceBatteryIds
    .filter((id) => availableBatteryIds.has(id))
    .map((id) => String(id))
  const batteriesCopied = batteryIds.length === sourceBatteryIds.length
  const mode = batteryIds.length >= 2 ? (source.batteryConnectionMode ?? '') : ''
  const missing: string[] = []
  if (!modelCopied) missing.push('model')
  if (!airfieldCopied) missing.push('airfield')
  if (!batteriesCopied) missing.push('batteries')
  const values: FlightCopyValues = {
    modelId: modelCopied ? source.modelId : 0,
    airfieldId: airfieldCopied && source.airfieldId != null ? source.airfieldId : 0,
    batteryIds,
    batteryConnectionMode: mode,
    takeoffAt: localDateTimeInputValue(),
    durationSeconds: source.durationSeconds,
    takeoffLandingCount: source.takeoffLandingCount,
    event: '',
    purpose: source.purpose ?? '',
    weather: source.weather ?? '',
    temperatureCelsius: contextNumber(source.temperatureCelsius),
    windSpeedKmh: contextNumber(source.windSpeedKmh),
    windGustKmh: contextNumber(source.windGustKmh),
    windDirectionDegrees: contextNumber(source.windDirectionDegrees),
    airPressureHpa: contextNumber(source.airPressureHpa),
    humidityPercent: contextNumber(source.humidityPercent),
    sunDurationSeconds: contextNumber(source.sunDurationSeconds),
    weatherCategory: source.weatherCategory ?? '',
    energyUsedWh: contextNumber(source.energyUsedWh),
    fuelUsedMl: contextNumber(source.fuelUsedMl),
    motorRunTimeSeconds: contextNumber(source.motorRunTimeSeconds),
  }
  const message = missing.length === 0
    ? 'Copied the flight. Review the draft before saving.'
    : `Copied the flight. Could not copy: ${missing.join(', ')}. Review the draft before saving.`
  return { values, message }
}
