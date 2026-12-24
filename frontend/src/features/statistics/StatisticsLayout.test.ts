import { flushPromises, mount } from '@vue/test-utils'
import { defineComponent, h } from 'vue'
import { createMemoryHistory, createRouter, RouterView, useRoute } from 'vue-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { FlightStatisticsResponse } from '../../api/types'
import { HOUR_KEYS, MONTH_KEYS, WEEKDAY_KEYS } from './flightStatistics'

const mocks = vi.hoisted(() => ({
  statistics: vi.fn(),
  listPilots: vi.fn(),
  listModels: vi.fn(),
  listAirfields: vi.fn(),
  listBatteries: vi.fn(),
  listFlights: vi.fn(),
}))

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    statistics: { get: mocks.statistics },
    pilots: { list: mocks.listPilots },
    models: { list: mocks.listModels },
    airfields: { list: mocks.listAirfields },
    batteries: { list: mocks.listBatteries },
    flights: { list: mocks.listFlights },
  },
}))

vi.mock('../../stores/auth', () => ({
  useAuthStore: () => ({
    username: 'synthetic-user',
    role: 'ADMIN',
    expired: false,
    hasRole: (...roles: string[]) => roles.includes('ADMIN'),
    clearSession: () => {},
  }),
}))

vi.mock('../../buildMetadata', () => ({
  get buildMetadata() {
    return { kind: 'version', value: 'v1.0.0' }
  },
}))

import AppLayout from '../../layouts/AppLayout.vue'
import StatisticsView from './StatisticsView.vue'

function pageOf<T>(content: T[]) {
  return {
    content,
    totalPages: 1,
    totalElements: content.length,
    number: 0,
    size: 20,
    first: true,
    last: true,
    empty: content.length === 0,
    numberOfElements: content.length,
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

function buildRouter() {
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
          { path: 'pilots', name: 'pilots', component: StubPage('pilots') },
          { path: 'pilots/:id', name: 'pilot-detail', component: DetailProbe },
          { path: 'models', name: 'models', component: StubPage('models') },
          { path: 'models/:id', name: 'model-detail', component: DetailProbe },
          { path: 'airfields', name: 'airfields', component: StubPage('airfields') },
          { path: 'airfields/:id', name: 'airfield-detail', component: DetailProbe },
          { path: 'flights', name: 'flights', component: StubPage('flights') },
          { path: 'flights/:id', name: 'flight-detail', component: DetailProbe },
          { path: 'batteries', name: 'batteries', component: StubPage('batteries') },
          { path: 'batteries/:id', name: 'battery-detail', component: DetailProbe },
          { path: 'statistics', name: 'statistics', component: StatisticsView },
          { path: 'users', name: 'users', component: StubPage('users') },
          { path: 'data-transfer', name: 'data-transfer', component: StubPage('data-transfer') },
        ],
      },
    ],
  })
}

const Root = defineComponent({
  name: 'RouterRoot',
  setup: () => () => h(RouterView),
})

const mounted: Array<{ unmount: () => void }> = []

async function mountAt(path: string) {
  const router = buildRouter()
  await router.push(path)
  await router.isReady()
  const wrapper = mount(Root, { global: { plugins: [router] } })
  mounted.push(wrapper)
  await flushPromises()
  return { router, wrapper }
}

beforeEach(() => {
  vi.resetAllMocks()
  detailMounts.splice(0)
  mocks.listPilots.mockResolvedValue(pageOf([{ id: 1, name: 'Alpha Pilot' }, { id: 2, name: 'Beta Pilot' }]))
  mocks.listModels.mockResolvedValue(pageOf([{ id: 3, name: 'Model Alpha' }]))
  mocks.listAirfields.mockResolvedValue(pageOf([{ id: 4, name: 'Public Field' }]))
  mocks.listBatteries.mockResolvedValue(pageOf([{ id: 5, name: 'Pack One' }]))
  mocks.listFlights.mockResolvedValue(pageOf([]))
  mocks.statistics.mockResolvedValue(zeroStatistics())
})

afterEach(() => {
  mounted.splice(0).forEach((wrapper) => wrapper.unmount())
})

describe('AppLayout keyed statistics route', () => {
  it('sends no reference-list request on Apply, Enter form submission, or Reset with the real router', async () => {
    const { router, wrapper } = await mountAt('/statistics')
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
    const { router, wrapper } = await mountAt('/pilots/1')
    expect(detailMounts).toEqual(['1'])
    expect(wrapper.get('[data-detail]').text()).toBe('Detail 1')

    await router.push('/pilots/2')
    await flushPromises()
    expect(detailMounts).toEqual(['1', '2'])
    expect(wrapper.get('[data-detail]').text()).toBe('Detail 2')
  })
})
