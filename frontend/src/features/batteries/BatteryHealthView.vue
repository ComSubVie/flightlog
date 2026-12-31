<template>
  <section class="battery-health" aria-labelledby="battery-health-title">
    <header class="battery-health-heading">
      <div>
        <span class="eyebrow">READ-ONLY HEALTH VIEW</span>
        <h2 id="battery-health-title">Battery health</h2>
        <p>Charts compare the matching batteries over time and by charge level. This view does not change battery records.</p>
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
          <div v-if="matching.length === 0" class="inline-state" role="status">
            <p>No batteries match the current filters.</p>
            <button class="button button-secondary" type="button" @click="resetFilters">Reset filters</button>
          </div>

          <template v-else>
            <section class="battery-health-group" aria-labelledby="battery-health-all-charts">
              <h3 id="battery-health-all-charts">All selected batteries</h3>
              <div class="battery-health-tabs">
                <div class="battery-health-tablist" role="tablist" aria-label="All selected batteries charts">
                  <button v-for="(chart, index) in chartPanels" :key="chart.key"
                    :ref="(element) => setTabButton(element, index)"
                    :id="`battery-health-tab-${index}`"
                    class="battery-health-tab" type="button" role="tab"
                    :aria-selected="activeTab === index ? 'true' : 'false'"
                    :aria-controls="`battery-health-panel-${index}`"
                    :tabindex="activeTab === index ? 0 : -1"
                    @click="selectTab(index, true)"
                    @keydown="handleTabKeydown($event, index)">
                    {{ chart.title }}
                  </button>
                </div>
                <div v-for="(chart, index) in chartPanels" :key="chart.key"
                  :id="`battery-health-panel-${index}`"
                  class="battery-health-tabpanel" role="tabpanel"
                  :aria-labelledby="`battery-health-tab-${index}`"
                  :hidden="activeTab !== index"
                  v-show="activeTab === index"
                  :tabindex="activeTab === index ? 0 : -1">
                  <BatteryHealthChart
                    :title="chart.title" :description="chart.description" :kind="chart.kind"
                    :x-label="chart.xLabel" :y-label="chart.yLabel"
                    :series="chart.series" :boxes="chart.boxes"
                    :x-time="chart.xTime" :y-integer="chart.yInteger"
                    :show-series-trendlines="chart.showSeriesTrendlines"
                    :overall-trendline="chart.overallTrendline"
                    use-battery-identity />
                </div>
              </div>
            </section>
          </template>
        </template>
      </template>
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, type ComponentPublicInstance } from 'vue'
import { ApiError } from '../../api/client'
import type {
  BatteryHealthBattery,
  BatteryHealthFilters,
  ChartBox,
  ChartSeries,
  LinearTrendline,
} from './batteryHealth'
import {
  BATTERY_HEALTH_CHART_TITLES as TITLES,
  batteryHealthBoxSeries,
  batteryHealthCellCountOptions,
  batteryHealthScoreSeries as buildHealthScoreSeries,
  batteryHealthSeries,
  defaultBatteryHealthFilters,
  filterBatteryHealthBatteries,
  hasBatteryHealthFilterErrors,
  overallLinearTrendline,
} from './batteryHealth'
import { flightlogApi } from '../../services/flightlogApi'
import BatteryHealthChart from './BatteryHealthChart.vue'

interface ChartPanel {
  key: string
  title: string
  description: string
  kind: 'scatter' | 'box'
  xLabel: string
  yLabel: string
  series: ChartSeries[]
  boxes: ChartBox[]
  xTime: boolean
  yInteger: boolean
  showSeriesTrendlines: boolean
  overallTrendline: LinearTrendline | null
}

const batteries = ref<BatteryHealthBattery[]>([])
const busy = ref(true)
const error = ref('')
const filters = reactive<BatteryHealthFilters>(defaultBatteryHealthFilters())
const activeTab = ref(0)
const tabButtons = ref<HTMLButtonElement[]>([])
let active = true
let loadGeneration = 0

const filterResult = computed(() => filterBatteryHealthBatteries(batteries.value, filters))
const filterErrors = computed(() => filterResult.value.errors)
const hasFilterErrors = computed(() => hasBatteryHealthFilterErrors(filterErrors.value))
const matching = computed(() => filterResult.value.matching)
const cellCountOptions = computed(() => batteryHealthCellCountOptions(batteries.value))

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

const chartPanels = computed<ChartPanel[]>(() => [
  {
    key: 'preChargeVoltageByChargeLevel',
    title: TITLES.preChargeVoltageByChargeLevel,
    description: 'Scatter plot of charge level and average pre-charge cell voltage for each selected battery, with a per-battery linear trendline.',
    kind: 'scatter',
    xLabel: 'Charge level (% of rated capacity)',
    yLabel: 'Average pre-charge cell voltage (V)',
    series: chargeLevelSeries.value,
    boxes: [],
    xTime: false,
    yInteger: false,
    showSeriesTrendlines: true,
    overallTrendline: null,
  },
  {
    key: 'overallPreChargeVoltageTrend',
    title: TITLES.overallPreChargeVoltageTrend,
    description: 'Scatter plot of charge level and average pre-charge cell voltage across all selected batteries, with one overall linear trendline.',
    kind: 'scatter',
    xLabel: 'Charge level (% of rated capacity)',
    yLabel: 'Average pre-charge cell voltage (V)',
    series: chargeLevelSeries.value,
    boxes: [],
    xTime: false,
    yInteger: false,
    showSeriesTrendlines: false,
    overallTrendline: overallTrendline.value,
  },
  {
    key: 'normalizedResistanceOverTime',
    title: TITLES.normalizedResistanceOverTime,
    description: 'Scatter plot of normalized resistance over time for each selected battery, with a per-battery linear trendline. Charges without recorded resistance are skipped.',
    kind: 'scatter',
    xLabel: 'Charge date (UTC)',
    yLabel: 'Normalized resistance (mΩ·Ah per cell)',
    series: normalizedResistanceSeries.value,
    boxes: [],
    xTime: true,
    yInteger: false,
    showSeriesTrendlines: true,
    overallTrendline: null,
  },
  {
    key: 'normalizedResistanceDistribution',
    title: TITLES.normalizedResistanceDistribution,
    description: 'Box plots of normalized resistance for each selected battery. Whiskers show minimum and maximum values.',
    kind: 'box',
    xLabel: 'Battery',
    yLabel: 'Normalized resistance (mΩ·Ah per cell)',
    series: [],
    boxes: normalizedResistanceBoxes.value,
    xTime: false,
    yInteger: false,
    showSeriesTrendlines: false,
    overallTrendline: null,
  },
  {
    key: 'cellVoltageDifferenceOverTime',
    title: TITLES.cellVoltageDifferenceOverTime,
    description: 'Scatter plot of cell voltage difference over time for each selected battery, with a per-battery linear trendline.',
    kind: 'scatter',
    xLabel: 'Charge date (UTC)',
    yLabel: 'Cell voltage difference (V)',
    series: voltageDifferenceSeries.value,
    boxes: [],
    xTime: true,
    yInteger: false,
    showSeriesTrendlines: true,
    overallTrendline: null,
  },
  {
    key: 'cellVoltageDifferenceDistribution',
    title: TITLES.cellVoltageDifferenceDistribution,
    description: 'Box plots of cell voltage difference for each selected battery. Whiskers show minimum and maximum values.',
    kind: 'box',
    xLabel: 'Battery',
    yLabel: 'Cell voltage difference (V)',
    series: [],
    boxes: voltageDifferenceBoxes.value,
    xTime: false,
    yInteger: false,
    showSeriesTrendlines: false,
    overallTrendline: null,
  },
  {
    key: 'resistanceImbalanceOverTime',
    title: TITLES.resistanceImbalanceOverTime,
    description: 'Scatter plot of resistance imbalance percentage over time for each selected battery, with a per-battery linear trendline. Charges without recorded resistance are skipped.',
    kind: 'scatter',
    xLabel: 'Charge date (UTC)',
    yLabel: 'Resistance imbalance (%)',
    series: resistanceImbalanceSeries.value,
    boxes: [],
    xTime: true,
    yInteger: false,
    showSeriesTrendlines: true,
    overallTrendline: null,
  },
  {
    key: 'healthScoreOverTime',
    title: TITLES.healthScoreOverTime,
    description: 'Scatter plot of calculated battery health scores over time for each selected battery, with a per-battery linear trendline. Charges without a calculated score are skipped.',
    kind: 'scatter',
    xLabel: 'Charge date (UTC)',
    yLabel: 'Health score',
    series: healthScoreCharts.value,
    boxes: [],
    xTime: true,
    yInteger: true,
    showSeriesTrendlines: true,
    overallTrendline: null,
  },
])

function setTabButton(element: Element | ComponentPublicInstance | null, index: number): void {
  if (element instanceof HTMLButtonElement) tabButtons.value[index] = element
}

function selectTab(index: number, focus = false): void {
  activeTab.value = index
  if (focus) nextTick(() => tabButtons.value[index]?.focus())
}

function handleTabKeydown(event: KeyboardEvent, index: number): void {
  const count = chartPanels.value.length
  let next: number
  if (event.key === 'ArrowRight') next = (index + 1) % count
  else if (event.key === 'ArrowLeft') next = (index - 1 + count) % count
  else if (event.key === 'Home') next = 0
  else if (event.key === 'End') next = count - 1
  else return
  event.preventDefault()
  selectTab(next, true)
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
.battery-health-heading h2 { margin: 4px 0 0; color: var(--c-35443a); font-family: 'Barlow Condensed', sans-serif; font-size: 26px; font-weight: 600; }
.battery-health-heading p { max-width: 660px; margin: 7px 0 0; color: var(--c-7d8980); font-size: 12px; line-height: 1.6; }
.battery-health-loading { display: grid; gap: 14px; }
.battery-health-loading p { margin: 0; }
.battery-health-filters { display: grid; min-width: 0; grid-template-columns: repeat(auto-fit, minmax(min(170px, 100%), 1fr)); gap: 11px; }
.filter-field { display: grid; grid-template-rows: subgrid; grid-row: span 3; min-width: 0; gap: 5px; }
.filter-field .filter-input, .filter-field .filter-select { width: 100%; min-width: 0; box-sizing: border-box; }
.filter-actions { display: grid; grid-template-rows: subgrid; grid-row: span 3; gap: 5px; align-items: start; }
.filter-actions .button { grid-row: 2; justify-self: start; }
.battery-health-summary { margin: 0; color: var(--c-637168); font-size: 11px; }
.battery-health-group { display: grid; min-width: 0; gap: 9px; }
.battery-health-group h3 { margin: 6px 0 0; color: var(--c-35443a); font-family: 'Barlow Condensed', sans-serif; font-size: 21px; font-weight: 600; }
.battery-health-tabs { display: grid; min-width: 0; gap: 10px; }
.battery-health-tablist { display: flex; min-width: 0; flex-wrap: wrap; gap: 6px; }
.battery-health-tab { box-sizing: border-box; max-width: 100%; min-height: 36px; padding: 6px 10px; color: var(--c-35443a); background: var(--surface); border: 1px solid var(--c-dfe4dc); border-radius: 4px; cursor: pointer; font-family: 'Manrope', sans-serif; font-size: 11px; font-weight: 600; line-height: 1.3; text-align: left; overflow-wrap: anywhere; }
.battery-health-tab:hover { background: var(--c-f0f2ed); border-color: var(--c-bdc8be); }
.battery-health-tab[aria-selected="true"] { color: var(--inverse-text); background: var(--c-24352d); border-color: var(--c-24352d); }
.battery-health-tabpanel { display: block; box-sizing: border-box; width: 100%; min-width: 0; }
.battery-health-invalid { margin: 0; }
</style>
