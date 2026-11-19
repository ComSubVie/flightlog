import { flushPromises, mount } from '@vue/test-utils'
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
    flightTransfers: { export: mocks.exportFlights },
  },
}))

vi.mock('../../stores/auth', () => ({
  useAuthStore: () => ({ hasRole: () => false }),
}))

import ResourceListView from './ResourceListView.vue'

const route = reactive(mocks.route)
const emptyPage = {
  content: [], totalElements: 0, totalPages: 0, number: 0, size: 20,
  first: true, last: true, empty: true, numberOfElements: 0,
}
const mounted: Array<{ unmount: () => void }> = []

function trackedMount() {
  const wrapper = mount(ResourceListView, {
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
  route.meta.resource = 'flights'
  route.query = {}
  route.fullPath = '/flights'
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
    await wrapper.get('button').trigger('click')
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
