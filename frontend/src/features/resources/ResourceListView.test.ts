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
    pilots: { list: mocks.listPilots },
    models: { list: mocks.listModels },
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

async function openImport(wrapper: ReturnType<typeof trackedMount>): Promise<void> {
  await wrapper.findAll('button').find((button) => button.text() === 'Import flights')?.trigger('click')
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
    content: [{ id: 7, name: 'Synthetic pilot' }],
    totalElements: 1,
    totalPages: 1,
  })
  mocks.listModels.mockReset().mockResolvedValue(emptyPage)
  mocks.listAirfields.mockReset().mockResolvedValue(emptyPage)
  mocks.listBatteries.mockReset().mockResolvedValue(emptyPage)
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
      content: [{ id: 12, pilotId: 7, name: 'Distinct pack', cellCount: 3, capacity: 2200,
        cRating: 45, chargeCRating: 2, maxDischargeCRating: null, manufacturer: null,
        batteryType: null, purchaseDate: null, weightGrams: null, cycles: 0, status: 'ACTIVE' }] })
    const wrapper = trackedMount()
    await flushPromises()
    expect(wrapper.text()).toContain('Distinct pack')
    expect(wrapper.text()).toContain('Continuous discharge (C): 45')
    expect(wrapper.text()).toContain('Charge (C): 2')
    expect(wrapper.text()).toContain('Maximum discharge (C): Unknown')
    expect(wrapper.text()).toContain('0')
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

    expect(mocks.previewFlightImport).toHaveBeenCalledWith(file, 'csv', { mode: 'merge' })
    expect(wrapper.text()).toContain('create 2, update 1, remove 0, and leave 3 matching flights unchanged')
    expect((wrapper.get('#flight-import-mode').element as HTMLSelectElement).value).toBe('merge')
    expect(wrapper.text()).toContain('Merge is the default')
    expect(mocks.importFlightHistory).not.toHaveBeenCalled()
  })

  it.each(['ADMIN', 'PILOT'])('%s invalidates preview on format changes and preserves choices on a failed commit', async (role) => {
    mocks.role = role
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

    expect(mocks.previewFlightImport).toHaveBeenLastCalledWith(expect.any(File), 'xlsx', { mode: 'merge' })
    expect(mocks.importFlightHistory).toHaveBeenCalledWith(
      expect.any(File), 'xlsx', 'synthetic-preview-token', {
        mode: 'merge', confirmReplace: false,
      })
    expect(wrapper.get('[role="alert"]').text()).toBe('Synthetic import failure.')
    expect((wrapper.get('#flight-import-format').element as HTMLSelectElement).value).toBe('xlsx')
    expect((wrapper.get('#flight-import-file').element as HTMLInputElement).files?.[0]?.name)
      .toBe('flight-history.xlsx')
    expect(wrapper.text()).toContain('Import merge')
  })

  it('loads all writable pilot pages and separately gates an exact replacement preview', async () => {
    mocks.role = 'PILOT'
    mocks.listFlightReferences.mockImplementation(async ({ page }: { page: number }) => page === 0
      ? {
          ...emptyPage,
          content: [{ key: 'pilot-a', name: 'Managed A', context: 'REG A', writeEligible: true }],
          totalElements: 4, totalPages: 2,
        }
      : {
          ...emptyPage,
          content: [
            { key: 'pilot-b', name: 'Managed B', context: 'REG B', writeEligible: true },
            { key: 'pilot-c', name: 'Managed C', context: 'REG C', writeEligible: true },
            { key: 'pilot-d', name: 'Managed C', context: 'REG C', writeEligible: true },
          ],
          totalElements: 4, totalPages: 2,
        })
    mocks.previewFlightImport.mockResolvedValueOnce({
      previewToken: 'replace-token',
      mode: 'replace',
      scope: { pilotKeys: ['pilot-a', 'pilot-b'], fromDate: '2026-03-01', toDate: '2026-03-31' },
      flights: { create: 1, update: 2, noOp: 3, remove: 4 },
    })
    mocks.importFlightHistory.mockRejectedValueOnce(new ApiError(403, 'Management was revoked.'))
    const wrapper = trackedMount()
    await flushPromises()
    await openImport(wrapper)
    await wrapper.get('#flight-import-mode').setValue('replace')
    expect(mocks.listFlightReferences).toHaveBeenCalledTimes(2)
    expect(wrapper.text()).toContain('Managed B · REG B')
    expect(wrapper.text()).toContain('Ambiguous choice')
    const labels = wrapper.findAll('.pilot-scope-option')
    await labels[0].get('input').setValue(true)
    await labels[1].get('input').setValue(true)
    await wrapper.get('#flight-replace-from').setValue('2026-03-01')
    await wrapper.get('#flight-replace-to').setValue('2026-03-31')
    const file = new File(['header'], 'replacement.csv', { type: 'text/csv' })
    await selectFile(wrapper, file)
    await wrapper.findAll('.flight-import button').find((button) => button.text() === 'Preview replacement')?.trigger('click')
    await flushPromises()
    expect(mocks.previewFlightImport).toHaveBeenCalledWith(file, 'csv', {
      mode: 'replace', pilotKeys: ['pilot-a', 'pilot-b'], fromDate: '2026-03-01', toDate: '2026-03-31',
    })
    expect(wrapper.text()).toContain('create 1, update 2, remove 4')
    expect(wrapper.text()).toContain('2026-03-01 through 2026-03-31 UTC (inclusive)')
    expect(wrapper.text()).toContain('Replace removes existing flights')
    const confirmButton = wrapper.findAll('.flight-import button')
      .find((button) => button.text() === 'Confirm replacement')!
    expect((confirmButton.element as HTMLButtonElement).disabled).toBe(true)
    await wrapper.get('.replace-confirm input').setValue(true)
    await confirmButton.trigger('click')
    await flushPromises()
    expect(mocks.importFlightHistory).toHaveBeenCalledWith(file, 'csv', 'replace-token', {
      mode: 'replace', pilotKeys: ['pilot-a', 'pilot-b'],
      fromDate: '2026-03-01', toDate: '2026-03-31', confirmReplace: true,
    })
    expect(wrapper.get('[role="alert"]').text()).toBe('Management was revoked.')
    expect((wrapper.get('#flight-import-mode').element as HTMLSelectElement).value).toBe('replace')
    expect((wrapper.get('#flight-replace-from').element as HTMLInputElement).value).toBe('2026-03-01')
    expect((wrapper.get('#flight-import-file').element as HTMLInputElement).files?.[0]?.name)
      .toBe('replacement.csv')
  })

  it('communicates pilot-reference loading and keeps replacement preview disabled until resolved', async () => {
    mocks.role = 'PILOT'
    let finishReferences!: (value: typeof emptyPage) => void
    mocks.listFlightReferences.mockImplementationOnce(() => new Promise((resolve) => {
      finishReferences = resolve
    }))
    const wrapper = trackedMount()
    await flushPromises()
    await openImport(wrapper)
    await wrapper.get('#flight-import-mode').setValue('replace')
    await selectFile(wrapper, new File(['header'], 'replacement.csv', { type: 'text/csv' }))

    expect(wrapper.get('.pilot-scope [role="status"]').text()).toBe('Loading writable pilots…')
    expect((wrapper.findAll('.flight-import button')
      .find((button) => button.text() === 'Preview replacement')!.element as HTMLButtonElement).disabled).toBe(true)

    finishReferences(emptyPage)
    await flushPromises()
  })

  it('shows no writable pilots and keeps replacement preview disabled after an empty result', async () => {
    mocks.role = 'PILOT'
    let finishReferences!: (value: typeof emptyPage) => void
    mocks.listFlightReferences.mockImplementationOnce(() => new Promise((resolve) => {
      finishReferences = resolve
    }))
    const wrapper = trackedMount()
    await flushPromises()
    await openImport(wrapper)
    await wrapper.get('#flight-import-mode').setValue('replace')
    await selectFile(wrapper, new File(['header'], 'replacement.csv', { type: 'text/csv' }))
    finishReferences(emptyPage)
    await flushPromises()

    expect(wrapper.get('.pilot-scope').text()).toContain('No writable pilots are available.')
    expect((wrapper.findAll('.flight-import button')
      .find((button) => button.text() === 'Preview replacement')!.element as HTMLButtonElement).disabled).toBe(true)
    expect(wrapper.findAll('.pilot-scope-option')).toHaveLength(0)
  })

  it('disables ambiguous pilot options and renders only their visible name and context', async () => {
    mocks.role = 'PILOT'
    const ambiguousPage = {
      ...emptyPage,
      content: [
        { key: 'internal-pilot-key-a', name: 'Duplicate Pilot', context: 'REG 42', writeEligible: true },
        { key: 'internal-pilot-key-b', name: 'Duplicate Pilot', context: 'REG 42', writeEligible: true },
      ],
      totalElements: 2,
      totalPages: 1,
    }
    let finishReferences!: (value: typeof ambiguousPage) => void
    mocks.listFlightReferences.mockImplementationOnce(() => new Promise((resolve) => {
      finishReferences = resolve
    }))
    const wrapper = trackedMount()
    await flushPromises()
    await openImport(wrapper)
    await wrapper.get('#flight-import-mode').setValue('replace')
    finishReferences(ambiguousPage)
    await flushPromises()

    const options = wrapper.findAll('.pilot-scope-option')
    expect(options.map((option) => option.text())).toEqual([
      'Duplicate Pilot · REG 42Ambiguous choice',
      'Duplicate Pilot · REG 42Ambiguous choice',
    ])
    expect(wrapper.text()).not.toContain('internal-pilot-key')
    expect(options.map((option) => (option.get('input').element as HTMLInputElement).disabled))
      .toEqual([true, true])
    expect((wrapper.findAll('.flight-import button')
      .find((button) => button.text() === 'Preview replacement')!.element as HTMLButtonElement).disabled).toBe(true)
  })

  it.each(['ADMIN', 'PILOT'])('%s cancel never commits and restores focus; success refreshes the same filtered page', async (role) => {
    mocks.role = role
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
    expect((wrapper.get('.flight-import button').element as HTMLButtonElement).disabled).toBe(true)
    await selectFile(wrapper, file)
    await wrapper.get('.flight-import button').trigger('click')
    await flushPromises()
    await wrapper.findAll('.flight-import button').find((button) => button.text() === 'Import merge')?.trigger('click')
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenCalledTimes(2)
    expect(mocks.listModels).toHaveBeenCalledTimes(2)
    expect(mocks.listAirfields).toHaveBeenCalledTimes(2)
    expect(mocks.listBatteries).toHaveBeenCalledTimes(2)
    expect(wrapper.text()).toContain('2 created, 1 updated, 0 removed, 3 unchanged')
    expect(wrapper.text()).toContain('synthetic flight')
    expect(mocks.listFlights).toHaveBeenLastCalledWith(expect.objectContaining({
      page: 2, pilotId: 7,
    }))
    expect(document.activeElement).toBe(wrapper.findAll('button')
      .find((button) => button.text() === 'Import flights')?.element)
  })

  it.each(['ADMIN', 'PILOT'])('%s blocks duplicate preview and commit while pending', async (role) => {
    mocks.role = role
    let finishPreview!: (value: {
      previewToken: string; mode: 'merge'; flights: { create: number; update: number; noOp: number; remove: number }
    }) => void
    mocks.previewFlightImport.mockImplementationOnce(() => new Promise((resolve) => { finishPreview = resolve }))
    let finishImport!: (value: { flights: { create: number; update: number; noOp: number; remove: number } }) => void
    mocks.importFlightHistory.mockImplementationOnce(() => new Promise((resolve) => { finishImport = resolve }))
    const wrapper = trackedMount()
    await flushPromises()
    await openImport(wrapper)
    await selectFile(wrapper, new File(['csv'], 'synthetic.csv'))
    await wrapper.get('.flight-import button').trigger('click')
    await wrapper.get('.flight-import button').trigger('click')
    expect(mocks.previewFlightImport).toHaveBeenCalledTimes(1)
    expect((wrapper.get('#flight-import-format').element as HTMLSelectElement).disabled).toBe(true)
    expect((wrapper.get('#flight-import-file').element as HTMLInputElement).disabled).toBe(true)
    finishPreview({ previewToken: 'one', mode: 'merge', flights: { create: 1, update: 0, noOp: 0, remove: 0 } })
    await flushPromises()
    const submit = wrapper.findAll('.flight-import button').find((button) => button.text() === 'Import merge')!
    await submit.trigger('click')
    await submit.trigger('click')
    expect(mocks.importFlightHistory).toHaveBeenCalledTimes(1)
    finishImport({ flights: { create: 1, update: 0, noOp: 0, remove: 0 } })
    await flushPromises()
    expect(wrapper.text()).toContain('1 created, 0 updated, 0 removed, 0 unchanged')
  })

  it.each(['preview-success', 'preview-error', 'import-success', 'import-error'])(
    'ignores stale %s after navigation away and back to the same route', async (scenario) => {
      mocks.role = 'ADMIN'
      let finish!: (value: unknown) => void
      let fail!: (error: Error) => void
      const deferred = new Promise((resolve, reject) => { finish = resolve; fail = reject })
      if (scenario.startsWith('preview')) mocks.previewFlightImport.mockReturnValueOnce(deferred)
      else mocks.importFlightHistory.mockReturnValueOnce(deferred)
      const wrapper = trackedMount()
      await flushPromises()
      await openImport(wrapper)
      await selectFile(wrapper, new File(['csv'], 'synthetic.csv'))
      await wrapper.get('.flight-import button').trigger('click')
      await flushPromises()
      if (scenario.startsWith('import')) {
        await wrapper.findAll('.flight-import button').find((button) => button.text() === 'Import merge')!.trigger('click')
      }
      route.fullPath = '/models'
      await nextTick()
      route.fullPath = '/flights'
      await nextTick()
      if (scenario.endsWith('error')) fail(new ApiError(400, 'obsolete failure'))
      else finish({ previewToken: 'obsolete', mode: 'merge',
        flights: { create: 99, update: 0, noOp: 0, remove: 0 } })
      await flushPromises()
      expect(wrapper.text()).not.toContain('obsolete failure')
      expect(wrapper.text()).not.toContain('99')
      expect(wrapper.find('.preview-result').exists()).toBe(false)
      expect(mocks.listFlights).toHaveBeenCalledTimes(1)
    })

  it('invalidates file and identity previews and ignores a late refresh after unmount', async () => {
    mocks.role = 'PILOT'
    const wrapper = trackedMount()
    await flushPromises()
    await openImport(wrapper)
    await selectFile(wrapper, new File(['one'], 'one.csv'))
    await wrapper.get('.flight-import button').trigger('click')
    await flushPromises()
    await selectFile(wrapper, new File(['two'], 'two.csv'))
    expect(wrapper.find('.preview-result').exists()).toBe(false)
    await wrapper.get('.flight-import button').trigger('click')
    await flushPromises()
    identity.session.userId = 2
    await nextTick()
    expect(wrapper.find('.preview-result').exists()).toBe(false)
    await wrapper.get('.flight-import button').trigger('click')
    await flushPromises()
    let finishReferences!: (value: typeof emptyPage) => void
    mocks.listPilots.mockImplementationOnce(() => new Promise((resolve) => { finishReferences = resolve }))
    await wrapper.findAll('.flight-import button').find((button) => button.text() === 'Import merge')!.trigger('click')
    await flushPromises()
    wrapper.unmount()
    finishReferences(emptyPage)
    await flushPromises()
    expect(mocks.listFlights).toHaveBeenCalledTimes(1)
  })
})
