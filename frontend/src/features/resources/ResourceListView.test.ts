import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { nextTick, reactive } from 'vue'
import { ApiError } from '../../api/client'

const mocks = vi.hoisted(() => ({
  listFlights: vi.fn(),
  listPilots: vi.fn(),
  listModels: vi.fn(),
  listAirfields: vi.fn(),
  listBatteries: vi.fn(),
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
    pilots: { list: mocks.listPilots },
    models: { list: mocks.listModels },
    airfields: { list: mocks.listAirfields },
    batteries: { list: mocks.listBatteries },
    flightTransfers: {
      export: mocks.exportFlights,
      previewImport: mocks.previewFlightImport,
      import: mocks.importFlightHistory,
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

import ResourceListView from './ResourceListView.vue'

const route = reactive(mocks.route)
const emptyPage = {
  content: [], totalElements: 0, totalPages: 0, number: 0, size: 20,
  first: true, last: true, empty: true, numberOfElements: 0,
}
const mounted: Array<{ unmount: () => void }> = []

function trackedMount(attachToDocument = false) {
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

async function openImport(wrapper: ReturnType<typeof trackedMount>): Promise<void> {
  await wrapper.findAll('button').find((button) => button.text() === 'Import flights')?.trigger('click')
}

afterEach(() => {
  mounted.splice(0).forEach((wrapper) => wrapper.unmount())
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

beforeEach(() => {
  route.meta.resource = 'flights'
  route.query = {}
  route.fullPath = '/flights'
  mocks.role = 'VIEWER'
  mocks.replace.mockReset()
  mocks.listFlights.mockReset().mockResolvedValue(emptyPage)
  mocks.listPilots.mockReset().mockResolvedValue({
    ...emptyPage,
    content: [{ id: 7, name: 'Synthetic pilot' }],
    totalElements: 1,
    totalPages: 1,
  })
  mocks.listModels.mockReset().mockResolvedValue(emptyPage)
  mocks.listAirfields.mockReset().mockResolvedValue(emptyPage)
  mocks.listBatteries.mockReset().mockResolvedValue(emptyPage)
  mocks.exportFlights.mockReset().mockResolvedValue({ blob: new Blob(['synthetic']), filename: 'flight-history.csv' })
  mocks.previewFlightImport.mockReset().mockResolvedValue({
    previewToken: 'synthetic-preview-token',
    flights: { create: 2, update: 1, noOp: 3 },
  })
  mocks.importFlightHistory.mockReset().mockResolvedValue({
    flights: { create: 2, update: 1, noOp: 3 },
  })
})

describe('flight history export controls', () => {
  it('exports selected format with current filters and BOM without changing the page query', async () => {
    const createObjectUrl = vi.fn().mockReturnValue('blob:synthetic')
    vi.stubGlobal('URL', { createObjectURL: createObjectUrl, revokeObjectURL: vi.fn() })
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined)
    const wrapper = trackedMount()
    await flushPromises()

    await wrapper.get('[aria-label="Filter by pilot"]').setValue('7')
    await wrapper.get('input[aria-label="Takeoff on or after"]').setValue('2026-02-03')
    await wrapper.get('#flight-export-format').setValue('csv')
    await wrapper.get('.export-bom input').setValue(true)
    await wrapper.findAll('button').find((button) => button.text().includes('Export flights'))?.trigger('click')
    await flushPromises()

    expect(mocks.exportFlights).toHaveBeenCalledWith({
      format: 'csv', bom: true, pilotId: 7, modelId: undefined, airfieldId: undefined,
      batteryId: undefined, fromDate: '2026-02-03', toDate: undefined,
    })

    expect(createObjectUrl).toHaveBeenCalledOnce()
    expect(click).toHaveBeenCalledOnce()
    expect(wrapper.text()).toContain('Saved flight-history.csv')
    expect(mocks.replace).not.toHaveBeenCalled()
  })

  it('shows errors and ignores a pending result after navigation', async () => {
    mocks.exportFlights.mockRejectedValueOnce(new ApiError(503, 'Synthetic export failure.'))
    const wrapper = trackedMount()
    await flushPromises()
    await wrapper.get('#flight-export-format').setValue('xlsx')
    await wrapper.findAll('button').find((button) => button.text().includes('Export flights'))?.trigger('click')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toBe('Synthetic export failure.')

    let resolveDownload: ((value: { blob: Blob; filename: string }) => void) | undefined
    mocks.exportFlights.mockReturnValueOnce(new Promise((resolve) => { resolveDownload = resolve }))
    const exportButton = wrapper.findAll('button').find((button) => button.text().includes('Export flights'))
    await exportButton?.trigger('click')
    expect(wrapper.text()).toContain('Preparing flight export')

    route.meta.resource = 'pilots'
    route.fullPath = '/pilots'
    await nextTick()
    resolveDownload?.({ blob: new Blob(['stale']), filename: 'flight-history.xlsx' })
    await flushPromises()
    expect(wrapper.text()).not.toContain('Preparing flight export')
    expect(wrapper.text()).not.toContain('Saved flight-history.xlsx')
    expect(wrapper.text()).not.toContain('Synthetic export failure.')
  })
})

describe('merge-only flight import controls', () => {
  const selectFile = async (wrapper: VueWrapper, file: File) => {
    const input = wrapper.get('#flight-import-file').element as HTMLInputElement
    Object.defineProperty(input, 'files', { configurable: true, value: [file] })
    await wrapper.get('#flight-import-file').trigger('change')
  }

  it('hides import from VIEWER and shows a read-only exact-count preview to PILOT', async () => {
    const viewer = trackedMount()
    await flushPromises()
    expect(viewer.findAll('button').some((button) => button.text().includes('Import flights'))).toBe(false)
    viewer.unmount()

    mocks.role = 'PILOT'
    const wrapper = trackedMount()
    await flushPromises()
    await openImport(wrapper)
    const file = new File(['synthetic CSV'], 'flight-history.csv', { type: 'text/csv' })
    await selectFile(wrapper, file)
    await wrapper.get('.flight-import button').trigger('click')
    await flushPromises()

    expect(mocks.previewFlightImport).toHaveBeenCalledWith(file, 'csv')
    expect(wrapper.text()).toContain('create 2, update 1, and leave 3 flights unchanged')
    expect(wrapper.text()).toContain('Replace is not available')
    expect(mocks.importFlightHistory).not.toHaveBeenCalled()
  })

  it('invalidates preview on format changes and preserves choices on a failed commit', async () => {
    mocks.role = 'ADMIN'
    mocks.importFlightHistory.mockRejectedValueOnce(new ApiError(400, 'Synthetic import failure.'))
    const wrapper = trackedMount()
    await flushPromises()
    await openImport(wrapper)
    const file = new File(['synthetic CSV'], 'flight-history.csv', { type: 'text/csv' })
    await selectFile(wrapper, file)
    await wrapper.get('.flight-import button').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('flights unchanged')

    await wrapper.get('#flight-import-format').setValue('xlsx')
    expect(wrapper.text()).not.toContain('flights unchanged')
    await selectFile(wrapper,
      new File(['synthetic XLSX'], 'flight-history.xlsx', { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' }))
    await wrapper.get('.flight-import button').trigger('click')
    await flushPromises()
    await wrapper.findAll('.flight-import button').find((button) => button.text() === 'Import merge')?.trigger('click')
    await flushPromises()

    expect(mocks.previewFlightImport).toHaveBeenLastCalledWith(expect.any(File), 'xlsx')
    expect(mocks.importFlightHistory).toHaveBeenCalledWith(
      expect.any(File), 'xlsx', 'synthetic-preview-token')
    expect(wrapper.get('[role="alert"]').text()).toBe('Synthetic import failure.')
    expect((wrapper.get('#flight-import-format').element as HTMLSelectElement).value).toBe('xlsx')
    expect((wrapper.get('#flight-import-file').element as HTMLInputElement).files?.[0]?.name)
      .toBe('flight-history.xlsx')
    expect(wrapper.text()).toContain('Import merge')
  })

  it('cancel never commits and restores focus; success refreshes the same filtered page', async () => {
    mocks.role = 'ADMIN'
    route.query = { page: '2', pilotId: '7' }
    mocks.listFlights.mockResolvedValue({
      ...emptyPage, content: [{ id: 8, event: 'synthetic flight' }], totalElements: 41, totalPages: 3,
    })
    const wrapper = trackedMount(true)
    await flushPromises()
    await openImport(wrapper)
    const file = new File(['synthetic CSV'], 'flight-history.csv', { type: 'text/csv' })
    await selectFile(wrapper, file)
    await wrapper.get('.flight-import button').trigger('click')
    await flushPromises()
    await wrapper.findAll('.flight-import button').find((button) => button.text() === 'Cancel')?.trigger('click')
    await nextTick()
    expect(mocks.importFlightHistory).not.toHaveBeenCalled()
    expect(document.activeElement).toBe(wrapper.findAll('button')
      .find((button) => button.text() === 'Import flights')?.element)

    await openImport(wrapper)
    await selectFile(wrapper, file)
    await wrapper.get('.flight-import button').trigger('click')
    await flushPromises()
    await wrapper.findAll('.flight-import button').find((button) => button.text() === 'Import merge')?.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('2 created, 1 updated, 3 unchanged')
    expect(wrapper.text()).toContain('synthetic flight')
    expect(mocks.listFlights).toHaveBeenLastCalledWith(expect.objectContaining({
      page: 2, pilotId: 7,
    }))
    expect(document.activeElement).toBe(wrapper.findAll('button')
      .find((button) => button.text() === 'Import flights')?.element)
  })
})
