import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'
import { ApiError } from '../../api/client'
import type { ModelStatisticsResponse, PilotStatisticsResponse } from '../../api/types'
import ResourceStatisticsSection from './ResourceStatisticsSection.vue'
import { FLIGHT_STATISTICS_CHART_DESCRIPTIONS } from '../statistics/flightStatistics'

const mocks = vi.hoisted(() => ({
  pilotStatistics: vi.fn(),
  modelStatistics: vi.fn(),
  listFlights: vi.fn(),
}))

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    pilots: { statistics: mocks.pilotStatistics },
    models: { statistics: mocks.modelStatistics },
    flights: { list: mocks.listFlights, get: vi.fn() },
  },
}))

const pilotStats: PilotStatisticsResponse = {
  summary: {
    averageDurationSeconds: 3725,
    firstFlightDate: '2024-12-31',
    lastFlightDate: '2025-02-03',
    currentYear: 2026,
    currentYearFlightCount: 2,
  },
  activity: {
    monthly: [
      { year: 2024, month: 12, flights: 1, totalDurationSeconds: 3725 },
      { year: 2025, month: 1, flights: 1, totalDurationSeconds: 60 },
      { year: 2025, month: 2, flights: 0, totalDurationSeconds: 0 },
    ],
    daily: [
      { date: '2024-12-31', flights: 1 },
      { date: '2025-01-01', flights: 1 },
      { date: '2025-01-02', flights: 2 },
      { date: '2025-02-03', flights: 1 },
    ],
    longestStreakDays: 3,
    latestStreakDays: 1,
    busiestDay: { date: '2025-01-02', flights: 2 },
  },
  footprint: {
    distinctModelCount: 2,
    distinctAirfieldCount: 3,
    mostUsedModel: { id: 4, name: 'Alpha Glider', flights: 4, totalDurationSeconds: 100 },
    mostUsedAirfield: { airfieldId: null, name: null, flights: 2, totalDurationSeconds: 50 },
    totalTakeoffs: 7,
    totalLandings: 8,
  },
}

const modelStats: ModelStatisticsResponse = {
  summary: {
    averageDurationSeconds: 45,
    firstFlightDate: '2024-01-02',
    lastFlightDate: '2025-01-05',
    pilotFlights: [
      { pilotId: 3, name: 'Ada Pilot', flights: 4 },
      { pilotId: 4, name: 'Bo Pilot', flights: 0 },
    ],
  },
  activity: {
    monthly: [
      { year: 2024, month: 12, flights: 1, totalDurationSeconds: 3600 },
      { year: 2025, month: 1, flights: 4, totalDurationSeconds: 3725 },
    ],
    lastMaintenanceDate: '2025-01-03',
    flightsSinceLastMaintenance: 2,
  },
  footprint: {
    airfields: [
      { airfieldId: 1, name: 'Alpha Field', flights: 6, totalDurationSeconds: 600 },
      { airfieldId: 2, name: 'Bravo Field', flights: 5, totalDurationSeconds: 500 },
      { airfieldId: 3, name: 'Charlie Field', flights: 4, totalDurationSeconds: 400 },
      { airfieldId: 4, name: 'Delta Field', flights: 3, totalDurationSeconds: 300 },
      { airfieldId: 5, name: 'Echo Field', flights: 2, totalDurationSeconds: 200 },
      { airfieldId: null, name: null, flights: 1, totalDurationSeconds: 100 },
    ],
    averageBatteryPacksPerFlight: 2.5,
    averageTakeoffsPerFlight: 1.25,
    averageLandingsPerFlight: 1,
  },
}

const zeroPilot: PilotStatisticsResponse = {
  summary: {
    averageDurationSeconds: 0, firstFlightDate: null, lastFlightDate: null,
    currentYear: 2026, currentYearFlightCount: 0,
  },
  activity: { monthly: [], daily: [], longestStreakDays: 0, latestStreakDays: 0, busiestDay: null },
  footprint: {
    distinctModelCount: 0, distinctAirfieldCount: 0, mostUsedModel: null, mostUsedAirfield: null,
    totalTakeoffs: 0, totalLandings: 0,
  },
}

const zeroModel: ModelStatisticsResponse = {
  summary: {
    averageDurationSeconds: 0, firstFlightDate: null, lastFlightDate: null,
    pilotFlights: [{ pilotId: 3, name: 'Ada Pilot', flights: 0 }],
  },
  activity: { monthly: [], lastMaintenanceDate: null, flightsSinceLastMaintenance: 0 },
  footprint: {
    airfields: [], averageBatteryPacksPerFlight: 0, averageTakeoffsPerFlight: 0,
    averageLandingsPerFlight: 0,
  },
}

function makeRouter() {
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/detail', component: { template: '<div />' } },
      { path: '/statistics', name: 'statistics', component: { template: '<div />' } },
    ],
  })
}

async function mountSection(kind: 'pilots' | 'models', recordId: number) {
  const router = makeRouter()
  await router.push('/detail')
  await router.isReady()
  return mount(ResourceStatisticsSection, {
    props: { kind, recordId },
    global: { plugins: [router] },
  })
}

function cellPairs(wrapper: Awaited<ReturnType<typeof mountSection>>) {
  return wrapper.findAll('.statistics-cell').map((cell) => ({
    label: cell.get('span').text(),
    value: cell.get('strong').text(),
  }))
}

function figureByTitle(wrapper: Awaited<ReturnType<typeof mountSection>>, title: string) {
  const figure = wrapper.findAll('figure.statistics-chart')
    .find((item) => item.attributes('data-chart-title') === title)
  if (!figure) throw new Error(`Missing chart figure ${title}`)
  return figure
}

function assertChartAccessibility(wrapper: Awaited<ReturnType<typeof mountSection>>, title: string,
  legend: string) {
  const figure = figureByTitle(wrapper, title)
  expect(figure.get('figcaption').text()).toBe(title)
  const legendList = figure.get('.chart-legend')
  expect(legendList.attributes('aria-label')).toBe(`Legend for ${title}`)
  expect(legendList.findAll('.chart-legend-item').map((item) => item.attributes('data-series')))
    .toEqual([legend])
  const svg = figure.get('svg')
  expect(svg.attributes('role')).toBe('img')
  const labelledBy = (svg.attributes('aria-labelledby') ?? '').split(' ')
  expect(labelledBy).toHaveLength(2)
  expect(figure.get(`#${labelledBy[0]}`).text()).toBe(title)
  expect(figure.get(`#${labelledBy[1]}`).text().trim().length).toBeGreaterThan(0)
  expect(figure.get('details summary').text()).toBe(`Show data table for ${title}`)
  expect(figure.get('table').attributes('aria-label')).toBe(`${title} data table`)
  expect(figure.get('table caption').text()).toBe(`${title} data`)
  return figure
}

beforeEach(() => {
  mocks.pilotStatistics.mockReset().mockResolvedValue(pilotStats)
  mocks.modelStatistics.mockReset().mockResolvedValue(modelStats)
  mocks.listFlights.mockReset()
})

afterEach(() => {
  vi.clearAllMocks()
})

describe.each(['ADMIN', 'PILOT', 'VIEWER'])('ResourceStatisticsSection for %s', (role) => {
  it('renders the pilot statistics section with exact labels, values, link, and charts', async () => {
    const wrapper = await mountSection('pilots', 12)
    await flushPromises()

    expect(wrapper.get('h2').text()).toBe(`Flight statistics`)
    expect(wrapper.get('.detail-statistics-link').text()).toBe('Open in Statistics')
    expect(wrapper.get('.detail-statistics-link').attributes('href')).toBe('/statistics?pilotId=12')
    expect(wrapper.findAll('h3').map((heading) => heading.text())).toEqual([
      'Flight summary', 'Flight activity', 'Flight footprint',
    ])
    expect(cellPairs(wrapper)).toEqual([
      { label: 'Average duration', value: '1h 02m' },
      { label: 'First flight', value: '2024-12-31' },
      { label: 'Last flight', value: '2025-02-03' },
      { label: 'Flights in 2026', value: '2' },
      { label: 'Longest daily streak', value: '3 days' },
      { label: 'Latest daily streak', value: '1 day' },
      { label: 'Busiest day', value: '2025-01-02 · 2 flights' },
      { label: 'Distinct models', value: '2' },
      { label: 'Distinct airfields', value: '3' },
      { label: 'Most-used model', value: 'Alpha Glider · 4 flights' },
      { label: 'Most-used airfield', value: 'Hidden airfield · 2 flights' },
      { label: 'Total takeoffs', value: '7' },
      { label: 'Total landings', value: '8' },
    ])
    expect(wrapper.find('a[href*="Hidden airfield"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('airfieldId')

    const heatmap = assertChartAccessibility(wrapper, 'Flight calendar heatmap', 'Flights per day')
    expect(heatmap.get('svg > desc').text()).toBe(FLIGHT_STATISTICS_CHART_DESCRIPTIONS.calendarHeatmap)
    expect(heatmap.findAll('table thead th').map((header) => header.text())).toEqual(['Date', 'Flights'])
    expect(heatmap.findAll('tbody tr').map((row) => [...row.findAll('th, td')].map((cell) => cell.text())))
      .toEqual([
        ['2024-12-31', '1'],
        ['2025-01-01', '1'],
        ['2025-01-02', '2'],
        ['2025-02-03', '1'],
      ])
    const flights = assertChartAccessibility(wrapper, 'Monthly flights', 'Flights')
    expect(flights.get('svg > desc').text()).toBe(FLIGHT_STATISTICS_CHART_DESCRIPTIONS.monthlyFlights)
    expect(flights.findAll('table thead th').map((header) => header.text()))
      .toEqual(['Month', 'Flights', 'Flight time'])
    expect(flights.findAll('table tbody tr').map((row) => [...row.findAll('th, td')].map((cell) => cell.text())))
      .toEqual([
        ['2024-12', '1', '1h 02m'],
        ['2025-01', '1', '1m 00s'],
        ['2025-02', '0', '—'],
      ])
    expect(flights.findAll('svg .chart-axis-label').map((label) => label.text()))
      .toEqual(expect.arrayContaining(['Flights', 'Month (preferred timezone)']))
    const hours = assertChartAccessibility(wrapper, 'Monthly flight hours', 'Flight hours')
    expect(hours.get('svg > desc').text()).toBe(FLIGHT_STATISTICS_CHART_DESCRIPTIONS.monthlyFlightHours)
    expect(hours.findAll('table thead th').map((header) => header.text()))
      .toEqual(['Month', 'Flights', 'Flight hours'])
    expect(hours.findAll('table tbody tr').map((row) => [...row.findAll('th, td')].map((cell) => cell.text())))
      .toEqual([
        ['2024-12', '1', '1.0 h'],
        ['2025-01', '1', '0.0 h'],
        ['2025-02', '0', '0.0 h'],
      ])
    expect(hours.findAll('svg .chart-axis-label').map((label) => label.text()))
      .toEqual(expect.arrayContaining(['Flight hours', 'Month (preferred timezone)']))

    expect(mocks.pilotStatistics).toHaveBeenCalledTimes(1)
    expect(mocks.pilotStatistics).toHaveBeenCalledWith(12)
    expect(mocks.modelStatistics).not.toHaveBeenCalled()
    expect(mocks.listFlights).not.toHaveBeenCalled()
    expect(role).toBeTruthy()
    wrapper.unmount()
  })

  it('renders the model statistics section with pilot rows, top five airfields, and charts', async () => {
    const wrapper = await mountSection('models', 7)
    await flushPromises()

    expect(wrapper.get('.detail-statistics-link').attributes('href')).toBe('/statistics?modelId=7')
    expect(cellPairs(wrapper)).toEqual([
      { label: 'Average duration', value: '0m 45s' },
      { label: 'First flight', value: '2024-01-02' },
      { label: 'Last flight', value: '2025-01-05' },
      { label: 'Last maintenance', value: '2025-01-03' },
      { label: 'Flights since last maintenance', value: '2' },
      { label: 'Average battery packs per flight', value: '2.50' },
      { label: 'Takeoffs per flight', value: '1.25' },
      { label: 'Landings per flight', value: '1.00' },
    ])
    const pilotTable = wrapper.get('table[aria-label="Flights per pilot"]')
    expect(pilotTable.findAll('thead th').map((header) => header.text())).toEqual(['Pilot', 'Flights'])
    expect(pilotTable.findAll('tbody tr').map((row) => [...row.findAll('td')].map((cell) => cell.text())))
      .toEqual([['Ada Pilot', '4'], ['Bo Pilot', '0']])

    const airfields = wrapper.get('table[aria-label="Top airfields"]')
    expect(airfields.findAll('thead th').map((header) => header.text()))
      .toEqual(['Rank', 'Airfield', 'Flights', 'Flight time'])
    expect(airfields.findAll('tbody tr').map((row) => [...row.findAll('td')].map((cell) => cell.text())))
      .toEqual([
        ['1', 'Alpha Field', '6', '10m 00s'],
        ['2', 'Bravo Field', '5', '8m 20s'],
        ['3', 'Charlie Field', '4', '6m 40s'],
        ['4', 'Delta Field', '3', '5m 00s'],
        ['5', 'Echo Field', '2', '3m 20s'],
      ])
    expect(wrapper.get('.statistics-more').text()).toBe('Showing top 5 of 6')
    expect(wrapper.text()).not.toContain('Hidden airfield')

    const flights = assertChartAccessibility(wrapper, 'Monthly flights', 'Flights')
    expect(flights.get('svg > desc').text()).toBe(FLIGHT_STATISTICS_CHART_DESCRIPTIONS.monthlyFlights)
    expect(flights.findAll('table thead th').map((header) => header.text()))
      .toEqual(['Month', 'Flights', 'Flight time'])
    expect(flights.findAll('table tbody tr').map((row) => [...row.findAll('th, td')].map((cell) => cell.text())))
      .toEqual([
        ['2024-12', '1', '1h 00m'],
        ['2025-01', '4', '1h 02m'],
      ])
    const hours = assertChartAccessibility(wrapper, 'Monthly flight hours', 'Flight hours')
    expect(hours.get('svg > desc').text()).toBe(FLIGHT_STATISTICS_CHART_DESCRIPTIONS.monthlyFlightHours)
    expect(hours.findAll('table thead th').map((header) => header.text()))
      .toEqual(['Month', 'Flights', 'Flight hours'])
    expect(hours.findAll('table tbody tr').map((row) => [...row.findAll('th, td')].map((cell) => cell.text())))
      .toEqual([
        ['2024-12', '1', '1.0 h'],
        ['2025-01', '4', '1.0 h'],
      ])
    expect(wrapper.findAll('figure.statistics-chart')).toHaveLength(2)

    expect(mocks.modelStatistics).toHaveBeenCalledTimes(1)
    expect(mocks.modelStatistics).toHaveBeenCalledWith(7)
    expect(mocks.pilotStatistics).not.toHaveBeenCalled()
    expect(mocks.listFlights).not.toHaveBeenCalled()
    wrapper.unmount()
  })
})

describe('ResourceStatisticsSection states', () => {
  it('shows zero and empty states for pilots and models', async () => {
    mocks.pilotStatistics.mockResolvedValueOnce(zeroPilot)
    const pilot = await mountSection('pilots', 1)
    await flushPromises()
    expect(cellPairs(pilot)).toEqual([
      { label: 'Average duration', value: '—' },
      { label: 'First flight', value: '—' },
      { label: 'Last flight', value: '—' },
      { label: 'Flights in 2026', value: '0' },
      { label: 'Longest daily streak', value: '0 days' },
      { label: 'Latest daily streak', value: '0 days' },
      { label: 'Busiest day', value: '—' },
      { label: 'Distinct models', value: '0' },
      { label: 'Distinct airfields', value: '0' },
      { label: 'Most-used model', value: '—' },
      { label: 'Most-used airfield', value: '—' },
      { label: 'Total takeoffs', value: '0' },
      { label: 'Total landings', value: '0' },
    ])
    for (const title of ['Flight calendar heatmap', 'Monthly flights', 'Monthly flight hours']) {
      const figure = figureByTitle(pilot, title)
      expect(figure.get('.chart-empty').attributes('role')).toBe('status')
      expect(figure.get('.chart-empty').text()).toBe('No values are available for this chart.')
      expect(figure.findAll('svg rect')).toHaveLength(0)
      expect(figure.findAll('tbody tr')).toHaveLength(0)
    }
    pilot.unmount()

    mocks.modelStatistics.mockResolvedValueOnce({
      ...zeroModel,
      summary: { ...zeroModel.summary, pilotFlights: [] },
    })
    const model = await mountSection('models', 2)
    await flushPromises()
    expect(cellPairs(model)).toEqual([
      { label: 'Average duration', value: '—' },
      { label: 'First flight', value: '—' },
      { label: 'Last flight', value: '—' },
      { label: 'Last maintenance', value: '—' },
      { label: 'Flights since last maintenance', value: 'No maintenance recorded' },
      { label: 'Average battery packs per flight', value: '0.00' },
      { label: 'Takeoffs per flight', value: '0.00' },
      { label: 'Landings per flight', value: '0.00' },
    ])
    expect(model.find('table[aria-label="Flights per pilot"]').exists()).toBe(false)
    expect(model.findAll('.statistics-empty').map((node) => node.text())).toEqual([
      '—', 'No airfields were used by the recorded flights.',
    ])
    for (const title of ['Monthly flights', 'Monthly flight hours']) {
      const figure = figureByTitle(model, title)
      expect(figure.get('.chart-empty').attributes('role')).toBe('status')
      expect(figure.get('.chart-empty').text()).toBe('No values are available for this chart.')
    }
    expect(model.findAll('figure.statistics-chart')).toHaveLength(2)
    model.unmount()
  })

  it('shows the loading class while waiting and keeps surrounding detail on failure and retry', async () => {
    let resolveFirst!: (value: PilotStatisticsResponse) => void
    const pending = new Promise<PilotStatisticsResponse>((resolve) => { resolveFirst = resolve })
    mocks.pilotStatistics.mockReturnValueOnce(pending)
    const wrapper = mount({
      components: { ResourceStatisticsSection },
      template: '<div><p data-testid="other">Other detail</p>'
        + '<ResourceStatisticsSection kind="pilots" :record-id="12" /></div>',
    }, { global: { plugins: [makeRouter()] } })
    await flushPromises()
    const loading = wrapper.get('.detail-statistics-loading')
    expect(loading.attributes('role')).toBe('status')
    expect(loading.text()).toBe('Loading pilot statistics…')
    expect(wrapper.get('[data-testid="other"]').text()).toBe('Other detail')
    resolveFirst(pilotStats)
    await flushPromises()
    expect(wrapper.find('.detail-statistics-loading').exists()).toBe(false)
    expect(wrapper.get('h2').text()).toBe('Flight statistics')
    wrapper.unmount()

    mocks.pilotStatistics.mockReset()
      .mockRejectedValueOnce(new ApiError(500, 'Statistics could not be loaded'))
      .mockResolvedValueOnce(pilotStats)
    const failed = mount({
      components: { ResourceStatisticsSection },
      template: '<div><p data-testid="other">Other detail</p>'
        + '<ResourceStatisticsSection kind="pilots" :record-id="12" /></div>',
    }, { global: { plugins: [makeRouter()] } })
    await flushPromises()
    expect(failed.get('[role="alert"]').text()).toContain('Statistics could not be loaded')
    expect(failed.get('[data-testid="other"]').text()).toBe('Other detail')
    await failed.get('button').trigger('click')
    await flushPromises()
    expect(mocks.pilotStatistics).toHaveBeenCalledTimes(2)
    expect(mocks.pilotStatistics).toHaveBeenNthCalledWith(1, 12)
    expect(mocks.pilotStatistics).toHaveBeenNthCalledWith(2, 12)
    expect(failed.find('[role="alert"]').exists()).toBe(false)
    expect(failed.get('h2').text()).toBe('Flight statistics')
    expect(failed.text()).toContain('Alpha Glider · 4 flights')
    failed.unmount()
  })

  it('ignores stale results and errors after a kind or ID change and after unmount', async () => {
    let resolvePilot!: (value: PilotStatisticsResponse) => void
    const pendingPilot = new Promise<PilotStatisticsResponse>((resolve) => {
      resolvePilot = resolve
    })
    mocks.pilotStatistics.mockReturnValueOnce(pendingPilot)
    mocks.modelStatistics.mockResolvedValueOnce(modelStats)
    const wrapper = await mountSection('pilots', 1)
    await wrapper.setProps({ kind: 'models', recordId: 2 })
    await flushPromises()
    expect(wrapper.get('.detail-statistics-link').attributes('href')).toBe('/statistics?modelId=2')
    expect(wrapper.text()).toContain('Flights since last maintenance')
    resolvePilot(pilotStats)
    await flushPromises()
    expect(wrapper.text()).not.toContain('Alpha Glider · 4 flights')
    expect(wrapper.text()).toContain('Flights since last maintenance')
    expect(mocks.pilotStatistics).toHaveBeenCalledWith(1)
    expect(mocks.modelStatistics).toHaveBeenCalledWith(2)
    wrapper.unmount()

    let resolveLate!: (value: PilotStatisticsResponse) => void
    const late = new Promise<PilotStatisticsResponse>((resolve) => { resolveLate = resolve })
    mocks.pilotStatistics.mockReset().mockReturnValueOnce(late)
    const unmounted = await mountSection('pilots', 9)
    unmounted.unmount()
    resolveLate(pilotStats)
    await flushPromises()
    expect(mocks.pilotStatistics).toHaveBeenCalledTimes(1)
    expect(mocks.listFlights).not.toHaveBeenCalled()

    let rejectLate!: (reason: unknown) => void
    const lateFailure = new Promise<PilotStatisticsResponse>((_, reject) => { rejectLate = reject })
    mocks.pilotStatistics.mockReset().mockReturnValueOnce(lateFailure)
    const unmountedFailure = await mountSection('pilots', 10)
    unmountedFailure.unmount()
    rejectLate(new ApiError(500, 'Late statistics error'))
    await flushPromises()
    expect(mocks.listFlights).not.toHaveBeenCalled()
  })
})
