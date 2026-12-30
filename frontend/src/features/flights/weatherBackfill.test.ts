import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../api/client'
import type { FlightWeatherBackfillPreviewResponse, FlightWeatherBackfillResponse } from '../../api/types'
import {
  useWeatherBackfill,
  WEATHER_BACKFILL_EMPTY_MESSAGE,
  WEATHER_BACKFILL_RATE_LIMIT_MESSAGE,
  weatherBackfillDialogDescription,
  weatherBackfillSuccessMessage,
} from './weatherBackfill'

const mocks = vi.hoisted(() => ({
  backfillPreview: vi.fn(),
  backfill: vi.fn(),
}))

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    weather: {
      backfillPreview: mocks.backfillPreview,
      backfill: mocks.backfill,
    },
  },
}))

function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (cause: Error) => void
  const promise = new Promise<T>((resolvePromise, rejectPromise) => {
    resolve = resolvePromise
    reject = rejectPromise
  })
  return { promise, resolve, reject }
}

const previewOf = (count: number): FlightWeatherBackfillPreviewResponse => ({
  eligibleFlightCount: count,
})

const resultOf = (overrides: Partial<FlightWeatherBackfillResponse> = {}): FlightWeatherBackfillResponse => ({
  candidateCount: 2,
  attemptedCount: 2,
  updatedCount: 2,
  skippedCount: 0,
  rateLimited: false,
  ...overrides,
})

beforeEach(() => {
  mocks.backfillPreview.mockReset()
  mocks.backfill.mockReset()
})

afterEach(() => {
  vi.restoreAllMocks()
})

describe('flight weather backfill helper', () => {
  it('shows the exact dialog description and success messages including the rate-limit suffix', () => {
    expect(weatherBackfillDialogDescription(2)).toBe(
      'Fill missing weather values for 2 flights? The backend requests a weather suggestion for each flight, '
      + 'fills only null fields, and keeps existing values unchanged. The Geosphere service is rate-limited, so '
      + 'the run can stop early and leave some flights unchanged.')
    expect(weatherBackfillSuccessMessage(resultOf())).toBe(
      'Updated 2 of 2 flights; 0 flights had no suggestion.')
    expect(weatherBackfillSuccessMessage(resultOf({
      candidateCount: 3,
      attemptedCount: 2,
      updatedCount: 1,
      skippedCount: 1,
      rateLimited: true,
    }))).toBe(
      `Updated 1 of 3 flights; 1 flights had no suggestion. ${WEATHER_BACKFILL_RATE_LIMIT_MESSAGE}`)
  })

  it('shows the zero-count message without opening the dialog or sending an apply request', async () => {
    mocks.backfillPreview.mockResolvedValue(previewOf(0))
    const backfill = useWeatherBackfill()

    await expect(backfill.preview()).resolves.toBe('empty')

    expect(mocks.backfillPreview).toHaveBeenCalledTimes(1)
    expect(mocks.backfill).not.toHaveBeenCalled()
    expect(backfill.dialogOpen.value).toBe(false)
    expect(backfill.candidateCount.value).toBe(0)
    expect(backfill.message.value).toBe(WEATHER_BACKFILL_EMPTY_MESSAGE)
    expect(backfill.alertMessage.value).toBe('')
    expect(backfill.previewPending.value).toBe(false)
  })

  it('opens the dialog only for a positive count and sends exactly one apply request', async () => {
    mocks.backfillPreview.mockResolvedValue(previewOf(2))
    mocks.backfill.mockResolvedValue(resultOf())
    const backfill = useWeatherBackfill()

    await expect(backfill.preview()).resolves.toBe('confirm')
    expect(backfill.dialogOpen.value).toBe(true)
    expect(backfill.candidateCount.value).toBe(2)
    expect(backfill.message.value).toBe('')

    await expect(backfill.apply()).resolves.toBe('success')
    expect(mocks.backfill).toHaveBeenCalledTimes(1)
    expect(backfill.dialogOpen.value).toBe(false)
    expect(backfill.candidateCount.value).toBe(0)
    expect(backfill.message.value).toBe('Updated 2 of 2 flights; 0 flights had no suggestion.')
    expect(backfill.applyPending.value).toBe(false)
  })

  it('uses the server message for preview and apply failures and keeps the dialog open on apply failure', async () => {
    mocks.backfillPreview.mockRejectedValueOnce(new ApiError(500, 'Preview failed on the server.'))
    const backfill = useWeatherBackfill()

    await expect(backfill.preview()).resolves.toBe('error')
    expect(backfill.alertMessage.value).toBe('Preview failed on the server.')
    expect(backfill.dialogOpen.value).toBe(false)
    expect(backfill.previewPending.value).toBe(false)

    mocks.backfillPreview.mockResolvedValueOnce(previewOf(2))
    mocks.backfill.mockRejectedValueOnce(new ApiError(500, 'Apply failed on the server.'))
    await expect(backfill.preview()).resolves.toBe('confirm')
    await expect(backfill.apply()).resolves.toBe('error')
    expect(backfill.dialogOpen.value).toBe(true)
    expect(backfill.dialogError.value).toBe('Apply failed on the server.')
    expect(backfill.applyPending.value).toBe(false)
    expect(backfill.message.value).toBe('')
  })

  it('disables pending preview and apply work and sends one request for each activation', async () => {
    const preview = deferred<FlightWeatherBackfillPreviewResponse>()
    mocks.backfillPreview.mockReturnValueOnce(preview.promise)
    const backfill = useWeatherBackfill()

    const firstPreview = backfill.preview()
    expect(backfill.previewPending.value).toBe(true)
    await expect(backfill.preview()).resolves.toBe('stale')
    expect(mocks.backfillPreview).toHaveBeenCalledTimes(1)
    preview.resolve(previewOf(1))
    await expect(firstPreview).resolves.toBe('confirm')
    expect(backfill.previewPending.value).toBe(false)

    const apply = deferred<FlightWeatherBackfillResponse>()
    mocks.backfill.mockReturnValueOnce(apply.promise)
    const firstApply = backfill.apply()
    expect(backfill.applyPending.value).toBe(true)
    await expect(backfill.apply()).resolves.toBe('stale')
    expect(mocks.backfill).toHaveBeenCalledTimes(1)
    apply.resolve(resultOf({ candidateCount: 1, attemptedCount: 1, updatedCount: 1, skippedCount: 0 }))
    await expect(firstApply).resolves.toBe('success')
    expect(backfill.applyPending.value).toBe(false)
  })

  it('cancels without sending an apply request and ignores cancel while apply is pending', async () => {
    mocks.backfillPreview.mockResolvedValue(previewOf(1))
    const backfill = useWeatherBackfill()

    await backfill.preview()
    expect(backfill.cancel()).toBe(true)
    expect(backfill.dialogOpen.value).toBe(false)
    expect(mocks.backfill).not.toHaveBeenCalled()

    const apply = deferred<FlightWeatherBackfillResponse>()
    mocks.backfillPreview.mockResolvedValue(previewOf(1))
    mocks.backfill.mockReturnValueOnce(apply.promise)
    await backfill.preview()
    const pendingApply = backfill.apply()
    expect(backfill.applyPending.value).toBe(true)
    expect(backfill.cancel()).toBe(false)
    expect(backfill.dialogOpen.value).toBe(true)
    apply.resolve(resultOf({ candidateCount: 1, attemptedCount: 1, updatedCount: 1, skippedCount: 0 }))
    await pendingApply
    expect(backfill.dialogOpen.value).toBe(false)
  })

  it('ignores stale preview and apply responses after invalidation', async () => {
    const preview = deferred<FlightWeatherBackfillPreviewResponse>()
    mocks.backfillPreview.mockReturnValueOnce(preview.promise)
    const backfill = useWeatherBackfill()

    const pendingPreview = backfill.preview()
    backfill.invalidate()
    expect(backfill.previewPending.value).toBe(false)
    preview.resolve(previewOf(2))
    await expect(pendingPreview).resolves.toBe('stale')
    expect(backfill.dialogOpen.value).toBe(false)
    expect(backfill.candidateCount.value).toBe(0)
    expect(backfill.message.value).toBe('')

    mocks.backfillPreview.mockResolvedValueOnce(previewOf(2))
    await backfill.preview()
    const apply = deferred<FlightWeatherBackfillResponse>()
    mocks.backfill.mockReturnValueOnce(apply.promise)
    const pendingApply = backfill.apply()
    backfill.invalidate()
    expect(backfill.applyPending.value).toBe(false)
    expect(backfill.dialogOpen.value).toBe(false)
    apply.resolve(resultOf())
    await expect(pendingApply).resolves.toBe('stale')
    expect(backfill.message.value).toBe('')
    expect(backfill.dialogOpen.value).toBe(false)
  })
})
