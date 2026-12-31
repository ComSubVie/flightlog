import { flushPromises, mount } from '@vue/test-utils'
import { defineComponent, h, nextTick, reactive } from 'vue'
import { RouterView, createMemoryHistory, createRouter, useRoute } from 'vue-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../api/client'
import type { FlightStatisticsResponse } from '../../api/types'

const mocks = vi.hoisted(() => {
  const replace = vi.fn()
  return {
    statistics: vi.fn(),
    listPilots: vi.fn(),
    listModels: vi.fn(),
    listAirfields: vi.fn(),
    listBatteries: vi.fn(),
    listFlights: vi.fn(),
    createFlight: vi.fn(),
    listSavedViews: vi.fn(),
    createSavedView: vi.fn(),
    removeSavedView: vi.fn(),
    replace,
    router: { replace },
    loadPreferences: vi.fn(),
    applyPreferencesTheme: vi.fn(),
    resetPreferences: vi.fn(),
    role: 'ADMIN',
    route: { name: 'statistics', query: {} as Record<string, string | string[] | undefined> },
  }
})

vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-router')>()
  const { inject } = await import('vue')
  return {
    ...actual,
    // Views mounted inside a real router read the provided router and route;
    // the standalone view tests fall back to the mocked route and router.
    useRoute: () => inject(actual.routeLocationKey, null) ?? mocks.route,
    useRouter: () => inject(actual.routerKey, null) ?? mocks.router,
  }
})

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    statistics: { get: mocks.statistics },
    pilots: { list: mocks.listPilots },
    models: { list: mocks.listModels },
    airfields: { list: mocks.listAirfields },
    batteries: { list: mocks.listBatteries },
    flights: { list: mocks.listFlights, create: mocks.createFlight },
    savedViews: {
      list: mocks.listSavedViews, create: mocks.createSavedView, remove: mocks.removeSavedView,
    },
  },
}))

vi.mock('../../stores/auth', () => ({
  useAuthStore: () => ({
    username: 'synthetic-user',
    role: mocks.role,
    session: { userId: 1 },
    hasRole: (...roles: string[]) => roles.includes(mocks.role),
  }),
}))

vi.mock('../../stores/preferences', () => ({
  usePreferencesStore: () => ({
    load: mocks.loadPreferences,
    applyTheme: mocks.applyPreferencesTheme,
    reset: mocks.resetPreferences,
  }),
}))

import AppLayout from '../../layouts/AppLayout.vue'
import StatisticsView from './StatisticsView.vue'
import { clearSavedViewsCache } from '../savedViews/savedViews'
import {
  FLIGHT_STATISTICS_CHART_DESCRIPTIONS,
  FLIGHT_STATISTICS_CHART_TITLES,
  FLIGHT_STATISTICS_SECTION_TITLES,
  HOUR_KEYS,
  MONTH_KEYS,
  WEEKDAY_KEYS,
  formatDuration,
  formatFlightHours,
} from './flightStatistics'

const CHART_TITLES = [
  FLIGHT_STATISTICS_CHART_TITLES.calendarHeatmap,
  FLIGHT_STATISTICS_CHART_TITLES.monthlyFlights,
  FLIGHT_STATISTICS_CHART_TITLES.monthlyFlightHours,
  FLIGHT_STATISTICS_CHART_TITLES.durationDistribution,
  FLIGHT_STATISTICS_CHART_TITLES.weekdayFlights,
  FLIGHT_STATISTICS_CHART_TITLES.hourFlights,
  FLIGHT_STATISTICS_CHART_TITLES.monthFlights,
] as const

const SECTION_TITLES = Object.values(FLIGHT_STATISTICS_SECTION_TITLES)

const EXPECTED_CHART_LEGENDS: Record<string, string[]> = {
  'Flight calendar heatmap': ['Flights per day'],
  'Monthly flights': ['Flights'],
  'Monthly flight hours': ['Flight hours'],
  'Flight duration distribution': ['Flights'],
  'Flights by weekday': ['Flights'],
  'Flights by hour of day': ['Flights'],
  'Flights by month': ['Flights'],
}

function pageOf<T>(content: T[], totalPages = 1, number = 0) {
  return {
    content,
    totalPages,
    totalElements: content.length,
    number,
    size: 20,
    first: number === 0,
    last: number === totalPages - 1,
    empty: content.length === 0,
    numberOfElements: content.length,
  }
}

function statisticsFixture(): FlightStatisticsResponse {
  return {
    summary: {
      flightCount: 11,
      totalDurationSeconds: 3725,
      averageDurationSeconds: 339,
      medianDurationSeconds: 300,
      totalTakeoffs: 14,
      totalLandings: 14,
    },
    timeline: {
      daily: [
        { date: '2025-01-01', flights: 2 },
        { date: '2025-01-02', flights: 0 },
        { date: '2025-01-03', flights: 1 },
      ],
      monthly: [
        { year: 2024, month: 12, flights: 1, totalDurationSeconds: 3600 },
        { year: 2025, month: 1, flights: 10, totalDurationSeconds: 125 },
      ],
    },
    durationDistribution: {
      histogram: [
        { label: 'Under 1 min', minimumSeconds: 0, maximumSeconds: 60, flights: 4 },
        { label: '1 to under 2 min', minimumSeconds: 60, maximumSeconds: 120, flights: 3 },
        { label: '2 to under 5 min', minimumSeconds: 120, maximumSeconds: 300, flights: 2 },
        { label: '5 to under 10 min', minimumSeconds: 300, maximumSeconds: 600, flights: 1 },
        { label: '10 to under 15 min', minimumSeconds: 600, maximumSeconds: 900, flights: 1 },
        { label: '15 to under 30 min', minimumSeconds: 900, maximumSeconds: 1800, flights: 0 },
        { label: '30 to under 60 min', minimumSeconds: 1800, maximumSeconds: 3600, flights: 0 },
        { label: '60 min or more', minimumSeconds: 3600, maximumSeconds: null, flights: 0 },
      ],
      shortestDurationSeconds: 30,
      longestDurationSeconds: 3600,
      p10Seconds: 45,
      p25Seconds: 120,
      p50Seconds: 300,
      p75Seconds: 900,
      p90Seconds: 3600,
    },
    timePatterns: {
      weekdays: WEEKDAY_KEYS.map((key, index) => ({
        key,
        flights: index === 0 ? 5 : 1,
        totalDurationSeconds: index === 0 ? 1000 : 100,
      })),
      hours: HOUR_KEYS.map((key) => ({
        key,
        flights: key === '10' ? 3 : key === '12' ? 2 : 0,
        totalDurationSeconds: key === '10' ? 600 : key === '12' ? 300 : 0,
      })),
      months: MONTH_KEYS.map((key) => ({
        key,
        flights: key === '1' ? 11 : 0,
        totalDurationSeconds: key === '1' ? 3725 : 0,
      })),
    },
    rankings: {
      pilots: Array.from({ length: 12 }, (_, index) => ({
        id: index + 1,
        name: `Pilot ${index + 1}`,
        flights: 12 - index,
        totalDurationSeconds: 1000 - index * 10,
      })),
      models: [
        { id: 21, name: 'Model Alpha', flights: 6, totalDurationSeconds: 2000 },
        { id: 22, name: 'Model Bravo', flights: 4, totalDurationSeconds: 1500 },
        { id: 23, name: 'Model Charlie', flights: 1, totalDurationSeconds: 225 },
      ],
      airfields: [
        { airfieldId: 31, name: 'Public Field', flights: 7, totalDurationSeconds: 2500 },
        { airfieldId: null, name: null, flights: 2, totalDurationSeconds: 625 },
        { airfieldId: 32, name: 'Shared Field', flights: 2, totalDurationSeconds: 625 },
      ],
    },
    batteryUsage: {
      totalBatteryPacks: 23,
      averageBatteryPacksPerFlight: 2.09,
      batteries: [
        { batteryId: 41, name: 'Pack One', flights: 7, totalDurationSeconds: 6617 },
        { batteryId: 42, name: 'Pack Two', flights: 5, totalDurationSeconds: 2960 },
      ],
    },
    yearOverYear: {
      years: [2024, 2025].map((year) => ({
        year,
        flights: year === 2024 ? 1 : 10,
        totalDurationSeconds: year === 2024 ? 3600 : 125,
        months: MONTH_KEYS.map((key) => ({
          year,
          month: Number(key),
          flights: (year === 2024 && key === '12') || (year === 2025 && key === '1') ? 1 : 0,
          totalDurationSeconds: year === 2024 && key === '12' ? 3600
            : year === 2025 && key === '1' ? 125 : 0,
        })),
      })),
    },
  }
}

function zeroStatistics(): FlightStatisticsResponse {
  return {
    summary: {
      flightCount: 0,
      totalDurationSeconds: 0,
      averageDurationSeconds: 0,
      medianDurationSeconds: 0,
      totalTakeoffs: 0,
      totalLandings: 0,
    },
    timeline: { daily: [], monthly: [] },
    durationDistribution: {
      histogram: [
        { label: 'Under 1 min', minimumSeconds: 0, maximumSeconds: 60, flights: 0 },
        { label: '1 to under 2 min', minimumSeconds: 60, maximumSeconds: 120, flights: 0 },
        { label: '2 to under 5 min', minimumSeconds: 120, maximumSeconds: 300, flights: 0 },
        { label: '5 to under 10 min', minimumSeconds: 300, maximumSeconds: 600, flights: 0 },
        { label: '10 to under 15 min', minimumSeconds: 600, maximumSeconds: 900, flights: 0 },
        { label: '15 to under 30 min', minimumSeconds: 900, maximumSeconds: 1800, flights: 0 },
        { label: '30 to under 60 min', minimumSeconds: 1800, maximumSeconds: 3600, flights: 0 },
        { label: '60 min or more', minimumSeconds: 3600, maximumSeconds: null, flights: 0 },
      ],
      shortestDurationSeconds: 0,
      longestDurationSeconds: 0,
      p10Seconds: 0,
      p25Seconds: 0,
      p50Seconds: 0,
      p75Seconds: 0,
      p90Seconds: 0,
    },
    timePatterns: {
      weekdays: WEEKDAY_KEYS.map((key) => ({ key, flights: 0, totalDurationSeconds: 0 })),
      hours: HOUR_KEYS.map((key) => ({ key, flights: 0, totalDurationSeconds: 0 })),
      months: MONTH_KEYS.map((key) => ({ key, flights: 0, totalDurationSeconds: 0 })),
    },
    rankings: { pilots: [], models: [], airfields: [] },
    batteryUsage: { totalBatteryPacks: 0, averageBatteryPacksPerFlight: 0, batteries: [] },
    yearOverYear: { years: [] },
  }
}

function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (reason?: unknown) => void
  const promise = new Promise<T>((done, fail) => {
    resolve = done
    reject = fail
  })
  return { promise, resolve, reject }
}

const mounted: Array<{ unmount: () => void }> = []

function track<T extends { unmount: () => void }>(wrapper: T): T {
  mounted.push(wrapper)
  return wrapper
}

async function mountView() {
  const wrapper = track(mount(StatisticsView))
  await flushPromises()
  return wrapper
}

function metricValue(wrapper: ReturnType<typeof mount>, label: string) {
  const item = wrapper.findAll('.statistics-metrics > div')
    .find((entry) => entry.find('dt').text() === label)
  if (!item) throw new Error(`Missing metric ${label}`)
  return item.find('dd').text()
}

function chartFigure(wrapper: ReturnType<typeof mount>, title: string) {
  const figure = wrapper.findAll('figure[data-chart-title]')
    .find((item) => item.attributes('data-chart-title') === title)
  if (!figure) throw new Error(`Missing chart figure ${title}`)
  return figure
}

function tableRows(table: ReturnType<ReturnType<typeof mount>['get']>) {
  return table.findAll('tbody tr').map((row) => [...row.findAll('th, td')].map((cell) => cell.text()))
}

function paged(first: Record<string, unknown>, second: Record<string, unknown>) {
  return (page: number) => Promise.resolve(page === 0
    ? pageOf([first], 2, 0)
    : pageOf([second], 2, 1))
}

function setupReferences() {
  mocks.listPilots.mockImplementation(paged({ id: 1, name: 'Alpha Pilot' }, { id: 2, name: 'Beta Pilot' }))
  mocks.listModels.mockImplementation(paged({ id: 3, name: 'Model Alpha' }, { id: 4, name: 'Model Bravo' }))
  mocks.listAirfields.mockResolvedValue(pageOf([{ id: 5, name: 'Public Field' }]))
  mocks.listBatteries.mockImplementation(paged({ id: 6, name: 'Pack One' }, { id: 7, name: 'Pack Two' }))
}

beforeEach(() => {
  vi.resetAllMocks()
  mocks.role = 'ADMIN'
  mocks.route = reactive({ name: 'statistics', query: {} })
  setupReferences()
  mocks.listSavedViews.mockResolvedValue(pageOf([]))
  mocks.createSavedView.mockReset()
  mocks.removeSavedView.mockReset()
  clearSavedViewsCache()
  mocks.loadPreferences.mockResolvedValue(undefined)
  mocks.applyPreferencesTheme.mockReset()
  mocks.resetPreferences.mockReset()
  mocks.statistics.mockResolvedValue(statisticsFixture())
  mocks.replace.mockImplementation((location: { query?: Record<string, string | string[] | undefined> }) => {
    mocks.route.query = { ...(location.query ?? {}) }
    return Promise.resolve()
  })
})

afterEach(() => {
  mounted.splice(0).forEach((wrapper) => wrapper.unmount())
})

describe('StatisticsView role parity and content', () => {
  it.each(['ADMIN', 'PILOT', 'VIEWER'] as const)('%s sees the read-only statistics page with every section and chart', async (role) => {
    mocks.role = role
    const wrapper = await mountView()

    expect(wrapper.get('h1').text()).toBe('Statistics')
    const form = wrapper.get('form[aria-label="Filter statistics"]')
    expect(form.findAll('label.field-label').map((label) => label.text())).toEqual([
      'Pilot', 'Model', 'Airfield', 'Battery', 'Takeoff on or after', 'Takeoff on or before',
    ])
    const controls = form.findAll('select, input, button')
    expect(controls.map((control) => control.element.tagName.toLowerCase())).toEqual([
      'select', 'select', 'select', 'select', 'input', 'input', 'button', 'button',
    ])
    expect(controls.map((control) => (control.element as HTMLInputElement).value)).toEqual([
      '', '', '', '', '', '', '', '',
    ])
    expect(form.findAll('select')[0].findAll('option').map((option) => option.text()))
      .toEqual(['All pilots', 'Alpha Pilot', 'Beta Pilot'])
    expect(form.findAll('select')[1].findAll('option').map((option) => option.text()))
      .toEqual(['All models', 'Model Alpha', 'Model Bravo'])
    expect(form.findAll('select')[2].findAll('option').map((option) => option.text()))
      .toEqual(['All airfields', 'Public Field'])
    expect(form.findAll('select')[3].findAll('option').map((option) => option.text()))
      .toEqual(['All batteries', 'Pack One', 'Pack Two'])
    expect(form.get('button[type="submit"]').text()).toBe('Apply')
    expect(form.findAll('button').map((button) => button.text())).toEqual(['Apply', 'Reset filters'])

    expect(wrapper.findAll('h2').map((heading) => heading.text())).toEqual(SECTION_TITLES)
    expect(wrapper.findAll('figure[data-chart-title]').map((figure) => figure.attributes('data-chart-title')))
      .toEqual(CHART_TITLES)
    for (const title of CHART_TITLES) {
      const figure = chartFigure(wrapper, title)
      expect(figure.get('figcaption').text()).toBe(title)
      expect(figure.get('.chart-legend').attributes('aria-label')).toBe(`Legend for ${title}`)
      const legendItems = figure.findAll('.chart-legend .chart-legend-item')
      expect(legendItems.map((item) => item.attributes('data-series'))).toEqual(EXPECTED_CHART_LEGENDS[title])
      expect(legendItems.map((item) => item.get('span:not(.legend-marker)').text()))
        .toEqual(EXPECTED_CHART_LEGENDS[title])
      const svg = figure.get('svg')
      expect(svg.attributes('role')).toBe('img')
      const labelledBy = (svg.attributes('aria-labelledby') ?? '').split(' ')
      expect(labelledBy).toHaveLength(2)
      expect(figure.get(`#${labelledBy[0]}`).text()).toBe(title)
      expect(figure.get(`#${labelledBy[1]}`).text().trim().length).toBeGreaterThan(0)
      expect(figure.get('details summary').text()).toBe(`Show data table for ${title}`)
      const table = figure.get('table')
      expect(table.attributes('aria-label')).toBe(`${title} data table`)
      expect(table.get('caption').text()).toBe(`${title} data`)
    }

    expect(metricValue(wrapper, 'Flights')).toBe('11')
    expect(metricValue(wrapper, 'Total flight time')).toBe('1h 02m')
    expect(metricValue(wrapper, 'Average duration')).toBe('5m 39s')
    expect(metricValue(wrapper, 'Median duration')).toBe('5m 00s')
    expect(metricValue(wrapper, 'Takeoffs and landings')).toBe('14 takeoffs and 14 landings')
    expect(metricValue(wrapper, 'Shortest')).toBe('0m 30s')
    expect(metricValue(wrapper, 'Longest')).toBe('1h 00m')
    expect(metricValue(wrapper, '10th percentile')).toBe('0m 45s')
    expect(metricValue(wrapper, '25th percentile')).toBe('2m 00s')
    expect(metricValue(wrapper, '50th percentile')).toBe('5m 00s')
    expect(metricValue(wrapper, '75th percentile')).toBe('15m 00s')
    expect(metricValue(wrapper, '90th percentile')).toBe('1h 00m')
    expect(metricValue(wrapper, 'Average battery packs per flight')).toBe('2.09')
    expect(metricValue(wrapper, 'Total battery packs used')).toBe('23')

    const durationTable = chartFigure(wrapper, 'Flight duration distribution').get('table')
    expect(durationTable.findAll('thead th').map((header) => header.text()))
      .toEqual(['Duration', 'Minimum seconds', 'Maximum seconds', 'Flights'])
    expect(tableRows(durationTable)).toEqual([
      ['Under 1 min', '0', '60', '4'],
      ['1 to under 2 min', '60', '120', '3'],
      ['2 to under 5 min', '120', '300', '2'],
      ['5 to under 10 min', '300', '600', '1'],
      ['10 to under 15 min', '600', '900', '1'],
      ['15 to under 30 min', '900', '1800', '0'],
      ['30 to under 60 min', '1800', '3600', '0'],
      ['60 min or more', '3600', '—', '0'],
    ])
    const weekdayTable = chartFigure(wrapper, 'Flights by weekday').get('table')
    expect(weekdayTable.findAll('thead th').map((header) => header.text()))
      .toEqual(['Weekday', 'Flights', 'Flight time'])
    expect(tableRows(weekdayTable)).toEqual([
      ['Monday', '5', '16m 40s'], ['Tuesday', '1', '1m 40s'], ['Wednesday', '1', '1m 40s'],
      ['Thursday', '1', '1m 40s'], ['Friday', '1', '1m 40s'], ['Saturday', '1', '1m 40s'],
      ['Sunday', '1', '1m 40s'],
    ])
    const hourTable = chartFigure(wrapper, 'Flights by hour of day').get('table')
    expect(hourTable.findAll('thead th').map((header) => header.text()))
      .toEqual(['Hour (preferred timezone)', 'Flights', 'Flight time'])
    expect(tableRows(hourTable)).toHaveLength(24)
    expect(tableRows(hourTable)[10]).toEqual(['10', '3', '10m 00s'])
    const monthTable = chartFigure(wrapper, 'Flights by month').get('table')
    expect(monthTable.findAll('thead th').map((header) => header.text()))
      .toEqual(['Month (preferred timezone)', 'Flights', 'Flight time'])
    expect(tableRows(monthTable)[0]).toEqual(['Jan', '11', '1h 02m'])

    const airfieldsTable = wrapper.get('table[aria-label="Top airfields"]')
    expect(airfieldsTable.findAll('thead th').map((header) => header.text()))
      .toEqual(['Rank', 'Name', 'Flights', 'Flight time'])
    const airfieldRows = tableRows(airfieldsTable)
    expect(airfieldRows).toEqual([
      ['1', 'Public Field', '7', '41m 40s'],
      ['2', 'Shared Field', '2', '10m 25s'],
      ['3', 'Hidden airfield', '2', '10m 25s'],
    ])
    expect(airfieldsTable.findAll('a')).toHaveLength(0)
    const hiddenRow = airfieldsTable.findAll('tbody tr').find((row) => row.text().includes('Hidden airfield'))
    expect(hiddenRow?.text()).not.toContain('#')
    expect(hiddenRow?.findAll('a')).toHaveLength(0)
    expect(wrapper.get('table[aria-label="Top pilots"]').findAll('tbody tr')).toHaveLength(10)
    expect(wrapper.text()).toContain('Showing top 10 of 12')
    expect(wrapper.get('table[aria-label="Top pilots"]').findAll('tbody tr')[0].text())
      .toContain('Pilot 1')
    expect(wrapper.get('table[aria-label="Top models"]').findAll('tbody tr').map((row) => row.findAll('td')[1].text()))
      .toEqual(['Model Alpha', 'Model Bravo', 'Model Charlie'])

    const batteriesTable = wrapper.get('table[aria-label="Batteries"]')
    expect(batteriesTable.findAll('thead th').map((header) => header.text()))
      .toEqual(['Battery', 'Flights', 'Flight time'])
    expect(tableRows(batteriesTable)).toEqual([
      ['Pack One', '7', formatDuration(6617)],
      ['Pack Two', '5', formatDuration(2960)],
    ])

    const yearlyTable = wrapper.get('table[aria-label="Yearly totals"]')
    expect(tableRows(yearlyTable)).toEqual([
      ['2024', '1', formatFlightHours(3600)],
      ['2025', '10', formatFlightHours(125)],
    ])
    const monthlyTable = wrapper.get('table[aria-label="Monthly totals"]')
    expect(monthlyTable.findAll('thead th').map((header) => header.text()))
      .toEqual(['Month', 'Flights', 'Flight time'])
    expect(tableRows(monthlyTable)).toHaveLength(24)
    expect(tableRows(monthlyTable)[0]).toEqual(['2024-01', '0', '0.0 h'])
    expect(tableRows(monthlyTable)[11]).toEqual(['2024-12', '1', '1.0 h'])
    expect(tableRows(monthlyTable)[12]).toEqual(['2025-01', '1', '0.0 h'])

    expect(wrapper.findAll('a')).toHaveLength(0)
    expect(wrapper.findAll('button').map((button) => button.text())).toEqual([
      'Apply', 'Reset filters', 'Apply view', 'Delete view', 'Save view',
    ])
    expect(mocks.listFlights).not.toHaveBeenCalled()
    expect(mocks.createFlight).not.toHaveBeenCalled()
    expect(mocks.statistics).toHaveBeenCalledTimes(1)
    expect(mocks.statistics).toHaveBeenCalledWith({})
  })

  it('sorts rankings by flight time and keeps the hidden entry last on ties', async () => {
    const wrapper = await mountView()
    const select = wrapper.get('#statistics-rank-by')
    expect(select.findAll('option').map((option) => option.text())).toEqual(['Flights', 'Flight time'])
    await select.setValue('flightTime')
    const airfields = wrapper.get('table[aria-label="Top airfields"]')
    expect(tableRows(airfields).map((row) => row[1]))
      .toEqual(['Public Field', 'Shared Field', 'Hidden airfield'])
    const models = wrapper.get('table[aria-label="Top models"]')
    expect(tableRows(models).map((row) => row[1]))
      .toEqual(['Model Alpha', 'Model Bravo', 'Model Charlie'])
  })
})

describe('StatisticsView filters and URL query', () => {
  it('applies nonblank filters on form submit and saves them to the route query', async () => {
    const wrapper = await mountView()
    await wrapper.get('#statistics-pilot').setValue('2')
    await wrapper.get('#statistics-from-date').setValue('2025-01-01')
    await wrapper.get('#statistics-to-date').setValue('2025-01-02')
    await wrapper.get('form[aria-label="Filter statistics"]').trigger('submit')
    await flushPromises()
    const expected = { pilotId: '2', fromDate: '2025-01-01', toDate: '2025-01-02' }
    expect(mocks.replace).toHaveBeenLastCalledWith({ query: expected })
    expect(mocks.statistics).toHaveBeenLastCalledWith(expected)

    await wrapper.get('#statistics-model').setValue('4')
    await wrapper.get('form[aria-label="Filter statistics"]').trigger('submit')
    await flushPromises()
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { pilotId: '2', modelId: '4', fromDate: '2025-01-01', toDate: '2025-01-02' },
    })
    expect(mocks.statistics).toHaveBeenLastCalledWith({
      pilotId: '2', modelId: '4', fromDate: '2025-01-01', toDate: '2025-01-02',
    })

    await wrapper.get('#statistics-pilot').setValue('')
    await wrapper.get('#statistics-from-date').setValue('')
    await wrapper.get('form[aria-label="Filter statistics"]').trigger('submit')
    await flushPromises()
    expect(mocks.replace).toHaveBeenLastCalledWith({ query: { modelId: '4', toDate: '2025-01-02' } })
    expect(mocks.statistics).toHaveBeenLastCalledWith({ modelId: '4', toDate: '2025-01-02' })
    expect(mocks.listPilots).toHaveBeenCalledTimes(2)
  })

  it('sends one statistics request per Apply and Reset when the route query actually updates', async () => {
    const wrapper = await mountView()
    expect(mocks.statistics).toHaveBeenCalledTimes(1)
    expect(mocks.statistics).toHaveBeenCalledWith({})

    mocks.statistics.mockClear()
    await wrapper.get('#statistics-pilot').setValue('2')
    await wrapper.get('form[aria-label="Filter statistics"]').trigger('submit')
    await flushPromises()
    expect(mocks.route.query).toEqual({ pilotId: '2' })
    expect(mocks.statistics).toHaveBeenCalledTimes(1)
    expect(mocks.statistics).toHaveBeenCalledWith({ pilotId: '2' })

    mocks.statistics.mockClear()
    await wrapper.findAll('button').find((button) => button.text() === 'Reset filters')!.trigger('click')
    await flushPromises()
    expect(mocks.route.query).toEqual({})
    expect(mocks.statistics).toHaveBeenCalledTimes(1)
    expect(mocks.statistics).toHaveBeenCalledWith({})

    mocks.statistics.mockClear()
    await wrapper.get('form[aria-label="Filter statistics"]').trigger('submit')
    await flushPromises()
    expect(mocks.statistics).toHaveBeenCalledTimes(1)
    expect(mocks.statistics).toHaveBeenCalledWith({})
  })

  it('sends one statistics request and reloads no reference list on Apply, form submit, and Reset', async () => {
    const wrapper = await mountView()
    const loadCounts = () => [
      mocks.listPilots, mocks.listModels, mocks.listAirfields, mocks.listBatteries, mocks.listFlights,
    ].map((mock) => mock.mock.calls.length)
    const mountCounts = loadCounts()
    expect(mountCounts.slice(0, 4).every((count) => count > 0)).toBe(true)
    expect(mountCounts[4]).toBe(0)

    mocks.statistics.mockClear()
    await wrapper.get('#statistics-pilot').setValue('2')
    await wrapper.get('form[aria-label="Filter statistics"]').trigger('submit')
    await flushPromises()
    expect(mocks.statistics).toHaveBeenCalledTimes(1)
    expect(mocks.statistics).toHaveBeenCalledWith({ pilotId: '2' })
    expect(loadCounts()).toEqual(mountCounts)

    // A real browser Enter in a filter input dispatches the same form submit event.
    mocks.statistics.mockClear()
    await wrapper.get('#statistics-from-date').setValue('2025-01-01')
    await wrapper.get('form[aria-label="Filter statistics"]').trigger('submit')
    await flushPromises()
    expect(mocks.statistics).toHaveBeenCalledTimes(1)
    expect(mocks.statistics).toHaveBeenCalledWith({ pilotId: '2', fromDate: '2025-01-01' })
    expect(loadCounts()).toEqual(mountCounts)

    mocks.statistics.mockClear()
    await wrapper.findAll('button').find((button) => button.text() === 'Reset filters')!.trigger('click')
    await flushPromises()
    expect(mocks.statistics).toHaveBeenCalledTimes(1)
    expect(mocks.statistics).toHaveBeenCalledWith({})
    expect(loadCounts()).toEqual(mountCounts)
  })

  it('waits for the route update before the single statistics request even when the response is ready', async () => {
    const routeUpdate = deferred<void>()
    mocks.replace.mockImplementationOnce(async (location: { query?: Record<string, string | string[] | undefined> }) => {
      await routeUpdate.promise
      mocks.route.query = { ...(location.query ?? {}) }
    })
    const wrapper = await mountView()
    mocks.statistics.mockClear()

    await wrapper.get('#statistics-pilot').setValue('2')
    await wrapper.get('form[aria-label="Filter statistics"]').trigger('submit')
    await flushPromises()
    expect(mocks.statistics).not.toHaveBeenCalled()

    routeUpdate.resolve()
    await flushPromises()
    expect(mocks.statistics).toHaveBeenCalledTimes(1)
    expect(mocks.statistics).toHaveBeenCalledWith({ pilotId: '2' })
  })

  it('restores string route query values, ignores blanks and arrays, and sends invalid text', async () => {
    mocks.route = reactive({
      name: 'statistics',
      query: {
        pilotId: '2',
        modelId: '',
        airfieldId: 'abc',
        batteryId: ['6', '7'],
        fromDate: '2025-13-40',
      },
    })
    const wrapper = await mountView()
    expect(mocks.statistics).toHaveBeenCalledWith({ pilotId: '2', airfieldId: 'abc', fromDate: '2025-13-40' })
    expect((wrapper.get('#statistics-pilot').element as HTMLSelectElement).value).toBe('2')
    expect((wrapper.get('#statistics-model').element as HTMLSelectElement).value).toBe('')
    expect((wrapper.get('#statistics-airfield').element as HTMLSelectElement).value).toBe('')
  })

  it('clears controls, query keys, and reloads on Reset filters', async () => {
    mocks.route = reactive({ name: 'statistics', query: { pilotId: '5', fromDate: '2025-01-01' } })
    const wrapper = await mountView()
    await wrapper.findAll('button').find((button) => button.text() === 'Reset filters')!.trigger('click')
    await flushPromises()
    expect(mocks.replace).toHaveBeenLastCalledWith({ query: {} })
    expect(mocks.statistics).toHaveBeenLastCalledWith({})
    expect((wrapper.get('#statistics-pilot').element as HTMLSelectElement).value).toBe('')
    expect((wrapper.get('#statistics-from-date').element as HTMLInputElement).value).toBe('')
  })
})

describe('StatisticsView loading, errors, and empty data', () => {
  it('shows the dedicated loading element and hides sections while a request is pending', async () => {
    const pending = deferred<FlightStatisticsResponse>()
    mocks.statistics.mockReturnValue(pending.promise)
    const wrapper = track(mount(StatisticsView))
    await flushPromises()
    const loading = wrapper.get('.statistics-loading')
    expect(loading.text()).toBe('Loading flight statistics…')
    expect(loading.attributes('role')).toBe('status')
    expect(wrapper.find('h2').exists()).toBe(false)
    expect(wrapper.findAll('figure[data-chart-title]')).toHaveLength(0)
    pending.resolve(statisticsFixture())
    await flushPromises()
    expect(wrapper.find('.statistics-loading').exists()).toBe(false)
    expect(wrapper.findAll('h2')).toHaveLength(7)
  })

  it('shows a failed statistics request message and retries the active filters with retained values', async () => {
    mocks.statistics.mockRejectedValueOnce(new ApiError(400, 'Request could not be parsed'))
    const wrapper = await mountView()
    const alert = wrapper.get('[role="alert"]')
    expect(alert.text()).toContain('Request could not be parsed')
    expect(wrapper.find('h2').exists()).toBe(false)
    await wrapper.get('#statistics-pilot').setValue('2')
    const retry = alert.findAll('button').find((button) => button.text() === 'Retry')!
    await retry.trigger('click')
    await flushPromises()
    expect(mocks.statistics).toHaveBeenLastCalledWith({})
    expect(wrapper.findAll('h2')).toHaveLength(7)
  })

  it('shows a failed reference request with error and Retry, then loads the options', async () => {
    mocks.listPilots.mockRejectedValueOnce(new ApiError(500, 'Reference lists failed'))
    const wrapper = await mountView()
    const alert = wrapper.get('[role="alert"]')
    expect(alert.text()).toContain('Reference lists failed')
    expect(wrapper.findAll('h2')).toHaveLength(7)
    await alert.findAll('button').find((button) => button.text() === 'Retry')!.trigger('click')
    await flushPromises()
    expect(wrapper.get('#statistics-pilot').findAll('option').map((option) => option.text()))
      .toEqual(['All pilots', 'Alpha Pilot', 'Beta Pilot'])
  })

  it('renders all seven sections with zero values and chart empty states for zero flights', async () => {
    mocks.statistics.mockResolvedValue(zeroStatistics())
    const wrapper = await mountView()
    expect(wrapper.findAll('h2').map((heading) => heading.text())).toEqual(SECTION_TITLES)
    expect(metricValue(wrapper, 'Flights')).toBe('0')
    expect(metricValue(wrapper, 'Total flight time')).toBe('—')
    expect(metricValue(wrapper, 'Average duration')).toBe('—')
    expect(metricValue(wrapper, 'Median duration')).toBe('—')
    expect(metricValue(wrapper, 'Takeoffs and landings')).toBe('0 takeoffs and 0 landings')
    expect(metricValue(wrapper, 'Average battery packs per flight')).toBe('0.00')
    expect(metricValue(wrapper, 'Total battery packs used')).toBe('0')
    expect(wrapper.text()).toContain('No batteries were used by the matching flights.')
    for (const title of CHART_TITLES) {
      const figure = chartFigure(wrapper, title)
      expect(figure.get('.chart-empty').text()).toBe('No values are available for this chart.')
      expect(figure.get('.chart-empty').attributes('role')).toBe('status')
      expect(figure.findAll('svg rect')).toHaveLength(0)
      expect(figure.findAll('tbody tr')).toHaveLength(0)
    }
    expect(wrapper.get('table[aria-label="Top pilots"]').findAll('tbody tr')).toHaveLength(0)
    expect(wrapper.get('table[aria-label="Top models"]').findAll('tbody tr')).toHaveLength(0)
    expect(wrapper.get('table[aria-label="Top airfields"]').findAll('tbody tr')).toHaveLength(0)
    expect(wrapper.get('table[aria-label="Yearly totals"]').findAll('tbody tr')).toHaveLength(0)
    expect(wrapper.get('table[aria-label="Monthly totals"]').findAll('tbody tr')).toHaveLength(0)
    expect(wrapper.find('table[aria-label="Batteries"]').exists()).toBe(false)
  })
})

describe('StatisticsView stale response handling', () => {
  it('ignores superseded results and errors after an Apply, route navigation, or Reset filters', async () => {
    let current = deferred<FlightStatisticsResponse>()
    mocks.statistics.mockImplementation(() => current.promise)
    const first = current
    const wrapper = await mountView()
    expect(mocks.statistics).toHaveBeenCalledTimes(1)

    current = deferred<FlightStatisticsResponse>()
    const second = current
    await wrapper.get('#statistics-pilot').setValue('2')
    await wrapper.get('form[aria-label="Filter statistics"]').trigger('submit')
    await flushPromises()
    expect(mocks.statistics).toHaveBeenCalledTimes(2)

    first.resolve(statisticsFixture())
    await flushPromises()
    expect(wrapper.find('.statistics-loading').exists()).toBe(true)
    expect(wrapper.find('h2').exists()).toBe(false)

    second.resolve(zeroStatistics())
    await flushPromises()
    expect(wrapper.findAll('h2')).toHaveLength(7)
    expect(metricValue(wrapper, 'Flights')).toBe('0')

    current = deferred<FlightStatisticsResponse>()
    const third = current
    await wrapper.get('#statistics-pilot').setValue('1')
    await wrapper.get('form[aria-label="Filter statistics"]').trigger('submit')
    await flushPromises()
    current = deferred<FlightStatisticsResponse>()
    const fourth = current
    await wrapper.findAll('button').find((button) => button.text() === 'Reset filters')!.trigger('click')
    await flushPromises()
    third.reject(new ApiError(400, 'Stale failure'))
    await flushPromises()
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    expect(wrapper.find('.statistics-loading').exists()).toBe(true)
    expect(wrapper.find('h2').exists()).toBe(false)

    fourth.resolve(statisticsFixture())
    await flushPromises()
    expect(wrapper.findAll('h2')).toHaveLength(7)
    expect(metricValue(wrapper, 'Flights')).toBe('11')

    current = deferred<FlightStatisticsResponse>()
    const fifth = current
    mocks.route.query = { modelId: '4' }
    await flushPromises()
    expect(mocks.statistics).toHaveBeenLastCalledWith({ modelId: '4' })
    fifth.resolve(statisticsFixture())
    await flushPromises()
    expect(wrapper.findAll('h2')).toHaveLength(7)

    current = deferred<FlightStatisticsResponse>()
    const sixth = current
    await wrapper.get('#statistics-model').setValue('3')
    await wrapper.get('form[aria-label="Filter statistics"]').trigger('submit')
    await flushPromises()
    expect(mocks.statistics).toHaveBeenLastCalledWith({ modelId: '3' })
    current = deferred<FlightStatisticsResponse>()
    const seventh = current
    await wrapper.get('#statistics-model').setValue('4')
    await wrapper.get('form[aria-label="Filter statistics"]').trigger('submit')
    await flushPromises()
    expect(mocks.statistics).toHaveBeenLastCalledWith({ modelId: '4' })
    sixth.reject(new ApiError(400, 'Stale apply failure'))
    await flushPromises()
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    expect(wrapper.find('.statistics-loading').exists()).toBe(true)
    seventh.resolve(zeroStatistics())
    await flushPromises()
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    expect(wrapper.findAll('h2')).toHaveLength(7)
    expect(metricValue(wrapper, 'Flights')).toBe('0')
  })

  it('ignores superseded results and errors that arrive after the newer request has settled', async () => {
    let current = deferred<FlightStatisticsResponse>()
    mocks.statistics.mockImplementation(() => current.promise)
    const wrapper = await mountView()
    const first = current

    current = deferred<FlightStatisticsResponse>()
    const second = current
    await wrapper.get('#statistics-pilot').setValue('2')
    await wrapper.get('form[aria-label="Filter statistics"]').trigger('submit')
    await flushPromises()
    second.resolve(zeroStatistics())
    await flushPromises()
    expect(wrapper.find('.statistics-loading').exists()).toBe(false)
    expect(metricValue(wrapper, 'Flights')).toBe('0')
    first.resolve(statisticsFixture())
    await flushPromises()
    expect(metricValue(wrapper, 'Flights')).toBe('0')
    expect(wrapper.find('.statistics-loading').exists()).toBe(false)
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)

    current = deferred<FlightStatisticsResponse>()
    const third = current
    await wrapper.get('#statistics-model').setValue('3')
    await wrapper.get('form[aria-label="Filter statistics"]').trigger('submit')
    await flushPromises()
    current = deferred<FlightStatisticsResponse>()
    const fourth = current
    await wrapper.findAll('button').find((button) => button.text() === 'Reset filters')!.trigger('click')
    await flushPromises()
    fourth.resolve(statisticsFixture())
    await flushPromises()
    expect(metricValue(wrapper, 'Flights')).toBe('11')
    third.reject(new ApiError(400, 'Late stale failure'))
    await flushPromises()
    expect(metricValue(wrapper, 'Flights')).toBe('11')
    expect(wrapper.find('.statistics-loading').exists()).toBe(false)
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)

    current = deferred<FlightStatisticsResponse>()
    const fifth = current
    await wrapper.get('#statistics-pilot').setValue('1')
    await wrapper.get('form[aria-label="Filter statistics"]').trigger('submit')
    await flushPromises()
    current = deferred<FlightStatisticsResponse>()
    const sixth = current
    mocks.route.query = { modelId: '4' }
    await flushPromises()
    expect(mocks.statistics).toHaveBeenLastCalledWith({ modelId: '4' })
    sixth.resolve(zeroStatistics())
    await flushPromises()
    expect(metricValue(wrapper, 'Flights')).toBe('0')
    fifth.resolve(statisticsFixture())
    await flushPromises()
    expect(metricValue(wrapper, 'Flights')).toBe('0')
    expect(wrapper.find('.statistics-loading').exists()).toBe(false)
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })

  it('ignores completions after unmount', async () => {
    const pending = deferred<FlightStatisticsResponse>()
    mocks.statistics.mockReturnValueOnce(pending.promise)
    const wrapper = mount(StatisticsView)
    await flushPromises()
    wrapper.unmount()
    pending.resolve(statisticsFixture())
    await flushPromises()
    expect(wrapper.findAll('h2')).toHaveLength(0)

    const failing = deferred<FlightStatisticsResponse>()
    mocks.statistics.mockReturnValueOnce(failing.promise)
    const second = mount(StatisticsView)
    await flushPromises()
    second.unmount()
    failing.reject(new ApiError(400, 'Late failure'))
    await flushPromises()
    expect(second.find('[role="alert"]').exists()).toBe(false)
  })
})

const detailMounts: string[] = []
const DetailProbe = defineComponent({
  name: 'DetailProbe',
  setup() {
    const route = useRoute()
    detailMounts.push(String(route.params.id))
    return () => h('p', { 'data-detail': String(route.params.id) }, `Detail ${String(route.params.id)}`)
  },
})

function StubPage(name: string) {
  return defineComponent({
    name: `Stub${name}`,
    setup: () => () => h('p', `Page ${name}`),
  })
}

function buildLayoutRouter() {
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/login', name: 'login', component: StubPage('login') },
      { path: '/register', name: 'register', component: StubPage('register') },
      {
        path: '/',
        component: AppLayout,
        children: [
          { path: '', name: 'dashboard', component: StubPage('dashboard') },
          { path: 'search', name: 'search', component: StubPage('search') },
          { path: 'pilots', name: 'pilots', component: StubPage('pilots') },
          { path: 'pilots/:id', name: 'pilot-detail', component: DetailProbe },
          { path: 'models', name: 'models', component: StubPage('models') },
          { path: 'models/:id', name: 'model-detail', component: DetailProbe },
          { path: 'airfields', name: 'airfields', component: StubPage('airfields') },
          { path: 'airfields/:id', name: 'airfield-detail', component: DetailProbe },
          { path: 'flights', name: 'flights', component: StubPage('flights') },
          { path: 'flights/:id', name: 'flight-detail', component: DetailProbe },
          { path: 'calendar', name: 'calendar', component: StubPage('calendar') },
          { path: 'batteries', name: 'batteries', component: StubPage('batteries') },
          { path: 'batteries/:id', name: 'battery-detail', component: DetailProbe },
          { path: 'statistics', name: 'statistics', component: StatisticsView },
          { path: 'users', name: 'users', component: StubPage('users') },
          { path: 'data-transfer', name: 'data-transfer', component: StubPage('data-transfer') },
          { path: 'preferences', name: 'preferences', component: StubPage('preferences') },
        ],
      },
    ],
  })
}

const RouterRoot = defineComponent({
  name: 'RouterRoot',
  setup: () => () => h(RouterView),
})

async function mountLayoutAt(path: string) {
  const router = buildLayoutRouter()
  await router.push(path)
  await router.isReady()
  const wrapper = track(mount(RouterRoot, { global: { plugins: [router] } }))
  await flushPromises()
  return { router, wrapper }
}

describe('AppLayout keyed statistics route', () => {
  beforeEach(() => {
    detailMounts.splice(0)
    mocks.listPilots.mockResolvedValue(pageOf([{ id: 1, name: 'Alpha Pilot' }, { id: 2, name: 'Beta Pilot' }]))
    mocks.listModels.mockResolvedValue(pageOf([{ id: 3, name: 'Model Alpha' }]))
    mocks.listAirfields.mockResolvedValue(pageOf([{ id: 4, name: 'Public Field' }]))
    mocks.listBatteries.mockResolvedValue(pageOf([{ id: 5, name: 'Pack One' }]))
    mocks.listFlights.mockResolvedValue(pageOf([]))
    mocks.statistics.mockResolvedValue(zeroStatistics())
  })

  it('sends no reference-list request on Apply, Enter form submission, or Reset with the real router', async () => {
    const { router, wrapper } = await mountLayoutAt('/statistics')
    const loadCounts = () => [
      mocks.listPilots, mocks.listModels, mocks.listAirfields, mocks.listBatteries, mocks.listFlights,
    ].map((mock) => mock.mock.calls.length)
    const mountCounts = loadCounts()
    expect(mountCounts.slice(0, 4)).toEqual([1, 1, 1, 1])
    expect(mountCounts[4]).toBe(0)
    expect(mocks.statistics).toHaveBeenCalledTimes(1)
    expect(mocks.statistics).toHaveBeenCalledWith({})
    const heading = wrapper.get('h1').element

    mocks.statistics.mockClear()
    await wrapper.get('#statistics-pilot').setValue('2')
    await wrapper.get('form[aria-label="Filter statistics"]').trigger('submit')
    await flushPromises()
    expect(router.currentRoute.value.fullPath).toBe('/statistics?pilotId=2')
    expect(mocks.statistics).toHaveBeenCalledTimes(1)
    expect(mocks.statistics).toHaveBeenCalledWith({ pilotId: '2' })
    expect(loadCounts()).toEqual(mountCounts)
    expect(wrapper.get('h1').element).toBe(heading)

    // A real browser Enter in a filter input dispatches the same form submit event.
    mocks.statistics.mockClear()
    await wrapper.get('#statistics-from-date').setValue('2025-01-01')
    await wrapper.get('form[aria-label="Filter statistics"]').trigger('submit')
    await flushPromises()
    expect(router.currentRoute.value.fullPath).toBe('/statistics?pilotId=2&fromDate=2025-01-01')
    expect(mocks.statistics).toHaveBeenCalledTimes(1)
    expect(mocks.statistics).toHaveBeenCalledWith({ pilotId: '2', fromDate: '2025-01-01' })
    expect(loadCounts()).toEqual(mountCounts)
    expect(wrapper.get('h1').element).toBe(heading)

    mocks.statistics.mockClear()
    await wrapper.findAll('button').find((button) => button.text() === 'Reset filters')!.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.fullPath).toBe('/statistics')
    expect(mocks.statistics).toHaveBeenCalledTimes(1)
    expect(mocks.statistics).toHaveBeenCalledWith({})
    expect(loadCounts()).toEqual(mountCounts)
    expect(wrapper.get('h1').element).toBe(heading)
  })

  it('keeps the fullPath remount for detail routes', async () => {
    const { router, wrapper } = await mountLayoutAt('/pilots/1')
    expect(detailMounts).toEqual(['1'])
    expect(wrapper.get('[data-detail]').text()).toBe('Detail 1')

    await router.push('/pilots/2')
    await flushPromises()
    expect(detailMounts).toEqual(['1', '2'])
    expect(wrapper.get('[data-detail]').text()).toBe('Detail 2')
  })
})

describe('StatisticsView chart tooltips', () => {
  it('chart-tooltip-component-statistics', async () => {
    const wrapper = await mountView()
    const emitPointer = async (element: Element, type: 'pointerenter' | 'pointerleave') => {
      element.dispatchEvent(new Event(type))
      await nextTick()
    }
    const emitFocus = async (element: Element) => {
      element.dispatchEvent(new FocusEvent('focus'))
      await nextTick()
    }
    const emitBlur = async (element: Element) => {
      element.dispatchEvent(new FocusEvent('blur'))
      await nextTick()
    }
    const emitKey = async (element: Element, key: string) => {
      element.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }))
      await nextTick()
    }
    const emitEscape = async () => {
      document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }))
      await nextTick()
    }
    const tooltipState = (figure: ReturnType<typeof chartFigure>) => {
      const tooltip = figure.get('.chart-tooltip')
      return {
        hidden: tooltip.attributes('hidden') !== undefined,
        heading: tooltip.find('.chart-tooltip-heading').exists()
          ? tooltip.get('.chart-tooltip-heading').text() : '',
        rows: tooltip.findAll('.chart-tooltip-row').map((row) => ({
          label: row.get('dt').text(),
          value: row.get('dd').text(),
        })),
      }
    }

    expect(wrapper.findAll('figure[data-chart-title]')).toHaveLength(7)
    const descriptions: Record<string, string> = {
      [FLIGHT_STATISTICS_CHART_TITLES.calendarHeatmap]: FLIGHT_STATISTICS_CHART_DESCRIPTIONS.calendarHeatmap,
      [FLIGHT_STATISTICS_CHART_TITLES.monthlyFlights]: FLIGHT_STATISTICS_CHART_DESCRIPTIONS.monthlyFlights,
      [FLIGHT_STATISTICS_CHART_TITLES.monthlyFlightHours]: FLIGHT_STATISTICS_CHART_DESCRIPTIONS.monthlyFlightHours,
      [FLIGHT_STATISTICS_CHART_TITLES.durationDistribution]: FLIGHT_STATISTICS_CHART_DESCRIPTIONS.durationDistribution,
      [FLIGHT_STATISTICS_CHART_TITLES.weekdayFlights]: FLIGHT_STATISTICS_CHART_DESCRIPTIONS.weekdayFlights,
      [FLIGHT_STATISTICS_CHART_TITLES.hourFlights]: FLIGHT_STATISTICS_CHART_DESCRIPTIONS.hourFlights,
      [FLIGHT_STATISTICS_CHART_TITLES.monthFlights]: FLIGHT_STATISTICS_CHART_DESCRIPTIONS.monthFlights,
    }
    for (const title of CHART_TITLES) {
      const figure = chartFigure(wrapper, title)
      const capId = figure.attributes('aria-labelledby')
      expect(figure.get('figcaption').text()).toBe(title)
      expect(figure.get(`#${capId}`).text()).toBe(title)
      expect(figure.get('.chart-legend').attributes('aria-label')).toBe(`Legend for ${title}`)
      expect(figure.get('details summary').text()).toBe(`Show data table for ${title}`)
      expect(figure.get('table').attributes('aria-label')).toBe(`${title} data table`)
      expect(figure.get('table caption').text()).toBe(`${title} data`)
      const svg = figure.get('svg')
      expect(svg.attributes('role')).toBe('img')
      expect(figure.findAll('svg title')).toHaveLength(1)
      expect(figure.findAll('svg > title')).toHaveLength(1)
      expect(figure.findAll('svg > desc')).toHaveLength(1)
      expect(figure.get('svg > desc').text()).toBe(descriptions[title])
      expect(figure.findAll('svg rect title, svg circle title, svg polygon title, svg path title'))
        .toHaveLength(0)
      const tooltip = figure.get('.chart-tooltip')
      expect(tooltip.attributes('hidden')).toBeDefined()
      expect(tooltip.attributes('style')).toContain('pointer-events: none')
      expect(tooltip.findAll('button, input, select, textarea, a, [tabindex]')).toHaveLength(0)
    }

    const heatmap = chartFigure(wrapper, FLIGHT_STATISTICS_CHART_TITLES.calendarHeatmap)
    const heatmapRows = heatmap.findAll('tbody tr').map((row) =>
      [...row.findAll('th, td')].map((cell) => cell.text()))
    const grid = heatmap.get('svg .heatmap-grid')
    expect(grid.attributes('tabindex')).toBe('0')
    expect(heatmap.findAll('svg [tabindex]')).toHaveLength(1)
    expect(heatmap.findAll('svg rect.heatmap-cell')
      .every((cell) => cell.attributes('tabindex') === undefined)).toBe(true)
    await emitFocus(grid.element)
    expect(tooltipState(heatmap)).toEqual({
      hidden: false,
      heading: heatmapRows[0][0],
      rows: [{ label: 'Flights', value: heatmapRows[0][1] }],
    })
    expect(grid.attributes('aria-label')).toBe(`${heatmapRows[0][0]}, Flights: ${heatmapRows[0][1]}`)
    expect(heatmap.find('.chart-focus-ring').exists()).toBe(true)
    await emitKey(grid.element, 'ArrowRight')
    expect(tooltipState(heatmap).heading).toBe(heatmapRows[1][0])
    expect(grid.attributes('aria-label')).toBe(`${heatmapRows[1][0]}, Flights: ${heatmapRows[1][1]}`)
    await emitKey(grid.element, 'ArrowUp')
    expect(tooltipState(heatmap).heading).toBe(heatmapRows[1][0])
    await emitKey(grid.element, 'ArrowLeft')
    expect(tooltipState(heatmap).heading).toBe(heatmapRows[0][0])
    await emitEscape()
    expect(tooltipState(heatmap).hidden).toBe(true)
    expect(heatmap.find('.chart-focus-ring').exists()).toBe(true)
    await emitBlur(grid.element)

    const barTitles = [
      FLIGHT_STATISTICS_CHART_TITLES.monthlyFlights,
      FLIGHT_STATISTICS_CHART_TITLES.monthlyFlightHours,
      FLIGHT_STATISTICS_CHART_TITLES.durationDistribution,
      FLIGHT_STATISTICS_CHART_TITLES.weekdayFlights,
      FLIGHT_STATISTICS_CHART_TITLES.hourFlights,
      FLIGHT_STATISTICS_CHART_TITLES.monthFlights,
    ] as const
    for (const title of barTitles) {
      const figure = chartFigure(wrapper, title)
      const legend = figure.get('.chart-legend-item span:not(.legend-marker)').text()
      const headers = figure.findAll('thead th').map((cell) => cell.text())
      const columnIndex = headers.indexOf(legend)
      expect(columnIndex).toBeGreaterThan(0)
      const tableRows = figure.findAll('tbody tr').map((row) =>
        [...row.findAll('th, td')].map((cell) => cell.text()))
      const bars = figure.findAll('svg rect.chart-bar')
      expect(bars.length).toBeGreaterThan(0)
      expect(tableRows).toHaveLength(bars.length)
      expect(figure.findAll('svg [tabindex]')).toHaveLength(bars.length)
      for (const [index, bar] of bars.entries()) {
        const row = tableRows[index]
        expect(bar.attributes('tabindex')).toBe('0')
        expect(bar.attributes('role')).toBe('img')
        expect(bar.attributes('aria-label'))
          .toBe(`${row[0]}, ${legend}: ${row[columnIndex]}`)
      }
      const representativeIndex = Math.max(0, tableRows.findIndex((row) =>
        !['0', '0.0 h', '—'].includes(row[columnIndex])))
      const representative = bars[representativeIndex]
      const row = tableRows[representativeIndex]
      await emitPointer(representative.element, 'pointerenter')
      let content = tooltipState(figure)
      expect(content.hidden).toBe(false)
      expect(content.heading).toBe(row[0])
      expect(content.rows).toEqual([{ label: legend, value: row[columnIndex] }])
      await emitPointer(representative.element, 'pointerleave')
      expect(tooltipState(figure).hidden).toBe(true)
      await emitFocus(representative.element)
      content = tooltipState(figure)
      expect(content.hidden).toBe(false)
      expect(content.rows).toEqual([{ label: legend, value: row[columnIndex] }])
      expect(figure.find('.chart-focus-ring').exists()).toBe(true)
      await emitEscape()
      expect(tooltipState(figure).hidden).toBe(true)
      expect(figure.find('.chart-focus-ring').exists()).toBe(true)
      await emitBlur(representative.element)
      expect(figure.find('.chart-focus-ring').exists()).toBe(false)
      expect(tooltipState(figure).hidden).toBe(true)
    }

    mocks.statistics.mockResolvedValue(zeroStatistics())
    const empty = await mountView()
    for (const title of CHART_TITLES) {
      const figure = chartFigure(empty, title)
      expect(figure.findAll('svg [tabindex]')).toHaveLength(0)
      expect(figure.get('.chart-empty').attributes('role')).toBe('status')
      expect(figure.get('.chart-empty').text()).toBe('No values are available for this chart.')
      expect(tooltipState(figure).hidden).toBe(true)
      expect(figure.find('.chart-focus-ring').exists()).toBe(false)
    }
  })
})

describe('StatisticsView saved view control', () => {
  it('applies a saved statistics view by replacing the route query and loading statistics once', async () => {
    mocks.listSavedViews.mockResolvedValue(pageOf([{
      id: 1,
      kind: 'STATISTICS',
      name: 'Stats view',
      filters: { pilotId: '2', fromDate: '2031-01-01' },
    }]))
    mocks.route.query = { pilotId: '1', sort: 'ignored' }
    const wrapper = await mountView()
    expect(wrapper.find('section[role="group"][aria-label="Saved views"]').exists()).toBe(true)
    expect(mocks.listSavedViews).toHaveBeenCalledTimes(1)
    mocks.statistics.mockClear()
    await wrapper.get('#saved-view-select').setValue('1')
    const apply = wrapper.findAll('button').find((button) => button.text().trim() === 'Apply view')!
    await apply.trigger('click')
    await flushPromises()

    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { pilotId: '2', fromDate: '2031-01-01' },
    })
    expect(mocks.statistics).toHaveBeenCalledTimes(1)
    expect(mocks.statistics).toHaveBeenCalledWith({ pilotId: '2', fromDate: '2031-01-01' })
    expect(mocks.listSavedViews).toHaveBeenCalledTimes(1)
    expect(mocks.createSavedView).not.toHaveBeenCalled()
    expect(mocks.removeSavedView).not.toHaveBeenCalled()
  })

  it('keeps no page-level horizontal overflow with the saved-view control at 1280x900 and 390x844', async () => {
    mocks.listSavedViews.mockResolvedValue(pageOf([{
      id: 1,
      kind: 'STATISTICS',
      name: 'A long synthetic statistics view name that must wrap instead of overflowing the page',
      filters: { pilotId: '2', fromDate: '2031-01-01' },
    }]))
    const originalWidth = window.innerWidth
    const originalHeight = window.innerHeight
    try {
      for (const geometry of [{ width: 1280, height: 900 }, { width: 390, height: 844 }]) {
        Object.defineProperty(window, 'innerWidth', { configurable: true, value: geometry.width })
        Object.defineProperty(window, 'innerHeight', { configurable: true, value: geometry.height })
        const wrapper = await mountView()
        expect(wrapper.find('section[role="group"][aria-label="Saved views"]').exists()).toBe(true)
        expect(document.documentElement.scrollWidth).toBeLessThanOrEqual(geometry.width + 1)
        expect(document.body.scrollWidth).toBeLessThanOrEqual(geometry.width + 1)
        wrapper.unmount()
        mounted.splice(mounted.indexOf(wrapper), 1)
      }
    } finally {
      Object.defineProperty(window, 'innerWidth', { configurable: true, value: originalWidth })
      Object.defineProperty(window, 'innerHeight', { configurable: true, value: originalHeight })
    }
  })
})
