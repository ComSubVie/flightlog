import { ref } from 'vue'
import { defineStore, getActivePinia } from 'pinia'
import { ApiError } from '../api/client'
import type { ThemePreference, UserPreferencesRequest, UserPreferencesResponse } from '../api/types'
import { flightlogApi } from '../services/flightlogApi'
import { applyTheme } from '../theme'

function errorMessage(cause: unknown): string {
  if (cause instanceof ApiError) return cause.message
  if (cause instanceof Error && cause.message) return cause.message
  return 'Preferences could not be loaded.'
}

const usePiniaPreferencesStore = defineStore('preferences', () => {
  const theme = ref<ThemePreference>('SYSTEM')
  const timezone = ref('UTC')
  const loading = ref(false)
  const loaded = ref(false)
  const error = ref('')

  let pendingLoad: Promise<void> | null = null
  let generation = 0
  let removeThemeListener: (() => void) | null = null

  function applyStoredTheme(): void {
    removeThemeListener?.()
    removeThemeListener = applyTheme(theme.value)
  }

  async function load(): Promise<void> {
    if (loaded.value) return
    if (pendingLoad) return pendingLoad

    const requestGeneration = generation
    loading.value = true
    error.value = ''
    const request = (async () => {
      try {
        const response = await flightlogApi.preferences.get()
        if (requestGeneration !== generation) return
        theme.value = response.theme
        timezone.value = response.timezone
        loaded.value = true
        error.value = ''
        applyStoredTheme()
      } catch (cause) {
        if (requestGeneration !== generation) return
        error.value = errorMessage(cause)
        loaded.value = false
      } finally {
        if (requestGeneration === generation) {
          loading.value = false
          pendingLoad = null
        }
      }
    })()
    pendingLoad = request
    return request
  }

  async function save(data: UserPreferencesRequest): Promise<UserPreferencesResponse> {
    const response = await flightlogApi.preferences.update(data)
    theme.value = response.theme
    timezone.value = response.timezone
    loaded.value = true
    error.value = ''
    applyStoredTheme()
    return response
  }

  function reset(): void {
    generation += 1
    pendingLoad = null
    loading.value = false
    loaded.value = false
    error.value = ''
    theme.value = 'SYSTEM'
    timezone.value = 'UTC'
    applyStoredTheme()
  }

  return {
    theme,
    timezone,
    loading,
    loaded,
    error,
    load,
    save,
    reset,
    applyTheme: applyStoredTheme,
  }
})

type PreferencesStore = ReturnType<typeof usePiniaPreferencesStore>

const fallbackPreferencesStore = {
  theme: 'SYSTEM',
  timezone: 'UTC',
  loading: false,
  loaded: false,
  error: '',
  async load(): Promise<void> {},
  async save(): Promise<UserPreferencesResponse> {
    throw new ApiError(0, 'Preferences are unavailable.')
  },
  reset(): void {},
  applyTheme(): void {},
} as unknown as PreferencesStore

export function usePreferencesStore(): PreferencesStore {
  return getActivePinia() ? usePiniaPreferencesStore() : fallbackPreferencesStore
}
