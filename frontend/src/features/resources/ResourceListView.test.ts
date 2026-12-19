import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { reactive } from 'vue'

const mocks = vi.hoisted(() => ({
  listFlights: vi.fn(),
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
    batteries: { list: mocks.listBatteries, health: mocks.health },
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

  it('shows the HEALTH column in the required position with exact health text', async () => {
    route.meta.resource = 'batteries'
    route.fullPath = '/batteries'
    mocks.role = 'ADMIN'
    const healthRows = [
      [1, 'Good pack', { score: 86, status: 'GOOD', trend: 'STABLE' }, 'Good · 86 · Stable'],
      [2, 'Fair pack', { score: 65, status: 'FAIR', trend: 'DECLINING' }, 'Fair · 65 · Declining'],
      [3, 'Poor pack', { score: 0, status: 'POOR', trend: 'IMPROVING' }, 'Poor · 0 · Improving'],
      [4, 'Unknown trend pack', { score: 90, status: 'GOOD', trend: 'UNKNOWN' }, 'Good · 90 · Trend unknown'],
      [5, 'Unknown pack', { score: null, status: 'UNKNOWN', trend: 'UNKNOWN' }, 'Unknown'],
      [6, 'Unknown score pack', { score: null, status: 'GOOD', trend: 'STABLE' }, 'Unknown'],
    ] as const
    mocks.listBatteries.mockResolvedValue({
      ...emptyPage,
      totalElements: healthRows.length,
      totalPages: 1,
      content: healthRows.map(([id, name, health]) => ({
        id, pilots: [{ id: 7, name: 'Synthetic pilot' }], name, cellCount: 3, capacity: 2200,
        cRating: 45, chargeCRating: null, maxDischargeCRating: null, manufacturer: null, batteryType: null,
        purchaseDate: null, weightGrams: null, cycles: 0, status: 'ACTIVE', health,
      })),
    })
    const wrapper = trackedMount()
    await flushPromises()
    expect(wrapper.findAll('.data-table thead th').map((header) => header.text())).toEqual([
      'BATTERY', 'PILOTS', 'CELLS', 'LIFETIME CYCLES', 'HEALTH', 'STATUS', 'Open record',
    ])
    const rows = wrapper.findAll('.data-table tbody tr')
    expect(rows).toHaveLength(healthRows.length)
    expect(rows.map((row) => row.findAll('td')[4].text())).toEqual(
      healthRows.map(([, , , expected]) => expected),
    )
    for (const row of rows) {
      expect(row.findAll('td')[4].find('.cell-text').exists()).toBe(true)
      expect(row.findAll('td')[4].find('.status-chip').exists()).toBe(false)
    }
  })

  it.each(['ADMIN', 'PILOT', 'VIEWER'])('%s sees readable health text in the Batteries register', async (role) => {
    route.meta.resource = 'batteries'
    route.fullPath = '/batteries'
    mocks.role = role
    mocks.listBatteries.mockResolvedValue(batteryPage())
    const wrapper = trackedMount()
    await flushPromises()
    expect(wrapper.get('.table-shell').text()).toContain('Good · 86 · Stable')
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


const batteryHealthBattery = (id: number, name: string, status: 'ACTIVE' | 'RETIRED' = 'ACTIVE') => ({
  id,
  name,
  cellCount: 3,
  capacity: 2200,
  cycles: 1,
  status,
  pilots: [{ id: 7, name: 'Synthetic pilot' }],
  charges: [],
})

function deferred<T>() {
  let resolve!: (value: T) => void
  const promise = new Promise<T>((done) => { resolve = done })
  return { promise, resolve }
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
    expect(mocks.listBatteries).toHaveBeenLastCalledWith(1)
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
    expect(wrapper.findAll('figure.battery-chart')).toHaveLength(11)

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
      mocks.health.mockResolvedValue({ batteries: [batteryHealthBattery(12, 'Role health pack')] })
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
      expect(health.text()).toContain('Role health pack')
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
