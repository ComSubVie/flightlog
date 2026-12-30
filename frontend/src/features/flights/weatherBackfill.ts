import { ref } from 'vue'
import { ApiError } from '../../api/client'
import type { FlightWeatherBackfillResponse } from '../../api/types'
import { flightlogApi } from '../../services/flightlogApi'

export const WEATHER_BACKFILL_BUTTON_LABEL = 'Fill missing flight weather'
export const WEATHER_BACKFILL_DIALOG_TITLE = 'Fill missing flight weather?'
export const WEATHER_BACKFILL_CONFIRM_LABEL = 'Fill weather values'
export const WEATHER_BACKFILL_CANCEL_LABEL = 'Cancel'
export const WEATHER_BACKFILL_EMPTY_MESSAGE = 'No flights are missing weather values.'
export const WEATHER_BACKFILL_RATE_LIMIT_MESSAGE =
  'The weather service rate limit stopped the run; retry later for the remaining flights.'

export type WeatherBackfillPreviewOutcome = 'confirm' | 'empty' | 'error' | 'stale'
export type WeatherBackfillApplyOutcome = 'success' | 'error' | 'stale'

export function weatherBackfillDialogDescription(count: number): string {
  return `Fill missing weather values for ${count} flights? The backend requests a weather suggestion for each `
    + 'flight, fills only null fields, and keeps existing values unchanged. The Geosphere service is '
    + 'rate-limited, so the run can stop early and leave some flights unchanged.'
}

export function weatherBackfillSuccessMessage(result: FlightWeatherBackfillResponse): string {
  const base = `Updated ${result.updatedCount} of ${result.candidateCount} flights; `
    + `${result.skippedCount} flights had no suggestion.`
  return result.rateLimited ? `${base} ${WEATHER_BACKFILL_RATE_LIMIT_MESSAGE}` : base
}

function errorMessage(cause: unknown, fallback: string): string {
  return cause instanceof ApiError ? cause.message : fallback
}

export function useWeatherBackfill() {
  const previewPending = ref(false)
  const applyPending = ref(false)
  const dialogOpen = ref(false)
  const candidateCount = ref(0)
  const message = ref('')
  const alertMessage = ref('')
  const dialogError = ref('')
  let generation = 0

  function invalidate(): void {
    generation++
    previewPending.value = false
    applyPending.value = false
    dialogOpen.value = false
    candidateCount.value = 0
    message.value = ''
    alertMessage.value = ''
    dialogError.value = ''
  }

  async function preview(): Promise<WeatherBackfillPreviewOutcome> {
    if (previewPending.value || applyPending.value) return 'stale'
    const operation = ++generation
    previewPending.value = true
    message.value = ''
    alertMessage.value = ''
    dialogError.value = ''
    try {
      const result = await flightlogApi.weather.backfillPreview()
      if (operation !== generation) return 'stale'
      candidateCount.value = result.eligibleFlightCount
      if (result.eligibleFlightCount === 0) {
        message.value = WEATHER_BACKFILL_EMPTY_MESSAGE
        return 'empty'
      }
      dialogOpen.value = true
      return 'confirm'
    } catch (cause) {
      if (operation !== generation) return 'stale'
      alertMessage.value = errorMessage(cause, 'Unable to check missing flight weather values.')
      return 'error'
    } finally {
      if (operation === generation) previewPending.value = false
    }
  }

  async function apply(): Promise<WeatherBackfillApplyOutcome> {
    if (applyPending.value || !dialogOpen.value) return 'stale'
    const operation = ++generation
    applyPending.value = true
    dialogError.value = ''
    message.value = ''
    alertMessage.value = ''
    try {
      const result = await flightlogApi.weather.backfill()
      if (operation !== generation) return 'stale'
      message.value = weatherBackfillSuccessMessage(result)
      dialogOpen.value = false
      candidateCount.value = 0
      return 'success'
    } catch (cause) {
      if (operation !== generation) return 'stale'
      dialogError.value = errorMessage(cause, 'Unable to fill missing flight weather values.')
      return 'error'
    } finally {
      if (operation === generation) applyPending.value = false
    }
  }

  function cancel(): boolean {
    if (applyPending.value) return false
    generation++
    dialogOpen.value = false
    candidateCount.value = 0
    dialogError.value = ''
    return true
  }

  return {
    previewPending, applyPending, dialogOpen, candidateCount, message, alertMessage, dialogError,
    preview, apply, cancel, invalidate,
  }
}
