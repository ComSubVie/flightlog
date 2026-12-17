import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { reactive } from 'vue'

const mocks = vi.hoisted(() => ({
  listFlights: vi.fn(),
  listPilots: vi.fn(),
  listModels: vi.fn(),
  listAirfields: vi.fn(),
  listBatteries: vi.fn(),
  pilotImage: vi.fn(),
  modelImage: vi.fn(),
  listFlightReferences: vi.fn(),
  exportFlights: vi.fn(),
  previewFlightImport: vi.fn(),
  importFlightHistory: vi.fn(),
  role: 'VIEWER',
  route: { meta: { resource: 'flights' }, query: {} as Record<string, string>, fullPath: '/flights' },
  replace: vi.fn(),
}))

vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-router')>()
  return {
    ...actual,
    useRoute: () => route,
    useRouter: () => ({ replace: mocks.replace }),
  }
})

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    flights: { list: mocks.listFlights },
    pilots: { list: mocks.listPilots, image: mocks.pilotImage },
    models: { list: mocks.listModels, image: mocks.modelImage },
    airfields: { list: mocks.listAirfields },
    batteries: { list: mocks.listBatteries },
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
        ResourceEditor: true,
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
  mocks.listPilots.mockReset().mockResolvedValue({
    ...emptyPage,
    content: [{ id: 7, name: 'Synthetic pilot', imageUrl: '/api/pilots/7/image' }],
    totalElements: 1,
    totalPages: 1,
  })
  mocks.listModels.mockReset().mockResolvedValue(emptyPage)
  mocks.listAirfields.mockReset().mockResolvedValue(emptyPage)
  mocks.listBatteries.mockReset().mockResolvedValue(emptyPage)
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
})

describe('battery metadata register', () => {
  it('shows independent ratings, unknown maximum and zero lifetime cycles', async () => {
    route.meta.resource = 'batteries'
    route.fullPath = '/batteries'
    mocks.listBatteries.mockResolvedValue({ ...emptyPage, totalElements: 1, totalPages: 1,
      content: [{ id: 12, pilots: [{ id: 7, name: 'Synthetic pilot' }, { id: 8, name: 'Shared Pilot' }], name: 'Distinct pack', cellCount: 3, capacity: 2200,
        cRating: 45, chargeCRating: 2, maxDischargeCRating: null, manufacturer: null,
        batteryType: null, purchaseDate: null, weightGrams: null, cycles: 0, status: 'ACTIVE' }] })
    const wrapper = trackedMount()
    await flushPromises()
    expect(wrapper.text()).toContain('Distinct pack')
    expect(wrapper.text()).toContain('Synthetic pilot, Shared Pilot')
    expect(wrapper.text()).toContain('Continuous discharge (C): 45')
    expect(wrapper.text()).toContain('Charge (C): 2')
    expect(wrapper.text()).toContain('Maximum discharge (C): Unknown')
    expect(wrapper.text()).toContain('0')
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
    expect(wrapper.findAll('.filter-row input.filter-input')).toHaveLength(2)
    expect(wrapper.find('button.filter-apply').exists()).toBe(true)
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
    await wrapper.get('button.filter-apply').trigger('click')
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
