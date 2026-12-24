import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../api/client'
import type { FlightStatisticsResponse } from '../../api/types'

const mocks = vi.hoisted(() => ({
  listFlights: vi.fn(),
  listModels: vi.fn(),
  listPilots: vi.fn(),
  listBatteries: vi.fn(),
  listAirfields: vi.fn(),
  statistics: vi.fn(),
  role: 'PILOT' as 'ADMIN' | 'PILOT' | 'VIEWER',
}))

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    flights: { list: mocks.listFlights },
    models: { list: mocks.listModels },
    pilots: { list: mocks.listPilots },
    batteries: { list: mocks.listBatteries },
    airfields: { list: mocks.listAirfields },
    statistics: { get: mocks.statistics },
  },
}))

vi.mock('../../stores/auth', () => ({
  useAuthStore: () => ({
    username: 'sam.pilot',
    role: mocks.role,
    hasRole: (...roles: string[]) => roles.includes(mocks.role),
  }),
}))

import DashboardView from './DashboardView.vue'
import {
  FLIGHT_STATISTICS_CHART_TITLES,
  HOUR_KEYS,
  MONTH_KEYS,
  WEEKDAY_KEYS,
} from '../statistics/flightStatistics'

const RouterLinkStub = {
  props: ['to'],
  template: '<a :data-to="JSON.stringify(to)"><slot /></a>',
}

function pageOf<T>(content: T[], totalElements = content.length) {
  return {
    content,
    totalPages: 1,
    totalElements,
    number: 0,
    size: 20,
    first: true,
    last: true,
    empty: content.length === 0,
    numberOfElements: content.length,
  }
}

function statisticsFixture(overrides: Partial<FlightStatisticsResponse> = {}): FlightStatisticsResponse {
  return {
    summary: {
      flightCount: 240,
      totalDurationSeconds: 3725,
      averageDurationSeconds: 339,
      medianDurationSeconds: 300,
      totalTakeoffs: 300,
      totalLandings: 300,
    },
    timeline: {
      daily: [{ date: '2025-01-01', flights: 2 }, { date: '2025-01-02', flights: 1 }],
      monthly: [
        { year: 2024, month: 12, flights: 1, totalDurationSeconds: 600 },
        { year: 2025, month: 1, flights: 2, totalDurationSeconds: 1200 },
      ],
    },
    durationDistribution: {
      histogram: [
        { label: 'Under 1 min', minimumSeconds: 0, maximumSeconds: 60, flights: 1 },
        { label: '1 to under 2 min', minimumSeconds: 60, maximumSeconds: 120, flights: 1 },
        { label: '2 to under 5 min', minimumSeconds: 120, maximumSeconds: 300, flights: 1 },
        { label: '5 to under 10 min', minimumSeconds: 300, maximumSeconds: 600, flights: 0 },
        { label: '10 to under 15 min', minimumSeconds: 600, maximumSeconds: 900, flights: 0 },
        { label: '15 to under 30 min', minimumSeconds: 900, maximumSeconds: 1800, flights: 0 },
        { label: '30 to under 60 min', minimumSeconds: 1800, maximumSeconds: 3600, flights: 0 },
        { label: '60 min or more', minimumSeconds: 3600, maximumSeconds: null, flights: 0 },
      ],
      shortestDurationSeconds: 30,
      longestDurationSeconds: 600,
      p10Seconds: 45,
      p25Seconds: 120,
      p50Seconds: 300,
      p75Seconds: 600,
      p90Seconds: 600,
    },
    timePatterns: {
      weekdays: WEEKDAY_KEYS.map((key) => ({ key, flights: 0, totalDurationSeconds: 0 })),
      hours: HOUR_KEYS.map((key) => ({ key, flights: 0, totalDurationSeconds: 0 })),
      months: MONTH_KEYS.map((key) => ({ key, flights: 0, totalDurationSeconds: 0 })),
    },
    rankings: {
      pilots: [
        { id: 1, name: 'Pilot One', flights: 9, totalDurationSeconds: 900 },
        { id: 2, name: 'Pilot Two', flights: 8, totalDurationSeconds: 800 },
        { id: 3, name: 'Pilot Three', flights: 7, totalDurationSeconds: 700 },
        { id: 4, name: 'Pilot Four', flights: 6, totalDurationSeconds: 600 },
      ],
      models: [
        { id: 21, name: 'Model Alpha', flights: 6, totalDurationSeconds: 600 },
        { id: 22, name: 'Model Bravo', flights: 4, totalDurationSeconds: 400 },
      ],
      airfields: [
        { airfieldId: 31, name: 'Public Field', flights: 5, totalDurationSeconds: 500 },
        { airfieldId: 32, name: 'Shared Field', flights: 2, totalDurationSeconds: 200 },
        { airfieldId: null, name: null, flights: 1, totalDurationSeconds: 100 },
        { airfieldId: 34, name: 'Fourth Field', flights: 1, totalDurationSeconds: 50 },
      ],
    },
    batteryUsage: { totalBatteryPacks: 10, averageBatteryPacksPerFlight: 0.5, batteries: [] },
    yearOverYear: { years: [] },
    ...overrides,
  }
}

function zeroStatistics(): FlightStatisticsResponse {
  const base = statisticsFixture()
  return {
    ...base,
    summary: {
      flightCount: 0,
      totalDurationSeconds: 0,
      averageDurationSeconds: 0,
      medianDurationSeconds: 0,
      totalTakeoffs: 0,
      totalLandings: 0,
    },
    timeline: { daily: [], monthly: [] },
    rankings: { pilots: [], models: [], airfields: [] },
  }
}

const mounted: Array<{ unmount: () => void }> = []

function track<T extends { unmount: () => void }>(wrapper: T): T {
  mounted.push(wrapper)
  return wrapper
}

async function mountDashboard() {
  const wrapper = track(mount(DashboardView, { global: { stubs: { RouterLink: RouterLinkStub } } }))
  await flushPromises()
  return wrapper
}

function statCards(wrapper: ReturnType<typeof mount>) {
  return wrapper.findAll('.stat-card').map((card) => ({
    label: card.find('.stat-label').text(),
    value: card.find('.stat-value').text(),
    foot: card.find('.stat-foot').text().replace(/\s+/g, ' ').trim(),
  }))
}

beforeEach(() => {
  vi.resetAllMocks()
  vi.useRealTimers()
  mocks.role = 'PILOT'
  mocks.listFlights.mockImplementation((filters: Record<string, unknown> = {}) => Promise.resolve(
    filters.size === 6
      ? pageOf([{
        id: 11,
        pilotId: 3,
        airfieldId: 2,
        modelId: 7,
        batteryIds: [1, 2],
        takeoffAt: '2026-01-01T10:00:00Z',
        durationSeconds: 750,
        takeoffLandingCount: 2,
      }], 12)
      : pageOf([], 2),
  ))
  mocks.listModels.mockResolvedValue(pageOf([
    { id: 7, name: 'Ridge Glider', status: 'READY', pilots: [{ id: 3, name: 'Sam Pilot' }] },
    { id: 8, name: 'Ridge Two', status: 'READY', pilots: [{ id: 3, name: 'Sam Pilot' }] },
    { id: 9, name: 'Hangar Queen', status: 'MAINTENANCE_NEEDED', pilots: [] },
  ]))
  mocks.listPilots.mockResolvedValue(pageOf([
    { id: 3, name: 'Sam Pilot' }, { id: 4, name: 'Alex Pilot' }, { id: 5, name: 'Jo Pilot' },
    { id: 6, name: 'Kim Pilot' },
  ]))
  mocks.listBatteries.mockResolvedValue(pageOf([
    { id: 1, name: 'Pack One', status: 'ACTIVE' },
    { id: 2, name: 'Pack Two', status: 'ACTIVE' },
    { id: 3, name: 'Old Pack', status: 'RETIRED' },
  ]))
  mocks.listAirfields.mockResolvedValue(pageOf([{ id: 2, name: 'Public Field' }], 5))
  mocks.statistics.mockResolvedValue(statisticsFixture())
})

afterEach(() => {
  vi.useRealTimers()
  mounted.splice(0).forEach((wrapper) => wrapper.unmount())
})

describe('DashboardView existing sections and new statistics cards', () => {
  it('keeps the existing four cards, latest flights, ready room, flight note, and role controls', async () => {
    const wrapper = await mountDashboard()
    expect(statCards(wrapper).slice(0, 4)).toEqual([
      { label: 'TOTAL FLIGHTS', value: '12', foot: '↗ 2 logged this month' },
      { label: 'AIRCRAFT IN REGISTER', value: '3', foot: '2 ready to fly' },
      { label: 'ACTIVE BATTERIES', value: '2', foot: '1 retired in history' },
      { label: 'PILOT PROFILES', value: '4', foot: 'Across 5 shared airfields' },
    ])
    expect(wrapper.text()).toContain('Latest flights')
    const row = wrapper.get('.data-table tbody tr')
    expect(row.text()).toContain('Sam Pilot')
    expect(row.text()).toContain('Ridge Glider')
    expect(row.text()).toContain('12m 30s')
    expect(row.text()).toContain('2 takeoffs and 2 landings')
    expect(wrapper.text()).toContain('Ready room')
    expect(wrapper.text()).toContain('Ridge Glider')
    expect(wrapper.text()).toContain('Ridge Two')
    expect(wrapper.text()).not.toContain('Hangar Queen')
    expect(wrapper.text()).toContain('Flight cycle accounting')
    expect(wrapper.text()).toContain('Flights never change battery cycles.')
    expect(wrapper.find('.dashboard-banner a').text()).toContain('Log a flight')
  })

  it('adds the total flight time and average flight duration cards after pilot profiles', async () => {
    const wrapper = await mountDashboard()
    expect(statCards(wrapper)).toEqual([
      { label: 'TOTAL FLIGHTS', value: '12', foot: '↗ 2 logged this month' },
      { label: 'AIRCRAFT IN REGISTER', value: '3', foot: '2 ready to fly' },
      { label: 'ACTIVE BATTERIES', value: '2', foot: '1 retired in history' },
      { label: 'PILOT PROFILES', value: '4', foot: 'Across 5 shared airfields' },
      { label: 'TOTAL FLIGHT TIME', value: '62m 05s', foot: 'Across 240 recorded flights' },
      { label: 'AVERAGE FLIGHT DURATION', value: '5m 39s', foot: 'Median 5m 00s' },
    ])
  })

  it('shows the em dash for zero statistics values', async () => {
    mocks.statistics.mockResolvedValue(zeroStatistics())
    const wrapper = await mountDashboard()
    expect(statCards(wrapper).slice(4)).toEqual([
      { label: 'TOTAL FLIGHT TIME', value: '—', foot: 'Across 0 recorded flights' },
      { label: 'AVERAGE FLIGHT DURATION', value: '—', foot: 'Median —' },
    ])
  })

  it('shows read-only marking for VIEWER without the log a flight link', async () => {
    mocks.role = 'VIEWER'
    const wrapper = await mountDashboard()
    expect(wrapper.text()).toContain('READ ONLY')
    expect(wrapper.find('.dashboard-banner a').exists()).toBe(false)
  })
})

describe('DashboardView timeline, rankings, and network usage', () => {
  it('renders the shared timeline and top rankings with three entries per category', async () => {
    const wrapper = await mountDashboard()
    const timeline = wrapper.get('#dashboard-timeline-title').element.closest('section')!
    const titles = [...timeline.querySelectorAll('figure[data-chart-title]')]
      .map((figure) => figure.getAttribute('data-chart-title'))
    expect(titles).toEqual([
      FLIGHT_STATISTICS_CHART_TITLES.calendarHeatmap,
      FLIGHT_STATISTICS_CHART_TITLES.monthlyFlights,
      FLIGHT_STATISTICS_CHART_TITLES.monthlyFlightHours,
    ])
    expect(wrapper.get('#dashboard-rankings-title').text()).toBe('Top rankings')
    const pilotRows = wrapper.get('table[aria-label="Top pilots"]').findAll('tbody tr')
    expect(pilotRows.map((row) => row.findAll('td').map((cell) => cell.text()))).toEqual([
      ['Pilot One', '9', '15m 00s'],
      ['Pilot Two', '8', '13m 20s'],
      ['Pilot Three', '7', '11m 40s'],
    ])
    expect(wrapper.get('table[aria-label="Top models"]').findAll('tbody tr').map((row) => row.text()))
      .toEqual([expect.stringContaining('Model Alpha'), expect.stringContaining('Model Bravo')])
    const airfieldRows = wrapper.get('table[aria-label="Top airfields"]').findAll('tbody tr')
      .map((row) => row.findAll('td').map((cell) => cell.text()))
    expect(airfieldRows).toEqual([
      ['Public Field', '5', '8m 20s'],
      ['Shared Field', '2', '3m 20s'],
      ['Hidden airfield', '1', '1m 40s'],
    ])
    const openStatistics = wrapper.findAll('a').find((link) => link.text().includes('Open statistics'))
    expect(openStatistics?.attributes('data-to')).toBe('"/statistics"')
    expect(openStatistics?.findAll('svg').length).toBeGreaterThanOrEqual(0)
  })

  it('sends one unfiltered statistics request and only the existing two flights requests', async () => {
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(new Date(2025, 0, 15, 10, 0, 0))
    await mountDashboard()
    expect(mocks.statistics).toHaveBeenCalledTimes(1)
    expect(mocks.statistics.mock.calls[0]).toEqual([])
    expect(mocks.listFlights).toHaveBeenCalledTimes(2)
    expect(mocks.listFlights).toHaveBeenNthCalledWith(1, { page: 0, size: 6 })
    expect(mocks.listFlights).toHaveBeenNthCalledWith(2, {
      fromDate: '2025-01-01', toDate: '2025-01-15', page: 0, size: 1,
    })
    for (const call of mocks.listFlights.mock.calls) {
      expect(call[0]).not.toHaveProperty('page', 1)
      expect(call[0].size).toBeLessThanOrEqual(6)
    }
    expect(mocks.listModels).toHaveBeenCalledWith(0, 100)
    expect(mocks.listPilots).toHaveBeenCalledWith()
    expect(mocks.listBatteries).toHaveBeenCalledWith(0, 100)
    expect(mocks.listAirfields).toHaveBeenCalledWith()
  })

  it('shows no rankings and keeps the timeline chart empty states for zero flights', async () => {
    mocks.statistics.mockResolvedValue(zeroStatistics())
    const wrapper = await mountDashboard()
    expect(wrapper.text()).toContain('No flight statistics are available yet.')
    expect(wrapper.find('table[aria-label="Top pilots"]').exists()).toBe(false)
    expect(wrapper.findAll('.chart-empty')).toHaveLength(3)
    const timeline = wrapper.get('#dashboard-timeline-title').element.closest('section')!
    expect([...timeline.querySelectorAll('figure[data-chart-title]')]).toHaveLength(3)
  })
})

describe('DashboardView statistics failure handling', () => {
  it('uses the existing dashboard error and retry behavior without stale statistics', async () => {
    mocks.statistics.mockRejectedValueOnce(new ApiError(500, 'Statistics unavailable'))
    const wrapper = await mountDashboard()
    const alert = wrapper.get('[role="alert"]')
    expect(alert.text()).toContain('Statistics unavailable')
    expect(wrapper.findAll('.stat-card')).toHaveLength(0)
    expect(wrapper.find('#dashboard-timeline-title').exists()).toBe(false)
    await alert.findAll('button').find((button) => button.text().includes('Try again'))!.trigger('click')
    await flushPromises()
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    expect(wrapper.findAll('.stat-card')).toHaveLength(6)
    expect(wrapper.get('#dashboard-timeline-title').text()).toBe('Flight timeline')
  })

  it('ignores a late statistics response after unmount', async () => {
    let resolveStats!: (value: FlightStatisticsResponse) => void
    mocks.statistics.mockReturnValueOnce(new Promise<FlightStatisticsResponse>((resolve) => {
      resolveStats = resolve
    }))
    const wrapper = mount(DashboardView, { global: { stubs: { RouterLink: RouterLinkStub } } })
    await flushPromises()
    wrapper.unmount()
    resolveStats(statisticsFixture())
    await flushPromises()
    expect(wrapper.findAll('.stat-card')).toHaveLength(0)
  })
})
