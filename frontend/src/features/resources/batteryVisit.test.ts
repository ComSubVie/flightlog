import { config, flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { reactive } from 'vue'
import { ApiError } from '../../api/client'

config.global.stubs.Teleport = true

const mocks = vi.hoisted(() => ({
  get: vi.fn(), update: vi.fn(), charge: vi.fn(), charges: vi.fn(),
  pilots: vi.fn(), models: vi.fn(), airfields: vi.fn(), flights: vi.fn(),
  comments: vi.fn(), audit: vi.fn(),
  route: { meta: { resource: 'batteries' }, params: { id: '12' }, query: {} },
}))

vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-router')>()
  return { ...actual, useRoute: () => route, useRouter: () => ({ push: vi.fn() }) }
})
vi.mock('../../stores/auth', () => ({
  useAuthStore: () => ({ hasRole: (role: string) => role === 'ADMIN', role: 'ADMIN',
    isAuthenticated: true, session: { userId: 1 } }),
}))
vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    batteries: { get: mocks.get, update: mocks.update, charge: mocks.charge, charges: mocks.charges },
    pilots: { list: mocks.pilots, image: vi.fn() }, models: { list: mocks.models }, airfields: { list: mocks.airfields },
    flights: { list: mocks.flights }, comments: { list: mocks.comments }, audit: { list: mocks.audit },
  },
}))

import ResourceDetailView from './ResourceDetailView.vue'

const route = reactive(mocks.route)
const page = { content: [], totalElements: 0, totalPages: 0, number: 0, size: 20,
  first: true, last: true, empty: true, numberOfElements: 0 }
const a = { id: 12, pilots: [{ id: 3, name: 'Pilot' }, { id: 4, name: 'Shared Pilot' }], name: 'Current A', cellCount: 1, capacity: 1000,
  cRating: 20, chargeCRating: 2, maxDischargeCRating: null, manufacturer: 'Current maker',
  batteryType: null, cycles: 4, purchaseDate: '2025-01-01', status: 'ACTIVE', weightGrams: null,
  health: { score: 86, status: 'GOOD', trend: 'STABLE' } }
const b = { ...a, id: 13, name: 'Battery B', health: { score: 70, status: 'FAIR', trend: 'UNKNOWN' } }
const mounted: Array<{ unmount: () => void }> = []

function deferred<T>() {
  let resolve!: (value: T) => void
  const promise = new Promise<T>((done) => { resolve = done })
  return { promise, resolve }
}

function chargePage(content: unknown[], number = 0, totalPages = 1) {
  return {
    content, totalElements: content.length, totalPages, number, size: 20,
    first: number === 0, last: number >= totalPages - 1, empty: content.length === 0,
    numberOfElements: content.length,
  }
}

function chargeEntry(overrides: Record<string, unknown>) {
  return {
    id: 100, batteryId: 12, chargedAt: '2026-01-01T10:00:00Z', capacityCharged: 500,
    cellVoltages: [3.7], cellResistances: null, healthScore: null,
    ...overrides,
  }
}

function detailHealthCells(wrapper: ReturnType<typeof mount>) {
  return {
    health: wrapper.findAll('.detail-grid .detail-cell')
      .find((cell) => cell.get('span').text().trim() === 'Health')!,
    section: wrapper.get('.battery-detail-health'),
  }
}

type FoundElement = ReturnType<VueWrapper['find']>

function figureByTitle(section: { findAll: (selector: string) => FoundElement[] }, title: string): FoundElement {
  const figures = section.findAll('figure.battery-chart')
    .filter((figure) => figure.attributes('data-chart-title') === title)
  expect(figures).toHaveLength(1)
  return figures[0]
}

function tableRows(figure: { findAll: (selector: string) => FoundElement[] }) {
  return figure.findAll('tbody tr').map((row) =>
    row.findAll('th, td').map((cell) => cell.text()))
}

function button(wrapper: ReturnType<typeof mount>, text: string) {
  return wrapper.findAll('button').find((item) => item.text().includes(text))!
}

function editButton(wrapper: ReturnType<typeof mount>) {
  return wrapper.find('button[aria-label="Edit details"]')
}

beforeEach(() => {
  route.params.id = '12'
  mocks.get.mockReset().mockImplementation(async (id: number) => id === 12 ? a : b)
  mocks.update.mockReset()
  mocks.charge.mockReset()
  mocks.charges.mockReset().mockResolvedValue(page)
  mocks.pilots.mockReset().mockResolvedValue({ ...page, content: [{ id: 3, name: 'Pilot', managerIds: [1], imageUrl: '/api/pilots/3/image' }] })
  for (const fn of [mocks.models, mocks.airfields, mocks.flights, mocks.comments, mocks.audit]) {
    fn.mockReset().mockResolvedValue(page)
  }
})
afterEach(() => mounted.splice(0).forEach((wrapper) => wrapper.unmount()))

async function open() {
  const wrapper = mount(ResourceDetailView, { attachTo: document.body, global: { stubs: { RouterLink: true } } })
  mounted.push(wrapper)
  await flushPromises()
  return wrapper
}

describe('battery visit isolation', () => {
  it('restores edit focus on cancel and after an authoritative save refresh', async () => {
    const wrapper = await open()
    const trigger = editButton(wrapper)
    await trigger.trigger('click')
    await flushPromises()
    expect(wrapper.find('[role="dialog"]').attributes('aria-modal')).toBe('true')
    expect(wrapper.find('.modal-panel').text()).toContain('Edit battery')
    expect(document.activeElement).toBe(wrapper.get('#edit-battery-name').element)
    await wrapper.get('#edit-battery-name').setValue('Discarded draft')
    expect(wrapper.get('[role="dialog"] form button[type="submit"]').attributes('disabled')).toBeUndefined()
    await button(wrapper, 'Cancel').trigger('click')
    await flushPromises()
    expect(mocks.update).not.toHaveBeenCalled()
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)
    expect(wrapper.text()).toContain('Current A')
    expect(wrapper.text()).toContain('Pilot, Shared Pilot')
    expect(document.activeElement).toBe(editButton(wrapper).element)

    await editButton(wrapper).trigger('click')
    await flushPromises()
    await wrapper.get('#edit-battery-name').setValue('Saved battery')
    const saved = { ...a, name: 'Saved battery' }
    mocks.update.mockResolvedValueOnce(saved)
    mocks.get.mockResolvedValueOnce(saved)
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(mocks.update).toHaveBeenCalledWith(12, expect.objectContaining({ name: 'Saved battery' }))
    expect(mocks.update.mock.calls[0][1]).not.toHaveProperty('pilotId')
    expect(wrapper.text()).toContain('Saved battery')
    expect(wrapper.find('#edit-battery-name').exists()).toBe(false)
    expect(document.activeElement).toBe(editButton(wrapper).element)
  })

  it('ignores an earlier charge completion after A to B to A while the current detail is loading', async () => {
    const oldCharge = deferred<unknown>()
    mocks.charge.mockReturnValueOnce(oldCharge.promise)
    const wrapper = await open()
    await button(wrapper, 'Record charge').trigger('click')
    await wrapper.get('#charge-capacity').setValue('500')
    await wrapper.get('#cell-voltage-1').setValue('3.7')
    await wrapper.get('.charge-panel form').trigger('submit')
    expect(mocks.charge).toHaveBeenCalledWith(12, expect.anything())

    mocks.charges.mockResolvedValueOnce({ ...page, totalElements: 1, totalPages: 1, content: [{
      id: 33, batteryId: 13, chargedAt: '2025-01-01T10:00:00Z', capacityCharged: 999,
      cellVoltages: [3.7], cellResistances: null,
    }] })
    route.params.id = '13'
    await flushPromises()
    expect(wrapper.text()).toContain('Battery B')
    expect(wrapper.text()).toContain('999 mAh added')
    const currentRead = deferred<typeof a>()
    mocks.get.mockReturnValueOnce(currentRead.promise)
    route.params.id = '12'
    await flushPromises()
    expect(wrapper.find('.detail-back-row .mono').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('RECORD /')
    expect(wrapper.get('[role="status"]').text()).toContain('Loading records')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('Current A')
    expect(wrapper.find('.detail-cell').exists()).toBe(false)
    const readsBeforeCompletion = mocks.get.mock.calls.length
    oldCharge.resolve({})
    await flushPromises()
    expect(mocks.get).toHaveBeenCalledTimes(readsBeforeCompletion)
    expect(wrapper.find('.detail-back-row .mono').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('RECORD /')
    expect(wrapper.get('[role="status"]').text()).toContain('Loading records')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('Current A')
    expect(wrapper.find('.detail-cell').exists()).toBe(false)
    const currentCharges = deferred<typeof page>()
    mocks.charges.mockReturnValueOnce(currentCharges.promise)
    currentRead.resolve({ ...a, cycles: 9, manufacturer: 'Authoritative maker' })
    await flushPromises()
    expect(wrapper.find('.detail-back-row .mono').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('RECORD /')
    expect(wrapper.text()).toContain('Current A')
    expect(wrapper.text()).toContain('Authoritative maker')
    expect(wrapper.text()).toContain('Lifetime cycles9')
    expect(wrapper.text()).toContain('Recorded charge entriesUnknown')
    expect(wrapper.text()).not.toContain('999 mAh added')
    expect(wrapper.findAll('[role="status"]').some((status) => status.text().includes('Loading records'))).toBe(true)
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    expect(button(wrapper, 'Record charge').exists()).toBe(true)
    expect(editButton(wrapper).exists()).toBe(true)
    expect(wrapper.text()).not.toContain('Stale update')
    currentCharges.resolve({ ...page, totalElements: 3 })
    await flushPromises()
    expect(wrapper.text()).toContain('Current A')
    expect(wrapper.text()).toContain('Authoritative maker')
    expect(wrapper.text()).toContain('Lifetime cycles9')
    expect(wrapper.text()).toContain('Recorded charge entries3')
    expect(button(wrapper, 'Record charge').exists()).toBe(true)
    expect(wrapper.find('.charge-panel').exists()).toBe(false)
  })

  it('ignores an earlier edit response after A to B to A', async () => {
    const oldUpdate = deferred<typeof a>()
    mocks.update.mockReturnValueOnce(oldUpdate.promise)
    const wrapper = await open()
    await editButton(wrapper).trigger('click')
    await flushPromises()
    await wrapper.get('#edit-battery-name').setValue('Old draft')
    await wrapper.get('[role="dialog"] form').trigger('submit')
    expect(mocks.update).toHaveBeenCalledWith(12, expect.objectContaining({ name: 'Old draft' }))
    route.params.id = '13'
    await flushPromises()
    route.params.id = '12'
    await flushPromises()
    expect(wrapper.text()).toContain('Current A')
    oldUpdate.resolve({ ...a, name: 'Stale update' })
    await flushPromises()
    expect(wrapper.text()).toContain('Current A')
    expect(wrapper.text()).not.toContain('Stale update')
    expect(editButton(wrapper).exists()).toBe(true)
  })
})

describe('battery detail health charts', () => {
  const chartBattery = {
    ...a,
    cellCount: 3,
    capacity: 1000,
    health: { score: 88, status: 'GOOD', trend: 'IMPROVING' },
  }
  const firstPageCharges = [
    chargeEntry({
      id: 201, chargedAt: '2026-01-01T10:00:00Z', capacityCharged: 500,
      cellVoltages: [3.7, 3.71, 3.72], cellResistances: null, healthScore: 70,
    }),
    chargeEntry({
      id: 202, chargedAt: '2026-01-02T10:00:00Z', capacityCharged: 750,
      cellVoltages: [3.75, 3.75, 3.75], cellResistances: [10, 12, 14], healthScore: null,
    }),
  ]
  const secondPageCharges = [
    chargeEntry({
      id: 203, chargedAt: '2026-01-03T10:00:00Z', capacityCharged: 900,
      cellVoltages: [3.8, 3.7, 3.6], cellResistances: [11.5, 13.5, 15.5], healthScore: 92,
    }),
  ]

  it('loads every charge page and renders the three Battery health charts', async () => {
    const secondPage = deferred<ReturnType<typeof chargePage>>()
    mocks.get.mockImplementation(async (id: number) => id === 12 ? chartBattery : b)
    mocks.charges.mockImplementation(async (_id: number, requestedPage = 0) => {
      if (requestedPage === 0) return chargePage(firstPageCharges, 0, 2)
      if (requestedPage === 1) return secondPage.promise
      throw new Error(`Unexpected charge page ${requestedPage}`)
    })
    const wrapper = await open()
    expect(mocks.charges).toHaveBeenCalledWith(12, 0)
    expect(mocks.charges).toHaveBeenCalledWith(12, 1)
    const loadingSection = wrapper.get('.battery-detail-health')
    expect(loadingSection.get('[role="status"]').text()).toContain('Loading battery health charts')
    expect(loadingSection.findAll('figure.battery-chart')).toHaveLength(0)
    expect(wrapper.findAll('.charge-row')).toHaveLength(2)
    expect(wrapper.get('.pager').text()).toContain('PAGE 1 OF 2')
    expect(detailHealthCells(wrapper).health.get('.health-cell .status-chip').text()).toBe('Good')
    expect(detailHealthCells(wrapper).health.get('.health-cell .health-score').text()).toBe('88')
    expect(detailHealthCells(wrapper).health.get('.health-cell .health-trend').attributes('aria-label'))
      .toBe('Trend: Improving')

    secondPage.resolve(chargePage(secondPageCharges, 1, 2))
    await flushPromises()
    const section = wrapper.get('.battery-detail-health')
    expect(section.get('h2').text()).toBe('Battery health')
    expect(section.find('[role="status"]').exists()).toBe(false)
    const figures = section.findAll('figure.battery-chart')
    expect(figures.map((figure) => figure.attributes('data-chart-title'))).toEqual([
      'Per-cell resistance over time',
      'Per-cell voltage deviation over time',
      'Health score over time',
    ])
    for (const figure of figures) {
      const title = figure.attributes('data-chart-title')!
      expect(figure.get('figcaption').text()).toBe(title)
      const captionId = figure.attributes('aria-labelledby')!
      expect(figure.find(`#${captionId}`).exists()).toBe(true)
      const svg = figure.get('svg')
      expect(svg.attributes('role')).toBe('img')
      const labelledBy = svg.attributes('aria-labelledby')!.split(' ')
      expect(labelledBy).toHaveLength(2)
      expect(svg.find(`#${labelledBy[0]}`).text()).toBe(title)
      expect(svg.find(`#${labelledBy[1]}`).text().length).toBeGreaterThan(10)
      expect(figure.find('.chart-empty').exists()).toBe(false)
      expect(figure.find('.chart-legend').text().length).toBeGreaterThan(0)
      expect(figure.find('.chart-legend-item').text().length).toBeGreaterThan(0)
      const table = figure.get('table')
      expect(table.find('caption').text()).toContain(title)
      expect(table.findAll('thead th').length).toBeGreaterThanOrEqual(3)
      expect(table.findAll('tbody tr').length).toBeGreaterThan(0)
      for (const value of figure.html().match(/-?\d+(?:\.\d+)?/g) ?? []) {
        expect(Number.isFinite(Number(value))).toBe(true)
      }
      expect(figure.html()).not.toMatch(/NaN|Infinity/)
    }

    const resistance = figureByTitle(section, 'Per-cell resistance over time')
    expect(resistance.get('.chart-legend').text()).toContain('Cell 1')
    expect(tableRows(resistance)).toEqual([
      ['Cell 1', '2026-01-02', '10'],
      ['Cell 1', '2026-01-03', '11.5'],
      ['Cell 2', '2026-01-02', '12'],
      ['Cell 2', '2026-01-03', '13.5'],
      ['Cell 3', '2026-01-02', '14'],
      ['Cell 3', '2026-01-03', '15.5'],
    ])
    expect(tableRows(resistance).some((row) => row[1] === '2026-01-01')).toBe(false)
    expect(resistance.find('.chart-empty').exists()).toBe(false)

    const deviation = figureByTitle(section, 'Per-cell voltage deviation over time')
    expect(deviation.get('.chart-legend').text()).toContain('Cell 1')
    const deviationRows = tableRows(deviation)
    expect(deviationRows).toHaveLength(9)
    expect(deviationRows).toContainEqual(['Cell 1', '2026-01-01', '-0.01'])
    expect(deviationRows).toContainEqual(['Cell 1', '2026-01-03', '0.1'])
    expect(deviationRows).toContainEqual(['Cell 3', '2026-01-03', '-0.1'])
    expect(deviation.find('.chart-empty').exists()).toBe(false)

    const score = figureByTitle(section, 'Health score over time')
    expect(score.get('.chart-legend').text()).toContain('Current A')
    expect(tableRows(score)).toEqual([
      ['Current A', '2026-01-01', '70'],
      ['Current A', '2026-01-03', '92'],
    ])
    expect(tableRows(score).some((row) => row[2] === '0')).toBe(false)
    expect(score.find('.chart-empty').exists()).toBe(false)

    expect(resistance.findAll('.chart-legend-item .legend-marker').map((marker) => marker.text()))
      .toEqual(['●', '■', '▲'])
    for (const [series, shape] of [['Cell 1', 'circle'], ['Cell 2', 'square'], ['Cell 3', 'triangle']]) {
      expect(resistance.findAll(`.chart-point[data-series="${series}"]`).length).toBeGreaterThan(0)
      expect(resistance.findAll(`.chart-point[data-series="${series}"]`)
        .every((point) => point.attributes('data-marker') === shape)).toBe(true)
    }
    expect(resistance.findAll('.chart-point').every((point) => !point.attributes('style'))).toBe(true)
    expect(resistance.findAll('.legend-marker').every((marker) => !marker.attributes('style'))).toBe(true)
    expect(resistance.findAll('.chart-trendline').every((line) => !line.attributes('style'))).toBe(true)
    expect(deviation.findAll('.chart-legend-item .legend-marker').map((marker) => marker.text()))
      .toEqual(['●', '■', '▲'])
    expect(deviation.findAll('.chart-point[data-series="Cell 3"]')
      .every((point) => point.attributes('data-marker') === 'triangle')).toBe(true)
    expect(deviation.findAll('.chart-point').every((point) => !point.attributes('style'))).toBe(true)
    expect(score.findAll('.chart-legend-item .legend-marker').map((marker) => marker.text()))
      .toEqual(['●'])
    expect(score.findAll('.chart-point[data-series="Current A"]').length).toBeGreaterThan(0)
    expect(score.findAll('.chart-point[data-series="Current A"]')
      .every((point) => point.attributes('data-marker') === 'circle')).toBe(true)
    expect(score.findAll('.chart-point').every((point) => !point.attributes('style'))).toBe(true)
    expect(score.findAll('.legend-marker').every((marker) => !marker.attributes('style'))).toBe(true)
    expect(score.findAll('.chart-trendline').every((line) => !line.attributes('style'))).toBe(true)

    const pager = wrapper.get('.pager')
    await pager.get('button[aria-label="Next page"]').trigger('click')
    await flushPromises()
    expect(mocks.charges).toHaveBeenCalledWith(12, 1)
    expect(wrapper.findAll('.charge-row')).toHaveLength(1)
    expect(wrapper.get('.charge-row').text()).toContain('900 mAh added')
    expect(wrapper.get('.pager').text()).toContain('PAGE 2 OF 2')
    expect(tableRows(figureByTitle(wrapper.get('.battery-detail-health'), 'Per-cell resistance over time')))
      .toHaveLength(6)
    await wrapper.get('.pager').get('button[aria-label="Previous page"]').trigger('click')
    await flushPromises()
    expect(wrapper.findAll('.charge-row')).toHaveLength(2)
    expect(wrapper.get('.pager').text()).toContain('PAGE 1 OF 2')
  })

  it('shows chart-specific empty states for a battery with no charges', async () => {
    mocks.get.mockResolvedValueOnce({ ...chartBattery, health: { score: null, status: 'UNKNOWN', trend: 'UNKNOWN' } })
    mocks.charges.mockResolvedValue(chargePage([]))
    const wrapper = await open()
    const { health, section } = detailHealthCells(wrapper)
    expect(health.get('.health-cell').text()).toBe('Unknown')
    const figures = section.findAll('figure.battery-chart')
    expect(figures).toHaveLength(3)
    for (const figure of figures) {
      expect(figure.get('.chart-empty').text()).toBe('No values are available for this chart.')
      expect(figure.findAll('.chart-point')).toHaveLength(0)
      expect(figure.findAll('.chart-trendline')).toHaveLength(0)
      expect(figure.findAll('tbody tr')).toHaveLength(0)
    }
  })

  it('shows an error with retry when loading the complete charge pages fails', async () => {
    let failSecondPage = true
    mocks.get.mockImplementation(async (id: number) => id === 12 ? chartBattery : b)
    mocks.charges.mockImplementation(async (_id: number, requestedPage = 0) => {
      if (requestedPage === 0) return chargePage(firstPageCharges, 0, 2)
      if (requestedPage === 1) {
        if (failSecondPage) throw new ApiError(503, 'Charge page unavailable')
        return chargePage(secondPageCharges, 1, 2)
      }
      throw new Error(`Unexpected charge page ${requestedPage}`)
    })
    const wrapper = await open()
    const section = wrapper.get('.battery-detail-health')
    expect(section.get('[role="alert"]').text()).toContain('Charge page unavailable')
    expect(section.findAll('figure.battery-chart')).toHaveLength(0)
    expect(section.findAll('button').map((button) => button.text())).toContain('Retry')
    expect(wrapper.findAll('.charge-row')).toHaveLength(2)
    expect(wrapper.get('.pager').text()).toContain('PAGE 1 OF 2')

    failSecondPage = false
    await section.findAll('button').find((button) => button.text() === 'Retry')!.trigger('click')
    await flushPromises()
    const retried = wrapper.get('.battery-detail-health')
    expect(retried.find('[role="alert"]').exists()).toBe(false)
    expect(retried.findAll('figure.battery-chart')).toHaveLength(3)
    expect(tableRows(figureByTitle(retried, 'Per-cell resistance over time'))
      .some((row) => row[2] === '11.5')).toBe(true)
    expect(wrapper.findAll('.charge-row')).toHaveLength(2)
  })

  it('ignores a stale chart response after A to B to A while the current battery chart read is still pending', async () => {
    const oldChartRead = deferred<ReturnType<typeof chargePage>>()
    const currentChartRead = deferred<ReturnType<typeof chargePage>>()
    const pageAOld = chargePage([chargeEntry({
      id: 101, chargedAt: '2026-01-05T10:00:00Z', capacityCharged: 101,
      cellVoltages: [3.7, 3.7, 3.7], cellResistances: [1.25, 2.25, 3.25], healthScore: 61,
    })])
    const pageANew = chargePage([chargeEntry({
      id: 301, chargedAt: '2026-03-05T10:00:00Z', capacityCharged: 301,
      cellVoltages: [3.7, 3.7, 3.7], cellResistances: [41.5, 43.5, 45.5], healthScore: 81,
    })])
    const pageBCharges = chargePage([chargeEntry({
      id: 202, batteryId: 13, chargedAt: '2026-02-05T10:00:00Z', capacityCharged: 202,
      cellVoltages: [3.7, 3.7, 3.7], cellResistances: [20.5, 22.5, 24.5], healthScore: 71,
    })])
    const id12Responses = [pageAOld, oldChartRead.promise, pageANew, currentChartRead.promise]
    mocks.get.mockImplementation(async (id: number) => id === 12
      ? { ...chartBattery, health: { score: 61, status: 'POOR', trend: 'UNKNOWN' } }
      : { ...chartBattery, id: 13, name: 'Battery B', health: { score: 71, status: 'FAIR', trend: 'UNKNOWN' } })
    mocks.charges.mockImplementation(async (id: number, requestedPage = 0) => {
      if (requestedPage !== 0) throw new Error(`Unexpected charge page ${requestedPage}`)
      if (id === 13) return pageBCharges
      return id12Responses.shift()
    })
    const wrapper = await open()
    expect(wrapper.get('.battery-detail-health [role="status"]').text()).toContain('Loading battery health charts')
    expect(wrapper.get('.charge-row').text()).toContain('101 mAh added')

    route.params.id = '13'
    await flushPromises()
    expect(wrapper.text()).toContain('Battery B')
    const bSection = wrapper.get('.battery-detail-health')
    expect(bSection.findAll('figure.battery-chart')).toHaveLength(3)
    expect(tableRows(figureByTitle(bSection, 'Per-cell resistance over time'))
      .some((row) => row[2] === '20.5')).toBe(true)

    route.params.id = '12'
    await flushPromises()
    expect(wrapper.text()).toContain('Current A')
    expect(wrapper.get('.battery-detail-health [role="status"]').text()).toContain('Loading battery health charts')
    expect(wrapper.findAll('.battery-detail-health figure.battery-chart')).toHaveLength(0)
    expect(wrapper.get('.charge-row').text()).toContain('301 mAh added')
    expect(wrapper.text()).not.toContain('20.5')

    oldChartRead.resolve(pageAOld)
    await flushPromises()
    expect(wrapper.get('.battery-detail-health [role="status"]').text()).toContain('Loading battery health charts')
    expect(wrapper.findAll('.battery-detail-health figure.battery-chart')).toHaveLength(0)
    expect(wrapper.text()).not.toContain('1.25')

    currentChartRead.resolve(pageANew)
    await flushPromises()
    const aSection = wrapper.get('.battery-detail-health')
    expect(aSection.findAll('figure.battery-chart')).toHaveLength(3)
    expect(aSection.find('[role="status"]').exists()).toBe(false)
    const resistance = tableRows(figureByTitle(aSection, 'Per-cell resistance over time'))
    expect(resistance.some((row) => row[2] === '41.5')).toBe(true)
    expect(resistance.some((row) => row[2] === '1.25')).toBe(false)
    expect(resistance.some((row) => row[2] === '20.5')).toBe(false)
  })

  it('refreshes the health summary and complete chart data after a successful edit', async () => {
    const updatedBattery = {
      ...chartBattery, name: 'Saved battery', health: { score: 65, status: 'FAIR', trend: 'DECLINING' },
    }
    const initialCharges = chargePage([chargeEntry({
      id: 102, chargedAt: '2026-01-02T10:00:00Z', capacityCharged: 500,
      cellVoltages: [3.7, 3.7, 3.7], cellResistances: [10, 12, 14], healthScore: 86,
    })])
    const updatedCharges = chargePage([
      ...initialCharges.content,
      chargeEntry({
        id: 103, chargedAt: '2026-01-03T10:00:00Z', capacityCharged: 600,
        cellVoltages: [3.8, 3.7, 3.6], cellResistances: [21.5, 23.5, 25.5], healthScore: 65,
      }),
    ])
    let served = initialCharges
    mocks.get.mockResolvedValue(chartBattery)
    mocks.charges.mockImplementation(async () => served)
    const wrapper = await open()
    const section = wrapper.get('.battery-detail-health')
    expect(section.findAll('figure.battery-chart')).toHaveLength(3)
    expect(tableRows(figureByTitle(section, 'Per-cell resistance over time'))
      .some((row) => row[2] === '21.5')).toBe(false)

    await editButton(wrapper).trigger('click')
    await flushPromises()
    await wrapper.get('#edit-battery-name').setValue('Saved battery')
    mocks.update.mockResolvedValueOnce(updatedBattery)
    mocks.get.mockResolvedValueOnce(updatedBattery)
    served = updatedCharges
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()

    expect(wrapper.text()).toContain('Saved battery')
    const health = detailHealthCells(wrapper).health
    expect(health.get('.health-cell .status-chip').text()).toBe('Fair')
    expect(health.get('.health-cell .health-score').text()).toBe('65')
    expect(health.get('.health-cell .health-trend').attributes('aria-label')).toBe('Trend: Declining')
    const refreshed = wrapper.get('.battery-detail-health')
    expect(tableRows(figureByTitle(refreshed, 'Per-cell resistance over time'))
      .some((row) => row[2] === '21.5')).toBe(true)
    expect(tableRows(figureByTitle(refreshed, 'Health score over time'))).toEqual([
      ['Saved battery', '2026-01-02', '86'],
      ['Saved battery', '2026-01-03', '65'],
    ])
  })
})
