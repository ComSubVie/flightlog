import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { ApiError } from '../api/client'
import type { ThemePreference, UserPreferencesResponse } from '../api/types'

const mocks = vi.hoisted(() => ({
  get: vi.fn(),
  update: vi.fn(),
  applyTheme: vi.fn(),
}))

vi.mock('../services/flightlogApi', () => ({
  flightlogApi: {
    preferences: {
      get: mocks.get,
      update: mocks.update,
    },
  },
}))

vi.mock('../theme', () => ({
  applyTheme: mocks.applyTheme,
}))

import { usePreferencesStore } from './preferences'

function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (reason?: unknown) => void
  const promise = new Promise<T>((done, fail) => {
    resolve = done
    reject = fail
  })
  return { promise, resolve, reject }
}

function preferences(theme: ThemePreference, timezone: string): UserPreferencesResponse {
  return { theme, timezone }
}

beforeEach(() => {
  setActivePinia(createPinia())
  mocks.get.mockReset()
  mocks.update.mockReset()
  mocks.applyTheme.mockReset().mockReturnValue(vi.fn())
})

afterEach(() => {
  vi.restoreAllMocks()
})

describe('preferences store', () => {
  it('starts with SYSTEM and UTC defaults and no loading state', () => {
    const store = usePreferencesStore()
    expect(store.theme).toBe('SYSTEM')
    expect(store.timezone).toBe('UTC')
    expect(store.loading).toBe(false)
    expect(store.loaded).toBe(false)
    expect(store.error).toBe('')
  })

  it('deduplicates concurrent loads, skips a loaded request, and applies returned preferences', async () => {
    const store = usePreferencesStore()
    const pending = deferred<UserPreferencesResponse>()
    mocks.get.mockReturnValue(pending.promise)
    const first = store.load()
    const second = store.load()
    expect(mocks.get).toHaveBeenCalledTimes(1)
    expect(store.loading).toBe(true)
    pending.resolve(preferences('DARK', 'Europe/Vienna'))
    await Promise.all([first, second])
    expect(store.theme).toBe('DARK')
    expect(store.timezone).toBe('Europe/Vienna')
    expect(store.loaded).toBe(true)
    expect(store.loading).toBe(false)
    expect(mocks.applyTheme).toHaveBeenCalledWith('DARK')
    await store.load()
    expect(mocks.get).toHaveBeenCalledTimes(1)
  })

  it('keeps defaults on load failure and allows retry', async () => {
    const store = usePreferencesStore()
    mocks.get.mockRejectedValueOnce(new ApiError(500, 'Preference service unavailable'))
    await store.load()
    expect(mocks.get).toHaveBeenCalledTimes(1)
    expect(store.theme).toBe('SYSTEM')
    expect(store.timezone).toBe('UTC')
    expect(store.loaded).toBe(false)
    expect(store.loading).toBe(false)
    expect(store.error).toBe('Preference service unavailable')
    mocks.get.mockResolvedValueOnce(preferences('LIGHT', 'UTC'))
    await store.load()
    expect(mocks.get).toHaveBeenCalledTimes(2)
    expect(store.theme).toBe('LIGHT')
    expect(store.loaded).toBe(true)
    expect(store.error).toBe('')
  })

  it('saves one PUT, applies returned preferences on success, and keeps values on failure', async () => {
    const store = usePreferencesStore()
    mocks.get.mockResolvedValue(preferences('SYSTEM', 'UTC'))
    await store.load()
    mocks.applyTheme.mockClear()
    mocks.update.mockResolvedValueOnce(preferences('DARK', 'America/New_York'))
    await store.save({ theme: 'DARK', timezone: 'America/New_York' })
    expect(mocks.update).toHaveBeenCalledTimes(1)
    expect(mocks.update).toHaveBeenCalledWith({ theme: 'DARK', timezone: 'America/New_York' })
    expect(store.theme).toBe('DARK')
    expect(store.timezone).toBe('America/New_York')
    expect(mocks.applyTheme).toHaveBeenCalledWith('DARK')

    mocks.applyTheme.mockClear()
    mocks.update.mockRejectedValueOnce(new ApiError(400, 'Timezone must be a valid IANA timezone'))
    await expect(store.save({ theme: 'LIGHT', timezone: 'Not/AZone' })).rejects.toBeInstanceOf(ApiError)
    expect(store.theme).toBe('DARK')
    expect(store.timezone).toBe('America/New_York')
    expect(mocks.applyTheme).not.toHaveBeenCalled()
  })

  it('resets defaults and returns to the system theme', async () => {
    const store = usePreferencesStore()
    mocks.get.mockResolvedValue(preferences('DARK', 'Europe/Vienna'))
    await store.load()
    mocks.applyTheme.mockClear()
    store.reset()
    expect(store.theme).toBe('SYSTEM')
    expect(store.timezone).toBe('UTC')
    expect(store.loaded).toBe(false)
    expect(store.loading).toBe(false)
    expect(store.error).toBe('')
    expect(mocks.applyTheme).toHaveBeenCalledWith('SYSTEM')
  })
})
