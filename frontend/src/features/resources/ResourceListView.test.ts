import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { defineComponent, nextTick, reactive } from 'vue'
import { RouterView, createMemoryHistory, createRouter } from 'vue-router'
import { ApiError } from '../../api/client'

const mocks = vi.hoisted(() => {
  const replace = vi.fn()
  return {
    listFlights: vi.fn(),
    getFlight: vi.fn(),
    createFlight: vi.fn(),
    listPilots: vi.fn(),
    listModels: vi.fn(),
    listAirfields: vi.fn(),
    listBatteries: vi.fn(),
    health: vi.fn(),
    pilotImage: vi.fn(),
    modelImage: vi.fn(),
    listFlightReferences: vi.fn(),
    exportFlights: vi.fn(),
    previewFlightImport: vi.fn(),
    importFlightHistory: vi.fn(),
    backfillPreview: vi.fn(),
    backfill: vi.fn(),
    listSavedViews: vi.fn(),
    createSavedView: vi.fn(),
    removeSavedView: vi.fn(),
    role: 'VIEWER',
    route: { meta: { resource: 'flights' }, query: {} as Record<string, string>, fullPath: '/flights' },
    replace,
    router: { replace },
  }
})

vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-router')>()
  const { inject } = await import('vue')
  return {
    ...actual,
    useRoute: () => inject(actual.routeLocationKey, null) ?? route,
    useRouter: () => inject(actual.routerKey, null) ?? mocks.router,
  }
})

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    flights: { list: mocks.listFlights, get: mocks.getFlight, create: mocks.createFlight },
    pilots: { list: mocks.listPilots, image: mocks.pilotImage },
    models: { list: mocks.listModels, image: mocks.modelImage },
    airfields: { list: mocks.listAirfields },
    batteries: { list: mocks.listBatteries, health: mocks.health },
    savedViews: {
      list: mocks.listSavedViews, create: mocks.createSavedView, remove: mocks.removeSavedView,
    },
    weather: { backfillPreview: mocks.backfillPreview, backfill: mocks.backfill },
    flightTransfers: {
      export: mocks.exportFlights,
      references: mocks.listFlightReferences,
      previewImport: mocks.previewFlightImport,
      import: mocks.importFlightHistory,
    },
  },
}))

vi.mock('../../stores/auth', () => ({
  useAuthStore: () => identity,
}))

import ResourceListView from './ResourceListView.vue'
import { clearSavedViewsCache } from '../savedViews/savedViews'

const route = reactive(mocks.route)
const identity = reactive({
  username: 'synthetic-user',
  role: 'VIEWER',
  session: { userId: 1 },
  hasRole: (...roles: string[]) => roles.includes(identity.role),
})
const emptyPage = {
  content: [], totalElements: 0, totalPages: 0, number: 0, size: 20,
  first: true, last: true, empty: true, numberOfElements: 0,
}
const mounted: Array<{ unmount: () => void }> = []

function trackedMount(attachToDocument = false) {
  identity.role = mocks.role
  const wrapper = mount(ResourceListView, {
    ...(attachToDocument ? { attachTo: document.body } : {}),
    global: {
      stubs: {
        RouterLink: { template: '<a><slot /></a>' },
        ResourceEditor: {
          props: ['open', 'kind'],
          template: '<div class="resource-editor-stub" :data-open="String(open)" :data-kind="String(kind)" />',
        },
      },
    },
  })
  mounted.push(wrapper)
  return wrapper
}

afterEach(() => {
  mounted.splice(0).forEach((wrapper) => wrapper.unmount())
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

beforeEach(() => {
  identity.username = 'synthetic-user'
  identity.session.userId = 1
  route.meta.resource = 'flights'
  route.query = {}
  route.fullPath = '/flights'
  mocks.role = 'VIEWER'
  mocks.replace.mockReset()
  mocks.listFlights.mockReset().mockResolvedValue(emptyPage)
  mocks.getFlight.mockReset()
  mocks.createFlight.mockReset()
  mocks.listPilots.mockReset().mockResolvedValue({
    ...emptyPage,
    content: [{ id: 7, name: 'Synthetic pilot', imageUrl: '/api/pilots/7/image' }],
    totalElements: 1,
    totalPages: 1,
  })
  mocks.listModels.mockReset().mockResolvedValue(emptyPage)
  mocks.listAirfields.mockReset().mockResolvedValue(emptyPage)
  mocks.listBatteries.mockReset().mockResolvedValue(emptyPage)
  mocks.health.mockReset().mockResolvedValue({ batteries: [] })
  mocks.pilotImage.mockReset().mockResolvedValue(new Blob(['pilot'], { type: 'image/png' }))
  mocks.modelImage.mockReset().mockResolvedValue(new Blob(['model'], { type: 'image/png' }))
  URL.createObjectURL = vi.fn(() => 'blob:pilot-image')
  URL.revokeObjectURL = vi.fn()
  mocks.listFlightReferences.mockReset().mockResolvedValue(emptyPage)
  mocks.exportFlights.mockReset().mockResolvedValue({ blob: new Blob(['synthetic']), filename: 'flight-history.csv' })
  mocks.previewFlightImport.mockReset().mockResolvedValue({
    previewToken: 'synthetic-preview-token',
    mode: 'merge',
    scope: null,
    flights: { create: 2, update: 1, noOp: 3, remove: 0 },
  })
  mocks.importFlightHistory.mockReset().mockResolvedValue({
    flights: { create: 2, update: 1, noOp: 3, remove: 0 },
  })
  mocks.backfillPreview.mockReset()
  mocks.backfill.mockReset()
  mocks.listSavedViews.mockReset().mockResolvedValue(emptyPage)
  mocks.createSavedView.mockReset()
  mocks.removeSavedView.mockReset()
  clearSavedViewsCache()
})

describe('battery metadata register', () => {
  it('shows independent ratings, unknown maximum and zero lifetime cycles', async () => {
    route.meta.resource = 'batteries'
    route.fullPath = '/batteries'
    mocks.listBatteries.mockResolvedValue({ ...emptyPage, totalElements: 1, totalPages: 1,
      content: [{ id: 12, pilots: [{ id: 7, name: 'Synthetic pilot' }, { id: 8, name: 'Shared Pilot' }], name: 'Distinct pack', cellCount: 3, capacity: 2200,
        cRating: 45, chargeCRating: 2, maxDischargeCRating: null, manufacturer: null,
        batteryType: null, purchaseDate: null, weightGrams: null, cycles: 0, status: 'ACTIVE',
        health: { score: null, status: 'UNKNOWN', trend: 'UNKNOWN' } }] })
    const wrapper = trackedMount()
    await flushPromises()
    expect(wrapper.text()).toContain('Distinct pack')
    expect(wrapper.text()).toContain('Synthetic pilot, Shared Pilot')
    expect(wrapper.text()).toContain('Continuous discharge (C): 45')
    expect(wrapper.text()).toContain('Charge (C): 2')
    expect(wrapper.text()).toContain('Maximum discharge (C): Unknown')
    expect(wrapper.text()).toContain('0')
  })

  it('adds CAPACITY between CELLS and LIFETIME CYCLES and removes capacity from the battery metadata', async () => {
    route.meta.resource = 'batteries'
    route.fullPath = '/batteries'
    mocks.role = 'ADMIN'
    mocks.listBatteries.mockResolvedValue({
      ...emptyPage,
      totalElements: 2,
      totalPages: 1,
      content: [
        batteryRegisterRow({
          id: 12, name: 'Capacity pack', capacity: 2200,
          pilots: [{ id: 7, name: 'Synthetic pilot' }, { id: 8, name: 'Shared Pilot' }],
        }),
        batteryRegisterRow({ id: 13, name: 'Missing capacity pack', capacity: null }),
      ],
    })
    const wrapper = trackedMount()
    await flushPromises()
    expect(wrapper.findAll('.data-table thead th').map((header) => header.text())).toEqual([
      'BATTERY', 'PILOTS', 'CELLS', 'CAPACITY', 'LIFETIME CYCLES', 'HEALTH', 'STATUS', 'Open record',
    ])
    const rows = wrapper.findAll('.data-table tbody tr')
    expect(rows).toHaveLength(2)
    const firstCells = rows[0].findAll('td')
    expect(firstCells[3].text()).toBe('2200 mAh')
    expect(firstCells[0].text()).not.toContain('2200 mAh')
    for (const expected of [
      'Manufacturer: Maker', 'Type: LiPo', 'Continuous discharge (C): 45', 'Charge (C): 2',
      'Maximum discharge (C): Unknown', 'Purchase date: 2026-01-15', 'Weight (g): 180',
    ]) {
      expect(firstCells[0].text()).toContain(expected)
    }
    expect(firstCells[1].text()).toBe('Synthetic pilot, Shared Pilot')
    expect(firstCells[4].text()).toBe('7')
    expect(firstCells[6].text()).toBe('Active')
    expect(firstCells[0].find('a.table-link').exists()).toBe(true)
    expect(rows[0].get('.row-open a').attributes('aria-label')).toBe('Open battery')
    expect(rows[1].findAll('td')[3].text()).toBe('—')
  })

  it('renders structured health cells for every known state and unknown health', async () => {
    route.meta.resource = 'batteries'
    route.fullPath = '/batteries'
    mocks.role = 'ADMIN'
    const healthRows = [
      {
        id: 1, name: 'Good pack', health: { score: 86, status: 'GOOD', trend: 'STABLE' },
        expected: { badge: 'Good', badgeClass: '', score: '86', trend: 'Trend: Stable' },
      },
      {
        id: 2, name: 'Improving poor pack', health: { score: 0, status: 'POOR', trend: 'IMPROVING' },
        expected: { badge: 'Poor', badgeClass: 'status-danger', score: '0', trend: 'Trend: Improving' },
      },
      {
        id: 3, name: 'Declining fair pack', health: { score: 65, status: 'FAIR', trend: 'DECLINING' },
        expected: { badge: 'Fair', badgeClass: 'status-warning', score: '65', trend: 'Trend: Declining' },
      },
      {
        id: 4, name: 'Unknown trend pack', health: { score: 90, status: 'GOOD', trend: 'UNKNOWN' },
        expected: { badge: 'Good', badgeClass: '', score: '90', trend: 'Trend: Unknown' },
      },
      { id: 5, name: 'Unknown pack', health: { score: null, status: 'UNKNOWN', trend: 'UNKNOWN' } },
      { id: 6, name: 'Unknown score pack', health: { score: null, status: 'GOOD', trend: 'STABLE' } },
      { id: 7, name: 'Unknown status pack', health: { score: 50, status: 'UNKNOWN', trend: 'STABLE' } },
      { id: 8, name: 'Missing health pack', health: undefined },
    ] as const
    mocks.listBatteries.mockResolvedValue({
      ...emptyPage,
      totalElements: healthRows.length,
      totalPages: 1,
      content: healthRows.map((row) => batteryRegisterRow(row)),
    })
    const wrapper = trackedMount()
    await flushPromises()
    const headers = wrapper.findAll('.data-table thead th').map((header) => header.text())
    const healthIndex = headers.indexOf('HEALTH')
    expect(healthIndex).toBeGreaterThan(-1)
    const tableRows = wrapper.findAll('.data-table tbody tr')
    expect(tableRows).toHaveLength(healthRows.length)
    const iconMarkups = new Set<string>()
    healthRows.forEach((row, index) => {
      const healthCell = tableRows[index].findAll('td')[healthIndex].get('.health-cell')
      if (!('expected' in row)) {
        expect(healthCell.text()).toBe('Unknown')
        expect(healthCell.find('.status-chip').exists()).toBe(false)
        expect(healthCell.find('.health-score').exists()).toBe(false)
        expect(healthCell.find('.health-trend').exists()).toBe(false)
        expect(healthCell.find('svg').exists()).toBe(false)
        return
      }
      const badge = healthCell.get('.status-chip')
      expect(badge.text()).toBe(row.expected.badge)
      if (row.expected.badgeClass) {
        expect(badge.classes()).toContain(row.expected.badgeClass)
      } else {
        expect(badge.classes()).not.toContain('status-warning')
        expect(badge.classes()).not.toContain('status-danger')
      }
      expect(healthCell.get('.health-score').text()).toBe(row.expected.score)
      const trend = healthCell.get('.health-trend')
      expect(trend.attributes('role')).toBe('img')
      expect(trend.attributes('aria-label')).toBe(row.expected.trend)
      expect(trend.find('svg').exists()).toBe(true)
      iconMarkups.add(trend.html())
      expect(healthCell.text()).not.toContain('·')
    })
    expect(iconMarkups.size).toBe(4)
  })

  it.each(['ADMIN', 'PILOT', 'VIEWER'])('%s sees the same structured health cell in the Batteries register', async (role) => {
    route.meta.resource = 'batteries'
    route.fullPath = '/batteries'
    mocks.role = role
    mocks.listBatteries.mockResolvedValue(batteryPage())
    const wrapper = trackedMount()
    await flushPromises()
    expect(wrapper.text()).not.toContain('Good · 86 · Stable')
    const headers = wrapper.findAll('.data-table thead th').map((header) => header.text())
    const healthCell = wrapper.get('.data-table tbody tr').findAll('td')[headers.indexOf('HEALTH')]
      .get('.health-cell')
    expect(healthCell.get('.status-chip').text()).toBe('Good')
    expect(healthCell.get('.health-score').text()).toBe('86')
    expect(healthCell.get('.health-trend').attributes('aria-label')).toBe('Trend: Stable')
  })
})

describe('battery register search', () => {
  it('renders one labeled Search batteries form only for the battery List view', async () => {
    route.meta.resource = 'batteries'
    route.fullPath = '/batteries'
    mocks.listBatteries.mockResolvedValue(batteryPage())
    const wrapper = trackedMount()
    await flushPromises()
    const forms = wrapper.findAll('form[role="search"][aria-label="Search batteries"]')
    expect(forms).toHaveLength(1)
    const form = forms[0]
    const label = form.get('label')
    const input = form.get('input')
    expect(label.text()).toBe('Search batteries')
    expect(label.attributes('for')).toBe(input.attributes('id'))
    expect(input.attributes('placeholder')).toBe('Battery name')
    expect(form.get('button[type="submit"]').text()).toContain('Apply')

    const healthButton = wrapper.findAll('.battery-view-controls button')
      .find((button) => button.text() === 'Health')!
    await healthButton.trigger('click')
    await flushPromises()
    expect(wrapper.find('form[role="search"][aria-label="Search batteries"]').exists()).toBe(false)

    for (const resource of ['pilots', 'models', 'airfields', 'flights']) {
      route.meta.resource = resource
      route.fullPath = `/${resource}`
      mocks.role = 'VIEWER'
      const other = trackedMount()
      await flushPromises()
      expect(other.find('form[role="search"][aria-label="Search batteries"]').exists()).toBe(false)
      expect(other.find('input[placeholder="Battery name"]').exists()).toBe(false)
      if (resource === 'flights') {
        expect(other.find('[role="search"][aria-label="Filter flights"]').exists()).toBe(true)
      }
      other.unmount()
      mounted.splice(mounted.indexOf(other), 1)
    }
  })

  it('applies a trimmed search on page zero, saves name and page, and clears to unfiltered rows', async () => {
    route.meta.resource = 'batteries'
    route.fullPath = '/batteries'
    mocks.role = 'ADMIN'
    const initial = {
      ...emptyPage,
      totalElements: 41,
      totalPages: 3,
      content: [batteryRegisterRow({ id: 1, name: 'Unfiltered pack' })],
    }
    const filtered = {
      ...emptyPage,
      totalElements: 1,
      totalPages: 1,
      content: [batteryRegisterRow({ id: 2, name: 'Alpha pack' })],
    }
    mocks.listBatteries.mockReset()
      .mockResolvedValueOnce(initial)
      .mockResolvedValueOnce(filtered)
      .mockResolvedValueOnce(initial)
    const wrapper = trackedMount()
    await flushPromises()
    expect(wrapper.get('.table-shell').text()).toContain('Unfiltered pack')
    mocks.replace.mockClear()

    const form = wrapper.get('form[role="search"][aria-label="Search batteries"]')
    await form.get('input').setValue('  AlphA  ')
    await form.trigger('submit')
    await flushPromises()
    expect(mocks.listBatteries).toHaveBeenLastCalledWith(0, 20, 'AlphA')
    expect((wrapper.get('form[role="search"][aria-label="Search batteries"] input')
      .element as HTMLInputElement).value).toBe('AlphA')
    expect(wrapper.get('.table-shell').text()).toContain('Alpha pack')
    expect(wrapper.get('.table-shell').text()).not.toContain('Unfiltered pack')
    expect(wrapper.get('.table-toolbar-title').text()).toBe('1 RECORDS')
    expect(mocks.replace).toHaveBeenLastCalledWith({ query: { page: undefined, name: 'AlphA' } })

    const refreshedForm = wrapper.get('form[role="search"][aria-label="Search batteries"]')
    await refreshedForm.get('input').setValue('   ')
    await refreshedForm.trigger('submit')
    await flushPromises()
    expect(mocks.listBatteries).toHaveBeenLastCalledWith(0, 20, undefined)
    expect(wrapper.get('.table-shell').text()).toContain('Unfiltered pack')
    expect(wrapper.get('.table-toolbar-title').text()).toBe('41 RECORDS')
    expect(mocks.replace).toHaveBeenLastCalledWith({ query: { page: undefined } })
  })

  it('restores the battery search and page from the route query and fills the input', async () => {
    route.meta.resource = 'batteries'
    route.fullPath = '/batteries?name=Register%20pack&page=1'
    route.query = { name: 'Register pack', page: '1' }
    mocks.listBatteries.mockResolvedValue({
      ...batteryPage(),
      content: [batteryRegisterRow({ id: 12, name: 'Register pack' })],
    })
    const wrapper = trackedMount()
    await flushPromises()
    expect(mocks.listBatteries).toHaveBeenLastCalledWith(1, 20, 'Register pack')
    expect((wrapper.get('form[role="search"][aria-label="Search batteries"] input')
      .element as HTMLInputElement).value).toBe('Register pack')
    expect(wrapper.get('.table-shell').text()).toContain('Register pack')
  })

  it('shows the distinct empty state when an active search matches no batteries', async () => {
    route.meta.resource = 'batteries'
    route.fullPath = '/batteries'
    mocks.listBatteries.mockReset()
      .mockResolvedValueOnce({
        ...emptyPage,
        totalElements: 1,
        totalPages: 1,
        content: [batteryRegisterRow({ id: 1, name: 'Visible pack' })],
      })
      .mockResolvedValueOnce(emptyPage)
    const wrapper = trackedMount()
    await flushPromises()
    const form = wrapper.get('form[role="search"][aria-label="Search batteries"]')
    await form.get('input').setValue('No match')
    await form.trigger('submit')
    await flushPromises()
    expect(wrapper.find('.data-table tbody tr').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('Visible pack')
    expect(wrapper.get('.async-state h3').text()).toBe('No batteries match this search')
  })

  it('keeps the search name in requests and the route query when paging', async () => {
    route.meta.resource = 'batteries'
    route.fullPath = '/batteries'
    const initial = {
      ...emptyPage,
      totalElements: 1,
      totalPages: 1,
      content: [batteryRegisterRow({ id: 99, name: 'Initial pack' })],
    }
    const filteredFirstPage = {
      ...emptyPage,
      totalElements: 5,
      totalPages: 3,
      content: [batteryRegisterRow({ id: 1, name: 'Filtered pack' })],
    }
    const filteredSecondPage = {
      ...filteredFirstPage,
      number: 1,
      content: [batteryRegisterRow({ id: 2, name: 'Filtered pack 2' })],
    }
    mocks.listBatteries.mockReset()
      .mockResolvedValueOnce(initial)
      .mockResolvedValueOnce(filteredFirstPage)
      .mockResolvedValueOnce(filteredSecondPage)
    const wrapper = trackedMount()
    await flushPromises()
    const form = wrapper.get('form[role="search"][aria-label="Search batteries"]')
    await form.get('input').setValue('Filter pack')
    await form.trigger('submit')
    await flushPromises()
    mocks.replace.mockClear()
    mocks.listBatteries.mockClear()
    await wrapper.get('button[aria-label="Next page"]').trigger('click')
    await flushPromises()
    expect(mocks.listBatteries).toHaveBeenLastCalledWith(1, 20, 'Filter pack')
    expect(mocks.replace).toHaveBeenLastCalledWith({ query: { page: 1, name: 'Filter pack' } })
  })

  it('keeps the active search when retrying a failed request', async () => {
    route.meta.resource = 'batteries'
    route.fullPath = '/batteries?name=Alpha'
    route.query = { name: 'Alpha' }
    mocks.listBatteries.mockReset()
      .mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValueOnce({
        ...emptyPage,
        totalElements: 1,
        totalPages: 1,
        content: [batteryRegisterRow({ id: 1, name: 'Alpha pack' })],
      })
    const wrapper = trackedMount()
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('Unable to load records.')
    expect(mocks.listBatteries).toHaveBeenLastCalledWith(0, 20, 'Alpha')
    await wrapper.get('.async-state button').trigger('click')
    await flushPromises()
    expect(mocks.listBatteries).toHaveBeenLastCalledWith(0, 20, 'Alpha')
    expect(wrapper.get('.table-shell').text()).toContain('Alpha pack')
  })

  it('ignores stale rows from an older battery query', async () => {
    route.meta.resource = 'batteries'
    route.fullPath = '/batteries'
    const stale = {
      ...emptyPage,
      totalElements: 1,
      totalPages: 1,
      content: [batteryRegisterRow({ id: 1, name: 'Stale pack' })],
    }
    const fresh = {
      ...emptyPage,
      totalElements: 1,
      totalPages: 1,
      content: [batteryRegisterRow({ id: 2, name: 'Fresh pack' })],
    }
    const pending = deferred<typeof stale>()
    mocks.listBatteries.mockReset()
      .mockReturnValueOnce(pending.promise)
      .mockResolvedValueOnce(fresh)
    const wrapper = trackedMount()
    await flushPromises()
    expect(mocks.listBatteries).toHaveBeenCalledTimes(1)
    const form = wrapper.get('form[role="search"][aria-label="Search batteries"]')
    expect(form.get('button[type="submit"]').attributes('disabled')).toBeUndefined()
    await form.get('input').setValue('Fresh')
    await form.trigger('submit')
    await flushPromises()
    expect(wrapper.get('.table-shell').text()).toContain('Fresh pack')
    pending.resolve(stale)
    await flushPromises()
    expect(wrapper.get('.table-shell').text()).toContain('Fresh pack')
    expect(wrapper.get('.table-shell').text()).not.toContain('Stale pack')
  })
})

describe('register text search', () => {
  function registerPage(rows: Record<string, unknown>[], totalElements = rows.length, totalPages = 1) {
    return { ...emptyPage, content: rows, totalElements, totalPages }
  }
  const pilotRow = { id: 7, name: 'Alpha Pilot', description: null, registration: 'D-ALP', managerIds: [],
    imageUrl: '/api/pilots/7/image' }
  const airfieldRow = { id: 12, name: 'Meadow Field', latitude: 47.5, longitude: 11.25, elevationMeters: null,
    types: [], websiteUrl: null, madbId: 'AT101', ownerPilotId: null, visibility: 'PUBLIC', canEdit: false,
    aeroclub: null }
  const flightRow = { id: 8, pilotId: 7, modelId: 11, airfieldId: 12, takeoffAt: '2026-02-03T10:00:00Z',
    durationSeconds: 300, takeoffLandingCount: 1, event: 'synthetic flight' }

  it.each(['ADMIN', 'VIEWER'] as const)('%s sees exact register search controls only on their registers',
    async (role) => {
      mocks.role = role
      route.fullPath = '/pilots'
      route.meta.resource = 'pilots'
      route.query = {}
      const pilots = trackedMount()
      await flushPromises()
      const pilotForms = pilots.findAll('form[role="search"][aria-label="Search pilots"]')
      expect(pilotForms).toHaveLength(1)
      const pilotForm = pilotForms[0]
      const pilotLabel = pilotForm.get('label')
      const pilotInput = pilotForm.get('input')
      expect(pilotLabel.text()).toBe('Search pilots')
      expect(pilotLabel.attributes('for')).toBe('pilot-search-input')
      expect(pilotInput.attributes('id')).toBe('pilot-search-input')
      expect(pilotInput.attributes('placeholder')).toBe('Name, registration, or description')
      expect(pilotForm.get('button[type="submit"]').text()).toContain('Apply')
      expect(pilots.find('form[aria-label="Search airfields"]').exists()).toBe(false)
      expect(pilots.find('form[aria-label="Search batteries"]').exists()).toBe(false)
      expect(pilots.find('input[aria-label="Search flights"]').exists()).toBe(false)
      pilots.unmount()
      mounted.splice(mounted.indexOf(pilots), 1)

      route.fullPath = '/airfields'
      route.meta.resource = 'airfields'
      const airfields = trackedMount()
      await flushPromises()
      const airfieldForms = airfields.findAll('form[role="search"][aria-label="Search airfields"]')
      expect(airfieldForms).toHaveLength(1)
      const airfieldForm = airfieldForms[0]
      expect(airfieldForm.get('label').text()).toBe('Search airfields')
      expect(airfieldForm.get('label').attributes('for')).toBe('airfield-search-input')
      expect(airfieldForm.get('input').attributes('id')).toBe('airfield-search-input')
      expect(airfieldForm.get('input').attributes('placeholder')).toBe('Airfield name or MA-DB ID')
      expect(airfieldForm.get('button[type="submit"]').text()).toContain('Apply')
      expect(airfields.find('form[aria-label="Search pilots"]').exists()).toBe(false)
      expect(airfields.find('input[aria-label="Search flights"]').exists()).toBe(false)
      airfields.unmount()
      mounted.splice(mounted.indexOf(airfields), 1)

      route.fullPath = '/flights'
      route.meta.resource = 'flights'
      const flights = trackedMount()
      await flushPromises()
      const flightForm = flights.get('form[role="search"][aria-label="Filter flights"]')
      const flightSearch = flightForm.get('input[aria-label="Search flights"]')
      expect(flightSearch.attributes('placeholder')).toBe(
        'Event, weather, pilot, model, airfield, or battery',
      )
      expect(flightForm.get('button[type="submit"]').text()).toContain('Apply')
      expect(flightForm.findAll('select.filter-select')).toHaveLength(4)
      expect(flightForm.findAll('input[type="date"]')).toHaveLength(2)
      expect(flights.find('form[aria-label="Search pilots"]').exists()).toBe(false)
      expect(flights.find('form[aria-label="Search airfields"]').exists()).toBe(false)
      flights.unmount()
      mounted.splice(mounted.indexOf(flights), 1)

      route.fullPath = '/models'
      route.meta.resource = 'models'
      const models = trackedMount()
      await flushPromises()
      expect(models.find('form[role="search"][aria-label="Search and filter models"]').exists()).toBe(true)
      expect(models.find('form[aria-label="Search pilots"]').exists()).toBe(false)
      expect(models.find('form[aria-label="Search airfields"]').exists()).toBe(false)
      expect(models.find('input[aria-label="Search flights"]').exists()).toBe(false)
      models.unmount()
      mounted.splice(mounted.indexOf(models), 1)

      route.fullPath = '/batteries'
      route.meta.resource = 'batteries'
      const batteries = trackedMount()
      await flushPromises()
      expect(batteries.find('form[role="search"][aria-label="Search batteries"]').exists()).toBe(true)
      expect(batteries.find('form[aria-label="Search pilots"]').exists()).toBe(false)
      expect(batteries.find('form[aria-label="Search airfields"]').exists()).toBe(false)
      expect(batteries.find('input[aria-label="Search flights"]').exists()).toBe(false)
      batteries.unmount()
      mounted.splice(mounted.indexOf(batteries), 1)
    })

  it('hides the airfield search form while the Map view is active and shows it again in List view', async () => {
    route.meta.resource = 'airfields'
    route.fullPath = '/airfields'
    route.query = {}
    mocks.role = 'ADMIN'
    const wrapper = trackedMount()
    await flushPromises()
    expect(wrapper.find('form[aria-label="Search airfields"]').exists()).toBe(true)
    const mapButton = wrapper.findAll('.airfield-view-controls button')
      .find((button) => button.text() === 'Map')!
    await mapButton.trigger('click')
    await flushPromises()
    expect(wrapper.find('form[aria-label="Search airfields"]').exists()).toBe(false)
    expect(wrapper.find('.airfield-overview').exists()).toBe(true)
    const listButton = wrapper.findAll('.airfield-view-controls button')
      .find((button) => button.text() === 'List')!
    await listButton.trigger('click')
    await flushPromises()
    expect(wrapper.find('form[aria-label="Search airfields"]').exists()).toBe(true)
  })

  it('applies a trimmed pilot search on page zero keeping sort, rows, paging, and query keys', async () => {
    route.meta.resource = 'pilots'
    route.fullPath = '/pilots?page=2&sort=flightCount&order=desc&search=Alpha'
    route.query = { page: '2', sort: 'flightCount', order: 'desc', search: 'Alpha' }
    mocks.role = 'ADMIN'
    mocks.listPilots.mockReset()
      .mockResolvedValueOnce(registerPage([{ ...pilotRow }], 41, 3))
      .mockResolvedValueOnce(registerPage([{ ...pilotRow, id: 8, name: 'Beta Pilot' }], 1, 1))
    const wrapper = trackedMount()
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenLastCalledWith(2, 20,
      { search: 'Alpha', sort: 'flightCount', order: 'desc' })
    expect((wrapper.get('#pilot-search-input').element as HTMLInputElement).value).toBe('Alpha')
    mocks.replace.mockClear()
    const form = wrapper.get('form[role="search"][aria-label="Search pilots"]')
    await form.get('input').setValue('  Beta  ')
    await form.trigger('submit')
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenLastCalledWith(0, 20,
      { search: 'Beta', sort: 'flightCount', order: 'desc' })
    expect((wrapper.get('#pilot-search-input').element as HTMLInputElement).value).toBe('Beta')
    expect(wrapper.get('.table-shell').text()).toContain('Beta Pilot')
    expect(wrapper.get('.table-toolbar-title').text()).toBe('1 RECORDS')
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { page: undefined, search: 'Beta', sort: 'flightCount', order: 'desc' },
    })

    await wrapper.get('form[role="search"][aria-label="Search pilots"]').get('input').setValue('   ')
    await wrapper.get('form[role="search"][aria-label="Search pilots"]').trigger('submit')
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenLastCalledWith(0, 20,
      { sort: 'flightCount', order: 'desc' })
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { page: undefined, sort: 'flightCount', order: 'desc' },
    })
  })

  it('applies a trimmed airfield search on page zero keeping sort and query keys', async () => {
    route.meta.resource = 'airfields'
    route.fullPath = '/airfields?sort=name&order=asc&search=Meadow'
    route.query = { sort: 'name', order: 'asc', search: 'Meadow' }
    mocks.role = 'ADMIN'
    mocks.listAirfields.mockReset()
      .mockResolvedValueOnce(registerPage([{ ...airfieldRow }], 2, 1))
      .mockResolvedValueOnce(registerPage([{ ...airfieldRow, id: 13, name: 'Other Field' }], 1, 1))
    const wrapper = trackedMount()
    await flushPromises()
    expect(mocks.listAirfields).toHaveBeenLastCalledWith(0, 20, undefined,
      { search: 'Meadow', sort: 'name', order: 'asc' })
    expect((wrapper.get('#airfield-search-input').element as HTMLInputElement).value).toBe('Meadow')
    mocks.replace.mockClear()
    const form = wrapper.get('form[role="search"][aria-label="Search airfields"]')
    await form.get('input').setValue('  Field  ')
    await form.trigger('submit')
    await flushPromises()
    expect(mocks.listAirfields).toHaveBeenLastCalledWith(0, 20, undefined,
      { search: 'Field', sort: 'name', order: 'asc' })
    expect(wrapper.get('.table-shell').text()).toContain('Other Field')
    expect(wrapper.get('.table-toolbar-title').text()).toBe('1 RECORDS')
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { page: undefined, search: 'Field', sort: 'name', order: 'asc' },
    })

    await wrapper.get('form[role="search"][aria-label="Search airfields"]').get('input').setValue('  ')
    await wrapper.get('form[role="search"][aria-label="Search airfields"]').trigger('submit')
    await flushPromises()
    expect(mocks.listAirfields).toHaveBeenLastCalledWith(0, 20, undefined,
      { sort: 'name', order: 'asc' })
    const clearedQuery = mocks.replace.mock.calls.at(-1)![0].query as Record<string, unknown>
    expect(clearedQuery.search).toBeUndefined()
  })

  it('applies a trimmed flight search on page zero keeping every active filter and sort', async () => {
    route.meta.resource = 'flights'
    route.query = {
      pilotId: '7', modelId: '9', airfieldId: '5', batteryId: '3', fromDate: '2026-02-01',
      toDate: '2026-02-28', page: '1', sort: 'pilotName', order: 'desc', search: 'Dawn',
    }
    route.fullPath = '/flights?pilotId=7&modelId=9&airfieldId=5&batteryId=3&fromDate=2026-02-01'
      + '&toDate=2026-02-28&page=1&sort=pilotName&order=desc&search=Dawn'
    mocks.role = 'ADMIN'
    mocks.listFlights.mockReset()
      .mockResolvedValueOnce(registerPage([{ ...flightRow }], 41, 3))
      .mockResolvedValueOnce(registerPage([{ ...flightRow, id: 9, event: 'Evening Flight' }], 1, 1))
      .mockResolvedValueOnce(registerPage([{ ...flightRow, id: 8, event: 'synthetic flight' }], 41, 3))
    const wrapper = trackedMount()
    await flushPromises()
    expect(mocks.listFlights).toHaveBeenLastCalledWith(expect.objectContaining({
      pilotId: 7, modelId: 9, airfieldId: 5, batteryId: 3, fromDate: '2026-02-01',
      toDate: '2026-02-28', page: 1, sort: 'pilotName', order: 'desc', search: 'Dawn',
    }))
    expect((wrapper.get('[aria-label="Search flights"]').element as HTMLInputElement).value).toBe('Dawn')
    mocks.replace.mockClear()
    await wrapper.get('[aria-label="Search flights"]').setValue('  Flight  ')
    await wrapper.get('form[aria-label="Filter flights"]').trigger('submit')
    await flushPromises()
    expect(mocks.listFlights).toHaveBeenLastCalledWith(expect.objectContaining({
      pilotId: 7, modelId: 9, airfieldId: 5, batteryId: 3, fromDate: '2026-02-01',
      toDate: '2026-02-28', page: 0, sort: 'pilotName', order: 'desc', search: 'Flight',
    }))
    expect(wrapper.get('.table-shell').text()).toContain('Evening Flight')
    expect(wrapper.get('.table-toolbar-title').text()).toBe('1 RECORDS')
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: {
        pilotId: '7', modelId: '9', airfieldId: '5', batteryId: '3', fromDate: '2026-02-01',
        toDate: '2026-02-28', search: 'Flight', page: undefined, sort: 'pilotName', order: 'desc',
      },
    })

    await wrapper.get('[aria-label="Search flights"]').setValue('   ')
    await wrapper.get('form[aria-label="Filter flights"]').trigger('submit')
    await flushPromises()
    const cleared = mocks.listFlights.mock.calls.at(-1)![0] as Record<string, unknown>
    expect(cleared.search).toBeUndefined()
    expect(cleared.pilotId).toBe(7)
    expect(cleared.page).toBe(0)
    const clearedQuery = mocks.replace.mock.calls.at(-1)![0].query as Record<string, unknown>
    expect(clearedQuery.search).toBeUndefined()
  })

  it('keeps the active search across paging, sorting, and detail links for all three registers', async () => {
    route.meta.resource = 'pilots'
    route.fullPath = '/pilots?search=Alpha&page=1'
    route.query = { search: 'Alpha', page: '1' }
    mocks.role = 'ADMIN'
    mocks.listPilots.mockResolvedValue(registerPage([{ ...pilotRow }], 41, 3))
    const pilots = trackedMountWithRouteLinks()
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenLastCalledWith(1, 20, { search: 'Alpha' })
    expect(JSON.parse(pilots.get('.data-table tbody tr a.table-link').attributes('data-to') ?? '{}').query)
      .toEqual({ search: 'Alpha', page: '1' })
    await pilots.get('button[aria-label="Next page"]').trigger('click')
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenLastCalledWith(2, 20, { search: 'Alpha' })
    expect(mocks.replace).toHaveBeenLastCalledWith({ query: { page: 2, search: 'Alpha' } })
    await pilots.get('#register-sort-by').setValue('flightCount')
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenLastCalledWith(0, 20,
      { search: 'Alpha', sort: 'flightCount', order: 'desc' })
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { page: undefined, search: 'Alpha', sort: 'flightCount', order: 'desc' },
    })
    pilots.unmount()
    mounted.splice(mounted.indexOf(pilots), 1)

    route.meta.resource = 'airfields'
    route.fullPath = '/airfields?search=Field&page=1'
    route.query = { search: 'Field', page: '1' }
    mocks.listAirfields.mockResolvedValue(registerPage([{ ...airfieldRow }], 41, 3))
    const airfields = trackedMountWithRouteLinks()
    await flushPromises()
    expect(mocks.listAirfields).toHaveBeenLastCalledWith(1, 20, undefined, { search: 'Field' })
    expect(JSON.parse(airfields.get('.data-table tbody tr a.table-link').attributes('data-to') ?? '{}').query)
      .toEqual({ search: 'Field', page: '1' })
    await airfields.get('button[aria-label="Next page"]').trigger('click')
    await flushPromises()
    expect(mocks.listAirfields).toHaveBeenLastCalledWith(2, 20, undefined, { search: 'Field' })
    expect(mocks.replace).toHaveBeenLastCalledWith({ query: { page: 2, search: 'Field' } })
    airfields.unmount()
    mounted.splice(mounted.indexOf(airfields), 1)

    route.meta.resource = 'flights'
    route.fullPath = '/flights?search=Flight&page=1'
    route.query = { search: 'Flight', page: '1' }
    mocks.listFlights.mockResolvedValue(registerPage([{ ...flightRow }], 41, 3))
    const flights = trackedMountWithRouteLinks()
    await flushPromises()
    expect(mocks.listFlights).toHaveBeenLastCalledWith(expect.objectContaining({
      search: 'Flight', page: 1,
    }))
    expect(JSON.parse(flights.get('.data-table tbody tr a.table-link').attributes('data-to') ?? '{}').query)
      .toEqual({ search: 'Flight', page: '1' })
    await flights.get('button[aria-label="Next page"]').trigger('click')
    await flushPromises()
    expect(mocks.listFlights).toHaveBeenLastCalledWith(expect.objectContaining({
      search: 'Flight', page: 2,
    }))
    expect(mocks.replace).toHaveBeenLastCalledWith({ query: { search: 'Flight', page: 2 } })
    flights.unmount()
    mounted.splice(mounted.indexOf(flights), 1)
  })

  it('shows distinct no-match titles only for active searches and keeps unfiltered empty titles', async () => {
    type ListMock = {
      mockReset: () => ListMock
      mockResolvedValue: (value: unknown) => ListMock
      mockResolvedValueOnce: (value: unknown) => ListMock
    }
    const cases = [
      { kind: 'pilots' as const, list: mocks.listPilots as unknown as ListMock, row: pilotRow,
        rowText: pilotRow.name, title: 'No pilots match this search', emptyTitle: 'No pilots yet' },
      { kind: 'airfields' as const, list: mocks.listAirfields as unknown as ListMock, row: airfieldRow,
        rowText: airfieldRow.name, title: 'No airfields match this search', emptyTitle: 'No airfields yet' },
      { kind: 'flights' as const, list: mocks.listFlights as unknown as ListMock, row: flightRow,
        rowText: flightRow.event, title: 'No flights match this search', emptyTitle: 'No flights yet' },
    ]
    for (const { kind, list, row, rowText, title, emptyTitle } of cases) {
      route.meta.resource = kind
      route.fullPath = `/${kind}`
      route.query = {}
      mocks.role = 'ADMIN'
      if (kind === 'flights') {
        mocks.listPilots.mockResolvedValue(registerPage([{ ...pilotRow }], 1, 1))
        mocks.listModels.mockResolvedValue(registerPage([], 0, 0))
        mocks.listAirfields.mockResolvedValue(registerPage([], 0, 0))
        mocks.listBatteries.mockResolvedValue(registerPage([], 0, 0))
      }
      list.mockReset()
        .mockResolvedValueOnce(registerPage([{ ...row }], 1, 1))
        .mockResolvedValueOnce(registerPage([], 0, 0))
      const wrapper = trackedMount()
      await flushPromises()
      expect(wrapper.text()).toContain(rowText)
      const form = wrapper.get(kind === 'flights'
        ? 'form[role="search"][aria-label="Filter flights"]'
        : `form[role="search"][aria-label="Search ${kind}"]`)
      const input = kind === 'flights' ? form.get('[aria-label="Search flights"]') : form.get('input')
      await input.setValue('No match at all')
      await form.trigger('submit')
      await flushPromises()
      expect(wrapper.find('.data-table tbody tr').exists(), `${kind} no-match rows`).toBe(false)
      expect(wrapper.text()).not.toContain(rowText)
      expect(wrapper.get('.async-state h3').text()).toBe(title)
      wrapper.unmount()
      mounted.splice(mounted.indexOf(wrapper), 1)

      list.mockReset().mockResolvedValue(registerPage([], 0, 0))
      const empty = trackedMount()
      await flushPromises()
      expect(empty.get('.async-state h3').text()).toBe(emptyTitle)
      empty.unmount()
      mounted.splice(mounted.indexOf(empty), 1)
    }
  })

  it('keeps the entered search value on failure and retries the same search', async () => {
    const cases = [
      { kind: 'pilots' as const, list: mocks.listPilots, row: pilotRow },
      { kind: 'flights' as const, list: mocks.listFlights, row: flightRow },
    ]
    for (const { kind, list, row } of cases) {
      route.meta.resource = kind
      route.fullPath = `/${kind}?search=Alpha`
      route.query = { search: 'Alpha' }
      mocks.role = 'ADMIN'
      if (kind === 'flights') {
        mocks.listPilots.mockResolvedValue(registerPage([{ ...pilotRow }], 1, 1))
        mocks.listModels.mockResolvedValue(registerPage([], 0, 0))
        mocks.listAirfields.mockResolvedValue(registerPage([], 0, 0))
        mocks.listBatteries.mockResolvedValue(registerPage([], 0, 0))
      }
      list.mockReset()
        .mockRejectedValueOnce(new Error('offline'))
        .mockResolvedValueOnce(registerPage([{ ...row }], 1, 1))
      const wrapper = trackedMount()
      await flushPromises()
      expect(wrapper.get('[role="alert"]').text()).toContain('Unable to load records.')
      const input = wrapper.get(kind === 'flights' ? '[aria-label="Search flights"]' : '#pilot-search-input')
      expect((input.element as HTMLInputElement).value).toBe('Alpha')
      await wrapper.get('.async-state button').trigger('click')
      await flushPromises()
      if (kind === 'flights') {
        expect(mocks.listFlights).toHaveBeenLastCalledWith(expect.objectContaining({ search: 'Alpha', page: 0 }))
        expect(wrapper.get('.table-shell').text()).toContain('synthetic flight')
      } else {
        expect(mocks.listPilots).toHaveBeenLastCalledWith(0, 20, { search: 'Alpha' })
        expect(wrapper.get('.table-shell').text()).toContain('Alpha Pilot')
      }
      wrapper.unmount()
      mounted.splice(mounted.indexOf(wrapper), 1)
    }
  })

  it('never renders a stale response after a newer search or an unmount', async () => {
    route.meta.resource = 'flights'
    route.fullPath = '/flights'
    route.query = {}
    mocks.role = 'ADMIN'
    mocks.listPilots.mockResolvedValue(registerPage([{ ...pilotRow }], 1, 1))
    mocks.listModels.mockResolvedValue(registerPage([], 0, 0))
    mocks.listAirfields.mockResolvedValue(registerPage([], 0, 0))
    mocks.listBatteries.mockResolvedValue(registerPage([], 0, 0))
    const stale = deferred<ReturnType<typeof registerPage>>()
    const fresh = registerPage([{ ...flightRow, id: 9, event: 'Fresh Flight' }], 1, 1)
    mocks.listFlights.mockReset()
      .mockReturnValueOnce(stale.promise)
      .mockResolvedValueOnce(fresh)
    const wrapper = trackedMount()
    await flushPromises()
    const form = wrapper.get('form[role="search"][aria-label="Filter flights"]')
    await form.get('[aria-label="Search flights"]').setValue('Fresh')
    await form.trigger('submit')
    await flushPromises()
    expect(wrapper.get('.table-shell').text()).toContain('Fresh Flight')
    stale.resolve(registerPage([{ ...flightRow, id: 1, event: 'Stale Flight' }], 1, 1))
    await flushPromises()
    expect(wrapper.get('.table-shell').text()).toContain('Fresh Flight')
    expect(wrapper.get('.table-shell').text()).not.toContain('Stale Flight')
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)

    route.meta.resource = 'airfields'
    route.fullPath = '/airfields'
    route.query = {}
    const pending = deferred<ReturnType<typeof registerPage>>()
    mocks.listAirfields.mockReset().mockReturnValueOnce(pending.promise)
    const unmounted = trackedMount()
    await flushPromises()
    unmounted.unmount()
    mounted.splice(mounted.indexOf(unmounted), 1)
    pending.resolve(registerPage([{ ...airfieldRow, name: 'Late Field' }], 1, 1))
    await flushPromises()
    expect(unmounted.html()).not.toContain('Late Field')
  })

  it('submits pilot, airfield, and flight search forms through native form submission', async () => {
    const cases = [
      { kind: 'pilots' as const, list: mocks.listPilots, form: 'form[aria-label="Search pilots"]',
        input: '#pilot-search-input', expected: [0, 20, { search: 'Native' }] as unknown[] },
      { kind: 'airfields' as const, list: mocks.listAirfields, form: 'form[aria-label="Search airfields"]',
        input: '#airfield-search-input', expected: [0, 20, undefined, { search: 'Native' }] as unknown[] },
      { kind: 'flights' as const, list: mocks.listFlights, form: 'form[aria-label="Filter flights"]',
        input: '[aria-label="Search flights"]', expected: null },
    ]
    for (const { kind, list, form, input, expected } of cases) {
      route.meta.resource = kind
      route.fullPath = `/${kind}`
      route.query = {}
      mocks.role = 'ADMIN'
      if (kind === 'flights') {
        mocks.listPilots.mockResolvedValue(registerPage([{ ...pilotRow }], 1, 1))
        mocks.listModels.mockResolvedValue(registerPage([], 0, 0))
        mocks.listAirfields.mockResolvedValue(registerPage([], 0, 0))
        mocks.listBatteries.mockResolvedValue(registerPage([], 0, 0))
      }
      list.mockReset().mockResolvedValue(registerPage([], 0, 0))
      const wrapper = trackedMount()
      await flushPromises()
      const searchForm = wrapper.get(form)
      expect(searchForm.element.tagName).toBe('FORM')
      const submit = searchForm.get('button[type="submit"]')
      expect(submit.text()).toContain('Apply')
      await searchForm.get(input).setValue('  Native  ')
      await searchForm.trigger('submit')
      await flushPromises()
      if (kind === 'flights') {
        expect(mocks.listFlights).toHaveBeenLastCalledWith(expect.objectContaining({
          search: 'Native', page: 0,
        }))
      } else {
        expect(list).toHaveBeenLastCalledWith(...expected)
      }
      wrapper.unmount()
      mounted.splice(mounted.indexOf(wrapper), 1)
    }
  })
})

describe('flights register without transfer controls', () => {
  it.each(['ADMIN', 'PILOT', 'VIEWER'])('%s sees no flight transfer controls or transfer API calls', async (role) => {
    mocks.role = role
    mocks.listFlights.mockResolvedValue({
      ...emptyPage,
      content: [{
        id: 8, pilotId: 7, modelId: 11, airfieldId: 12,
        takeoffAt: '2026-02-03T10:00:00Z', durationSeconds: 300, takeoffLandingCount: 1,
        event: 'synthetic flight',
      }],
      totalElements: 1,
      totalPages: 1,
    })
    const wrapper = trackedMount()
    await flushPromises()

    expect(wrapper.text()).toContain('synthetic flight')
    expect(wrapper.find('.filter-row').exists()).toBe(true)
    expect(wrapper.findAll('.filter-row select.filter-select')).toHaveLength(4)
    expect(wrapper.findAll('.filter-row input.filter-input[type="date"]')).toHaveLength(2)
    expect(wrapper.findAll('.filter-row input.filter-input')).toHaveLength(3)
    expect(wrapper.get('[aria-label="Search flights"]').attributes('placeholder'))
      .toBe('Event, weather, pilot, model, airfield, or battery')
    expect(wrapper.get('form[aria-label="Filter flights"] button[type="submit"]').text()).toContain('Apply')
    const labels = wrapper.findAll('button').map((button) => button.text())
    expect(labels.some((label) => label.includes('Export flights'))).toBe(false)
    expect(labels.some((label) => label.includes('Import flights'))).toBe(false)
    expect(wrapper.find('.flight-export-controls').exists()).toBe(false)
    expect(wrapper.find('.flight-import').exists()).toBe(false)
    expect(wrapper.find('#flight-export-format').exists()).toBe(false)
    expect(wrapper.find('#flight-import-format').exists()).toBe(false)
    expect(wrapper.find('#flight-import-file').exists()).toBe(false)
    expect(wrapper.find('.export-bom').exists()).toBe(false)
    expect(wrapper.find('.pilot-scope').exists()).toBe(false)
    expect(mocks.exportFlights).not.toHaveBeenCalled()
    expect(mocks.listFlightReferences).not.toHaveBeenCalled()
    expect(mocks.previewFlightImport).not.toHaveBeenCalled()
    expect(mocks.importFlightHistory).not.toHaveBeenCalled()
  })

  it('keeps flight filters and pagination working', async () => {
    mocks.role = 'VIEWER'
    mocks.listFlights.mockResolvedValue({
      ...emptyPage,
      content: [{
        id: 8, pilotId: 7, modelId: 11, airfieldId: 12,
        takeoffAt: '2026-02-03T10:00:00Z', durationSeconds: 300, takeoffLandingCount: 1,
        event: 'synthetic flight',
      }],
      totalElements: 41,
      totalPages: 3,
      number: 0,
      first: true,
      last: false,
    })
    const wrapper = trackedMount()
    await flushPromises()
    expect(wrapper.get('.pager').text()).toContain('PAGE 1 OF 3')
    expect(wrapper.get('.pager').text()).toContain('41 RECORDS')

    await wrapper.get('[aria-label="Filter by pilot"]').setValue('7')
    await wrapper.get('input[aria-label="Takeoff on or after"]').setValue('2026-02-03')
    await wrapper.get('form[aria-label="Filter flights"]').trigger('submit')
    await flushPromises()
    expect(mocks.replace).toHaveBeenCalledWith({
      query: { pilotId: '7', fromDate: '2026-02-03', page: undefined },
    })
    expect(mocks.listFlights).toHaveBeenLastCalledWith(expect.objectContaining({
      pilotId: 7,
      fromDate: '2026-02-03',
      page: 0,
    }))

    await wrapper.get('button[aria-label="Next page"]').trigger('click')
    await flushPromises()
    expect(mocks.listFlights).toHaveBeenLastCalledWith(expect.objectContaining({
      pilotId: 7,
      fromDate: '2026-02-03',
      page: 1,
    }))
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { pilotId: '7', fromDate: '2026-02-03', page: 1 },
    })
  })

  it('formats flight duration cells with the shared hour-aware formatter', async () => {
    mocks.role = 'ADMIN'
    mocks.listFlights.mockResolvedValue({
      ...emptyPage,
      content: [
        {
          id: 8, pilotId: 7, modelId: 11, airfieldId: 12,
          takeoffAt: '2026-02-03T10:00:00Z', durationSeconds: 259620, takeoffLandingCount: 1,
          event: 'long synthetic flight',
        },
        {
          id: 9, pilotId: 7, modelId: 11, airfieldId: 12,
          takeoffAt: '2026-02-04T10:00:00Z', durationSeconds: 3725, takeoffLandingCount: 1,
          event: 'hour synthetic flight',
        },
        {
          id: 10, pilotId: 7, modelId: 11, airfieldId: 12,
          takeoffAt: '2026-02-05T10:00:00Z', durationSeconds: 0, takeoffLandingCount: 1,
          event: 'empty synthetic flight',
        },
        {
          id: 11, pilotId: 7, modelId: 11, airfieldId: 12,
          takeoffAt: '2026-02-06T10:00:00Z', takeoffLandingCount: 1,
          event: 'missing synthetic flight',
        },
      ],
      totalElements: 4,
      totalPages: 1,
    })
    const wrapper = trackedMount()
    await flushPromises()
    const headers = wrapper.findAll('.data-table thead th').map((header) => header.text())
    const rows = wrapper.findAll('.data-table tbody tr')
    expect(rows.map((row) => row.findAll('td')[headers.indexOf('DURATION')].text()))
      .toEqual(['72h 07m', '1h 02m', '—', '—'])
  })
})

describe('pilots register images', () => {
  it('renders each pilot image in the PILOT cell with accessible alternative and fallback', async () => {
    route.meta.resource = 'pilots'
    route.fullPath = '/pilots'
    mocks.role = 'VIEWER'
    mocks.listPilots.mockReset().mockResolvedValue({
      ...emptyPage,
      content: [{ id: 7, name: 'Synthetic pilot', description: null, registration: null, managerIds: [],
        imageUrl: '/api/pilots/7/image' }],
      totalElements: 1,
      totalPages: 1,
    })
    const wrapper = trackedMount()
    await flushPromises()
    expect(mocks.pilotImage).toHaveBeenCalledWith('/api/pilots/7/image')
    const image = wrapper.get('a.table-link .cell-with-image img')
    expect(image.attributes('alt')).toBe('Synthetic pilot image')
    expect(image.attributes('src')).toBe('blob:pilot-image')
    const frame = wrapper.get('.cell-with-image .model-image')
    expect(frame.classes()).toContain('model-image-sm')
    expect(wrapper.get('.cell-with-image').text()).toContain('Synthetic pilot')

    mocks.pilotImage.mockRejectedValueOnce(new Error('offline'))
    const fallbackWrapper = trackedMount()
    await flushPromises()
    expect(fallbackWrapper.find('[role="img"][aria-label="Synthetic pilot image"]').exists()).toBe(true)
  })
})


const ALL_BATTERY_TITLES = [
  'Pre-charge voltage by charge level',
  'Overall pre-charge voltage trend',
  'Normalized resistance over time',
  'Normalized resistance distribution',
  'Cell voltage difference over time',
  'Cell voltage difference distribution',
  'Resistance imbalance over time',
  'Health score over time',
]

const batteryHealthBattery = (id: number, name: string, status: 'ACTIVE' | 'RETIRED' = 'ACTIVE') => ({
  id,
  name,
  cellCount: 3,
  capacity: 2200,
  cycles: 1,
  status,
  pilots: [{ id: 7, name: 'Synthetic pilot' }],
  charges: [{
    id: 700 + id,
    batteryId: id,
    chargedAt: '2026-01-02T10:00:00Z',
    capacityCharged: 1100,
    cellVoltages: [3.7, 3.8, 3.7],
    cellResistances: [10, 12, 14],
    healthScore: 86,
  }],
})

function deferred<T>() {
  let resolve!: (value: T) => void
  const promise = new Promise<T>((done) => { resolve = done })
  return { promise, resolve }
}

function batteryRegisterRow(overrides: Record<string, unknown> = {}) {
  return {
    id: 12, pilots: [{ id: 7, name: 'Synthetic pilot' }], name: 'Register pack', cellCount: 3,
    capacity: 2200, cRating: 45, chargeCRating: 2, maxDischargeCRating: null, manufacturer: 'Maker',
    batteryType: 'LiPo', purchaseDate: '2026-01-15', weightGrams: 180, cycles: 7, status: 'ACTIVE',
    health: { score: 86, status: 'GOOD', trend: 'STABLE' },
    ...overrides,
  }
}

function batteryPage() {
  return {
    ...emptyPage,
    content: [{
      id: 12, pilots: [{ id: 7, name: 'Synthetic pilot' }], name: 'Register pack', cellCount: 3,
      capacity: 2200, cRating: 45, chargeCRating: 2, maxDischargeCRating: null, manufacturer: null,
      batteryType: null, purchaseDate: null, weightGrams: null, cycles: 0, status: 'ACTIVE',
      health: { score: 86, status: 'GOOD', trend: 'STABLE' },
    }],
    totalElements: 41,
    totalPages: 3,
    number: 0,
    first: true,
    last: false,
  }
}

describe('battery workspace list and health views', () => {
  it('keeps the existing List register, pagination, and Add battery behavior as the default', async () => {
    route.meta.resource = 'batteries'
    route.fullPath = '/batteries'
    mocks.role = 'ADMIN'
    mocks.listBatteries.mockResolvedValue(batteryPage())
    const wrapper = trackedMount()
    await flushPromises()

    const controls = wrapper.get('.battery-view-controls')
    expect(controls.attributes('role')).toBe('group')
    expect(controls.attributes('aria-label')).toBe('Battery views')
    const buttons = controls.findAll('button')
    expect(buttons.map((button) => button.text())).toEqual(['List', 'Health'])
    expect(buttons[0].attributes('aria-pressed')).toBe('true')
    expect(buttons[1].attributes('aria-pressed')).toBe('false')
    expect(wrapper.find('section.airfield-view-controls').exists()).toBe(false)
    expect(wrapper.get('.table-shell').text()).toContain('Register pack')
    expect(wrapper.get('.page-heading').text()).toContain('Add battery')
    expect(wrapper.get('.pager').text()).toContain('PAGE 1 OF 3')
    expect(wrapper.get('.pager').text()).toContain('41 RECORDS')
    expect(wrapper.get('.resource-editor-stub').attributes('data-open')).toBe('false')
    expect(mocks.health).not.toHaveBeenCalled()

    await wrapper.get('.page-heading button.button-primary').trigger('click')
    expect(wrapper.get('.resource-editor-stub').attributes('data-open')).toBe('true')
    await wrapper.get('button[aria-label="Next page"]').trigger('click')
    await flushPromises()
    expect(mocks.listBatteries).toHaveBeenLastCalledWith(1, 20, undefined)
    expect(mocks.replace).toHaveBeenLastCalledWith({ query: { page: 1 } })
    expect(mocks.health).not.toHaveBeenCalled()
  })

  it('switches to Health with one request and restores the unchanged List register', async () => {
    route.meta.resource = 'batteries'
    route.fullPath = '/batteries'
    mocks.role = 'ADMIN'
    mocks.listBatteries.mockResolvedValue(batteryPage())
    const pending = deferred<{ batteries: ReturnType<typeof batteryHealthBattery>[] }>()
    mocks.health.mockReturnValueOnce(pending.promise)
    const wrapper = trackedMount()
    await flushPromises()
    const listCalls = mocks.listBatteries.mock.calls.length

    const viewButton = (label: string) => wrapper.findAll('.battery-view-controls button')
      .find((button) => button.text() === label)!
    await viewButton('Health').trigger('click')
    expect(mocks.health).toHaveBeenCalledTimes(1)
    expect(wrapper.find('.battery-health').exists()).toBe(true)
    expect(wrapper.find('.table-shell').exists()).toBe(false)
    expect(wrapper.find('.pager').exists()).toBe(false)
    expect(wrapper.find('.page-heading button.button-primary').exists()).toBe(false)
    expect(wrapper.get('.battery-health').text()).toContain('Loading battery health charts')

    pending.resolve({ batteries: [batteryHealthBattery(12, 'Health response pack')] })
    await flushPromises()
    expect(wrapper.get('.battery-health').text()).toContain('Health response pack')
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(8)
    const tablist = wrapper.get('.battery-health [role="tablist"]')
    expect(tablist.attributes('aria-label')).toBe('All selected batteries charts')
    const healthTabs = tablist.findAll('[role="tab"]')
    expect(healthTabs.map((tab) => tab.text())).toEqual(ALL_BATTERY_TITLES)
    expect(healthTabs[0].attributes('aria-selected')).toBe('true')
    expect(healthTabs.slice(1).every((tab) =>
      tab.attributes('aria-selected') === 'false' && tab.attributes('tabindex') === '-1')).toBe(true)
    const healthPanels = wrapper.findAll('.battery-health [role="tabpanel"]')
    expect(healthPanels).toHaveLength(8)
    healthTabs.forEach((tab, index) => {
      const panel = wrapper.get(`#${tab.attributes('aria-controls')}`)
      expect(panel.attributes('role')).toBe('tabpanel')
      expect(panel.attributes('aria-labelledby')).toBe(tab.attributes('id'))
      expect((panel.element as HTMLElement).hidden).toBe(index !== 0)
      expect((panel.element as HTMLElement).style.display).toBe(index === 0 ? '' : 'none')
      expect(panel.attributes('tabindex')).toBe(index === 0 ? '0' : '-1')
    })
    expect(healthPanels.filter((panel) => !(panel.element as HTMLElement).hidden)).toHaveLength(1)
    expect(wrapper.find('.battery-health [role="tabpanel"]:not([hidden]) figure.battery-chart')
      .attributes('data-chart-title')).toBe(ALL_BATTERY_TITLES[0])
    expect(wrapper.find('#battery-health-battery').exists()).toBe(false)
    expect(wrapper.find('.selected-battery-label').exists()).toBe(false)
    expect(wrapper.find('.battery-health').text()).not.toContain('Selected battery')

    await viewButton('List').trigger('click')
    expect(wrapper.find('.battery-health').exists()).toBe(false)
    expect(wrapper.get('.table-shell').text()).toContain('Register pack')
    expect(wrapper.get('.pager').text()).toContain('PAGE 1 OF 3')
    expect(wrapper.get('.page-heading button.button-primary').text()).toContain('Add battery')
    expect(mocks.listBatteries).toHaveBeenCalledTimes(listCalls)
    expect(mocks.health).toHaveBeenCalledTimes(1)
  })

  it('starts a fresh request when re-entering Health and ignores a response after leaving', async () => {
    route.meta.resource = 'batteries'
    route.fullPath = '/batteries'
    mocks.role = 'ADMIN'
    mocks.listBatteries.mockResolvedValue(batteryPage())
    const obsolete = deferred<{ batteries: ReturnType<typeof batteryHealthBattery>[] }>()
    mocks.health.mockReturnValueOnce(obsolete.promise)
    const wrapper = trackedMount()
    await flushPromises()

    const viewButton = (label: string) => wrapper.findAll('.battery-view-controls button')
      .find((button) => button.text() === label)!
    await viewButton('Health').trigger('click')
    expect(mocks.health).toHaveBeenCalledTimes(1)
    await viewButton('List').trigger('click')
    expect(wrapper.find('.battery-health').exists()).toBe(false)
    expect(wrapper.get('.table-shell').text()).toContain('Register pack')
    obsolete.resolve({ batteries: [batteryHealthBattery(12, 'Late health battery')] })
    await flushPromises()
    expect(wrapper.text()).not.toContain('Late health battery')
    expect(wrapper.find('.battery-health').exists()).toBe(false)
    expect(wrapper.get('.table-shell').text()).toContain('Register pack')

    mocks.health.mockResolvedValueOnce({ batteries: [batteryHealthBattery(13, 'Fresh health battery')] })
    await viewButton('Health').trigger('click')
    expect(mocks.health).toHaveBeenCalledTimes(2)
    await flushPromises()
    expect(wrapper.get('.battery-health').text()).toContain('Fresh health battery')
    expect(wrapper.find('.table-shell').exists()).toBe(false)
  })

  it.each(['ADMIN', 'PILOT', 'VIEWER'])(
    '%s opens Health without mutation controls while List keeps permitted controls',
    async (role) => {
      route.meta.resource = 'batteries'
      route.fullPath = '/batteries'
      mocks.role = role
      mocks.listBatteries.mockResolvedValue(batteryPage())
      const nullScoreBattery = batteryHealthBattery(13, 'Null role pack')
      mocks.health.mockResolvedValue({
        batteries: [
          batteryHealthBattery(12, 'Known role pack'),
          {
            ...nullScoreBattery,
            charges: nullScoreBattery.charges.map((charge) => ({ ...charge, healthScore: null })),
          },
        ],
      })
      const wrapper = trackedMount()
      await flushPromises()
      const addButton = wrapper.find('.page-heading button.button-primary')
      expect(addButton.exists()).toBe(role !== 'VIEWER')
      expect(wrapper.get('.table-shell').text()).toContain('Register pack')
      expect(wrapper.find('.pager').exists()).toBe(true)

      const viewButton = (label: string) => wrapper.findAll('.battery-view-controls button')
        .find((button) => button.text() === label)!
      await viewButton('Health').trigger('click')
      await flushPromises()
      const health = wrapper.get('.battery-health')
      expect(health.text()).toContain('Known role pack')
      expect(wrapper.findAll('figure.battery-chart')).toHaveLength(8)
      const scoreFigures = wrapper.findAll('figure.battery-chart')
        .filter((figure) => figure.attributes('data-chart-title') === 'Health score over time')
      expect(scoreFigures).toHaveLength(1)
      expect(scoreFigures[0].findAll('tbody tr').map((row) =>
        row.findAll('th, td').map((cell) => cell.text()))).toEqual([
        ['Known role pack', '2026-01-02', '86'],
      ])
      expect(scoreFigures[0].text()).not.toContain('Null role pack')
      expect(wrapper.find('#battery-health-battery').exists()).toBe(false)
      expect(wrapper.find('.selected-battery-label').exists()).toBe(false)
      expect(wrapper.find('.battery-selector-field').exists()).toBe(false)
      expect(health.text()).not.toContain('Selected battery')
      expect(health.text()).not.toContain('Per-cell resistance over time')
      expect(health.text()).not.toContain('Per-cell voltage deviation over time')
      expect(wrapper.find('.table-shell').exists()).toBe(false)
      expect(wrapper.find('.page-heading button.button-primary').exists()).toBe(false)
      expect(wrapper.find('.pager').exists()).toBe(false)
      const mutationLabels = health.findAll('button').map((button) => button.text())
      for (const forbidden of [
        'Add battery', 'Record charge', 'Retire', 'Edit pilot associations', 'Edit details', 'Save battery',
      ]) {
        expect(mutationLabels).not.toContain(forbidden)
      }
      for (const forbidden of ['Add battery', 'Record charge', 'Edit pilot associations', 'Edit details', 'Save battery']) {
        expect(health.text()).not.toContain(forbidden)
      }
      const roleTabs = health.findAll('[role="tab"]')
      expect(roleTabs.map((tab) => tab.text())).toEqual(ALL_BATTERY_TITLES)
      expect(roleTabs[0].attributes('aria-selected')).toBe('true')
      expect(roleTabs[0].attributes('tabindex')).toBe('0')
      const selectedTabText = roleTabs[3].text()
      await roleTabs[3].trigger('click')
      await flushPromises()
      expect(wrapper.findAll('.battery-health [role="tab"]')
        .find((tab) => tab.attributes('aria-selected') === 'true')!.text()).toBe(selectedTabText)
      expect(wrapper.findAll('.battery-health [role="tabpanel"]')
        .filter((panel) => !(panel.element as HTMLElement).hidden)).toHaveLength(1)
      expect(wrapper.find('.battery-health [role="tabpanel"]:not([hidden]) figure.battery-chart')
        .attributes('data-chart-title')).toBe(selectedTabText)
      const healthCalls = mocks.health.mock.calls.length
      await wrapper.get('#battery-health-name').setValue('Missing role pack')
      expect(wrapper.text()).toContain('Showing 0 of 2 batteries')
      expect(wrapper.findAll('figure.battery-chart')).toHaveLength(0)
      expect(wrapper.findAll('.battery-health [role="tablist"]')).toHaveLength(0)
      await wrapper.get('#battery-health-name').setValue('Known role pack')
      expect(wrapper.text()).toContain('Showing 1 of 2 batteries')
      expect(wrapper.findAll('figure.battery-chart')).toHaveLength(8)
      expect(wrapper.findAll('.battery-health [role="tab"]')
        .find((tab) => tab.attributes('aria-selected') === 'true')!.text()).toBe(selectedTabText)
      await wrapper.findAll('button').find((button) => button.text() === 'Reset filters')!.trigger('click')
      expect(wrapper.text()).toContain('Showing 2 of 2 batteries')
      expect(wrapper.findAll('.battery-health [role="tab"]')
        .find((tab) => tab.attributes('aria-selected') === 'true')!.text()).toBe(selectedTabText)
      expect(mocks.health).toHaveBeenCalledTimes(healthCalls)

      await viewButton('List').trigger('click')
      expect(wrapper.find('.battery-health').exists()).toBe(false)
      expect(wrapper.get('.table-shell').text()).toContain('Register pack')
      expect(wrapper.find('.page-heading button.button-primary').exists()).toBe(role !== 'VIEWER')
    },
  )

  it('does not show a battery view toggle on other resource pages and keeps their existing behavior', async () => {
    for (const resource of ['pilots', 'models', 'airfields', 'flights']) {
      route.meta.resource = resource
      route.fullPath = `/${resource}`
      mocks.role = 'VIEWER'
      const wrapper = trackedMount()
      await flushPromises()
      expect(wrapper.find('.battery-view-controls').exists()).toBe(false)
      expect(wrapper.findAll('.data-table thead th').map((header) => header.text())).not.toContain('HEALTH')
      expect(mocks.health).not.toHaveBeenCalled()
      if (resource === 'pilots') {
        expect(wrapper.get('.table-shell').text()).toContain('Synthetic pilot')
      }
      if (resource === 'flights') {
        expect(wrapper.find('.filter-row').exists()).toBe(true)
      }
      wrapper.unmount()
      mounted.splice(mounted.indexOf(wrapper), 1)
    }
  })
})

function modelRegisterRow(overrides: Record<string, unknown> = {}) {
  return {
    id: 7, pilots: [{ id: 3, name: 'Sam Pilot' }], name: 'Ridge Glider', buildDate: '2025-01-02',
    status: 'READY', type: 'PLANE', imageUrl: '/api/models/7/image', batteryCompatibility: null,
    wingspanMm: 1500, lengthMm: 1200, weightGrams: 1234.5, manufacturer: null, sourceUrl: null,
    notes: null, ...overrides,
  }
}

function modelRegisterPage(rows: ReturnType<typeof modelRegisterRow>[], totalElements = rows.length,
  totalPages = totalElements > 0 ? 1 : 0): Record<string, unknown> {
  return { ...emptyPage, content: rows, totalElements, totalPages }
}

function trackedMountWithRouteLinks() {
  identity.role = mocks.role
  const wrapper = mount(ResourceListView, {
    global: {
      stubs: {
        RouterLink: {
          props: ['to'],
          template: '<a :data-to="JSON.stringify(to ?? null)"><slot /></a>',
        },
        ResourceEditor: {
          props: ['open', 'kind'],
          template: '<div class="resource-editor-stub" :data-open="String(open)" :data-kind="String(kind)" />',
        },
      },
    },
  })
  mounted.push(wrapper)
  return wrapper
}

const MODEL_FILTER_KEYS = [
  'name', 'type', 'status', 'minSizeMm', 'maxSizeMm', 'minWeightGrams', 'maxWeightGrams',
] as const

function modelFilterForm(wrapper: ReturnType<typeof trackedMount>) {
  return wrapper.get('form[role="search"][aria-label="Search and filter models"]')
}

describe('models register filter', () => {
  it('renders one accessible Search and filter models form only on /models', async () => {
    route.meta.resource = 'models'
    route.fullPath = '/models'
    const wrapper = trackedMount()
    await flushPromises()
    const forms = wrapper.findAll('form[role="search"][aria-label="Search and filter models"]')
    expect(forms).toHaveLength(1)
    const form = forms[0]
    const labels = form.findAll('label')
    expect(labels.map((label) => label.text())).toEqual([
      'Model name', 'Type', 'Status', 'Minimum size (mm)', 'Maximum size (mm)',
      'Minimum weight (g)', 'Maximum weight (g)',
    ])
    const controls = labels.map((label) => form.get(`#${label.attributes('for')}`))
    expect(controls.map((control) => control.element.tagName)).toEqual([
      'INPUT', 'SELECT', 'SELECT', 'INPUT', 'INPUT', 'INPUT', 'INPUT',
    ])
    expect((controls[0].element as HTMLInputElement).type).toBe('text')
    expect(controls[1].findAll('option').map((option) => option.text())).toEqual([
      'All types', 'Plane', 'Helicopter', 'Drone', 'Other',
    ])
    expect(controls[2].findAll('option').map((option) => option.text())).toEqual([
      'All statuses', 'Building', 'Ready', 'Maintenance Needed', 'Crashed', 'Retired',
    ])
    for (const control of controls) {
      expect(form.element.contains(control.element)).toBe(true)
    }
    expect(form.get('button[type="submit"]').text()).toContain('Apply')
    expect(form.findAll('button[type="submit"]')).toHaveLength(1)

    for (const resource of ['pilots', 'airfields', 'flights', 'batteries']) {
      route.meta.resource = resource
      route.fullPath = `/${resource}`
      mocks.role = 'VIEWER'
      const other = trackedMount()
      await flushPromises()
      expect(other.find('form[role="search"][aria-label="Search and filter models"]').exists()).toBe(false)
      if (resource === 'batteries') {
        const healthButton = other.findAll('.battery-view-controls button')
          .find((button) => button.text() === 'Health')!
        await healthButton.trigger('click')
        await flushPromises()
        expect(other.find('form[role="search"][aria-label="Search and filter models"]').exists()).toBe(false)
      }
      other.unmount()
      mounted.splice(mounted.indexOf(other), 1)
    }
  })

  it('applies all model filters from Apply or Enter on page zero and saves the route query', async () => {
    route.meta.resource = 'models'
    route.fullPath = '/models'
    mocks.role = 'ADMIN'
    mocks.listModels.mockResolvedValue(modelRegisterPage([modelRegisterRow()]))
    const wrapper = trackedMount()
    await flushPromises()
    const form = modelFilterForm(wrapper)
    await wrapper.get('#model-filter-name').setValue('  Ridge  ')
    await wrapper.get('#model-filter-type').setValue('DRONE')
    await wrapper.get('#model-filter-status').setValue('MAINTENANCE_NEEDED')
    await wrapper.get('#model-filter-min-size').setValue(' 1000 ')
    await wrapper.get('#model-filter-max-size').setValue('2000')
    await wrapper.get('#model-filter-min-weight').setValue(' 50.5 ')
    await wrapper.get('#model-filter-max-weight').setValue('100')
    mocks.replace.mockClear()
    mocks.listModels.mockClear()
    await form.trigger('submit')
    await flushPromises()
    const expectedFilters = {
      name: 'Ridge', type: 'DRONE', status: 'MAINTENANCE_NEEDED', minSizeMm: '1000',
      maxSizeMm: '2000', minWeightGrams: '50.5', maxWeightGrams: '100',
    }
    expect(mocks.listModels).toHaveBeenLastCalledWith(0, 20, undefined, expectedFilters)
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { page: undefined, ...expectedFilters },
    })
    expect((wrapper.get('#model-filter-name').element as HTMLInputElement).value).toBe('Ridge')
    expect((wrapper.get('#model-filter-min-size').element as HTMLInputElement).value).toBe(' 1000 ')

    mocks.replace.mockClear()
    mocks.listModels.mockClear()
    await wrapper.get('#model-filter-name').setValue('  Other  ')
    await form.get('button[type="submit"]').trigger('click')
    await flushPromises()
    expect(mocks.listModels).toHaveBeenLastCalledWith(0, 20, undefined, {
      ...expectedFilters, name: 'Other',
    })
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { page: undefined, ...expectedFilters, name: 'Other' },
    })
  })

  it('clears active model filters on an empty submission and reloads unfiltered page zero', async () => {
    route.meta.resource = 'models'
    route.fullPath = '/models?name=Ridge&minSizeMm=1000&page=2'
    route.query = { name: 'Ridge', minSizeMm: '1000', page: '2' }
    mocks.listModels.mockResolvedValue(modelRegisterPage([modelRegisterRow()]))
    const wrapper = trackedMount()
    await flushPromises()
    expect(mocks.listModels).toHaveBeenLastCalledWith(2, 20, undefined,
      { name: 'Ridge', minSizeMm: '1000' })
    const controlIds: Record<(typeof MODEL_FILTER_KEYS)[number], string> = {
      name: '#model-filter-name',
      type: '#model-filter-type',
      status: '#model-filter-status',
      minSizeMm: '#model-filter-min-size',
      maxSizeMm: '#model-filter-max-size',
      minWeightGrams: '#model-filter-min-weight',
      maxWeightGrams: '#model-filter-max-weight',
    }
    for (const key of MODEL_FILTER_KEYS) {
      await wrapper.get(controlIds[key]).setValue(key === 'type' || key === 'status' ? '' : '   ')
    }
    mocks.replace.mockClear()
    mocks.listModels.mockClear()
    await modelFilterForm(wrapper).trigger('submit')
    await flushPromises()
    expect(mocks.listModels).toHaveBeenLastCalledWith(0, 20, undefined, {})
    expect(mocks.replace).toHaveBeenLastCalledWith({ query: { page: undefined } })
    expect((wrapper.get('#model-filter-name').element as HTMLInputElement).value).toBe('')
    expect((wrapper.get('#model-filter-min-size').element as HTMLInputElement).value).toBe('')
  })

  it('restores all seven filters and page from the route query and ignores invalid values', async () => {
    route.meta.resource = 'models'
    route.fullPath = '/models?name=Ridge&page=2'
    route.query = {
      name: '  Ridge  ', type: 'DRONE', status: 'MAINTENANCE_NEEDED', minSizeMm: '1000',
      maxSizeMm: '2000', minWeightGrams: '50.5', maxWeightGrams: '100', page: '2',
    }
    mocks.listModels.mockResolvedValue(modelRegisterPage([modelRegisterRow()]))
    const wrapper = trackedMount()
    await flushPromises()
    expect(mocks.listModels).toHaveBeenLastCalledWith(2, 20, undefined, {
      name: 'Ridge', type: 'DRONE', status: 'MAINTENANCE_NEEDED', minSizeMm: '1000',
      maxSizeMm: '2000', minWeightGrams: '50.5', maxWeightGrams: '100',
    })
    expect((wrapper.get('#model-filter-name').element as HTMLInputElement).value).toBe('Ridge')
    expect((wrapper.get('#model-filter-type').element as HTMLSelectElement).value).toBe('DRONE')
    expect((wrapper.get('#model-filter-status').element as HTMLSelectElement).value).toBe('MAINTENANCE_NEEDED')
    expect((wrapper.get('#model-filter-min-size').element as HTMLInputElement).value).toBe('1000')
    expect((wrapper.get('#model-filter-max-weight').element as HTMLInputElement).value).toBe('100')
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)

    route.fullPath = '/models'
    route.query = {
      type: 'HOVERCRAFT', status: 'UNKNOWN', name: ['Alpha', 'Beta'], minSizeMm: '   ', page: '1',
    } as unknown as Record<string, string>
    mocks.listModels.mockClear()
    const invalid = trackedMount()
    await flushPromises()
    expect(mocks.listModels).toHaveBeenLastCalledWith(1, 20, undefined, {})
    expect((invalid.get('#model-filter-name').element as HTMLInputElement).value).toBe('')
    expect((invalid.get('#model-filter-type').element as HTMLSelectElement).value).toBe('')
    expect((invalid.get('#model-filter-status').element as HTMLSelectElement).value).toBe('')
    expect(invalid.find('.table-shell').exists()).toBe(true)
  })

  it('keeps filters through pagination and restores a filtered route, page, and detail link', async () => {
    route.meta.resource = 'models'
    route.fullPath = '/models?name=Ridge&type=DRONE&minSizeMm=1000'
    route.query = { name: 'Ridge', type: 'DRONE', minSizeMm: '1000' }
    const filteredPage = modelRegisterPage([modelRegisterRow()], 3, 2)
    mocks.listModels.mockResolvedValue(filteredPage)
    const wrapper = trackedMount()
    await flushPromises()
    mocks.replace.mockClear()
    mocks.listModels.mockClear()
    await wrapper.get('button[aria-label="Next page"]').trigger('click')
    await flushPromises()
    expect(mocks.listModels).toHaveBeenLastCalledWith(1, 20, undefined, {
      name: 'Ridge', type: 'DRONE', minSizeMm: '1000',
    })
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { page: 1, name: 'Ridge', type: 'DRONE', minSizeMm: '1000' },
    })
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)

    const savedQuery = { page: '1', name: 'Ridge', type: 'DRONE', minSizeMm: '1000' }
    route.fullPath = '/models?page=1&name=Ridge&type=DRONE&minSizeMm=1000'
    route.query = savedQuery
    mocks.listModels.mockClear()
    const restored = trackedMountWithRouteLinks()
    await flushPromises()
    expect(mocks.listModels).toHaveBeenLastCalledWith(1, 20, undefined, {
      name: 'Ridge', type: 'DRONE', minSizeMm: '1000',
    })
    expect((restored.get('#model-filter-name').element as HTMLInputElement).value).toBe('Ridge')
    expect((restored.get('#model-filter-type').element as HTMLSelectElement).value).toBe('DRONE')
    expect((restored.get('#model-filter-min-size').element as HTMLInputElement).value).toBe('1000')
    expect(restored.get('.data-table tbody tr').text()).toContain('Ridge Glider')
    expect(restored.get('.pager').text()).toContain('PAGE 2 OF 2')
    const detailLink = restored.get('.data-table tbody tr a.table-link')
    expect(JSON.parse(detailLink.attributes('data-to') ?? '{}').query).toEqual(savedQuery)
  })

  it('shows the distinct filtered empty title and keeps the generic unfiltered title', async () => {
    route.meta.resource = 'models'
    route.fullPath = '/models'
    mocks.listModels.mockReset()
      .mockResolvedValueOnce(modelRegisterPage([modelRegisterRow()]))
      .mockResolvedValueOnce(emptyPage)
    const wrapper = trackedMount()
    await flushPromises()
    expect(wrapper.get('.table-shell').text()).toContain('Ridge Glider')
    const form = modelFilterForm(wrapper)
    await wrapper.get('#model-filter-name').setValue('Missing model')
    await form.trigger('submit')
    await flushPromises()
    expect(wrapper.find('.data-table tbody tr').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('Ridge Glider')
    expect(wrapper.get('.async-state h3').text()).toBe('No models match this search')
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)

    route.fullPath = '/models'
    route.query = {}
    mocks.listModels.mockReset().mockResolvedValue(emptyPage)
    const unfiltered = trackedMount()
    await flushPromises()
    expect(unfiltered.get('.async-state h3').text()).toBe('No models yet')
  })

  it('keeps entered values and active filters on failure and reuses them on retry', async () => {
    route.meta.resource = 'models'
    route.fullPath = '/models?name=Ridge&type=DRONE'
    route.query = { name: 'Ridge', type: 'DRONE' }
    mocks.listModels.mockReset()
      .mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValueOnce(modelRegisterPage([modelRegisterRow()]))
    const wrapper = trackedMount()
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('Unable to load records.')
    expect((wrapper.get('#model-filter-name').element as HTMLInputElement).value).toBe('Ridge')
    expect((wrapper.get('#model-filter-type').element as HTMLSelectElement).value).toBe('DRONE')
    expect(mocks.listModels).toHaveBeenLastCalledWith(0, 20, undefined, { name: 'Ridge', type: 'DRONE' })
    await wrapper.get('.async-state button').trigger('click')
    await flushPromises()
    expect(mocks.listModels).toHaveBeenLastCalledWith(0, 20, undefined, { name: 'Ridge', type: 'DRONE' })
    expect(wrapper.get('.table-shell').text()).toContain('Ridge Glider')
  })

  it('ignores stale model responses after a newer query and after unmount', async () => {
    route.meta.resource = 'models'
    route.fullPath = '/models'
    const stale = modelRegisterPage([modelRegisterRow({ id: 1, name: 'Stale model' })])
    const fresh = modelRegisterPage([modelRegisterRow({ id: 2, name: 'Fresh model' })])
    const pending = deferred<ReturnType<typeof modelRegisterPage>>()
    mocks.listModels.mockReset()
      .mockReturnValueOnce(pending.promise)
      .mockResolvedValueOnce(fresh)
    const wrapper = trackedMount()
    await flushPromises()
    const form = modelFilterForm(wrapper)
    await wrapper.get('#model-filter-name').setValue('Fresh')
    await form.trigger('submit')
    await flushPromises()
    expect(wrapper.get('.table-shell').text()).toContain('Fresh model')
    pending.resolve(stale)
    await flushPromises()
    expect(wrapper.get('.table-shell').text()).toContain('Fresh model')
    expect(wrapper.get('.table-shell').text()).not.toContain('Stale model')
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)

    const abandoned = deferred<ReturnType<typeof modelRegisterPage>>()
    mocks.listModels.mockReset().mockReturnValueOnce(abandoned.promise)
    const unmounted = trackedMount()
    await flushPromises()
    unmounted.unmount()
    mounted.splice(mounted.indexOf(unmounted), 1)
    abandoned.resolve(modelRegisterPage([modelRegisterRow({ id: 3, name: 'Late model' })]))
    await flushPromises()
    expect(unmounted.find('.data-table').exists()).toBe(false)
    expect(mocks.replace).not.toHaveBeenCalledWith({
      query: expect.objectContaining({ name: 'Late model' }),
    })
  })
})

describe('pilot and model flight count registers', () => {
  const flightRequestMocks = () => [
    mocks.listFlights, mocks.health, mocks.listFlightReferences,
    mocks.exportFlights, mocks.previewFlightImport, mocks.importFlightHistory,
  ]
  const counts = [0, 1, 3, 761]

  it('renders the exact pilot columns and formatted values for every role with no flight requests', async () => {
    for (const role of ['ADMIN', 'PILOT', 'VIEWER'] as const) {
      mocks.role = role
      flightRequestMocks().forEach((mock) => mock.mockClear())
      route.meta.resource = 'pilots'
      route.fullPath = '/pilots'
      mocks.listPilots.mockResolvedValue({
        ...emptyPage,
        content: counts.map((flightCount, index) => ({
          id: 100 + index, name: `Flight count pilot ${index}`, description: null, registration: null,
          managerIds: [], imageUrl: `/api/pilots/${100 + index}/image`, flightCount,
          totalDurationSeconds: flightCount * 60,
          lastFlightDate: index === 0 ? null : `2025-02-0${index}`,
        })),
        totalElements: counts.length,
        totalPages: 1,
      })
      const wrapper = trackedMount()
      await flushPromises()
      const headers = wrapper.findAll('.data-table thead th').map((header) => header.text())
      expect(headers, role).toEqual([
        'PILOT', 'REGISTRATION', 'MANAGERS', 'FLIGHTS', 'FLIGHT TIME', 'AVG DURATION', 'LAST FLIGHT',
        'Open record',
      ])
      const rows = wrapper.findAll('.data-table tbody tr')
      expect(rows, role).toHaveLength(counts.length)
      expect(rows.map((row) => row.findAll('td')[headers.indexOf('FLIGHTS')].text()), role)
        .toEqual(['0', '1', '3', '761'])
      expect(rows.map((row) => row.findAll('td')[headers.indexOf('FLIGHT TIME')].text()), role)
        .toEqual(['—', '1m 00s', '3m 00s', '12h 41m'])
      expect(rows.map((row) => row.findAll('td')[headers.indexOf('AVG DURATION')].text()), role)
        .toEqual(['—', '1m 00s', '1m 00s', '1m 00s'])
      expect(rows.map((row) => row.findAll('td')[headers.indexOf('LAST FLIGHT')].text()), role)
        .toEqual(['—', '2025-02-01', '2025-02-02', '2025-02-03'])
      for (const mock of flightRequestMocks()) expect(mock, role).not.toHaveBeenCalled()
      wrapper.unmount()
      mounted.splice(mounted.indexOf(wrapper), 1)
    }
    mocks.role = 'ADMIN'
  })

  it('renders the exact model columns and formatted values for every role with no flight requests', async () => {
    for (const role of ['ADMIN', 'PILOT', 'VIEWER'] as const) {
      mocks.role = role
      flightRequestMocks().forEach((mock) => mock.mockClear())
      route.meta.resource = 'models'
      route.fullPath = '/models'
      mocks.listModels.mockResolvedValue(modelRegisterPage(counts.map((flightCount, index) =>
        modelRegisterRow({
          id: 200 + index, name: `Flight count model ${index}`, flightCount,
          totalDurationSeconds: flightCount * 60,
        })), counts.length, 1))
      const wrapper = trackedMount()
      await flushPromises()
      const headers = wrapper.findAll('.data-table thead th').map((header) => header.text())
      expect(headers, role).toEqual([
        'MODEL', 'TYPE', 'PILOTS', 'BUILD DATE', 'STATUS', 'FLIGHTS', 'FLIGHT TIME',
        'AVG DURATION', 'USAGE PER PILOT', 'Open record',
      ])
      const rows = wrapper.findAll('.data-table tbody tr')
      expect(rows, role).toHaveLength(counts.length)
      expect(rows.map((row) => row.findAll('td')[headers.indexOf('FLIGHTS')].text()), role)
        .toEqual(['0', '1', '3', '761'])
      expect(rows.map((row) => row.findAll('td')[headers.indexOf('FLIGHT TIME')].text()), role)
        .toEqual(['—', '1m 00s', '3m 00s', '12h 41m'])
      expect(rows.map((row) => row.findAll('td')[headers.indexOf('AVG DURATION')].text()), role)
        .toEqual(['—', '1m 00s', '1m 00s', '1m 00s'])
      expect(rows.map((row) => row.findAll('td')[headers.indexOf('USAGE PER PILOT')].text()), role)
        .toEqual(['0.00', '1.00', '3.00', '761.00'])
      for (const mock of flightRequestMocks()) expect(mock, role).not.toHaveBeenCalled()
      wrapper.unmount()
      mounted.splice(mounted.indexOf(wrapper), 1)
    }
    mocks.role = 'ADMIN'
  })

  it('keeps FLIGHTS out of other registers and the battery Health view', async () => {
    route.meta.resource = 'flights'
    route.fullPath = '/flights'
    mocks.listFlights.mockResolvedValue({
      ...emptyPage,
      content: [{
        id: 6, pilotId: 7, modelId: 9, airfieldId: 5, takeoffAt: '2026-01-02T10:00:00Z',
        durationSeconds: 60, takeoffLandingCount: 1, batteryIds: [],
        modelImageUrl: '/api/models/9/image',
      }],
      totalElements: 1,
      totalPages: 1,
    })
    let wrapper = trackedMount()
    await flushPromises()
    const flightHeaders = wrapper.findAll('.data-table thead th').map((header) => header.text())
    expect(flightHeaders).not.toContain('FLIGHTS')
    for (const header of ['FLIGHT TIME', 'AVG DURATION', 'LAST FLIGHT', 'USAGE PER PILOT']) {
      expect(flightHeaders).not.toContain(header)
    }
    expect(wrapper.find('.sort-controls').exists()).toBe(false)
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)

    route.meta.resource = 'batteries'
    route.fullPath = '/batteries'
    mocks.listBatteries.mockResolvedValue(batteryPage())
    wrapper = trackedMount()
    await flushPromises()
    const batteryHeaders = wrapper.findAll('.data-table thead th').map((header) => header.text())
    expect(batteryHeaders).not.toContain('FLIGHTS')
    for (const header of ['FLIGHT TIME', 'AVG DURATION', 'LAST FLIGHT', 'USAGE PER PILOT']) {
      expect(batteryHeaders).not.toContain(header)
    }
    expect(wrapper.find('.sort-controls').exists()).toBe(false)
    const healthButton = wrapper.findAll('.battery-view-controls button')
      .find((button) => button.text() === 'Health')!
    await healthButton.trigger('click')
    await flushPromises()
    expect(wrapper.find('.battery-health').exists()).toBe(true)
    const healthHeaders = wrapper.findAll('th').map((header) => header.text())
    expect(healthHeaders).not.toContain('FLIGHTS')
    for (const header of ['FLIGHT TIME', 'AVG DURATION', 'LAST FLIGHT', 'USAGE PER PILOT']) {
      expect(healthHeaders).not.toContain(header)
    }
    expect(wrapper.find('.sort-controls').exists()).toBe(false)
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)
  })
})

describe('pilot and model register sorting', () => {
  const flightRequestMocks = () => [
    mocks.listFlights, mocks.health, mocks.listFlightReferences,
    mocks.exportFlights, mocks.previewFlightImport, mocks.importFlightHistory,
  ]
  const pilotRows = [
    { id: 11, name: 'Zero pilot', description: null, registration: null, managerIds: [],
      imageUrl: '/api/pilots/11/image', flightCount: 0, totalDurationSeconds: 0, lastFlightDate: null },
    { id: 12, name: 'Round pilot', description: null, registration: null, managerIds: [],
      imageUrl: '/api/pilots/12/image', flightCount: 8, totalDurationSeconds: 12,
      lastFlightDate: '2025-02-28' },
    { id: 13, name: 'Half pilot', description: null, registration: null, managerIds: [],
      imageUrl: '/api/pilots/13/image', flightCount: 2, totalDurationSeconds: 5,
      lastFlightDate: '2025-01-01' },
  ]
  const modelRows = [
    modelRegisterRow({ id: 21, name: 'Zero model', flightCount: 0, totalDurationSeconds: 0,
      pilots: [{ id: 1, name: 'Pilot One' }], status: 'READY', type: 'PLANE' }),
    modelRegisterRow({ id: 22, name: 'Eighth model', flightCount: 1, totalDurationSeconds: 60,
      pilots: Array.from({ length: 8 }, (_, index) => ({ id: index + 1, name: `Pilot ${index + 1}` })),
      status: 'BUILDING', type: 'DRONE' }),
    modelRegisterRow({ id: 23, name: 'Half model', flightCount: 5, totalDurationSeconds: 3725,
      pilots: [{ id: 1, name: 'Pilot One' }, { id: 2, name: 'Pilot Two' }],
      status: 'READY', type: 'HELICOPTER' }),
    modelRegisterRow({ id: 24, name: 'Third model', flightCount: 2, totalDurationSeconds: 5,
      pilots: [{ id: 1, name: 'Pilot One' }, { id: 2, name: 'Pilot Two' }, { id: 3, name: 'Pilot Three' }],
      status: 'READY', type: 'OTHER' }),
  ]

  function sortControls(wrapper: ReturnType<typeof trackedMount>) {
    return {
      group: wrapper.get('.sort-controls'),
      by: wrapper.get('#register-sort-by'),
      direction: wrapper.get('#register-sort-direction'),
    }
  }

  function headerCells(wrapper: ReturnType<typeof trackedMount>) {
    return wrapper.findAll('.data-table thead th').map((header) => ({
      text: header.text(),
      ariaSort: header.attributes('aria-sort'),
      button: header.find('button.sort-header-button'),
    }))
  }

  it.each(['pilots', 'models'] as const)('renders sort labels and options for %s', async (kind) => {
    route.meta.resource = kind
    route.fullPath = `/${kind}`
    route.query = {}
    mocks.listPilots.mockResolvedValue({ ...emptyPage, content: pilotRows, totalElements: 3, totalPages: 1 })
    mocks.listModels.mockResolvedValue(modelRegisterPage(modelRows))
    const wrapper = trackedMount()
    await flushPromises()
    const { group, by, direction } = sortControls(wrapper)
    expect(group.attributes('role')).toBe('group')
    expect(group.attributes('aria-label')).toBe('Sort register')
    expect(wrapper.get('label[for="register-sort-by"]').text()).toBe('Sort by')
    expect(wrapper.get('label[for="register-sort-direction"]').text()).toBe('Sort direction')
    const expectedOptions = kind === 'pilots'
      ? ['Most recently added', 'Flight count', 'Total flight time', 'Average duration', 'Last flight date']
      : ['Most recently added', 'Flight count', 'Total flight time', 'Average duration', 'Usage per pilot']
    expect(by.findAll('option').map((option) => option.text())).toEqual(expectedOptions)
    expect(direction.findAll('option').map((option) => option.text())).toEqual(['Descending', 'Ascending'])
    expect((direction.element as HTMLSelectElement).disabled).toBe(true)
    expect(wrapper.text()).toContain('Sorted by most recently added')
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)
  })

  it('changes pilot sort immediately, resets page, updates the query, and restores the default note', async () => {
    route.meta.resource = 'pilots'
    route.fullPath = '/pilots?page=2'
    route.query = { page: '2' }
    mocks.role = 'ADMIN'
    mocks.listPilots.mockResolvedValue({ ...emptyPage, content: pilotRows, totalElements: 3, totalPages: 3,
      number: 2, first: false, last: true })
    const wrapper = trackedMount()
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenLastCalledWith(2, 20, {})
    expect((sortControls(wrapper).direction.element as HTMLSelectElement).disabled).toBe(true)
    mocks.replace.mockClear()
    mocks.listPilots.mockClear()

    await sortControls(wrapper).by.setValue('averageDurationSeconds')
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenLastCalledWith(0, 20,
      { sort: 'averageDurationSeconds', order: 'desc' })
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { page: undefined, sort: 'averageDurationSeconds', order: 'desc' },
    })
    expect((sortControls(wrapper).direction.element as HTMLSelectElement).disabled).toBe(false)
    expect(wrapper.text()).not.toContain('Sorted by most recently added')

    await sortControls(wrapper).direction.setValue('asc')
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenLastCalledWith(0, 20,
      { sort: 'averageDurationSeconds', order: 'asc' })
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { page: undefined, sort: 'averageDurationSeconds', order: 'asc' },
    })

    await sortControls(wrapper).by.setValue('')
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenLastCalledWith(0, 20, {})
    expect(mocks.replace).toHaveBeenLastCalledWith({ query: { page: undefined } })
    expect(wrapper.text()).toContain('Sorted by most recently added')
    expect((sortControls(wrapper).direction.element as HTMLSelectElement).disabled).toBe(true)
    for (const mock of flightRequestMocks()) expect(mock).not.toHaveBeenCalled()
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)
  })

  it('renders exact two-decimal usage and half-up duration cells for models on every role', async () => {
    for (const role of ['ADMIN', 'PILOT', 'VIEWER'] as const) {
      mocks.role = role
      route.meta.resource = 'models'
      route.fullPath = '/models'
      route.query = {}
      mocks.listModels.mockResolvedValue(modelRegisterPage(modelRows))
      const wrapper = trackedMount()
      await flushPromises()
      const headers = wrapper.findAll('.data-table thead th').map((header) => header.text())
      const rows = wrapper.findAll('.data-table tbody tr')
      expect(rows.map((row) => row.findAll('td')[headers.indexOf('USAGE PER PILOT')].text()), role)
        .toEqual(['0.00', '0.13', '2.50', '0.67'])
      expect(rows.map((row) => row.findAll('td')[headers.indexOf('AVG DURATION')].text()), role)
        .toEqual(['—', '1m 00s', '12m 25s', '0m 03s'])
      expect(rows.map((row) => row.findAll('td')[headers.indexOf('FLIGHT TIME')].text()), role)
        .toEqual(['—', '1m 00s', '1h 02m', '0m 05s'])
      wrapper.unmount()
      mounted.splice(mounted.indexOf(wrapper), 1)
    }
    mocks.role = 'ADMIN'
  })

  it('restores valid pilot sort and order from the route query and ignores invalid values', async () => {
    route.meta.resource = 'pilots'
    route.fullPath = '/pilots?page=2&sort=averageDurationSeconds&order=asc'
    route.query = { page: '2', sort: 'averageDurationSeconds', order: 'asc' }
    mocks.listPilots.mockResolvedValue({ ...emptyPage, content: pilotRows, totalElements: 3, totalPages: 3 })
    const restored = trackedMountWithRouteLinks()
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenLastCalledWith(2, 20,
      { sort: 'averageDurationSeconds', order: 'asc' })
    expect((sortControls(restored).by.element as HTMLSelectElement).value).toBe('averageDurationSeconds')
    expect((sortControls(restored).direction.element as HTMLSelectElement).value).toBe('asc')
    expect((sortControls(restored).direction.element as HTMLSelectElement).disabled).toBe(false)
    const cells = headerCells(restored)
    expect(cells.find((cell) => cell.text === 'AVG DURATION')?.ariaSort).toBe('ascending')
    expect(cells.find((cell) => cell.text === 'FLIGHTS')?.ariaSort).toBe('none')
    expect(JSON.parse(restored.get('.data-table tbody tr a.table-link').attributes('data-to') ?? '{}').query)
      .toEqual(route.query)
    const firstButton = cells.find((cell) => cell.text === 'AVG DURATION')!.button
    expect(firstButton.attributes('aria-label')).toBe('Sort by AVG DURATION')
    expect(firstButton.element.tagName).toBe('BUTTON')
    expect(firstButton.attributes('type')).toBe('button')
    restored.unmount()
    mounted.splice(mounted.indexOf(restored), 1)

    route.fullPath = '/pilots?sort=usagePerPilot&order=sideways'
    route.query = { sort: 'usagePerPilot', order: 'sideways' }
    mocks.listPilots.mockClear()
    const invalid = trackedMount()
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenLastCalledWith(0, 20, {})
    expect((sortControls(invalid).by.element as HTMLSelectElement).value).toBe('')
    expect((sortControls(invalid).direction.element as HTMLSelectElement).value).toBe('desc')
    invalid.unmount()
    mounted.splice(mounted.indexOf(invalid), 1)

    route.fullPath = '/pilots?sort=flightCount&order=sideways'
    route.query = { sort: 'flightCount', order: 'sideways' }
    mocks.listPilots.mockClear()
    const invalidOrder = trackedMount()
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenLastCalledWith(0, 20, { sort: 'flightCount', order: 'desc' })
    invalidOrder.unmount()
    mounted.splice(mounted.indexOf(invalidOrder), 1)
  })

  it('keeps model filters across sort changes, sort across Apply, and both across pagination and links', async () => {
    route.meta.resource = 'models'
    route.fullPath = '/models?name=Ridge&type=DRONE&page=1'
    route.query = { name: 'Ridge', type: 'DRONE', page: '1' }
    mocks.role = 'ADMIN'
    mocks.listModels.mockResolvedValue(modelRegisterPage(modelRows, 30, 3))
    const wrapper = trackedMountWithRouteLinks()
    await flushPromises()
    expect(mocks.listModels).toHaveBeenLastCalledWith(1, 20, undefined,
      { name: 'Ridge', type: 'DRONE' })
    mocks.replace.mockClear()
    mocks.listModels.mockClear()

    await sortControls(wrapper).by.setValue('usagePerPilot')
    await flushPromises()
    expect(mocks.listModels).toHaveBeenLastCalledWith(0, 20, undefined,
      { name: 'Ridge', type: 'DRONE', sort: 'usagePerPilot', order: 'desc' })
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { page: undefined, name: 'Ridge', type: 'DRONE', sort: 'usagePerPilot', order: 'desc' },
    })
    expect(JSON.parse(wrapper.get('.data-table tbody tr a.table-link').attributes('data-to') ?? '{}').query)
      .toEqual(route.query)

    await wrapper.get('#model-filter-name').setValue('Ridge')
    await wrapper.get('#model-filter-status').setValue('READY')
    mocks.replace.mockClear()
    mocks.listModels.mockClear()
    await modelFilterForm(wrapper).trigger('submit')
    await flushPromises()
    expect(mocks.listModels).toHaveBeenLastCalledWith(0, 20, undefined, {
      name: 'Ridge', type: 'DRONE', status: 'READY', sort: 'usagePerPilot', order: 'desc',
    })
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { page: undefined, name: 'Ridge', type: 'DRONE', status: 'READY',
        sort: 'usagePerPilot', order: 'desc' },
    })

    route.query = { name: 'Ridge', type: 'DRONE', status: 'READY', sort: 'usagePerPilot', order: 'desc' }
    route.fullPath = '/models?name=Ridge&type=DRONE&status=READY&sort=usagePerPilot&order=desc'
    mocks.replace.mockClear()
    mocks.listModels.mockClear()
    // update the current wrapper's saved route query so page change persists all active sort/filter values
    await wrapper.get('button[aria-label="Next page"]').trigger('click')
    await flushPromises()
    expect(mocks.listModels).toHaveBeenLastCalledWith(1, 20, undefined, {
      name: 'Ridge', type: 'DRONE', status: 'READY', sort: 'usagePerPilot', order: 'desc',
    })
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { page: 1, name: 'Ridge', type: 'DRONE', status: 'READY', sort: 'usagePerPilot', order: 'desc' },
    })
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)
  })

  it('renders half-up pilot averages and exact last-flight dates', async () => {
    route.meta.resource = 'pilots'
    route.fullPath = '/pilots'
    route.query = {}
    mocks.listPilots.mockResolvedValue({ ...emptyPage, content: pilotRows, totalElements: 3, totalPages: 1 })
    const wrapper = trackedMount()
    await flushPromises()
    const headers = wrapper.findAll('.data-table thead th').map((header) => header.text())
    const rows = wrapper.findAll('.data-table tbody tr')
    expect(rows.map((row) => row.findAll('td')[headers.indexOf('FLIGHT TIME')].text()))
      .toEqual(['—', '0m 12s', '0m 05s'])
    expect(rows.map((row) => row.findAll('td')[headers.indexOf('AVG DURATION')].text()))
      .toEqual(['—', '0m 02s', '0m 03s'])
    expect(rows.map((row) => row.findAll('td')[headers.indexOf('LAST FLIGHT')].text()))
      .toEqual(['—', '2025-02-28', '2025-01-01'])
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)
  })

  it('exposes exact sortable header buttons, accessible names, aria-sort states, and keyboard-native markup', async () => {
    for (const [kind, metricHeaders] of [
      ['pilots', ['FLIGHTS', 'FLIGHT TIME', 'AVG DURATION', 'LAST FLIGHT']],
      ['models', ['FLIGHTS', 'FLIGHT TIME', 'AVG DURATION', 'USAGE PER PILOT']],
    ] as const) {
      route.meta.resource = kind
      route.fullPath = `/${kind}`
      route.query = {}
      mocks.listPilots.mockResolvedValue({ ...emptyPage, content: pilotRows, totalElements: 3, totalPages: 1 })
      mocks.listModels.mockResolvedValue(modelRegisterPage(modelRows))
      const wrapper = trackedMount()
      await flushPromises()
      let cells = headerCells(wrapper)
      for (const cell of cells) {
        if (metricHeaders.includes(cell.text as never)) {
          expect(cell.button.exists(), `${kind} ${cell.text}`).toBe(true)
          expect(cell.button.attributes('aria-label')).toBe(`Sort by ${cell.text}`)
          expect(cell.button.attributes('type')).toBe('button')
          expect(cell.button.element.tagName).toBe('BUTTON')
          expect(cell.ariaSort, `${kind} ${cell.text}`).toBe('none')
        } else {
          expect(cell.button.exists(), `${kind} ${cell.text}`).toBe(false)
          expect(cell.ariaSort, `${kind} ${cell.text}`).toBeUndefined()
        }
      }
      const firstMetric = cells.find((cell) => cell.text === metricHeaders[0])!
      await firstMetric.button.trigger('click')
      await flushPromises()
      cells = headerCells(wrapper)
      expect(cells.find((cell) => cell.text === metricHeaders[0])?.ariaSort).toBe('descending')
      expect(cells.filter((cell) => metricHeaders.includes(cell.text as never) && cell.text !== metricHeaders[0])
        .every((cell) => cell.ariaSort === 'none')).toBe(true)
      const toggled = cells.find((cell) => cell.text === metricHeaders[0])!
      await toggled.button.trigger('click')
      await flushPromises()
      cells = headerCells(wrapper)
      expect(cells.find((cell) => cell.text === metricHeaders[0])?.ariaSort).toBe('ascending')
      const secondMetric = cells.find((cell) => cell.text === metricHeaders[1])!
      await secondMetric.button.trigger('click')
      await flushPromises()
      cells = headerCells(wrapper)
      expect(cells.find((cell) => cell.text === metricHeaders[1])?.ariaSort).toBe('descending')
      expect(cells.find((cell) => cell.text === metricHeaders[0])?.ariaSort).toBe('none')
      expect((sortControls(wrapper).by.element as HTMLSelectElement).value).toBe('totalDurationSeconds')
      for (const mock of flightRequestMocks()) expect(mock).not.toHaveBeenCalled()
      wrapper.unmount()
      mounted.splice(mounted.indexOf(wrapper), 1)
    }
  })

  it('restores sort and filters together and persists them to detail links on mount', async () => {
    route.meta.resource = 'models'
    route.fullPath = '/models?name=Ridge&sort=flightCount&order=asc&page=1'
    route.query = { name: 'Ridge', sort: 'flightCount', order: 'asc', page: '1' }
    mocks.listModels.mockResolvedValue(modelRegisterPage(modelRows, 40, 2))
    const wrapper = trackedMountWithRouteLinks()
    await flushPromises()
    expect(mocks.listModels).toHaveBeenLastCalledWith(1, 20, undefined,
      { name: 'Ridge', sort: 'flightCount', order: 'asc' })
    expect((sortControls(wrapper).by.element as HTMLSelectElement).value).toBe('flightCount')
    expect((sortControls(wrapper).direction.element as HTMLSelectElement).value).toBe('asc')
    expect(wrapper.text()).not.toContain('Sorted by most recently added')
    const link = wrapper.get('.data-table tbody tr a.table-link')
    expect(JSON.parse(link.attributes('data-to') ?? '{}').query).toEqual(route.query)
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)
  })
})

describe('register-sorting-resource-list', () => {
  const flightRows = [
    {
      id: 101, pilotId: 7, modelId: 9, airfieldId: 5, takeoffAt: '2026-01-02T10:00:00Z',
      durationSeconds: 60, takeoffLandingCount: 1, batteryIds: [3], event: 'Alpha flight',
    },
    {
      id: 102, pilotId: 8, modelId: 10, airfieldId: 5, takeoffAt: '2026-01-03T10:00:00Z',
      durationSeconds: 120, takeoffLandingCount: 2, batteryIds: [4], event: 'Bravo flight',
    },
  ]
  const batteryRows = [
    batteryRegisterRow({ id: 201, name: 'Alpha pack', cellCount: 2, capacity: 1000, cycles: 1, status: 'ACTIVE' }),
    batteryRegisterRow({ id: 202, name: 'Bravo pack', cellCount: 3, capacity: 2200, cycles: 2, status: 'RETIRED' }),
  ]
  const airfieldRows = [
    {
      id: 301, name: 'Alpha Field', latitude: 47.1, longitude: 15.1, elevationMeters: 100,
      types: ['CONVENTIONAL'], websiteUrl: null, madbId: 'AT100', ownerPilotId: null, visibility: 'PUBLIC',
      canEdit: true, aeroclub: null, flightCount: 0, lastFlightDate: null,
    },
    {
      id: 302, name: 'Bravo Field', latitude: 47.2, longitude: 15.2, elevationMeters: null,
      types: ['CONVENTIONAL'], websiteUrl: null, madbId: null, ownerPilotId: null, visibility: 'PRIVATE',
      canEdit: true, aeroclub: null, flightCount: 23, lastFlightDate: '2026-02-03',
    },
  ]
  const pageOf = (content: unknown[]) => ({
    ...emptyPage, content, totalElements: 25, totalPages: 3, number: 0, first: true, last: false,
  })
  const registerDefinitions = {
    flights: {
      headers: ['PILOT', 'MODEL', 'TAKEOFF', 'DURATION', 'TAKEOFFS / LANDINGS', 'BATTERIES', 'Open record'],
      sortable: {
        PILOT: 'pilotName', MODEL: 'modelName', TAKEOFF: 'takeoffAt',
        DURATION: 'durationSeconds', 'TAKEOFFS / LANDINGS': 'takeoffLandingCount',
      },
    },
    batteries: {
      headers: ['BATTERY', 'PILOTS', 'CELLS', 'CAPACITY', 'LIFETIME CYCLES', 'HEALTH', 'STATUS', 'Open record'],
      sortable: {
        BATTERY: 'name', CELLS: 'cellCount', CAPACITY: 'capacity', 'LIFETIME CYCLES': 'cycles',
        HEALTH: 'healthScore', STATUS: 'status',
      },
    },
    airfields: {
      headers: ['AIRFIELD', 'LATITUDE', 'LONGITUDE', 'ELEVATION', 'FLYING TYPES', 'VISIBILITY', 'WEBSITE',
        'MADB', 'FLIGHTS', 'LAST FLIGHT', 'Open record'],
      sortable: {
        AIRFIELD: 'name', LATITUDE: 'latitude', LONGITUDE: 'longitude', ELEVATION: 'elevationMeters',
        VISIBILITY: 'visibility', MADB: 'madbId', FLIGHTS: 'flightCount', 'LAST FLIGHT': 'lastFlightDate',
      },
    },
  } as const

  function headerCells(wrapper: ReturnType<typeof trackedMount>) {
    return wrapper.findAll('.data-table thead th').map((header) => ({
      text: header.text(),
      ariaSort: header.attributes('aria-sort'),
      button: header.find('button.sort-header-button'),
    }))
  }

  function assertDefaultHeaders(wrapper: ReturnType<typeof trackedMount>, kind: keyof typeof registerDefinitions) {
    const definition = registerDefinitions[kind]
    const cells = headerCells(wrapper)
    expect(cells.map((cell) => cell.text), kind).toEqual(definition.headers)
    for (const cell of cells) {
      if (cell.text in definition.sortable) {
        expect(cell.button.exists(), `${kind} ${cell.text}`).toBe(true)
        expect(cell.button.attributes('aria-label')).toBe(`Sort by ${cell.text}`)
        expect(cell.button.attributes('type')).toBe('button')
        expect(cell.button.element.tagName).toBe('BUTTON')
        expect(cell.ariaSort, `${kind} ${cell.text}`).toBe('none')
      } else {
        expect(cell.button.exists(), `${kind} ${cell.text}`).toBe(false)
        expect(cell.ariaSort, `${kind} ${cell.text}`).toBeUndefined()
      }
    }
  }

  function configureRegister(kind: keyof typeof registerDefinitions): void {
    route.meta.resource = kind
    mocks.role = 'ADMIN'
    mocks.listPilots.mockResolvedValue({
      ...emptyPage,
      content: [{ id: 7, name: 'Alpha Pilot' }, { id: 8, name: 'Bravo Pilot' }],
      totalElements: 2,
      totalPages: 1,
    })
    if (kind === 'flights') {
      mocks.listFlights.mockImplementation((filters: Record<string, unknown> = {}) =>
        Promise.resolve(pageOf(
          filters.sort && filters.order === 'asc'
            ? [flightRows[0], flightRows[1]]
            : filters.sort ? [flightRows[1], flightRows[0]] : [flightRows[0], flightRows[1]],
        )))
    } else if (kind === 'batteries') {
      mocks.listBatteries.mockImplementation((_page: number, _size: number, _name: string | undefined,
        filters: Record<string, unknown> = {}) =>
        Promise.resolve(pageOf(
          filters.sort && filters.order === 'asc'
            ? [batteryRows[0], batteryRows[1]]
            : filters.sort ? [batteryRows[1], batteryRows[0]] : [batteryRows[0], batteryRows[1]],
        )))
    } else {
      mocks.listAirfields.mockImplementation((_page: number, _size: number, _pilotId: number | undefined,
        filters: Record<string, unknown> = {}) =>
        Promise.resolve(pageOf(
          filters.sort && filters.order === 'asc'
            ? [airfieldRows[0], airfieldRows[1]]
            : filters.sort ? [airfieldRows[1], airfieldRows[0]] : [airfieldRows[0], airfieldRows[1]],
        )))
    }
  }

  it.each(['flights', 'batteries', 'airfields'] as const)(
    'renders exact headers, sortable header buttons, and no sort controls for %s',
    async (kind) => {
      route.fullPath = `/${kind}`
      route.query = {}
      configureRegister(kind)
      const wrapper = trackedMount()
      await flushPromises()
      assertDefaultHeaders(wrapper, kind)
      expect(wrapper.find('.sort-controls').exists()).toBe(false)
      expect(wrapper.find('#register-sort-by').exists()).toBe(false)
      expect(wrapper.find('#register-sort-direction').exists()).toBe(false)
      if (kind === 'flights') {
        expect(wrapper.find('.table-toolbar-note').exists()).toBe(false)
      } else {
        expect(wrapper.get('.table-toolbar-note').text()).toBe('Sorted by most recently added')
      }
      wrapper.unmount()
      mounted.splice(mounted.indexOf(wrapper), 1)
    },
  )

  it('sorts flights from active filters with page reset, rows, aria-sort, query, focus, pagination, and filter Apply', async () => {
    route.meta.resource = 'flights'
    route.fullPath = '/flights?page=2&pilotId=7&modelId=9&airfieldId=5&batteryId=3&fromDate=2026-01-01&toDate=2026-01-31'
    route.query = {
      page: '2', pilotId: '7', modelId: '9', airfieldId: '5', batteryId: '3',
      fromDate: '2026-01-01', toDate: '2026-01-31',
    }
    configureRegister('flights')
    const wrapper = trackedMount(true)
    await flushPromises()
    expect(mocks.listFlights).toHaveBeenLastCalledWith(expect.objectContaining({
      pilotId: 7, modelId: 9, airfieldId: 5, batteryId: 3,
      fromDate: '2026-01-01', toDate: '2026-01-31', page: 2,
    }))
    const initialFilters = mocks.listFlights.mock.calls[mocks.listFlights.mock.calls.length - 1][0]
    expect(initialFilters).not.toHaveProperty('sort')
    expect(initialFilters).not.toHaveProperty('order')
    mocks.replace.mockClear()
    mocks.listFlights.mockClear()

    await headerCells(wrapper).find((cell) => cell.text === 'TAKEOFF')!.button.trigger('click')
    await flushPromises()
    expect(mocks.listFlights).toHaveBeenLastCalledWith(expect.objectContaining({
      pilotId: 7, modelId: 9, airfieldId: 5, batteryId: 3,
      fromDate: '2026-01-01', toDate: '2026-01-31', page: 0, sort: 'takeoffAt', order: 'desc',
    }))
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: {
        pilotId: '7', modelId: '9', airfieldId: '5', batteryId: '3',
        fromDate: '2026-01-01', toDate: '2026-01-31', page: undefined,
        sort: 'takeoffAt', order: 'desc',
      },
    })
    expect(headerCells(wrapper).find((cell) => cell.text === 'TAKEOFF')?.ariaSort).toBe('descending')
    expect(wrapper.findAll('.data-table tbody tr')[0].text()).toContain('Bravo flight')
    expect(document.activeElement?.getAttribute('aria-label')).toBe('Sort by TAKEOFF')

    await headerCells(wrapper).find((cell) => cell.text === 'TAKEOFF')!.button.trigger('click')
    await flushPromises()
    expect(mocks.listFlights).toHaveBeenLastCalledWith(expect.objectContaining({
      page: 0, sort: 'takeoffAt', order: 'asc',
    }))
    expect(headerCells(wrapper).find((cell) => cell.text === 'TAKEOFF')?.ariaSort).toBe('ascending')
    expect(wrapper.findAll('.data-table tbody tr')[0].text()).toContain('Alpha flight')

    await headerCells(wrapper).find((cell) => cell.text === 'PILOT')!.button.trigger('click')
    await flushPromises()
    expect(mocks.listFlights).toHaveBeenLastCalledWith(expect.objectContaining({
      page: 0, sort: 'pilotName', order: 'desc',
    }))
    expect(headerCells(wrapper).find((cell) => cell.text === 'PILOT')?.ariaSort).toBe('descending')
    expect(headerCells(wrapper).find((cell) => cell.text === 'TAKEOFF')?.ariaSort).toBe('none')

    mocks.replace.mockClear()
    mocks.listFlights.mockClear()
    await wrapper.get('button[aria-label="Next page"]').trigger('click')
    await flushPromises()
    expect(mocks.listFlights).toHaveBeenLastCalledWith(expect.objectContaining({
      page: 1, sort: 'pilotName', order: 'desc', pilotId: 7, batteryId: 3,
    }))
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: expect.objectContaining({
        page: 1, sort: 'pilotName', order: 'desc',
        pilotId: '7', modelId: '9', airfieldId: '5', batteryId: '3',
      }),
    })

    mocks.replace.mockClear()
    mocks.listFlights.mockClear()
    await wrapper.get('select[aria-label="Filter by battery"]').setValue('')
    await wrapper.get('form[aria-label="Filter flights"]').trigger('submit')
    await flushPromises()
    const appliedFilters = mocks.listFlights.mock.calls[mocks.listFlights.mock.calls.length - 1][0]
    expect(appliedFilters).toEqual(expect.objectContaining({
      pilotId: 7, page: 0, sort: 'pilotName', order: 'desc',
    }))
    expect(appliedFilters.batteryId).toBeUndefined()
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: expect.objectContaining({
        pilotId: '7', sort: 'pilotName', order: 'desc', batteryId: undefined, page: undefined,
      }),
    })
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)
  })

  it('sorts batteries with the name search kept across sort, Apply, and pagination', async () => {
    route.meta.resource = 'batteries'
    route.fullPath = '/batteries?name=Alpha&page=1'
    route.query = { name: 'Alpha', page: '1' }
    configureRegister('batteries')
    const wrapper = trackedMount(true)
    await flushPromises()
    expect(mocks.listBatteries).toHaveBeenLastCalledWith(1, 20, 'Alpha')
    mocks.replace.mockClear()
    mocks.listBatteries.mockClear()

    await headerCells(wrapper).find((cell) => cell.text === 'BATTERY')!.button.trigger('click')
    await flushPromises()
    expect(mocks.listBatteries).toHaveBeenLastCalledWith(0, 20, 'Alpha', { sort: 'name', order: 'desc' })
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { page: undefined, name: 'Alpha', sort: 'name', order: 'desc' },
    })
    expect(headerCells(wrapper).find((cell) => cell.text === 'BATTERY')?.ariaSort).toBe('descending')
    expect(wrapper.findAll('.data-table tbody tr')[0].text()).toContain('Bravo pack')
    expect(document.activeElement?.getAttribute('aria-label')).toBe('Sort by BATTERY')

    await headerCells(wrapper).find((cell) => cell.text === 'BATTERY')!.button.trigger('click')
    await flushPromises()
    expect(mocks.listBatteries).toHaveBeenLastCalledWith(0, 20, 'Alpha', { sort: 'name', order: 'asc' })
    expect(headerCells(wrapper).find((cell) => cell.text === 'BATTERY')?.ariaSort).toBe('ascending')
    expect(wrapper.findAll('.data-table tbody tr')[0].text()).toContain('Alpha pack')

    await headerCells(wrapper).find((cell) => cell.text === 'CAPACITY')!.button.trigger('click')
    await flushPromises()
    expect(mocks.listBatteries).toHaveBeenLastCalledWith(0, 20, 'Alpha', { sort: 'capacity', order: 'desc' })
    expect(headerCells(wrapper).find((cell) => cell.text === 'CAPACITY')?.ariaSort).toBe('descending')
    expect(headerCells(wrapper).find((cell) => cell.text === 'BATTERY')?.ariaSort).toBe('none')

    mocks.replace.mockClear()
    mocks.listBatteries.mockClear()
    const searchForm = wrapper.get('form[role="search"][aria-label="Search batteries"]')
    await searchForm.get('input').setValue('  Beta  ')
    await searchForm.trigger('submit')
    await flushPromises()
    expect(mocks.listBatteries).toHaveBeenLastCalledWith(0, 20, 'Beta', { sort: 'capacity', order: 'desc' })
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { page: undefined, name: 'Beta', sort: 'capacity', order: 'desc' },
    })

    mocks.replace.mockClear()
    mocks.listBatteries.mockClear()
    await wrapper.get('button[aria-label="Next page"]').trigger('click')
    await flushPromises()
    expect(mocks.listBatteries).toHaveBeenLastCalledWith(1, 20, 'Beta', { sort: 'capacity', order: 'desc' })
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { page: 1, name: 'Beta', sort: 'capacity', order: 'desc' },
    })
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)
  })

  it('sorts airfields through sortable headers and keeps the sort across pagination', async () => {
    route.fullPath = '/airfields'
    route.query = {}
    configureRegister('airfields')
    const wrapper = trackedMount(true)
    await flushPromises()
    expect(mocks.listAirfields).toHaveBeenLastCalledWith(0)
    mocks.replace.mockClear()
    mocks.listAirfields.mockClear()

    await headerCells(wrapper).find((cell) => cell.text === 'AIRFIELD')!.button.trigger('click')
    await flushPromises()
    expect(mocks.listAirfields).toHaveBeenLastCalledWith(0, 20, undefined, { sort: 'name', order: 'desc' })
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { page: undefined, sort: 'name', order: 'desc' },
    })
    expect(headerCells(wrapper).find((cell) => cell.text === 'AIRFIELD')?.ariaSort).toBe('descending')
    expect(wrapper.findAll('.data-table tbody tr')[0].text()).toContain('Bravo Field')
    expect(document.activeElement?.getAttribute('aria-label')).toBe('Sort by AIRFIELD')

    await headerCells(wrapper).find((cell) => cell.text === 'AIRFIELD')!.button.trigger('click')
    await flushPromises()
    expect(mocks.listAirfields).toHaveBeenLastCalledWith(0, 20, undefined, { sort: 'name', order: 'asc' })
    expect(headerCells(wrapper).find((cell) => cell.text === 'AIRFIELD')?.ariaSort).toBe('ascending')
    expect(wrapper.findAll('.data-table tbody tr')[0].text()).toContain('Alpha Field')

    await headerCells(wrapper).find((cell) => cell.text === 'VISIBILITY')!.button.trigger('click')
    await flushPromises()
    expect(mocks.listAirfields).toHaveBeenLastCalledWith(0, 20, undefined, {
      sort: 'visibility', order: 'desc',
    })
    expect(headerCells(wrapper).find((cell) => cell.text === 'VISIBILITY')?.ariaSort).toBe('descending')
    expect(headerCells(wrapper).find((cell) => cell.text === 'AIRFIELD')?.ariaSort).toBe('none')

    route.query = { sort: 'visibility', order: 'desc' }
    mocks.replace.mockClear()
    mocks.listAirfields.mockClear()
    await wrapper.get('button[aria-label="Next page"]').trigger('click')
    await flushPromises()
    expect(mocks.listAirfields).toHaveBeenLastCalledWith(1, 20, undefined, {
      sort: 'visibility', order: 'desc',
    })
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { page: 1, sort: 'visibility', order: 'desc' },
    })
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)
  })

  it('restores valid sort queries, preserves them on detail links, and ignores other-register, blank, and invalid values', async () => {
    route.meta.resource = 'flights'
    route.fullPath = '/flights?sort=pilotName&order=asc&page=1'
    route.query = { sort: 'pilotName', order: 'asc', page: '1' }
    configureRegister('flights')
    let wrapper = trackedMountWithRouteLinks()
    await flushPromises()
    expect(mocks.listFlights).toHaveBeenLastCalledWith(expect.objectContaining({
      page: 1, sort: 'pilotName', order: 'asc',
    }))
    expect(headerCells(wrapper).find((cell) => cell.text === 'PILOT')?.ariaSort).toBe('ascending')
    expect(JSON.parse(wrapper.get('.data-table tbody tr a.table-link').attributes('data-to') ?? '{}').query)
      .toEqual(route.query)
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)

    route.fullPath = '/flights?sort=healthScore&order=asc'
    route.query = { sort: 'healthScore', order: 'asc' }
    mocks.listFlights.mockClear()
    wrapper = trackedMount()
    await flushPromises()
    const ignoredFlightFilters = mocks.listFlights.mock.calls[mocks.listFlights.mock.calls.length - 1][0]
    expect(ignoredFlightFilters).not.toHaveProperty('sort')
    expect(ignoredFlightFilters).not.toHaveProperty('order')
    expect(headerCells(wrapper).find((cell) => cell.text === 'PILOT')?.ariaSort).toBe('none')
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)

    route.fullPath = '/flights?sort=   &order=asc'
    route.query = { sort: '   ', order: 'asc' }
    mocks.listFlights.mockClear()
    wrapper = trackedMount()
    await flushPromises()
    const blankFlightFilters = mocks.listFlights.mock.calls[mocks.listFlights.mock.calls.length - 1][0]
    expect(blankFlightFilters).not.toHaveProperty('sort')
    expect(blankFlightFilters).not.toHaveProperty('order')
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)

    route.fullPath = '/flights?sort=pilotName&order=sideways'
    route.query = { sort: 'pilotName', order: 'sideways' }
    mocks.listFlights.mockClear()
    wrapper = trackedMount()
    await flushPromises()
    expect(mocks.listFlights).toHaveBeenLastCalledWith(expect.objectContaining({
      sort: 'pilotName', order: 'desc',
    }))
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)

    route.meta.resource = 'batteries'
    route.fullPath = '/batteries?name=Alpha&sort=healthScore&order=asc&page=1'
    route.query = { name: 'Alpha', sort: 'healthScore', order: 'asc', page: '1' }
    configureRegister('batteries')
    wrapper = trackedMountWithRouteLinks()
    await flushPromises()
    expect(mocks.listBatteries).toHaveBeenLastCalledWith(1, 20, 'Alpha',
      { sort: 'healthScore', order: 'asc' })
    expect(headerCells(wrapper).find((cell) => cell.text === 'HEALTH')?.ariaSort).toBe('ascending')
    expect(JSON.parse(wrapper.get('.data-table tbody tr a.table-link').attributes('data-to') ?? '{}').query)
      .toEqual(route.query)
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)

    route.fullPath = '/batteries?sort=takeoffAt&order=asc'
    route.query = { sort: 'takeoffAt', order: 'asc' }
    mocks.listBatteries.mockClear()
    wrapper = trackedMount()
    await flushPromises()
    expect(mocks.listBatteries).toHaveBeenLastCalledWith(0, 20, undefined)
    expect(headerCells(wrapper).find((cell) => cell.text === 'BATTERY')?.ariaSort).toBe('none')
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)

    route.fullPath = '/batteries?sort=capacity&order=up'
    route.query = { sort: 'capacity', order: 'up' }
    mocks.listBatteries.mockClear()
    wrapper = trackedMount()
    await flushPromises()
    expect(mocks.listBatteries).toHaveBeenLastCalledWith(0, 20, undefined,
      { sort: 'capacity', order: 'desc' })
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)

    route.meta.resource = 'airfields'
    route.fullPath = '/airfields?sort=madbId&order=desc&page=1'
    route.query = { sort: 'madbId', order: 'desc', page: '1' }
    configureRegister('airfields')
    wrapper = trackedMountWithRouteLinks()
    await flushPromises()
    expect(mocks.listAirfields).toHaveBeenLastCalledWith(1, 20, undefined,
      { sort: 'madbId', order: 'desc' })
    expect(headerCells(wrapper).find((cell) => cell.text === 'MADB')?.ariaSort).toBe('descending')
    expect(JSON.parse(wrapper.get('.data-table tbody tr a.table-link').attributes('data-to') ?? '{}').query)
      .toEqual(route.query)
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)

    route.fullPath = '/airfields?sort=status'
    route.query = { sort: 'status' }
    mocks.listAirfields.mockClear()
    wrapper = trackedMount()
    await flushPromises()
    expect(mocks.listAirfields).toHaveBeenLastCalledWith(0)
    expect(headerCells(wrapper).find((cell) => cell.text === 'AIRFIELD')?.ariaSort).toBe('none')
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)

    route.fullPath = '/airfields?sort=name&order=up'
    route.query = { sort: 'name', order: 'up' }
    mocks.listAirfields.mockClear()
    wrapper = trackedMount()
    await flushPromises()
    expect(mocks.listAirfields).toHaveBeenLastCalledWith(0, 20, undefined,
      { sort: 'name', order: 'desc' })
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)
  })

  it('handles loading, sort error with retry, and stale sort responses for flights', async () => {
    route.meta.resource = 'flights'
    route.fullPath = '/flights'
    route.query = {}
    configureRegister('flights')
    const initial = deferred<ReturnType<typeof pageOf>>()
    mocks.listFlights.mockReset().mockReturnValueOnce(initial.promise)
    const wrapper = trackedMount()
    expect(wrapper.get('.async-state').text()).toContain('Loading records')
    initial.resolve(pageOf(flightRows))
    await flushPromises()
    expect(wrapper.get('.table-shell').text()).toContain('Alpha flight')

    mocks.replace.mockClear()
    mocks.listFlights.mockReset().mockRejectedValueOnce(new Error('offline'))
    await headerCells(wrapper).find((cell) => cell.text === 'TAKEOFF')!.button.trigger('click')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('Unable to load records.')
    expect(mocks.replace).toHaveBeenLastCalledWith({
      query: { page: undefined, sort: 'takeoffAt', order: 'desc' },
    })
    mocks.listFlights.mockResolvedValueOnce(pageOf([flightRows[1], flightRows[0]]))
    await wrapper.get('.async-state button').trigger('click')
    await flushPromises()
    expect(mocks.listFlights).toHaveBeenLastCalledWith(expect.objectContaining({
      page: 0, sort: 'takeoffAt', order: 'desc',
    }))
    expect(headerCells(wrapper).find((cell) => cell.text === 'TAKEOFF')?.ariaSort).toBe('descending')
    expect(wrapper.findAll('.data-table tbody tr')[0].text()).toContain('Bravo flight')

    const stalePending = deferred<ReturnType<typeof pageOf>>()
    const freshPage = pageOf([{
      ...flightRows[0], id: 103, event: 'Fresh flight',
    }])
    const stalePage = pageOf([{
      ...flightRows[1], id: 104, event: 'Stale flight',
    }])
    mocks.listFlights.mockReset().mockImplementation((filters: Record<string, unknown> = {}) =>
      filters.order === 'desc' ? stalePending.promise : Promise.resolve(freshPage))
    const durationButton = headerCells(wrapper).find((cell) => cell.text === 'DURATION')!.button
    const durationElement = durationButton.element as HTMLButtonElement
    await durationButton.trigger('click')
    await flushPromises()
    expect(mocks.listFlights).toHaveBeenCalledTimes(1)
    expect(mocks.listFlights).toHaveBeenLastCalledWith(expect.objectContaining({
      sort: 'durationSeconds', order: 'desc',
    }))
    durationElement.dispatchEvent(new MouseEvent('click', { bubbles: true }))
    await flushPromises()
    expect(mocks.listFlights).toHaveBeenCalledTimes(2)
    expect(mocks.listFlights).toHaveBeenLastCalledWith(expect.objectContaining({
      sort: 'durationSeconds', order: 'asc',
    }))
    expect(wrapper.get('.table-shell').text()).toContain('Fresh flight')
    stalePending.resolve(stalePage)
    await flushPromises()
    expect(wrapper.get('.table-shell').text()).toContain('Fresh flight')
    expect(wrapper.get('.table-shell').text()).not.toContain('Stale flight')
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)
  })

  it('shows airfield FLIGHTS and LAST FLIGHT headers, cells, and header sorting for every role', async () => {
    const metricRows = [airfieldRows[0], { ...airfieldRows[0], id: 303, name: 'Charlie Field', flightCount: 1,
      lastFlightDate: '2026-04-05' }, airfieldRows[1]]
    for (const role of ['ADMIN', 'PILOT', 'VIEWER'] as const) {
      mocks.role = role
      route.fullPath = '/airfields'
      route.query = {}
      configureRegister('airfields')
      mocks.listAirfields.mockResolvedValue(pageOf(metricRows))
      const flights = [mocks.listFlights, mocks.health, mocks.listFlightReferences, mocks.exportFlights,
        mocks.previewFlightImport, mocks.importFlightHistory]
      flights.forEach((mock) => mock.mockClear())
      const wrapper = trackedMount(true)
      await flushPromises()
      const cells = headerCells(wrapper)
      expect(cells.map((cell) => cell.text), role).toEqual([
        'AIRFIELD', 'LATITUDE', 'LONGITUDE', 'ELEVATION', 'FLYING TYPES', 'VISIBILITY', 'WEBSITE', 'MADB',
        'FLIGHTS', 'LAST FLIGHT', 'Open record',
      ])
      for (const title of ['FLIGHTS', 'LAST FLIGHT']) {
        const cell = cells.find((candidate) => candidate.text === title)!
        expect(cell.button.exists(), `${role} ${title}`).toBe(true)
        expect(cell.button.element.tagName, `${role} ${title}`).toBe('BUTTON')
        expect(cell.button.attributes('type'), `${role} ${title}`).toBe('button')
        expect(cell.button.attributes('aria-label'), `${role} ${title}`).toBe(`Sort by ${title}`)
        expect(cell.ariaSort, `${role} ${title}`).toBe('none')
      }
      for (const title of ['FLYING TYPES', 'WEBSITE']) {
        const cell = cells.find((candidate) => candidate.text === title)!
        expect(cell.button.exists(), `${role} ${title}`).toBe(false)
        expect(cell.ariaSort, `${role} ${title}`).toBeUndefined()
      }
      expect(wrapper.find('.sort-controls').exists(), role).toBe(false)
      const headers = cells.map((cell) => cell.text)
      const rows = wrapper.findAll('.data-table tbody tr')
      expect(rows.map((row) => row.findAll('td')[headers.indexOf('FLIGHTS')].text()), role)
        .toEqual(['0', '1', '23'])
      expect(rows.map((row) => row.findAll('td')[headers.indexOf('LAST FLIGHT')].text()), role)
        .toEqual(['—', '2026-04-05', '2026-02-03'])
      for (const mock of flights) expect(mock, role).not.toHaveBeenCalled()

      mocks.listAirfields.mockClear()
      mocks.replace.mockClear()
      await headerCells(wrapper).find((cell) => cell.text === 'FLIGHTS')!.button.trigger('click')
      await flushPromises()
      expect(mocks.listAirfields, role).toHaveBeenLastCalledWith(0, 20, undefined, {
        sort: 'flightCount', order: 'desc',
      })
      expect(mocks.replace, role).toHaveBeenLastCalledWith({
        query: { page: undefined, sort: 'flightCount', order: 'desc' },
      })
      expect(headerCells(wrapper).find((cell) => cell.text === 'FLIGHTS')?.ariaSort).toBe('descending')
      expect(document.activeElement?.getAttribute('aria-label')).toBe('Sort by FLIGHTS')

      await headerCells(wrapper).find((cell) => cell.text === 'LAST FLIGHT')!.button.trigger('click')
      await flushPromises()
      expect(mocks.listAirfields, role).toHaveBeenLastCalledWith(0, 20, undefined, {
        sort: 'lastFlightDate', order: 'desc',
      })
      expect(mocks.replace, role).toHaveBeenLastCalledWith({
        query: { page: undefined, sort: 'lastFlightDate', order: 'desc' },
      })
      expect(headerCells(wrapper).find((cell) => cell.text === 'LAST FLIGHT')?.ariaSort).toBe('descending')
      expect(headerCells(wrapper).find((cell) => cell.text === 'FLIGHTS')?.ariaSort).toBe('none')
      expect(document.activeElement?.getAttribute('aria-label')).toBe('Sort by LAST FLIGHT')
      wrapper.unmount()
      mounted.splice(mounted.indexOf(wrapper), 1)
    }
    mocks.role = 'ADMIN'
  })

  it('restores valid flightCount and lastFlightDate airfield sort queries', async () => {
    for (const [key, title] of [['flightCount', 'FLIGHTS'], ['lastFlightDate', 'LAST FLIGHT']] as const) {
      route.meta.resource = 'airfields'
      route.fullPath = `/airfields?sort=${key}&order=asc&page=1`
      route.query = { sort: key, order: 'asc', page: '1' }
      configureRegister('airfields')
      const wrapper = trackedMountWithRouteLinks()
      await flushPromises()
      expect(mocks.listAirfields).toHaveBeenLastCalledWith(1, 20, undefined, { sort: key, order: 'asc' })
      expect(headerCells(wrapper).find((cell) => cell.text === title)?.ariaSort).toBe('ascending')
      expect(headerCells(wrapper).find((cell) => cell.text === 'AIRFIELD')?.ariaSort).toBe('none')
      expect(JSON.parse(wrapper.get('.data-table tbody tr a.table-link').attributes('data-to') ?? '{}').query)
        .toEqual(route.query)
      wrapper.unmount()
      mounted.splice(mounted.indexOf(wrapper), 1)
    }
  })
})

describe('flight creation weather suggestion action', () => {
  it('shows the weather suggestion action in the flight form for ADMIN and PILOT only', async () => {
    route.meta.resource = 'flights'
    route.fullPath = '/flights'
    route.query = {}
    for (const role of ['ADMIN', 'PILOT']) {
      identity.role = role
      const wrapper = mount(ResourceListView, {
        global: { stubs: { RouterLink: { template: '<a><slot /></a>' }, Teleport: true } },
      })
      mounted.push(wrapper)
      await flushPromises()
      await wrapper.get('.page-heading button.button-primary').trigger('click')
      await flushPromises()
      expect(
        wrapper.findAll('button').some((item) => item.text() === 'Use weather suggestion'),
        role,
      ).toBe(true)
    }
    identity.role = 'VIEWER'
    const viewer = mount(ResourceListView, {
      global: { stubs: { RouterLink: { template: '<a><slot /></a>' }, Teleport: true } },
    })
    mounted.push(viewer)
    await flushPromises()
    expect(viewer.find('.page-heading button.button-primary').exists()).toBe(false)
    expect(viewer.findAll('button').some((item) => item.text() === 'Use weather suggestion')).toBe(false)
  })
})

describe('flight-copy-register', () => {
  const pilot = { id: 7, name: 'Synthetic pilot', imageUrl: '/api/pilots/7/image', managerIds: [1] }
  const otherPilot = { id: 8, name: 'Second pilot', imageUrl: '/api/pilots/8/image', managerIds: [1] }
  const model = {
    id: 70, name: 'Copy Glider', pilots: [{ id: 7, name: 'Synthetic pilot' }], buildDate: null,
    status: 'READY', type: 'PLANE', imageUrl: '/api/models/70/image', batteryCompatibility: null,
  }
  const otherModel = {
    id: 71, name: 'Other Glider', pilots: [{ id: 7, name: 'Synthetic pilot' }], buildDate: null,
    status: 'READY', type: 'PLANE', imageUrl: '/api/models/71/image', batteryCompatibility: null,
  }
  const airfield = {
    id: 90, name: 'Copy Airfield', latitude: 47.1, longitude: 15.4, elevationMeters: null,
    types: ['CONVENTIONAL'], websiteUrl: null, madbId: null, ownerPilotId: null,
    visibility: 'PUBLIC', canEdit: false, aeroclub: null,
  }
  const battery = (id: number, status = 'ACTIVE', pilotIds = [7]) => ({
    id,
    pilots: pilotIds.map((pilotId) => ({ id: pilotId, name: pilotId === 7 ? pilot.name : otherPilot.name })),
    name: `Copy Battery ${id}`, cellCount: 3, capacity: 2200, cRating: null,
    chargeCRating: null, maxDischargeCRating: null, manufacturer: null, batteryType: null,
    cycles: null, purchaseDate: null, status, weightGrams: null,
    health: { score: null, status: 'UNKNOWN', trend: 'UNKNOWN' },
  })
  const copySource = {
    id: 60, pilotId: 7, airfieldId: 90, modelId: 70, modelImageUrl: '/api/models/70/image',
    batteryIds: [500, 501], takeoffAt: '2025-05-01T09:00:00Z', durationSeconds: 540,
    takeoffLandingCount: 2, event: 'Past incident', batteryConnectionMode: 'SERIES',
    purpose: 'TRAINING', weather: 'Clear skies', temperatureCelsius: 14.5, windSpeedKmh: 6.5,
    windGustKmh: 9.5, windDirectionDegrees: 180, airPressureHpa: 1013.25, humidityPercent: 55.5,
    sunDurationSeconds: 124, weatherCategory: 'CLOUDY', energyUsedWh: 30.5, fuelUsedMl: 5.5,
    motorRunTimeSeconds: 200,
  }

  const pageOf = <T,>(content: T[]) => ({
    ...emptyPage, content, totalElements: content.length, totalPages: content.length > 0 ? 1 : 0,
    empty: content.length === 0, numberOfElements: content.length,
  })

  function configureFlightOptions() {
    mocks.listPilots.mockResolvedValue(pageOf([otherPilot, pilot]))
    mocks.listModels.mockResolvedValue(pageOf([model, otherModel]))
    mocks.listAirfields.mockResolvedValue(pageOf([airfield]))
    mocks.listBatteries.mockResolvedValue(pageOf([
      battery(500), battery(501), battery(502, 'RETIRED'), battery(503, 'ACTIVE', [8]),
    ]))
  }

  function copyLastFlightCalls() {
    return mocks.listFlights.mock.calls.filter(([filters]) => filters?.size === 1)
  }

  function configureCopyLastFlight(source: unknown) {
    mocks.listFlights.mockImplementation((filters) =>
      filters?.size === 1
        ? Promise.resolve(pageOf(source ? [source] : []))
        : Promise.resolve(emptyPage))
  }

  function configureDeferredCopyLastFlight() {
    let resolve!: (value: unknown) => void
    let reject!: (cause: unknown) => void
    const promise = new Promise((resolvePromise, rejectPromise) => {
      resolve = resolvePromise
      reject = rejectPromise
    })
    mocks.listFlights.mockImplementation((filters) =>
      filters?.size === 1 ? promise : Promise.resolve(emptyPage))
    return { resolve, reject }
  }

  function mountFlightsWithEditor(attachToDocument = false) {
    identity.role = mocks.role
    const wrapper = mount(ResourceListView, {
      ...(attachToDocument ? { attachTo: document.body } : {}),
      global: {
        stubs: {
          RouterLink: { template: '<a><slot /></a>' },
          Teleport: true,
        },
      },
    })
    mounted.push(wrapper)
    return wrapper
  }

  async function settle(): Promise<void> {
    for (let index = 0; index < 6; index += 1) {
      await flushPromises()
      await nextTick()
    }
  }

  async function openFlightForm(wrapper: ReturnType<typeof mountFlightsWithEditor>, selectPilot = true) {
    await settle()
    await wrapper.get('.page-heading button.button-primary').trigger('click')
    await settle()
    if (selectPilot) {
      await wrapper.get('#flight-pilot').setValue('7')
      await settle()
    }
  }

  function copyLastFlightButton(wrapper: ReturnType<typeof mountFlightsWithEditor>) {
    return wrapper.get('.flight-copy button')
  }

  const toLocalInput = (iso: string) => new Date(
    Date.parse(iso) - new Date(iso).getTimezoneOffset() * 60_000,
  ).toISOString().slice(0, 16)

  async function mountWithRouter(path: string) {
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/flights', name: 'flights', component: { template: '<div />' }, meta: { resource: 'flights' } },
        { path: '/flights/:id', name: 'flight-detail', component: { template: '<div />' }, meta: { resource: 'flights' } },
      ],
    })
    await router.push(path)
    await router.isReady()
    identity.role = mocks.role
    const wrapper = mount(ResourceListView, {
      global: {
        plugins: [router],
        stubs: { RouterLink: { template: '<a><slot /></a>' }, Teleport: true },
      },
    })
    mounted.push(wrapper)
    return { router, wrapper }
  }

  it('sends no request on open or pilot change and sends one exact query on Copy last flight activation', async () => {
    mocks.role = 'ADMIN'
    configureFlightOptions()
    configureCopyLastFlight(copySource)
    const wrapper = mountFlightsWithEditor()
    await openFlightForm(wrapper)
    expect(copyLastFlightCalls()).toHaveLength(0)
    expect(mocks.listFlights).toHaveBeenCalledTimes(1)

    await copyLastFlightButton(wrapper).trigger('click')
    await settle()

    expect(copyLastFlightCalls()).toHaveLength(1)
    expect(mocks.listFlights).toHaveBeenLastCalledWith({
      pilotId: 7, sort: 'takeoffAt', order: 'desc', page: 0, size: 1,
    })
    expect(mocks.createFlight).not.toHaveBeenCalled()
  })

  it('sends no request and shows Select a pilot first when no pilot is selected', async () => {
    mocks.role = 'ADMIN'
    configureFlightOptions()
    configureCopyLastFlight(copySource)
    const wrapper = mountFlightsWithEditor()
    await openFlightForm(wrapper, false)
    await wrapper.get('#flight-duration').setValue('777')
    await copyLastFlightButton(wrapper).trigger('click')
    await settle()

    expect(copyLastFlightCalls()).toHaveLength(0)
    expect(wrapper.text()).toContain('Select a pilot first.')
    expect((wrapper.get('#flight-duration').element as HTMLInputElement).value).toBe('777')
  })

  it('keeps the draft and shows No previous flight to copy for an empty response', async () => {
    mocks.role = 'ADMIN'
    configureFlightOptions()
    configureCopyLastFlight(null)
    const wrapper = mountFlightsWithEditor()
    await openFlightForm(wrapper)
    await wrapper.get('#flight-duration').setValue('777')
    await wrapper.get('#flight-event').setValue('Keep this draft')
    await copyLastFlightButton(wrapper).trigger('click')
    await settle()

    expect(wrapper.text()).toContain('No previous flight to copy.')
    expect((wrapper.get('#flight-duration').element as HTMLInputElement).value).toBe('777')
    expect((wrapper.get('#flight-event').element as HTMLInputElement).value).toBe('Keep this draft')
    expect((wrapper.get('#flight-model').element as HTMLSelectElement).value).toBe('0')
  })

  it('keeps the draft and shows the server error in an alert when the copy request fails', async () => {
    mocks.role = 'ADMIN'
    configureFlightOptions()
    mocks.listFlights.mockImplementation((filters) =>
      filters?.size === 1
        ? Promise.reject(new ApiError(503, 'Copy source unavailable'))
        : Promise.resolve(emptyPage))
    const wrapper = mountFlightsWithEditor()
    await openFlightForm(wrapper)
    await wrapper.get('#flight-duration').setValue('777')
    await wrapper.get('#flight-event').setValue('Keep this draft')
    await copyLastFlightButton(wrapper).trigger('click')
    await settle()

    expect(wrapper.get('.flight-copy [role="alert"]').text()).toContain('Copy source unavailable')
    expect((wrapper.get('#flight-duration').element as HTMLInputElement).value).toBe('777')
    expect((wrapper.get('#flight-event').element as HTMLInputElement).value).toBe('Keep this draft')
    expect(mocks.createFlight).not.toHaveBeenCalled()
  })

  it('fills the draft, focuses the button, disables only itself while pending, never submits, and saves one reviewed POST', async () => {
    mocks.role = 'ADMIN'
    configureFlightOptions()
    mocks.createFlight.mockResolvedValue({ id: 61 })
    const pending = configureDeferredCopyLastFlight()
    const wrapper = mountFlightsWithEditor(true)
    await openFlightForm(wrapper)
    await wrapper.get('#flight-event').setValue('Current draft event')
    await copyLastFlightButton(wrapper).trigger('click')
    await settle()

    expect((copyLastFlightButton(wrapper).element as HTMLButtonElement).disabled).toBe(true)
    expect((wrapper.get('#flight-duration').element as HTMLInputElement).disabled).toBe(false)
    pending.resolve(pageOf([copySource]))
    await settle()

    expect((copyLastFlightButton(wrapper).element as HTMLButtonElement).disabled).toBe(false)
    expect((wrapper.get('#flight-pilot').element as HTMLSelectElement).value).toBe('7')
    expect((wrapper.get('#flight-model').element as HTMLSelectElement).value).toBe('70')
    expect((wrapper.get('#flight-airfield').element as HTMLSelectElement).value).toBe('90')
    expect((wrapper.get('#flight-batteries').element as HTMLSelectElement).selectedOptions)
      .toHaveLength(2)
    expect([...(wrapper.get('#flight-batteries').element as HTMLSelectElement).selectedOptions]
      .map((option) => option.value)).toEqual(['500', '501'])
    expect((wrapper.get('#flight-connection-mode').element as HTMLSelectElement).value).toBe('SERIES')
    const draftTakeoff = (wrapper.get('#flight-takeoff').element as HTMLInputElement).value
    expect(draftTakeoff).toMatch(/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}$/u)
    expect(draftTakeoff).not.toBe(toLocalInput(copySource.takeoffAt))
    expect((wrapper.get('#flight-duration').element as HTMLInputElement).value).toBe('540')
    expect((wrapper.get('#flight-takeoff-landing-count').element as HTMLInputElement).value).toBe('2')
    expect((wrapper.get('#flight-event').element as HTMLInputElement).value).toBe('')
    expect((wrapper.get('#flight-purpose').element as HTMLSelectElement).value).toBe('TRAINING')
    expect((wrapper.get('#flight-weather').element as HTMLInputElement).value).toBe('Clear skies')
    expect((wrapper.get('#flight-temperature').element as HTMLInputElement).value).toBe('14.5')
    expect((wrapper.get('#flight-wind-speed').element as HTMLInputElement).value).toBe('6.5')
    expect((wrapper.get('#flight-wind-gust').element as HTMLInputElement).value).toBe('9.5')
    expect((wrapper.get('#flight-wind-direction').element as HTMLInputElement).value).toBe('180')
    expect((wrapper.get('#flight-air-pressure').element as HTMLInputElement).value).toBe('1013.25')
    expect((wrapper.get('#flight-humidity').element as HTMLInputElement).value).toBe('55.5')
    expect((wrapper.get('#flight-sun-duration').element as HTMLInputElement).value).toBe('124')
    expect((wrapper.get('#flight-weather-category').element as HTMLSelectElement).value).toBe('CLOUDY')
    expect((wrapper.get('#flight-energy-used').element as HTMLInputElement).value).toBe('30.5')
    expect((wrapper.get('#flight-fuel-used').element as HTMLInputElement).value).toBe('5.5')
    expect((wrapper.get('#flight-motor-run-time').element as HTMLInputElement).value).toBe('200')
    expect(wrapper.get('.flight-copy [role="status"]').text()).toBe(
      'Copied the flight. Review the draft before saving.',
    )
    expect(document.activeElement).toBe(copyLastFlightButton(wrapper).element)
    expect(mocks.createFlight).not.toHaveBeenCalled()

    await wrapper.get('#flight-weather').setValue('Changed weather')
    await wrapper.get('form.modal-body').trigger('submit')
    await settle()

    expect(mocks.createFlight).toHaveBeenCalledTimes(1)
    expect(mocks.createFlight).toHaveBeenCalledWith({
      pilotId: 7,
      modelId: 70,
      airfieldId: 90,
      batteryIds: [500, 501],
      takeoffAt: new Date(draftTakeoff).toISOString(),
      durationSeconds: 540,
      takeoffLandingCount: 2,
      event: undefined,
      batteryConnectionMode: 'SERIES',
      purpose: 'TRAINING',
      weather: 'Changed weather',
      temperatureCelsius: 14.5,
      windSpeedKmh: 6.5,
      windGustKmh: 9.5,
      windDirectionDegrees: 180,
      airPressureHpa: 1013.25,
      humidityPercent: 55.5,
      sunDurationSeconds: 124,
      weatherCategory: 'CLOUDY',
      energyUsedWh: 30.5,
      fuelUsedMl: 5.5,
      motorRunTimeSeconds: 200,
    })
  })

  it('ignores a stale copy result after the pilot changes or the form closes', async () => {
    mocks.role = 'ADMIN'
    configureFlightOptions()
    const pilotChangePending = configureDeferredCopyLastFlight()
    const first = mountFlightsWithEditor()
    await openFlightForm(first)
    await copyLastFlightButton(first).trigger('click')
    await settle()
    await first.get('#flight-pilot').setValue('8')
    await settle()
    pilotChangePending.resolve(pageOf([copySource]))
    await settle()

    expect((first.get('#flight-duration').element as HTMLInputElement).value).toBe('300')
    expect((first.get('#flight-model').element as HTMLSelectElement).value).toBe('0')
    expect(first.text()).not.toContain('Copied the flight.')

    const closePending = configureDeferredCopyLastFlight()
    const second = mountFlightsWithEditor()
    await openFlightForm(second)
    await copyLastFlightButton(second).trigger('click')
    await settle()
    await second.get('form.modal-body .form-actions button.button-secondary').trigger('click')
    await settle()
    expect(second.find('form.modal-body').exists()).toBe(false)
    await openFlightForm(second)
    await second.get('#flight-duration').setValue('777')
    await settle()
    closePending.resolve(pageOf([copySource]))
    await settle()

    expect((second.get('#flight-duration').element as HTMLInputElement).value).toBe('777')
    expect((second.get('#flight-model').element as HTMLSelectElement).value).toBe('0')
    expect((second.get('#flight-takeoff-landing-count').element as HTMLInputElement).value).toBe('1')
    expect(second.find('.flight-copy [role="status"]').exists()).toBe(false)
    expect(second.text()).not.toContain('Copied the flight.')
  })

  it('fetches a copyFrom flight with the real router, opens the prefilled Add form for its actual pilot, and clears the query', async () => {
    mocks.role = 'ADMIN'
    configureFlightOptions()
    mocks.getFlight.mockResolvedValue(copySource)
    const { router, wrapper } = await mountWithRouter('/flights?copyFrom=60')
    await settle()

    expect(mocks.getFlight).toHaveBeenCalledTimes(1)
    expect(mocks.getFlight).toHaveBeenCalledWith(60)
    expect((wrapper.get('#flight-pilot').element as HTMLSelectElement).value).toBe('7')
    expect((wrapper.get('#flight-model').element as HTMLSelectElement).value).toBe('70')
    expect((wrapper.get('#flight-airfield').element as HTMLSelectElement).value).toBe('90')
    expect([...(wrapper.get('#flight-batteries').element as HTMLSelectElement).selectedOptions]
      .map((option) => option.value)).toEqual(['500', '501'])
    expect((wrapper.get('#flight-connection-mode').element as HTMLSelectElement).value).toBe('SERIES')
    expect((wrapper.get('#flight-duration').element as HTMLInputElement).value).toBe('540')
    expect((wrapper.get('#flight-takeoff-landing-count').element as HTMLInputElement).value).toBe('2')
    expect((wrapper.get('#flight-event').element as HTMLInputElement).value).toBe('')
    expect((wrapper.get('#flight-purpose').element as HTMLSelectElement).value).toBe('TRAINING')
    expect((wrapper.get('#flight-weather').element as HTMLInputElement).value).toBe('Clear skies')
    expect((wrapper.get('#flight-temperature').element as HTMLInputElement).value).toBe('14.5')
    expect((wrapper.get('#flight-wind-direction').element as HTMLInputElement).value).toBe('180')
    expect((wrapper.get('#flight-motor-run-time').element as HTMLInputElement).value).toBe('200')
    expect(wrapper.get('.flight-copy [role="status"]').text()).toBe(
      'Copied the flight. Review the draft before saving.',
    )
    expect(router.currentRoute.value.query.copyFrom).toBeUndefined()
    expect(router.currentRoute.value.fullPath).toBe('/flights')
    expect(mocks.createFlight).not.toHaveBeenCalled()
  })

  it('ignores invalid copyFrom query text and leaves the register unchanged', async () => {
    mocks.role = 'ADMIN'
    configureFlightOptions()
    for (const value of ['abc', '0', '-3', '1.5', '']) {
      const { router, wrapper } = await mountWithRouter(`/flights?copyFrom=${encodeURIComponent(value)}`)
      await settle()
      expect(mocks.getFlight, value).not.toHaveBeenCalled()
      expect(wrapper.find('#flight-pilot').exists(), value).toBe(false)
      expect(router.currentRoute.value.query.copyFrom, value).toBe(value)
      expect(mocks.listFlights, value).toHaveBeenCalledTimes(1)
      wrapper.unmount()
      mounted.splice(mounted.indexOf(wrapper), 1)
      mocks.getFlight.mockClear()
      mocks.listFlights.mockClear()
    }
  })

  it('shows a copyFrom read failure without opening the form', async () => {
    mocks.role = 'ADMIN'
    configureFlightOptions()
    mocks.getFlight.mockRejectedValue(new ApiError(404, 'Flight not found'))
    const { router, wrapper } = await mountWithRouter('/flights?copyFrom=60')
    await settle()

    expect(mocks.getFlight).toHaveBeenCalledWith(60)
    expect(wrapper.get('.copy-from-error').text()).toContain('Flight not found')
    expect(wrapper.find('#flight-pilot').exists()).toBe(false)
    expect(router.currentRoute.value.query.copyFrom).toBe('60')
  })

  it('keeps the prefilled form open after a fullPath-keyed layout remount clears copyFrom', async () => {
    mocks.role = 'ADMIN'
    configureFlightOptions()
    mocks.getFlight.mockResolvedValue(copySource)
    const KeyedLayout = defineComponent({
      components: { RouterView },
      template: '<RouterView v-slot="{ Component, route }"><component :is="Component" :key="route.fullPath" /></RouterView>',
    })
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/flights', name: 'flights', component: ResourceListView, meta: { resource: 'flights' } },
        { path: '/flights/:id', name: 'flight-detail', component: { template: '<div />' }, meta: { resource: 'flights' } },
      ],
    })
    await router.push('/flights?copyFrom=60')
    await router.isReady()
    identity.role = mocks.role
    const wrapper = mount(KeyedLayout, {
      global: {
        plugins: [router],
        stubs: { RouterLink: { template: '<a><slot /></a>' }, Teleport: true },
      },
    })
    mounted.push(wrapper)
    await settle()

    expect(mocks.getFlight).toHaveBeenCalledWith(60)
    expect(router.currentRoute.value.query.copyFrom).toBeUndefined()
    expect(router.currentRoute.value.fullPath).toBe('/flights')
    expect((wrapper.get('#flight-pilot').element as HTMLSelectElement).value).toBe('7')
    expect((wrapper.get('#flight-model').element as HTMLSelectElement).value).toBe('70')
    expect((wrapper.get('#flight-airfield').element as HTMLSelectElement).value).toBe('90')
    expect((wrapper.get('#flight-duration').element as HTMLInputElement).value).toBe('540')
    expect(wrapper.get('.flight-copy [role="status"]').text()).toBe(
      'Copied the flight. Review the draft before saving.',
    )
  })
})


describe('flight weather backfill register', () => {
  function backfillButton(wrapper: ReturnType<typeof trackedMount>) {
    return wrapper.findAll('button').find((button) => button.text().trim() === 'Fill missing flight weather')
  }

  function dialog(wrapper: ReturnType<typeof trackedMount>) {
    return wrapper.find('[role="alertdialog"]')
  }

  function dialogButton(wrapper: ReturnType<typeof trackedMount>, label: string) {
    return dialog(wrapper).findAll('button').find((button) => button.text().trim() === label)
  }

  function openDialog(wrapper: ReturnType<typeof trackedMount>) {
    return backfillButton(wrapper)!.trigger('click')
  }

  function deferredWithReject<T>() {
    let resolve!: (value: T) => void
    let reject!: (cause: unknown) => void
    const promise = new Promise<T>((resolvePromise, rejectPromise) => {
      resolve = resolvePromise
      reject = rejectPromise
    })
    return { promise, resolve, reject }
  }

  async function settle(): Promise<void> {
    await flushPromises()
    await nextTick()
    await flushPromises()
  }

  it('renders the ADMIN-only button beside Add Flight and hides it for PILOT and VIEWER', async () => {
    mocks.role = 'ADMIN'
    const admin = trackedMount()
    await settle()
    expect(backfillButton(admin)?.text().trim()).toBe('Fill missing flight weather')
    expect(admin.get('.page-heading button.button-primary').text()).toContain('Add flight')
    admin.unmount()
    mounted.splice(mounted.indexOf(admin), 1)

    for (const role of ['PILOT', 'VIEWER']) {
      mocks.role = role
      const wrapper = trackedMount()
      await settle()
      expect(backfillButton(wrapper), role).toBeUndefined()
      wrapper.unmount()
      mounted.splice(mounted.indexOf(wrapper), 1)
    }

    mocks.role = 'ADMIN'
    route.meta.resource = 'pilots'
    route.fullPath = '/pilots'
    const pilots = trackedMount()
    await settle()
    expect(backfillButton(pilots)).toBeUndefined()
  })

  it('sends one preview request, disables the trigger while pending, and shows the zero-count message without an apply request', async () => {
    mocks.role = 'ADMIN'
    const preview = deferredWithReject<{ eligibleFlightCount: number }>()
    mocks.backfillPreview.mockReturnValue(preview.promise)
    const wrapper = trackedMount()
    await settle()
    const loadCalls = mocks.listFlights.mock.calls.length
    const queryBefore = { ...route.query }

    await openDialog(wrapper)
    await nextTick()
    expect(mocks.backfillPreview).toHaveBeenCalledTimes(1)
    const trigger = backfillButton(wrapper)!
    expect(trigger.attributes('disabled')).toBeDefined()
    expect(trigger.attributes('aria-busy')).toBe('true')
    expect(dialog(wrapper).exists()).toBe(false)

    preview.resolve({ eligibleFlightCount: 0 })
    await settle()

    expect(trigger.attributes('disabled')).toBeUndefined()
    expect(trigger.attributes('aria-busy')).toBeUndefined()
    expect(wrapper.get('[role="status"]').text()).toBe('No flights are missing weather values.')
    expect(dialog(wrapper).exists()).toBe(false)
    expect(mocks.backfill).not.toHaveBeenCalled()
    expect(mocks.listFlights).toHaveBeenCalledTimes(loadCalls)
    expect(route.query).toEqual(queryBefore)
  })

  it('opens the alertdialog for a positive count with Cancel focused, traps Tab, and cancels without an apply request', async () => {
    mocks.role = 'ADMIN'
    mocks.backfillPreview.mockResolvedValue({ eligibleFlightCount: 2 })
    const wrapper = trackedMount(true)
    await settle()
    const trigger = backfillButton(wrapper)!

    await openDialog(wrapper)
    await settle()

    const panel = dialog(wrapper)
    expect(panel.exists()).toBe(true)
    expect(panel.attributes('role')).toBe('alertdialog')
    expect(panel.attributes('aria-modal')).toBe('true')
    const titleId = panel.attributes('aria-labelledby')
    const descriptionId = panel.attributes('aria-describedby')
    expect(titleId).toBeTruthy()
    expect(descriptionId).toBeTruthy()
    expect(wrapper.get(`#${titleId}`).text()).toBe('Fill missing flight weather?')
    expect(wrapper.get(`#${descriptionId}`).text()).toBe(
      'Fill missing weather values for 2 flights? The backend requests a weather suggestion for each flight, '
      + 'fills only null fields, and keeps existing values unchanged. The Geosphere service is rate-limited, so '
      + 'the run can stop early and leave some flights unchanged.')
    const cancel = dialogButton(wrapper, 'Cancel')!
    const confirm = dialogButton(wrapper, 'Fill weather values')!
    expect(cancel).toBeDefined()
    expect(confirm).toBeDefined()
    expect(document.activeElement).toBe(cancel.element)

    ;(confirm.element as HTMLButtonElement).focus()
    await panel.trigger('keydown', { key: 'Tab' })
    expect(document.activeElement).toBe(cancel.element)
    ;(cancel.element as HTMLButtonElement).focus()
    await panel.trigger('keydown', { key: 'Tab', shiftKey: true })
    expect(document.activeElement).toBe(confirm.element)

    await cancel.trigger('click')
    await settle()
    expect(dialog(wrapper).exists()).toBe(false)
    expect(document.activeElement).toBe(trigger.element)
    expect(mocks.backfill).not.toHaveBeenCalled()

    await openDialog(wrapper)
    await settle()
    await dialog(wrapper).trigger('keydown', { key: 'Escape' })
    await settle()
    expect(dialog(wrapper).exists()).toBe(false)
    expect(document.activeElement).toBe(trigger.element)

    await openDialog(wrapper)
    await settle()
    await wrapper.get('.weather-backfill-backdrop').trigger('click')
    await settle()
    expect(dialog(wrapper).exists()).toBe(false)
    expect(document.activeElement).toBe(trigger.element)
    expect(mocks.backfill).not.toHaveBeenCalled()
  })

  it('sends one apply request, disables both dialog buttons while pending, and keeps the register unchanged on success', async () => {
    mocks.role = 'ADMIN'
    route.query = { pilotId: '7', page: '1', sort: 'takeoffAt', order: 'asc' }
    route.fullPath = '/flights?pilotId=7&page=1&sort=takeoffAt&order=asc'
    const row = {
      id: 44, pilotId: 7, modelId: 70, airfieldId: 90, modelImageUrl: '', batteryIds: [1],
      takeoffAt: '2025-05-01T09:00:00Z', durationSeconds: 540, takeoffLandingCount: 1,
      event: 'Keep this row', batteryConnectionMode: null, purpose: null, weather: null,
      temperatureCelsius: null, windSpeedKmh: null, windGustKmh: null, windDirectionDegrees: null,
      airPressureHpa: null, humidityPercent: null, sunDurationSeconds: null, energyUsedWh: null,
      fuelUsedMl: null, motorRunTimeSeconds: null,
    }
    mocks.listFlights.mockResolvedValue({
      ...emptyPage, content: [row], totalElements: 21, totalPages: 2, number: 1, size: 20,
      first: false, last: false, empty: false, numberOfElements: 1,
    })
    const apply = deferredWithReject<{
      candidateCount: number; attemptedCount: number; updatedCount: number; skippedCount: number
      rateLimited: boolean
    }>()
    mocks.backfillPreview.mockResolvedValue({ eligibleFlightCount: 2 })
    mocks.backfill.mockReturnValueOnce(apply.promise)
    const wrapper = trackedMount(true)
    await settle()
    const trigger = backfillButton(wrapper)!
    const loadCalls = mocks.listFlights.mock.calls.length
    const queryBefore = { ...route.query }
    const rowBefore = wrapper.get('.data-table tbody tr').text()
    expect((wrapper.get('select[aria-label="Filter by pilot"]').element as HTMLSelectElement).value).toBe('7')

    await openDialog(wrapper)
    await settle()
    await dialogButton(wrapper, 'Fill weather values')!.trigger('click')
    await nextTick()

    expect(mocks.backfill).toHaveBeenCalledTimes(1)
    const panel = dialog(wrapper)
    expect(panel.attributes('aria-busy')).toBe('true')
    expect(dialogButton(wrapper, 'Cancel')!.attributes('disabled')).toBeDefined()
    expect(dialogButton(wrapper, 'Fill weather values')!.attributes('disabled')).toBeDefined()
    expect(panel.exists()).toBe(true)

    apply.resolve({ candidateCount: 2, attemptedCount: 2, updatedCount: 1, skippedCount: 1, rateLimited: false })
    await settle()

    expect(dialog(wrapper).exists()).toBe(false)
    expect(wrapper.get('[role="status"]').text()).toBe('Updated 1 of 2 flights; 1 flights had no suggestion.')
    expect(document.activeElement).toBe(trigger.element)
    expect(mocks.listFlights).toHaveBeenCalledTimes(loadCalls)
    expect(route.query).toEqual(queryBefore)
    expect((wrapper.get('select[aria-label="Filter by pilot"]').element as HTMLSelectElement).value).toBe('7')
    expect(wrapper.get('.data-table tbody tr').text()).toBe(rowBefore)
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)

    mocks.backfillPreview.mockResolvedValue({ eligibleFlightCount: 3 })
    mocks.backfill.mockResolvedValueOnce({
      candidateCount: 3, attemptedCount: 2, updatedCount: 1, skippedCount: 1, rateLimited: true,
    })
    await openDialog(wrapper)
    await settle()
    await dialogButton(wrapper, 'Fill weather values')!.trigger('click')
    await settle()
    expect(wrapper.get('[role="status"]').text()).toBe(
      'Updated 1 of 3 flights; 1 flights had no suggestion. The weather service rate limit stopped the run; '
      + 'retry later for the remaining flights.')
    expect(dialog(wrapper).exists()).toBe(false)
    expect(document.activeElement).toBe(trigger.element)
  })

  it('keeps the dialog open with the server alert on apply failure and keeps focus inside the dialog', async () => {
    mocks.role = 'ADMIN'
    mocks.backfillPreview.mockResolvedValue({ eligibleFlightCount: 1 })
    mocks.backfill.mockRejectedValueOnce(new ApiError(500, 'Weather backfill failed.'))
    const wrapper = trackedMount(true)
    await settle()
    await openDialog(wrapper)
    await settle()

    await dialogButton(wrapper, 'Fill weather values')!.trigger('click')
    await settle()

    expect(dialog(wrapper).exists()).toBe(true)
    expect(dialog(wrapper).get('[role="alert"]').text()).toBe('Weather backfill failed.')
    expect(dialogButton(wrapper, 'Cancel')!.attributes('disabled')).toBeUndefined()
    expect(dialogButton(wrapper, 'Fill weather values')!.attributes('disabled')).toBeUndefined()
    expect(document.activeElement).toBe(dialogButton(wrapper, 'Cancel')!.element)
  })

  it('shows a preview failure in the page alert and leaves the register unchanged', async () => {
    mocks.role = 'ADMIN'
    mocks.backfillPreview.mockRejectedValueOnce(new ApiError(500, 'Preview failed.'))
    const wrapper = trackedMount()
    await settle()
    const loadCalls = mocks.listFlights.mock.calls.length
    const queryBefore = { ...route.query }

    await openDialog(wrapper)
    await settle()

    expect(wrapper.get('[role="alert"]').text()).toBe('Preview failed.')
    expect(dialog(wrapper).exists()).toBe(false)
    expect(mocks.backfill).not.toHaveBeenCalled()
    expect(mocks.listFlights).toHaveBeenCalledTimes(loadCalls)
    expect(route.query).toEqual(queryBefore)
  })

  it('ignores stale preview and apply responses after leaving the Flights register', async () => {
    mocks.role = 'ADMIN'
    const preview = deferredWithReject<{ eligibleFlightCount: number }>()
    mocks.backfillPreview.mockReturnValueOnce(preview.promise)
    const wrapper = trackedMount()
    await settle()

    await openDialog(wrapper)
    await nextTick()
    route.meta.resource = 'pilots'
    route.fullPath = '/pilots'
    await nextTick()
    preview.resolve({ eligibleFlightCount: 2 })
    await settle()
    expect(wrapper.find('[role="alertdialog"]').exists()).toBe(false)
    expect(wrapper.find('[role="status"]').exists()).toBe(false)

    route.meta.resource = 'flights'
    route.fullPath = '/flights'
    mocks.backfillPreview.mockResolvedValueOnce({ eligibleFlightCount: 2 })
    const apply = deferredWithReject<{
      candidateCount: number; attemptedCount: number; updatedCount: number; skippedCount: number
      rateLimited: boolean
    }>()
    mocks.backfill.mockReturnValueOnce(apply.promise)
    await settle()
    await openDialog(wrapper)
    await settle()
    await dialogButton(wrapper, 'Fill weather values')!.trigger('click')
    await nextTick()
    route.meta.resource = 'batteries'
    route.fullPath = '/batteries'
    await nextTick()
    apply.resolve({ candidateCount: 2, attemptedCount: 2, updatedCount: 2, skippedCount: 0, rateLimited: false })
    await settle()
    expect(wrapper.find('[role="alertdialog"]').exists()).toBe(false)
    expect(wrapper.find('[role="status"]').exists()).toBe(false)
  })
})

describe('saved-view register control', () => {
  const savedViewKinds = {
    pilots: 'PILOTS', models: 'MODELS', airfields: 'AIRFIELDS', flights: 'FLIGHTS', batteries: 'BATTERIES',
  } as const

  it('shows the saved-view control for every supported register and maps its kind', async () => {
    mocks.role = 'ADMIN'
    for (const [resource, kind] of Object.entries(savedViewKinds)) {
      route.meta.resource = resource
      route.query = {}
      route.fullPath = `/${resource}`
      mocks.listSavedViews.mockClear()
      const wrapper = trackedMount()
      await flushPromises()
      const control = wrapper.get('section[role="group"][aria-label="Saved views"]')
      expect(control.find('#saved-view-select').exists()).toBe(true)
      expect(control.find('#saved-view-name').exists()).toBe(true)
      expect(control.findAll('button').map((item) => item.text().trim()))
        .toEqual(['Apply view', 'Delete view', 'Save view'])
      expect(mocks.listSavedViews.mock.calls[0]).toEqual([kind, 0])
      wrapper.unmount()
      mounted.splice(mounted.indexOf(wrapper), 1)
    }
  })

  it('hides the control in the battery Health view and the airfield Map view while keeping the map overview', async () => {
    mocks.role = 'ADMIN'
    route.meta.resource = 'batteries'
    route.fullPath = '/batteries'
    const batteryWrapper = trackedMount()
    await flushPromises()
    expect(batteryWrapper.find('[aria-label="Saved views"]').exists()).toBe(true)
    const health = batteryWrapper.findAll('button').find((item) => item.text().trim() === 'Health')!
    await health.trigger('click')
    await flushPromises()
    expect(batteryWrapper.find('[aria-label="Saved views"]').exists()).toBe(false)
    batteryWrapper.unmount()
    mounted.splice(mounted.indexOf(batteryWrapper), 1)

    route.meta.resource = 'airfields'
    route.fullPath = '/airfields'
    route.query = {}
    const airfieldWrapper = trackedMount()
    await flushPromises()
    expect(airfieldWrapper.find('[aria-label="Saved views"]').exists()).toBe(true)
    const map = airfieldWrapper.findAll('button').find((item) => item.text().trim() === 'Map')!
    await map.trigger('click')
    await flushPromises()
    expect(airfieldWrapper.find('.airfield-overview').exists()).toBe(true)
    expect(airfieldWrapper.find('form[role="search"][aria-label="Search airfields"]').exists()).toBe(false)
    expect(airfieldWrapper.find('[aria-label="Saved views"]').exists()).toBe(false)
    const list = airfieldWrapper.findAll('button').find((item) => item.text().trim() === 'List')!
    await list.trigger('click')
    await flushPromises()
    expect(airfieldWrapper.find('[aria-label="Saved views"]').exists()).toBe(true)
  })

  it('applies a saved register view by replacing the route query and loading the saved filters once at page zero', async () => {
    mocks.role = 'ADMIN'
    mocks.listSavedViews.mockResolvedValue({
      ...emptyPage,
      content: [{
        id: 1, kind: 'PILOTS', name: 'Saved search',
        filters: { search: 'Alpha', sort: 'flightCount', order: 'desc' },
      }],
      totalElements: 1,
      totalPages: 1,
    })
    mocks.listPilots.mockResolvedValue({ ...emptyPage, totalElements: 0, totalPages: 0 })
    const KeyedLayout = defineComponent({
      components: { RouterView },
      template: '<RouterView v-slot="{ Component, route }"><component :is="Component" :key="route.fullPath" /></RouterView>',
    })
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/pilots', name: 'pilots', component: ResourceListView, meta: { resource: 'pilots' } },
        { path: '/pilots/:id', name: 'pilot-detail', component: { template: '<div />' }, meta: { resource: 'pilots' } },
      ],
    })
    await router.push('/pilots?page=2&search=Old&unrelated=1')
    await router.isReady()
    identity.role = 'ADMIN'
    const wrapper = mount(KeyedLayout, {
      global: {
        plugins: [router],
        stubs: {
          RouterLink: { template: '<a><slot /></a>' },
          ResourceEditor: { props: ['open'], template: '<div class="resource-editor-stub" />' },
        },
      },
    })
    mounted.push(wrapper)
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenCalledTimes(1)
    expect(mocks.listSavedViews).toHaveBeenCalledTimes(1)
    mocks.listPilots.mockClear()

    await wrapper.get('#saved-view-select').setValue('1')
    const apply = wrapper.findAll('button').find((item) => item.text().trim() === 'Apply view')!
    await apply.trigger('click')
    for (let index = 0; index < 6; index += 1) {
      await flushPromises()
      await nextTick()
    }

    expect(router.currentRoute.value.query).toEqual({
      search: 'Alpha', sort: 'flightCount', order: 'desc',
    })
    expect(router.currentRoute.value.query.page).toBeUndefined()
    expect(router.currentRoute.value.query.unrelated).toBeUndefined()
    expect(mocks.listPilots).toHaveBeenCalledTimes(1)
    expect(mocks.listPilots).toHaveBeenCalledWith(0, 20, {
      search: 'Alpha', sort: 'flightCount', order: 'desc',
    })
    expect(mocks.listSavedViews).toHaveBeenCalledTimes(1)
    expect((wrapper.get('#saved-view-select').element as HTMLSelectElement).value).toBe('1')
  })

  it('keeps no page-level horizontal overflow with the saved-view control at 1280x900 and 390x844', async () => {
    mocks.role = 'ADMIN'
    const originalWidth = window.innerWidth
    const originalHeight = window.innerHeight
    try {
      for (const resource of Object.keys(savedViewKinds)) {
        route.meta.resource = resource
        route.query = {}
        route.fullPath = `/${resource}`
        for (const geometry of [{ width: 1280, height: 900 }, { width: 390, height: 844 }]) {
          Object.defineProperty(window, 'innerWidth', { configurable: true, value: geometry.width })
          Object.defineProperty(window, 'innerHeight', { configurable: true, value: geometry.height })
          const wrapper = trackedMount(true)
          await flushPromises()
          expect(wrapper.find('section[role="group"][aria-label="Saved views"]').exists()).toBe(true)
          expect(document.documentElement.scrollWidth).toBeLessThanOrEqual(geometry.width + 1)
          expect(document.body.scrollWidth).toBeLessThanOrEqual(geometry.width + 1)
          wrapper.unmount()
          mounted.splice(mounted.indexOf(wrapper), 1)
        }
      }
    } finally {
      Object.defineProperty(window, 'innerWidth', { configurable: true, value: originalWidth })
      Object.defineProperty(window, 'innerHeight', { configurable: true, value: originalHeight })
    }
  })
})
