<template>
  <section class="detail-section airfield-conditions" aria-labelledby="airfield-conditions-title">
    <div class="section-band">
      <div>
        <span>LIVE WEATHER AND FORECAST</span>
        <h2 id="airfield-conditions-title">Airfield conditions</h2>
      </div>
    </div>
    <div v-if="loading" class="inline-state airfield-conditions-loading" role="status">
      <p>Loading airfield conditions…</p>
    </div>
    <div v-else-if="error" class="inline-state state-error" role="alert">
      <p>{{ error }}</p>
      <button class="button button-secondary" type="button" @click="load">Retry conditions</button>
    </div>
    <template v-else-if="conditions">
      <h3 id="airfield-conditions-current-title">Current conditions</h3>
      <div v-if="conditions.available" class="detail-grid">
        <div v-for="item in currentCells" :key="item.label" class="detail-cell">
          <span>{{ item.label }}</span>
          <strong>{{ item.value }}</strong>
        </div>
      </div>
      <p v-else class="field-hint">Current conditions unavailable.</p>
      <p v-if="conditions.stationName" class="field-hint">
        Measurements from {{ conditions.stationName }} at {{ formatConditionTime(conditions.observedAt, conditions.timezone) }}.
      </p>
      <p v-if="conditions.weatherCategoryStationName" class="field-hint">
        Weather category from {{ conditions.weatherCategoryStationName }} at {{ formatConditionTime(conditions.weatherCategoryObservedAt, conditions.timezone) }}.
      </p>
      <h3 id="airfield-conditions-forecast-title">12-hour forecast</h3>
      <div v-if="conditions.forecast.length > 0" class="table-scroll">
      <table class="data-table airfield-forecast-table">
        <thead>
          <tr>
            <th scope="col">TIME</th>
            <th scope="col">TEMPERATURE</th>
            <th scope="col">WIND SPEED</th>
            <th scope="col">WIND GUST</th>
            <th scope="col">WIND DIRECTION</th>
            <th scope="col">WEATHER</th>
            <th scope="col">PRECIPITATION</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="(entry, index) in conditions.forecast" :key="`${entry.forecastAt}-${index}`">
            <th scope="row">{{ formatConditionTime(entry.forecastAt, conditions.timezone) }}</th>
            <td>{{ conditionValue(entry.temperatureCelsius, '°C') }}</td>
            <td>{{ conditionValue(entry.windSpeedKmh, 'km/h') }}</td>
            <td>{{ conditionValue(entry.windGustKmh, 'km/h') }}</td>
            <td>{{ conditionDegrees(entry.windDirectionDegrees) }}</td>
            <td>{{ weatherCategoryText(entry.weatherCategory) }}</td>
            <td>{{ conditionValue(entry.precipitationMm, 'mm') }}</td>
          </tr>
        </tbody>
      </table>
      </div>
      <p v-else class="field-hint">Forecast unavailable.</p>
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ApiError } from '../../api/client'
import type { AirfieldConditionsResponse } from '../../api/types'
import { flightlogApi } from '../../services/flightlogApi'
import {
  conditionDegrees, conditionValue, formatConditionTime, weatherCategoryText,
} from './airfieldConditions'

const props = defineProps<{ airfieldId: number }>()

const conditions = ref<AirfieldConditionsResponse | null>(null)
const loading = ref(true)
const error = ref('')
let generation = 0
let active = true

const currentCells = computed(() => {
  const value = conditions.value
  if (!value) return []
  return [
    { label: 'Temperature', value: conditionValue(value.temperatureCelsius, '°C') },
    { label: 'Wind speed', value: conditionValue(value.windSpeedKmh, 'km/h') },
    { label: 'Wind gust', value: conditionValue(value.windGustKmh, 'km/h') },
    { label: 'Wind direction', value: conditionDegrees(value.windDirectionDegrees) },
    { label: 'Air pressure', value: conditionValue(value.airPressureHpa, 'hPa') },
    { label: 'Humidity', value: conditionValue(value.humidityPercent, '%') },
    { label: 'Sun duration', value: conditionValue(value.sunDurationSeconds, 's') },
    { label: 'Weather category', value: weatherCategoryText(value.weatherCategory) },
  ]
})

async function load(): Promise<void> {
  const visit = ++generation
  loading.value = true
  error.value = ''
  const airfieldId = props.airfieldId
  try {
    const result = await flightlogApi.weather.airfieldConditions({ airfieldId })
    if (!active || visit !== generation) return
    conditions.value = result
  } catch (cause) {
    if (!active || visit !== generation) return
    conditions.value = null
    error.value = cause instanceof ApiError && cause.message
      ? cause.message
      : 'Unable to load airfield conditions.'
  } finally {
    if (active && visit === generation) loading.value = false
  }
}

watch(() => props.airfieldId, () => { void load() })
onMounted(() => { void load() })
onBeforeUnmount(() => {
  active = false
  generation++
})
</script>
