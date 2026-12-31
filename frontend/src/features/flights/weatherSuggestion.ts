import { ref } from 'vue'
import { ApiError } from '../../api/client'
import type { WeatherSuggestionResponse } from '../../api/types'
import { flightlogApi } from '../../services/flightlogApi'

export const WEATHER_SUGGESTION_BUTTON_LABEL = 'Use weather suggestion'
export const WEATHER_SUGGESTION_MISSING_MESSAGE = 'Select an airfield and takeoff time first.'
export const WEATHER_SUGGESTION_UNAVAILABLE_MESSAGE =
  'No weather suggestion available. Enter weather values manually.'

export type WeatherSuggestionOutcome = 'available' | 'unavailable' | 'invalid' | 'error' | 'stale'

export type WeatherSuggestionDraft = {
  temperatureCelsius: string | number
  windSpeedKmh: string | number
  windGustKmh: string | number
  windDirectionDegrees: string | number
  airPressureHpa: string | number
  humidityPercent: string | number
  sunDurationSeconds: string | number
  weatherCategory: string
}

export type WeatherSuggestionInput = {
  airfieldId?: unknown
  takeoffAt?: unknown
}

export function weatherSuggestionTarget(
  input: WeatherSuggestionInput,
): { airfieldId: number; takeoffAt: string } | null {
  const airfieldId = typeof input.airfieldId === 'number' ? input.airfieldId : Number(input.airfieldId)
  if (!Number.isInteger(airfieldId) || airfieldId <= 0) return null
  if (typeof input.takeoffAt !== 'string' || input.takeoffAt.trim() === '') return null
  const date = new Date(input.takeoffAt)
  if (Number.isNaN(date.valueOf())) return null
  return { airfieldId, takeoffAt: date.toISOString() }
}

export function weatherSuggestionMessage(suggestion: WeatherSuggestionResponse): string {
  const station = suggestion.stationName ?? suggestion.weatherCategoryStationName ?? ''
  return `Weather suggestion from ${station}. You can edit the values before saving.`
}

export function applyWeatherSuggestion(
  draft: WeatherSuggestionDraft,
  suggestion: WeatherSuggestionResponse,
): void {
  draft.temperatureCelsius = suggestion.temperatureCelsius == null ? '' : String(suggestion.temperatureCelsius)
  draft.windSpeedKmh = suggestion.windSpeedKmh == null ? '' : String(suggestion.windSpeedKmh)
  draft.windGustKmh = suggestion.windGustKmh == null ? '' : String(suggestion.windGustKmh)
  draft.windDirectionDegrees = suggestion.windDirectionDegrees == null
    ? '' : String(suggestion.windDirectionDegrees)
  draft.airPressureHpa = suggestion.airPressureHpa == null ? '' : String(suggestion.airPressureHpa)
  draft.humidityPercent = suggestion.humidityPercent == null ? '' : String(suggestion.humidityPercent)
  draft.sunDurationSeconds = suggestion.sunDurationSeconds == null ? ''
    : String(suggestion.sunDurationSeconds)
  draft.weatherCategory = suggestion.weatherCategory ?? ''
}

export function useWeatherSuggestion() {
  const pending = ref(false)
  const message = ref('')
  const alertMessage = ref('')
  let generation = 0

  function invalidate(): void {
    generation++
    pending.value = false
    message.value = ''
    alertMessage.value = ''
  }

  async function request(
    input: WeatherSuggestionInput,
    apply: (suggestion: WeatherSuggestionResponse) => void,
  ): Promise<WeatherSuggestionOutcome> {
    const target = weatherSuggestionTarget(input)
    if (!target) {
      pending.value = false
      alertMessage.value = ''
      message.value = WEATHER_SUGGESTION_MISSING_MESSAGE
      return 'invalid'
    }
    const operation = ++generation
    pending.value = true
    message.value = ''
    alertMessage.value = ''
    try {
      const suggestion = await flightlogApi.weather.suggestion(target)
      if (operation !== generation) return 'stale'
      if (!suggestion.available) {
        message.value = WEATHER_SUGGESTION_UNAVAILABLE_MESSAGE
        return 'unavailable'
      }
      apply(suggestion)
      message.value = weatherSuggestionMessage(suggestion)
      return 'available'
    } catch (cause) {
      if (operation !== generation) return 'stale'
      alertMessage.value = cause instanceof ApiError ? cause.message : 'Unable to request a weather suggestion.'
      return 'error'
    } finally {
      if (operation === generation) pending.value = false
    }
  }

  return { pending, message, alertMessage, request, invalidate }
}
