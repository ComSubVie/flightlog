import { flushPromises, mount } from '@vue/test-utils'
import { readFileSync } from 'node:fs'
import path from 'node:path'
import { defineComponent, h } from 'vue'
import { RouterView, createMemoryHistory, createRouter, useRoute } from 'vue-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../api/client'
import type { SearchResponse } from '../../api/types'

const mocks = vi.hoisted(() => ({
  query: vi.fn(),
  createPilot: vi.fn(),
  createModel: vi.fn(),
  createAirfield: vi.fn(),
  createFlight: vi.fn(),
  createBattery: vi.fn(),
  retireBattery: vi.fn(),
  role: 'ADMIN' as 'ADMIN' | 'PILOT' | 'VIEWER',
}))

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    search: { query: mocks.query },
    pilots: { create: mocks.createPilot },
    models: { create: mocks.createModel },
    airfields: { create: mocks.createAirfield },
    flights: { create: mocks.createFlight },
    batteries: { create: mocks.createBattery, retire: mocks.retireBattery },
  },
}))

vi.mock('../../stores/auth', () => ({
  useAuthStore: () => ({
    username: 'synthetic-user',
    role: mocks.role,
    expired: false,
    hasRole: (...roles: string[]) => roles.includes(mocks.role),
    clearSession: () => {},
  }),
}))

import AppLayout from '../../layouts/AppLayout.vue'
import SearchView from './SearchView.vue'

type Deferred<T> = {
  promise: Promise<T>
  resolve: (value: T) => void
  reject: (error: unknown) => void
}

function deferred<T>(): Deferred<T> {
  let resolve!: (value: T) => void
  let reject!: (error: unknown) => void
  const promise = new Promise<T>((res, rej) => {
    resolve = res
    reject = rej
  })
  return { promise, resolve, reject }
}

function searchResponse(overrides: Partial<SearchResponse> = {}): SearchResponse {
  return {
    query: 'Dawn',
    pilots: [],
    models: [],
    airfields: [],
    flights: [],
    batteries: [],
    ...overrides,
  }
}

function StubPage(name: string) {
  return defineComponent({
    name: `Stub${name}`,
    setup: () => () => h('p', `Page ${name}`),
  })
}

function DetailStub(name: string) {
  return defineComponent({
    name: `Detail${name}`,
    setup() {
      const route = useRoute()
      return () => h('p', { class: 'detail-probe' }, `${name} ${String(route.params.id)}`)
    },
  })
}

const RouterRoot = defineComponent({
  name: 'RouterRoot',
  setup: () => () => h(RouterView),
})

function buildRouter() {
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/search', name: 'search', component: SearchView },
      { path: '/pilots/:id', name: 'pilot-detail', component: DetailStub('pilot') },
      { path: '/models/:id', name: 'model-detail', component: DetailStub('model') },
      { path: '/airfields/:id', name: 'airfield-detail', component: DetailStub('airfield') },
      { path: '/flights/:id', name: 'flight-detail', component: DetailStub('flight') },
      { path: '/batteries/:id', name: 'battery-detail', component: DetailStub('battery') },
    ],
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
          { path: 'search', name: 'search', component: SearchView },
          { path: 'pilots', name: 'pilots', component: StubPage('pilots') },
          { path: 'pilots/:id', name: 'pilot-detail', component: DetailStub('pilot') },
          { path: 'models', name: 'models', component: StubPage('models') },
          { path: 'models/:id', name: 'model-detail', component: DetailStub('model') },
          { path: 'airfields', name: 'airfields', component: StubPage('airfields') },
          { path: 'airfields/:id', name: 'airfield-detail', component: DetailStub('airfield') },
          { path: 'flights', name: 'flights', component: StubPage('flights') },
          { path: 'flights/:id', name: 'flight-detail', component: DetailStub('flight') },
          { path: 'calendar', name: 'calendar', component: StubPage('calendar') },
          { path: 'batteries', name: 'batteries', component: StubPage('batteries') },
          { path: 'batteries/:id', name: 'battery-detail', component: DetailStub('battery') },
          { path: 'statistics', name: 'statistics', component: StubPage('statistics') },
          { path: 'users', name: 'users', component: StubPage('users') },
          { path: 'data-transfer', name: 'data-transfer', component: StubPage('data-transfer') },
        ],
      },
    ],
  })
}

const mounted: Array<{ unmount: () => void }> = []

function track<T extends { unmount: () => void }>(wrapper: T): T {
  mounted.push(wrapper)
  return wrapper
}

async function mountAt(url: string) {
  const router = buildRouter()
  await router.push(url)
  await router.isReady()
  const wrapper = track(mount(RouterRoot, { global: { plugins: [router] } }))
  await flushPromises()
  return { router, wrapper }
}

beforeEach(() => {
  mocks.role = 'ADMIN'
  mocks.query.mockReset()
  mocks.createPilot.mockReset()
  mocks.createModel.mockReset()
  mocks.createAirfield.mockReset()
  mocks.createFlight.mockReset()
  mocks.createBattery.mockReset()
  mocks.retireBattery.mockReset()
})

afterEach(() => {
  mounted.splice(0).forEach((wrapper) => wrapper.unmount())
  vi.restoreAllMocks()
})

describe('SearchView controls and query flow', () => {
  it('shows the heading, page search form, input attributes, submit button, and blank prompt', async () => {
    const { wrapper } = await mountAt('/search')

    expect(wrapper.get('h1').text()).toBe('Search')
    const form = wrapper.get('form[role="search"][aria-label="Search FlightLog"]')
    const label = form.get('label')
    expect(label.text()).toBe('Search FlightLog')
    expect(label.attributes('for')).toBe('global-search-page-input')
    const input = form.get('#global-search-page-input')
    expect(input.attributes('type')).toBe('text')
    expect(input.attributes('placeholder')).toBe('Search FlightLog')
    expect(form.get('button[type="submit"]').text()).toBe('Search')
    expect(wrapper.get('.search-prompt').text()).toBe('Enter a search term.')
    expect(mocks.query).not.toHaveBeenCalled()
  })

  it('treats an array query value as absent and sends no request', async () => {
    const { wrapper } = await mountAt('/search?q=one&q=two')
    expect(wrapper.get('.search-prompt').text()).toBe('Enter a search term.')
    expect(mocks.query).not.toHaveBeenCalled()
  })

  it('reads q on load, trims submitted text, replaces the route, and sends one request per query', async () => {
    mocks.query.mockResolvedValue(searchResponse({ query: 'Dawn' }))
    const { router, wrapper } = await mountAt('/search?q=Dawn')
    expect(mocks.query).toHaveBeenCalledTimes(1)
    expect(mocks.query).toHaveBeenCalledWith('Dawn')
    expect(wrapper.get('#global-search-page-input').element).toHaveProperty('value', 'Dawn')

    mocks.query.mockClear()
    const form = wrapper.get('form[role="search"][aria-label="Search FlightLog"]')
    await form.get('#global-search-page-input').setValue('  Dawn  ')
    await form.trigger('submit')
    await flushPromises()
    expect(mocks.query).toHaveBeenCalledTimes(1)
    expect(mocks.query).toHaveBeenCalledWith('Dawn')
    expect(router.currentRoute.value.fullPath).toBe('/search?q=Dawn')
    expect(wrapper.get('#global-search-page-input').element).toHaveProperty('value', 'Dawn')

    mocks.query.mockClear()
    await form.trigger('submit')
    await flushPromises()
    expect(mocks.query).toHaveBeenCalledTimes(1)
    expect(mocks.query).toHaveBeenCalledWith('Dawn')
    expect(router.currentRoute.value.fullPath).toBe('/search?q=Dawn')

    mocks.query.mockClear()
    await form.get('#global-search-page-input').setValue('   ')
    await form.trigger('submit')
    await flushPromises()
    expect(mocks.query).not.toHaveBeenCalled()
    expect(router.currentRoute.value.fullPath).toBe('/search')
    expect(wrapper.get('.search-prompt').text()).toBe('Enter a search term.')
  })

  it('uses router.replace for a different submitted query and sends one request for it', async () => {
    mocks.query.mockResolvedValue(searchResponse({ query: 'Dusk' }))
    const { router, wrapper } = await mountAt('/search?q=Dawn')
    mocks.query.mockClear()
    const replaceSpy = vi.spyOn(router, 'replace')
    const form = wrapper.get('form[role="search"][aria-label="Search FlightLog"]')
    await form.get('#global-search-page-input').setValue('  Dusk  ')
    await form.trigger('submit')
    await flushPromises()
    expect(replaceSpy).toHaveBeenCalledWith({ query: { q: 'Dusk' } })
    expect(router.currentRoute.value.fullPath).toBe('/search?q=Dusk')
    expect(mocks.query).toHaveBeenCalledTimes(1)
    expect(mocks.query).toHaveBeenCalledWith('Dusk')
  })

  it('shows the loading state while pending and keeps the form usable', async () => {
    const pending = deferred<SearchResponse>()
    mocks.query.mockReturnValueOnce(pending.promise)
    const { wrapper } = await mountAt('/search')
    const form = wrapper.get('form[role="search"][aria-label="Search FlightLog"]')
    await form.get('#global-search-page-input').setValue('Dawn')
    await form.trigger('submit')
    await flushPromises()

    expect(wrapper.get('.search-loading').text()).toBe('Loading search results…')
    expect((form.get('#global-search-page-input').element as HTMLInputElement).disabled).toBe(false)
    expect((form.get('button[type="submit"]').element as HTMLButtonElement).disabled).toBe(false)

    pending.resolve(searchResponse({ query: 'Dawn' }))
    await flushPromises()
    expect(wrapper.find('.search-loading').exists()).toBe(false)
  })

  it('shows the server error with Retry and repeats the active query', async () => {
    mocks.query.mockRejectedValueOnce(new ApiError(500, 'Synthetic search failure.'))
    const { wrapper } = await mountAt('/search?q=Dawn')
    const form = wrapper.get('form[role="search"][aria-label="Search FlightLog"]')
    expect(wrapper.get('.search-error').text()).toContain('Synthetic search failure.')
    expect(wrapper.get('.search-error button').text()).toBe('Retry')
    expect((form.get('#global-search-page-input').element as HTMLInputElement).disabled).toBe(false)

    mocks.query.mockResolvedValueOnce(searchResponse({ query: 'Dawn' }))
    await wrapper.get('.search-error button').trigger('click')
    await flushPromises()
    expect(mocks.query).toHaveBeenCalledTimes(2)
    expect(mocks.query).toHaveBeenLastCalledWith('Dawn')
    expect(wrapper.find('.search-error').exists()).toBe(false)
    expect(wrapper.get('.search-note').text()).toBe('Showing up to 10 matches per group.')
  })
})

describe('SearchView results, links, and states', () => {
  it('shows only non-empty groups in order with exact detail links, labels, and contexts', async () => {
    mocks.query.mockResolvedValue(searchResponse({
      query: 'Dawn',
      pilots: [
        { id: 11, label: 'Dawn Pilot', context: 'D-DAWN' },
        { id: 12, label: 'Another Pilot', context: '' },
      ],
      models: [{ id: 21, label: 'Dawn Model', context: 'Alpha Pilot, Beta Pilot' }],
      airfields: [],
      flights: [{ id: 31, label: 'Dawn Pilot · Dawn Model', context: 'Dawn Sortie' }],
      batteries: [{ id: 41, label: 'Dawn Pack', context: 'Alpha Pilot · ACTIVE' }],
    }))
    const { wrapper } = await mountAt('/search?q=Dawn')

    expect(wrapper.get('.search-note').text()).toBe('Showing up to 10 matches per group.')
    expect(wrapper.findAll('.search-group h2').map((heading) => heading.text()))
      .toEqual(['Pilots', 'Models', 'Flights', 'Batteries'])
    expect(wrapper.findAll('.search-group h2').map((heading) => heading.text())).not.toContain('Airfields')

    const links = wrapper.findAll('.search-result-link')
    expect(links.map((link) => link.attributes('href'))).toEqual([
      '/pilots/11', '/pilots/12', '/models/21', '/flights/31', '/batteries/41',
    ])
    expect(links[0].get('.search-result-label').text()).toBe('Dawn Pilot')
    expect(links[0].get('.search-result-context').text()).toBe('D-DAWN')
    expect(links[1].get('.search-result-label').text()).toBe('Another Pilot')
    expect(links[1].find('.search-result-context').exists()).toBe(false)
    expect(links[2].get('.search-result-context').text()).toBe('Alpha Pilot, Beta Pilot')
    expect(links[3].get('.search-result-context').text()).toBe('Dawn Sortie')
    expect(links[4].get('.search-result-context').text()).toBe('Alpha Pilot · ACTIVE')

    for (const mock of [
      mocks.createPilot, mocks.createModel, mocks.createAirfield, mocks.createFlight, mocks.createBattery,
      mocks.retireBattery,
    ]) {
      expect(mock).not.toHaveBeenCalled()
    }
    expect(wrapper.findAll('button').map((item) => item.text())).toEqual(['Search'])
    expect(wrapper.findAll('form')).toHaveLength(1)
  })

  it('shows the all-group empty state and note', async () => {
    mocks.query.mockResolvedValue(searchResponse({ query: 'Nothing' }))
    const { wrapper } = await mountAt('/search?q=Nothing')
    expect(wrapper.get('.search-note').text()).toBe('Showing up to 10 matches per group.')
    expect(wrapper.get('.search-empty').text()).toBe('No results match your search.')
    expect(wrapper.findAll('.search-group')).toHaveLength(0)
  })

  it('ignores stale responses from an earlier query after a newer query', async () => {
    const first = deferred<SearchResponse>()
    const second = deferred<SearchResponse>()
    mocks.query.mockImplementationOnce(() => first.promise).mockImplementationOnce(() => second.promise)
    const { wrapper } = await mountAt('/search')
    const form = wrapper.get('form[role="search"][aria-label="Search FlightLog"]')
    await form.get('#global-search-page-input').setValue('Alpha')
    await form.trigger('submit')
    await flushPromises()
    await form.get('#global-search-page-input').setValue('Bravo')
    await form.trigger('submit')
    await flushPromises()
    expect(mocks.query).toHaveBeenCalledTimes(2)

    second.resolve(searchResponse({
      query: 'Bravo', pilots: [{ id: 2, label: 'Bravo Result', context: '' }],
    }))
    await flushPromises()
    expect(wrapper.get('.search-result-label').text()).toBe('Bravo Result')

    first.resolve(searchResponse({
      query: 'Alpha', pilots: [{ id: 1, label: 'Alpha Result', context: '' }],
    }))
    await flushPromises()
    expect(wrapper.get('.search-result-label').text()).toBe('Bravo Result')
    expect(wrapper.text()).not.toContain('Alpha Result')
  })

  it('ignores a pending response after unmount', async () => {
    const pending = deferred<SearchResponse>()
    mocks.query.mockReturnValueOnce(pending.promise)
    const { wrapper } = await mountAt('/search?q=Dawn')
    expect(mocks.query).toHaveBeenCalledWith('Dawn')
    wrapper.unmount()
    const index = mounted.indexOf(wrapper)
    if (index >= 0) mounted.splice(index, 1)
    pending.resolve(searchResponse({ query: 'Dawn', pilots: [{ id: 1, label: 'Late Result', context: '' }] }))
    await flushPromises()
    expect(wrapper.find('.search-result-link').exists()).toBe(false)
  })
})

describe('SearchView keyed layout and layout safety', () => {
  it('keeps the search view mounted with one request per query change and preserves input focus', async () => {
    mocks.query.mockImplementation((query: string) => Promise.resolve(searchResponse({
      query, pilots: [{ id: 1, label: `${query} Result`, context: '' }],
    })))
    const router = buildLayoutRouter()
    await router.push('/search?q=Alpha')
    await router.isReady()
    const wrapper = track(mount(RouterRoot, {
      attachTo: document.body,
      global: { plugins: [router] },
    }))
    await flushPromises()
    expect(mocks.query).toHaveBeenCalledTimes(1)
    expect(mocks.query).toHaveBeenCalledWith('Alpha')
    const input = wrapper.get('#global-search-page-input').element as HTMLInputElement
    expect(wrapper.get('.search-result-label').text()).toBe('Alpha Result')

    input.focus()
    await wrapper.get('#global-search-page-input').setValue('Bravo')
    input.focus()
    await wrapper.get('form[role="search"][aria-label="Search FlightLog"]').trigger('submit')
    await flushPromises()

    expect(router.currentRoute.value.fullPath).toBe('/search?q=Bravo')
    expect(mocks.query).toHaveBeenCalledTimes(2)
    expect(mocks.query).toHaveBeenLastCalledWith('Bravo')
    expect(wrapper.get('#global-search-page-input').element).toBe(input)
    expect(input.value).toBe('Bravo')
    expect(document.activeElement).toBe(input)
    expect(wrapper.get('.search-result-label').text()).toBe('Bravo Result')
  })

  it('uses overflow-safe layout rules and reports no page-level overflow at desktop and narrow widths', async () => {
    const source = readFileSync(path.resolve(process.cwd(), 'src/features/search/SearchView.vue'), 'utf8')
    expect(source).toContain('.search-page { min-width: 0; }')
    expect(source).toContain('min-width: 0;')
    expect(source).toContain('overflow-wrap: anywhere;')
    expect(source).toContain('@media (max-width: 680px)')
    expect(source).toContain('.search-page-input { flex: 1 1 220px; min-width: 0; }')

    mocks.query.mockResolvedValue(searchResponse({
      query: 'Dawn',
      pilots: [{ id: 1, label: 'A very long synthetic pilot name that must wrap instead of overflowing the page', context: 'D-LONG' }],
    }))
    const originalWidth = window.innerWidth
    try {
      for (const width of [1280, 390]) {
        Object.defineProperty(window, 'innerWidth', { configurable: true, value: width })
        const { wrapper } = await mountAt('/search?q=Dawn')
        expect(wrapper.find('.search-page').exists()).toBe(true)
        expect(document.documentElement.scrollWidth).toBeLessThanOrEqual(width + 1)
        expect(document.body.scrollWidth).toBeLessThanOrEqual(width + 1)
        wrapper.unmount()
        const index = mounted.indexOf(wrapper)
        if (index >= 0) mounted.splice(index, 1)
      }
    } finally {
      Object.defineProperty(window, 'innerWidth', { configurable: true, value: originalWidth })
    }
  })
})
