<template>
  <div class="page-enter">
    <div class="page-heading">
      <div>
        <p class="eyebrow">ACCOUNT / PREFERENCES</p>
        <h1>Preferences</h1>
      </div>
    </div>

    <div v-if="!preferences.loaded && !preferences.error" class="inline-state preferences-loading" role="status">
      Loading preferences…
    </div>
    <div v-else-if="!preferences.loaded" class="form-error preferences-load-error" role="alert">
      <span>{{ preferences.error }}</span>
      <button class="button button-secondary" type="button" @click="retry">Retry</button>
    </div>
    <form v-else class="preferences-form" @submit.prevent="submit">
      <FormField label="Theme" field-id="preferences-theme" :error="fieldErrors.theme">
        <select id="preferences-theme" v-model="selectedTheme" class="form-control">
          <option value="LIGHT">Light</option>
          <option value="DARK">Dark</option>
          <option value="SYSTEM">System</option>
        </select>
      </FormField>

      <FormField label="Timezone" field-id="preferences-timezone" :error="fieldErrors.timezone"
        hint="Use an IANA timezone name such as Europe/Vienna.">
        <input id="preferences-timezone" v-model="timezoneInput" class="form-control" type="text"
          list="preferences-timezone-options" placeholder="Europe/Vienna" />
        <datalist id="preferences-timezone-options">
          <option v-for="zone in timezoneOptions" :key="zone" :value="zone" />
        </datalist>
      </FormField>

      <div class="form-actions preferences-actions">
        <button ref="saveButton" class="button button-primary" type="submit" :disabled="saving">
          Save preferences
        </button>
      </div>
      <p v-if="saving" class="inline-state preferences-saving" role="status">Saving preferences…</p>
      <p v-else-if="saved" class="inline-state preferences-saved" role="status">Preferences saved.</p>
      <p v-if="saveError" class="form-error preferences-error" role="alert">{{ saveError }}</p>
    </form>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { ApiError } from '../../api/client'
import type { ThemePreference, UserPreferencesResponse } from '../../api/types'
import FormField from '../../components/FormField.vue'
import { usePreferencesStore } from '../../stores/preferences'

const preferences = usePreferencesStore()
const selectedTheme = ref<ThemePreference>('SYSTEM')
const timezoneInput = ref('UTC')
const saving = ref(false)
const saved = ref(false)
const saveError = ref('')
const fieldErrors = ref<Record<string, string>>({})
const saveButton = ref<HTMLButtonElement | null>(null)

const timezoneOptions = computed(() => {
  const supported = typeof Intl !== 'undefined' && typeof Intl.supportedValuesOf === 'function'
    ? Intl.supportedValuesOf('timeZone')
    : []
  return [...new Set(['UTC', ...supported])].sort((left, right) => left.localeCompare(right))
})

watch(
  () => [preferences.loaded, preferences.theme, preferences.timezone] as const,
  ([loaded, theme, timezone]) => {
    if (!loaded) return
    selectedTheme.value = theme
    timezoneInput.value = timezone
  },
  { immediate: true },
)

function retry(): void {
  void preferences.load()
}

async function submit(): Promise<void> {
  if (saving.value) return
  saving.value = true
  saved.value = false
  saveError.value = ''
  fieldErrors.value = {}
  try {
    const response: UserPreferencesResponse = await preferences.save({
      theme: selectedTheme.value,
      timezone: timezoneInput.value.trim(),
    })
    selectedTheme.value = response.theme
    timezoneInput.value = response.timezone
    saved.value = true
  } catch (cause) {
    saved.value = false
    if (cause instanceof ApiError) {
      saveError.value = cause.message
      fieldErrors.value = { ...cause.fieldErrors }
    } else if (cause instanceof Error && cause.message) {
      saveError.value = cause.message
    } else {
      saveError.value = 'Preferences could not be saved.'
    }
  } finally {
    saving.value = false
    await nextTick()
    saveButton.value?.focus()
  }
}

onMounted(() => {
  void preferences.load()
})
</script>

<style scoped>
.preferences-form { display: grid; max-width: 520px; gap: 15px; }
.preferences-actions { padding-top: 0; }
.preferences-loading, .preferences-saving, .preferences-saved { margin: 0; }
.preferences-load-error, .preferences-error { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 10px; margin: 0; }
</style>
