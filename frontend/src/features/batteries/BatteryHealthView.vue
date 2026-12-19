<template>
  <section class="battery-health" aria-labelledby="battery-health-title">
    <header class="battery-health-heading">
      <div>
        <span class="eyebrow">READ-ONLY HEALTH VIEW</span>
        <h2 id="battery-health-title">Battery health</h2>
        <p>Charts compare the selected batteries over time and by charge level. This view does not change battery records.</p>
      </div>
    </header>

    <div v-if="error" class="inline-state state-error" role="alert">
      <p>{{ error }}</p>
      <button class="button button-secondary" type="button" @click="retry">Retry</button>
    </div>

    <template v-else>
      <div v-if="busy" class="inline-state battery-health-loading" role="status">
        <p>Loading battery health charts…</p>
        <button class="button button-secondary" type="button" @click="retry">Retry</button>
        <div class="battery-selector-field">
          <label class="field-label" for="battery-health-battery">Battery</label>
          <select id="battery-health-battery" class="filter-select" aria-label="Selected battery" disabled>
            <option value="">Loading batteries…</option>
          </select>
        </div>
      </div>

      <div v-else-if="batteries.length === 0" class="inline-state" role="status">
        <p>No battery data is available yet. Add a battery to see health charts.</p>
      </div>

      <template v-else>
        <form class="battery-health-filters" aria-label="Battery health filters" @submit.prevent>
          <div class="filter-field">
            <label class="field-label" for="battery-health-status">Status</label>
            <select id="battery-health-status" v-model="filters.status" class="filter-select">
              <option value="ACTIVE">Active</option>
              <option value="RETIRED">Retired</option>
              <option value="ALL">All statuses</option>
            </select>
          </div>
          <div class="filter-field">
            <label class="field-label" for="battery-health-cell-count">Cell count</label>
            <select id="battery-health-cell-count" v-model="filters.cellCount" class="filter-select">
              <option value="ALL">All cell counts</option>
              <option v-for="count in cellCountOptions" :key="count" :value="String(count)">{{ count }}s</option>
            </select>
          </div>
          <div class="filter-field">
            <label class="field-label" for="battery-health-min-capacity">Minimum capacity (mAh)</label>
            <input id="battery-health-min-capacity" v-model="filters.minCapacity" class="filter-input"
              type="text" inputmode="decimal" :aria-invalid="Boolean(filterErrors.minCapacity)"
              :aria-describedby="filterErrors.minCapacity ? 'battery-health-min-capacity-error' : undefined" />
            <p v-if="filterErrors.minCapacity" id="battery-health-min-capacity-error" class="field-error" role="alert">
              {{ filterErrors.minCapacity }}
            </p>
          </div>
          <div class="filter-field">
            <label class="field-label" for="battery-health-max-capacity">Maximum capacity (mAh)</label>
            <input id="battery-health-max-capacity" v-model="filters.maxCapacity" class="filter-input"
              type="text" inputmode="decimal" :aria-invalid="Boolean(filterErrors.maxCapacity)"
              :aria-describedby="filterErrors.maxCapacity ? 'battery-health-max-capacity-error' : undefined" />
            <p v-if="filterErrors.maxCapacity" id="battery-health-max-capacity-error" class="field-error" role="alert">
              {{ filterErrors.maxCapacity }}
            </p>
          </div>
          <div class="filter-field">
            <label class="field-label" for="battery-health-name">Battery name</label>
            <input id="battery-health-name" v-model="filters.name" class="filter-input" type="text" />
          </div>
          <div class="filter-actions">
            <button class="button button-secondary" type="button" @click="resetFilters">Reset filters</button>
          </div>
        </form>

        <p v-if="filterErrors.range" class="inline-error" role="alert">{{ filterErrors.range }}</p>
        <p class="battery-health-summary" role="status">Showing {{ matching.length }} of {{ batteries.length }} batteries</p>

        <div v-if="hasFilterErrors" class="inline-state battery-health-invalid" role="alert">
          <p>Fix the capacity filters to show battery health charts.</p>
        </div>

        <template v-else>
          <div class="battery-selector-field">
            <label class="field-label" for="battery-health-battery">Battery</label>
            <select id="battery-health-battery" class="filter-select" aria-label="Selected battery"
              :disabled="matching.length === 0" :value="selectedBatteryValue" @change="selectBattery">
              <option v-for="option in selectorOptions" :key="option.value" :value="option.value"
                :disabled="option.disabled">{{ option.label }}</option>
            </select>
          </div>

          <div v-if="matching.length === 0" class="inline-state" role="status">
            <p>No batteries match the current filters.</p>
            <button class="button button-secondary" type="button" @click="resetFilters">Reset filters</button>
          </div>

          <template v-else>
            <section class="battery-health-group" aria-labelledby="battery-health-all-charts">
              <h3 id="battery-health-all-charts">All selected batteries</h3>
              <div class="battery-health-chart-grid">
                <BatteryHealthChart
                  :title="TITLES.preChargeVoltageByChargeLevel"
                  description="Scatter plot of charge level and average pre-charge cell voltage for each selected battery, with a per-battery linear trendline."
                  kind="scatter" x-label="Charge level (% of rated capacity)"
                  y-label="Average pre-charge cell voltage (V)" :series="chargeLevelSeries" />
                <BatteryHealthChart
                  :title="TITLES.overallPreChargeVoltageTrend"
                  description="Scatter plot of charge level and average pre-charge cell voltage across all selected batteries, with one overall linear trendline."
                  kind="scatter" x-label="Charge level (% of rated capacity)"
                  y-label="Average pre-charge cell voltage (V)" :series="chargeLevelSeries"
                  :show-series-trendlines="false" :overall-trendline="overallTrendline" />
                <BatteryHealthChart
                  :title="TITLES.normalizedResistanceOverTime"
                  description="Scatter plot of normalized resistance over time for each selected battery, with a per-battery linear trendline. Charges without recorded resistance are skipped."
                  kind="scatter" x-label="Charge date (UTC)" y-label="Normalized resistance (mΩ·Ah per cell)"
                  x-time :series="normalizedResistanceSeries" />
                <BatteryHealthChart
                  :title="TITLES.normalizedResistanceDistribution"
                  description="Box plots of normalized resistance for each selected battery. Whiskers show minimum and maximum values."
                  kind="box" x-label="Battery" y-label="Normalized resistance (mΩ·Ah per cell)"
                  :boxes="normalizedResistanceBoxes" />
                <BatteryHealthChart
                  :title="TITLES.cellVoltageDifferenceOverTime"
                  description="Scatter plot of cell voltage difference over time for each selected battery, with a per-battery linear trendline."
                  kind="scatter" x-label="Charge date (UTC)" y-label="Cell voltage difference (V)"
                  x-time :series="voltageDifferenceSeries" />
                <BatteryHealthChart
                  :title="TITLES.cellVoltageDifferenceDistribution"
                  description="Box plots of cell voltage difference for each selected battery. Whiskers show minimum and maximum values."
                  kind="box" x-label="Battery" y-label="Cell voltage difference (V)"
                  :boxes="voltageDifferenceBoxes" />
                <BatteryHealthChart
                  :title="TITLES.resistanceImbalanceOverTime"
                  description="Scatter plot of resistance imbalance percentage over time for each selected battery, with a per-battery linear trendline. Charges without recorded resistance are skipped."
                  kind="scatter" x-label="Charge date (UTC)" y-label="Resistance imbalance (%)"
                  x-time :series="resistanceImbalanceSeries" />
                <BatteryHealthChart
                  :title="TITLES.healthScoreOverTime"
                  description="Scatter plot of calculated battery health scores over time for each selected battery, with a per-battery linear trendline. Charges without a calculated score are skipped."
                  kind="scatter" x-label="Charge date (UTC)" y-label="Health score"
                  x-time y-integer :series="healthScoreCharts" />
              </div>
            </section>

            <section v-if="selectedBattery" class="battery-health-group" aria-labelledby="battery-health-single-charts">
              <h3 id="battery-health-single-charts">Selected battery</h3>
              <p class="selected-battery-label">{{ selectedBatteryLabel }}</p>
              <div class="battery-health-chart-grid">
                <BatteryHealthChart
                  :title="TITLES.perCellResistanceOverTime"
                  description="Scatter plot of each cell's recorded resistance over time for the selected battery, with a per-cell linear trendline. Charges without recorded resistance are skipped."
                  kind="scatter" x-label="Charge date (UTC)" y-label="Cell resistance (mΩ)"
                  x-time :series="perCellResistanceCharts" />
                <BatteryHealthChart
                  :title="TITLES.perCellVoltageDeviationOverTime"
                  description="Scatter plot of each cell's voltage deviation from the pack average over time for the selected battery, with a per-cell linear trendline."
                  kind="scatter" x-label="Charge date (UTC)" y-label="Cell voltage deviation (V)"
                  x-time :series="perCellVoltageDeviationCharts" />
                <BatteryHealthChart
                  :title="TITLES.healthScoreOverTime"
                  description="Scatter plot of the selected battery's calculated health scores over time, with a linear trendline. Charges without a calculated score are skipped."
                  kind="scatter" x-label="Charge date (UTC)" y-label="Health score"
                  x-time y-integer :series="selectedHealthScoreCharts" />
              </div>
            </section>
          </template>
        </template>
      </template>
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { ApiError } from '../../api/client'
import type { BatteryHealthBattery } from './batteryHealth'
import {
  BATTERY_HEALTH_CHART_TITLES as TITLES,
  batteryHealthBoxSeries,
  batteryHealthCellCountOptions,
  batteryHealthScoreSeries as buildHealthScoreSeries,
  batteryHealthSeries,
  batteryHealthSelectorOptions,
  batteryHealthBatteryLabel,
  defaultBatteryHealthFilters,
  filterBatteryHealthBatteries,
  hasBatteryHealthFilterErrors,
  overallLinearTrendline,
  perCellResistanceSeries as buildPerCellResistanceSeries,
  perCellVoltageDeviationSeries as buildPerCellVoltageDeviationSeries,
  resolveSelectedBattery,
  type BatteryHealthFilters,
} from './batteryHealth'
import { flightlogApi } from '../../services/flightlogApi'
import BatteryHealthChart from './BatteryHealthChart.vue'

const batteries = ref<BatteryHealthBattery[]>([])
const busy = ref(true)
const error = ref('')
const filters = reactive<BatteryHealthFilters>(defaultBatteryHealthFilters())
const selectedBatteryId = ref<number | null>(null)
let active = true
let loadGeneration = 0

const filterResult = computed(() => filterBatteryHealthBatteries(batteries.value, filters))
const filterErrors = computed(() => filterResult.value.errors)
const hasFilterErrors = computed(() => hasBatteryHealthFilterErrors(filterErrors.value))
const matching = computed(() => filterResult.value.matching)
const cellCountOptions = computed(() => batteryHealthCellCountOptions(batteries.value))
const selectorOptions = computed(() => batteryHealthSelectorOptions(matching.value))
const selectedBattery = computed(() => resolveSelectedBattery(matching.value, selectedBatteryId.value))
const selectedBatteryValue = computed(() => (selectedBattery.value ? String(selectedBattery.value.id) : ''))
const selectedBatteryLabel = computed(() => (selectedBattery.value ? batteryHealthBatteryLabel(selectedBattery.value) : ''))

const chargeLevelSeries = computed(() => batteryHealthSeries(matching.value, {
  x: 'chargeLevel',
  y: 'averagePreChargeCellVoltage',
}))
const overallTrendline = computed(() => overallLinearTrendline(chargeLevelSeries.value))
const normalizedResistanceSeries = computed(() => batteryHealthSeries(matching.value, {
  x: 'time',
  y: 'normalizedResistance',
}))
const normalizedResistanceBoxes = computed(() => batteryHealthBoxSeries(matching.value, 'normalizedResistance'))
const voltageDifferenceSeries = computed(() => batteryHealthSeries(matching.value, {
  x: 'time',
  y: 'voltageDifference',
}))
const voltageDifferenceBoxes = computed(() => batteryHealthBoxSeries(matching.value, 'voltageDifference'))
const resistanceImbalanceSeries = computed(() => batteryHealthSeries(matching.value, {
  x: 'time',
  y: 'resistanceImbalancePercent',
}))
const healthScoreCharts = computed(() => buildHealthScoreSeries(matching.value))
const selectedHealthScoreCharts = computed(() => (selectedBattery.value
  ? buildHealthScoreSeries([selectedBattery.value])
  : []))
const perCellResistanceCharts = computed(() => (selectedBattery.value
  ? buildPerCellResistanceSeries(selectedBattery.value)
  : []))
const perCellVoltageDeviationCharts = computed(() => (selectedBattery.value
  ? buildPerCellVoltageDeviationSeries(selectedBattery.value)
  : []))

watch(() => matching.value.map((battery) => battery.id).join(','), () => {
  if (matching.value.length === 0) {
    selectedBatteryId.value = null
    return
  }
  if (!matching.value.some((battery) => battery.id === selectedBatteryId.value)) {
    selectedBatteryId.value = matching.value[0].id
  }
}, { immediate: true })

function selectBattery(event: Event): void {
  const value = Number((event.target as HTMLSelectElement).value)
  if (Number.isFinite(value)) selectedBatteryId.value = value
}

function resetFilters(): void {
  Object.assign(filters, defaultBatteryHealthFilters())
}

async function load(): Promise<void> {
  const generation = ++loadGeneration
  busy.value = true
  error.value = ''
  batteries.value = []
  try {
    const response = await flightlogApi.batteries.health()
    if (!active || generation !== loadGeneration) return
    batteries.value = response.batteries
  } catch (cause) {
    if (!active || generation !== loadGeneration) return
    error.value = cause instanceof ApiError ? cause.message : 'Unable to load battery health data.'
  } finally {
    if (active && generation === loadGeneration) busy.value = false
  }
}

function retry(): void {
  void load()
}

onMounted(() => {
  void load()
})

onBeforeUnmount(() => {
  active = false
  loadGeneration++
})
</script>

<style scoped>
.battery-health { display: grid; min-width: 0; gap: 14px; }
.battery-health-heading h2 { margin: 4px 0 0; color: #35443a; font-family: 'Barlow Condensed', sans-serif; font-size: 26px; font-weight: 600; }
.battery-health-heading p { max-width: 660px; margin: 7px 0 0; color: #7d8980; font-size: 12px; line-height: 1.6; }
.battery-health-loading { display: grid; gap: 14px; }
.battery-health-loading p { margin: 0; }
.battery-health-filters { display: grid; min-width: 0; grid-template-columns: repeat(auto-fit, minmax(min(170px, 100%), 1fr)); gap: 11px; align-items: start; }
.filter-field { display: grid; min-width: 0; gap: 5px; }
.filter-field .filter-input, .filter-field .filter-select, .battery-selector-field .filter-select { width: 100%; min-width: 0; box-sizing: border-box; }
.filter-actions { display: flex; align-items: flex-end; }
.battery-health-summary { margin: 0; color: #637168; font-size: 11px; }
.battery-selector-field { display: grid; min-width: 0; gap: 5px; }
.selected-battery-label { margin: 0 0 9px; color: #637168; font-size: 11px; line-height: 1.5; overflow-wrap: anywhere; }
.battery-health-group { display: grid; min-width: 0; gap: 9px; }
.battery-health-group h3 { margin: 6px 0 0; color: #35443a; font-family: 'Barlow Condensed', sans-serif; font-size: 21px; font-weight: 600; }
.battery-health-chart-grid { display: grid; min-width: 0; grid-template-columns: repeat(auto-fit, minmax(min(320px, 100%), 1fr)); gap: 13px; }
.battery-health-invalid { margin: 0; }
@media (max-width: 680px) { .battery-health-chart-grid { grid-template-columns: minmax(0, 1fr); } }
</style>
