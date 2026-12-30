import { config, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { reactive, nextTick } from 'vue'

config.global.stubs.Teleport = true

const mocks = vi.hoisted(() => ({
  addPilot: vi.fn(),
  removePilot: vi.fn(),
  getBattery: vi.fn(),
  addBatteryPilot: vi.fn(),
  removeBatteryPilot: vi.fn(),
  charge: vi.fn(),
  charges: vi.fn(),
  retire: vi.fn(),
  createModel: vi.fn(),
  getModel: vi.fn(),
  modelStatistics: vi.fn(),
  pilotStatistics: vi.fn(),
  listModels: vi.fn(),
  listPilots: vi.fn(),
  getPilot: vi.fn(),
  listAirfields: vi.fn(),
  listBatteries: vi.fn(),
  listFlights: vi.fn(),
  listComments: vi.fn(),
  listAudit: vi.fn(),
  attachmentsList: vi.fn(),
  attachmentsUpload: vi.fn(),
  attachmentsRemove: vi.fn(),
  attachmentsContent: vi.fn(),
  maintenance: vi.fn(),
  addMaintenance: vi.fn(),
  image: vi.fn(),
  pilotImage: vi.fn(),
  pilotUploadImage: vi.fn(),
  pilotRemoveImage: vi.fn(),
  route: { meta: { resource: 'models' }, params: { id: '7' }, query: {} },
  role: 'ADMIN',
}))

vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-router')>()
  return { ...actual, useRoute: () => route, useRouter: () => ({ push: vi.fn(), replace: vi.fn() }) }
})

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    models: {
      addPilot: mocks.addPilot,
      removePilot: mocks.removePilot,
      create: mocks.createModel,
      get: mocks.getModel,
      statistics: mocks.modelStatistics,
      list: mocks.listModels,
      update: vi.fn(),
      setStatus: vi.fn(),
      uploadImage: vi.fn(),
      removeImage: vi.fn(),
      image: mocks.image,
      maintenance: mocks.maintenance,
      addMaintenance: mocks.addMaintenance,
    },
    pilots: { list: mocks.listPilots, get: mocks.getPilot, statistics: mocks.pilotStatistics,
      image: mocks.pilotImage, uploadImage: mocks.pilotUploadImage, removeImage: mocks.pilotRemoveImage },
    airfields: { list: mocks.listAirfields },
    batteries: {
      list: mocks.listBatteries,
      get: mocks.getBattery,
      addPilot: mocks.addBatteryPilot,
      removePilot: mocks.removeBatteryPilot,
      charge: mocks.charge,
      charges: mocks.charges,
      retire: mocks.retire,
    },
    flights: { list: mocks.listFlights },
    comments: { list: mocks.listComments, add: vi.fn() },
    audit: { list: mocks.listAudit },
    attachments: {
      list: mocks.attachmentsList, upload: mocks.attachmentsUpload,
      remove: mocks.attachmentsRemove, content: mocks.attachmentsContent,
    },
    users: { list: vi.fn() },
  },
}))

vi.mock('../../stores/auth', () => ({
  useAuthStore: () => ({
    hasRole: (...roles: string[]) => roles.includes(mocks.role),
    isAuthenticated: true,
    role: mocks.role,
    session: { userId: 20 },
  }),
}))

import ResourceDetailView from './ResourceDetailView.vue'
import ResourceEditor from './ResourceEditor.vue'
import ResourceListView from './ResourceListView.vue'
const route = reactive(mocks.route)

const emptyPage = { content: [], totalElements: 0, totalPages: 0, number: 0, size: 20, first: true,
  last: true, empty: true, numberOfElements: 0 }
const pageOf = <T,>(content: T[], totalPages = 1, totalElements = content.length, number = 0) => ({
  ...emptyPage, content, number, totalElements, totalPages, empty: content.length === 0,
  first: number === 0, last: number === totalPages - 1, numberOfElements: content.length,
})
const pilotA = { id: 1, name: 'Pilot A', managerIds: [20], imageUrl: '/api/pilots/1/image',
  flightCount: 0, totalDurationSeconds: 0, lastFlightDate: null }
const pilotB = { id: 2, name: 'Pilot B', managerIds: [20], imageUrl: '/api/pilots/2/image',
  flightCount: 0, totalDurationSeconds: 0, lastFlightDate: null }
const pilotC = { id: 3, name: 'Pilot C', managerIds: [], imageUrl: '/api/pilots/3/image',
  flightCount: 0, totalDurationSeconds: 0, lastFlightDate: null }
const emptyPilotStatistics = {
  summary: {
    averageDurationSeconds: 0, firstFlightDate: null, lastFlightDate: null,
    currentYear: 2026, currentYearFlightCount: 0,
  },
  activity: { monthly: [], daily: [], longestStreakDays: 0, latestStreakDays: 0, busiestDay: null },
  footprint: { distinctModelCount: 0, distinctAirfieldCount: 0, mostUsedModel: null, mostUsedAirfield: null,
    totalTakeoffs: 0, totalLandings: 0 },
}
const emptyModelStatistics = {
  summary: {
    averageDurationSeconds: 0, firstFlightDate: null, lastFlightDate: null,
    pilotFlights: [{ pilotId: 1, name: 'Pilot A', flights: 0 }],
  },
  activity: { monthly: [], lastMaintenanceDate: null, flightsSinceLastMaintenance: 0 },
  footprint: { airfields: [], averageBatteryPacksPerFlight: 0, averageTakeoffsPerFlight: 0,
    averageLandingsPerFlight: 0 },
}
const modelA = { id: 7, pilots: [{ id: 1, name: 'Pilot A' }], name: 'Shared Glider', buildDate: null,
  status: 'READY', type: 'PLANE', imageUrl: '/api/models/7/image' }
const modelShared = { ...modelA, pilots: [modelA.pilots[0], { id: 2, name: 'Pilot B' }] }
const modelAOnly = { ...modelA, id: 8, name: 'Pilot A only model' }
const modelBOnly = { ...modelA, id: 9, name: 'Pilot B only model',
  pilots: [{ id: 2, name: 'Pilot B' }] }
const batteryA = { id: 12, pilots: [{ id: 1, name: 'Pilot A' }], name: 'Shared Pack', cellCount: 3,
  capacity: 2200, cRating: 35, chargeCRating: null, maxDischargeCRating: null, manufacturer: null,
  batteryType: null, cycles: 2, purchaseDate: '2025-01-01', status: 'ACTIVE', weightGrams: null }
const batteryShared = { ...batteryA, pilots: [batteryA.pilots[0], { id: 2, name: 'Pilot B' }] }
const batteryOther = { ...batteryA, id: 13, name: 'Other Pack' }
const linkStub = {
  props: ['to'],
  template: '<a :data-record-id="to?.params?.id"><slot /></a>',
}
const mounted: Array<{ unmount: () => void }> = []

function trackedMount(component: typeof ResourceDetailView | typeof ResourceEditor, options: Parameters<typeof mount>[1]) {
  const wrapper = mount(component, options)
  mounted.push(wrapper)
  return wrapper
}

afterEach(() => {
  mounted.splice(0).forEach((wrapper) => wrapper.unmount())
})

function resetRoute(): void {
  route.meta.resource = 'models'
  route.params.id = '7'
  mocks.role = 'ADMIN'
}

beforeEach(() => {
  resetRoute()
  mocks.addPilot.mockReset().mockResolvedValue(modelShared)
  mocks.removePilot.mockReset().mockResolvedValue(undefined)
  mocks.getBattery.mockReset().mockImplementation(async (id: number) =>
    id === 13 ? batteryOther : batteryA)
  mocks.addBatteryPilot.mockReset().mockResolvedValue(batteryShared)
  mocks.removeBatteryPilot.mockReset().mockResolvedValue(undefined)
  mocks.charge.mockReset().mockResolvedValue({})
  mocks.charges.mockReset().mockResolvedValue(emptyPage)
  mocks.retire.mockReset().mockResolvedValue(undefined)
  mocks.createModel.mockReset().mockResolvedValue(modelA)
  mocks.getModel.mockReset().mockImplementation(async (id: number) => id === 8
    ? { ...modelA, id: 8, name: 'Other model' } : modelA)
  mocks.modelStatistics.mockReset().mockResolvedValue(emptyModelStatistics)
  mocks.pilotStatistics.mockReset().mockResolvedValue(emptyPilotStatistics)
  mocks.listModels.mockReset().mockImplementation(async (page = 0, _size = 20, pilotId?: number) => {
    if (pilotId === 1 || pilotId === 2) return pageOf(page === 0 ? [modelShared] : [], 1)
    return pageOf(page === 0 ? [modelA] : [], 1)
  })
  mocks.listPilots.mockReset().mockImplementation(async (page = 0) => pageOf(page === 0 ? [pilotA] : [pilotB], 2))
  mocks.getPilot.mockReset().mockResolvedValue(pilotB)
  mocks.listAirfields.mockReset().mockResolvedValue(emptyPage)
  mocks.listBatteries.mockReset().mockResolvedValue(emptyPage)
  mocks.listFlights.mockReset().mockResolvedValue(emptyPage)
  mocks.listComments.mockReset().mockResolvedValue(emptyPage)
  mocks.attachmentsList.mockReset().mockResolvedValue(emptyPage)
  mocks.listAudit.mockReset().mockResolvedValue(emptyPage)
  mocks.maintenance.mockReset().mockResolvedValue(emptyPage)
  mocks.addMaintenance.mockReset().mockResolvedValue({})
  mocks.image.mockReset().mockResolvedValue(new Blob(['image'], { type: 'image/png' }))
  mocks.pilotImage.mockReset().mockResolvedValue(new Blob(['pilot'], { type: 'image/png' }))
  mocks.pilotUploadImage.mockReset().mockResolvedValue(pilotB)
  mocks.pilotRemoveImage.mockReset().mockResolvedValue(pilotB)
  URL.createObjectURL = vi.fn(() => 'blob:model')
  URL.revokeObjectURL = vi.fn()
})

describe('shared model association editor', () => {
  it('lists every pilot page, adds from a later page, and refreshes the same model', async () => {
    const wrapper = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    const trigger = wrapper.findAll('button').find((button) => button.text() === 'Edit pilot associations')
    expect(trigger).toBeDefined()
    await trigger?.trigger('click')
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenCalledWith(1)
    expect(wrapper.text()).toContain('Pilot B')
    expect(wrapper.findAll('label.association-option')
      .filter((label) => label.text().includes('Pilot B'))).toHaveLength(1)
    await wrapper.get('label.association-option').find('input').setValue(true)
    await wrapper.findAll('label.association-option').at(1)?.get('input').setValue(true)
    mocks.getModel.mockResolvedValue(modelShared)
    await wrapper.findAll('button').find((button) => button.text() === 'Save associations')?.trigger('click')
    await flushPromises()
    expect(mocks.addPilot).toHaveBeenCalledWith(7, { pilotId: 2 })
    expect(mocks.getModel).toHaveBeenCalledWith(7)
    expect(wrapper.text()).toContain('Pilot A, Pilot B')
    expect(wrapper.text()).toContain('Shared Glider')
  })

  it('keeps the editor loading until every pilot page resolves and reports duplicate names', async () => {
    let finishFirst!: (value: ReturnType<typeof pageOf>) => void
    let finishSecond!: (value: ReturnType<typeof pageOf>) => void
    const wrapper = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    mocks.listPilots.mockReset().mockImplementation((page = 0) => new Promise((resolve) => {
      if (page === 0) finishFirst = resolve
      else finishSecond = resolve
    }))
    await wrapper.findAll('button').find((button) => button.text() === 'Edit pilot associations')?.trigger('click')
    await nextTick()
    expect(wrapper.text()).toContain('Loading all pilot profiles')
    expect(wrapper.find('fieldset.association-options').exists()).toBe(false)
    finishFirst(pageOf([pilotA], 2))
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenCalledWith(1)
    expect(wrapper.text()).toContain('Loading all pilot profiles')
    expect(wrapper.find('fieldset.association-options').exists()).toBe(false)
    finishSecond(pageOf([pilotB, { ...pilotB, id: 3 }], 2))
    await flushPromises()
    expect(wrapper.text()).toContain('Pilot names are ambiguous')
    expect(wrapper.findAll('label.association-option')).toHaveLength(3)
    expect((wrapper.findAll('button').find((button) => button.text() === 'Save associations')
      ?.element as HTMLButtonElement).disabled).toBe(true)
  })

  it('surfaces and blocks an association editor with a missing associated pilot option', async () => {
    mocks.getModel.mockResolvedValue(modelShared)
    mocks.listPilots.mockResolvedValue(pageOf([pilotA]))
    const wrapper = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === 'Edit pilot associations')?.trigger('click')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('Pilot B')
    expect((wrapper.findAll('button').find((button) => button.text() === 'Save associations')
      ?.element as HTMLButtonElement).disabled).toBe(true)
    expect(wrapper.findAll('label.association-option')).toHaveLength(1)
  })

  it('stages removal without a request on cancel and restores focus to its trigger', async () => {
    mocks.getModel.mockResolvedValue(modelShared)
    const wrapper = trackedMount(ResourceDetailView, { attachTo: document.body, global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    const trigger = wrapper.findAll('button').find((button) => button.text() === 'Edit pilot associations')
    await trigger?.trigger('click')
    await flushPromises()
    const initialMembership = wrapper.findAll('label.association-option')
      .map((label) => (label.get('input').element as HTMLInputElement).checked)
    expect(initialMembership).toEqual([true, true])
    await wrapper.findAll('label.association-option')[0].get('input').setValue(false)
    await wrapper.findAll('label.association-option')[1].get('input').setValue(false)
    expect((wrapper.findAll('button').find((button) => button.text() === 'Save associations')
      ?.element as HTMLButtonElement).disabled).toBe(true)
    await wrapper.findAll('label.association-option')[0].get('input').setValue(true)
    expect((wrapper.findAll('button').find((button) => button.text() === 'Save associations')
      ?.element as HTMLButtonElement).disabled).toBe(false)
    expect(wrapper.findAll('label.association-option')
      .map((label) => (label.get('input').element as HTMLInputElement).checked))
      .toEqual([true, false])
    await wrapper.get('.modal-body button.button-secondary').trigger('click')
    await nextTick()
    expect(mocks.removePilot).not.toHaveBeenCalled()
    expect(mocks.addPilot).not.toHaveBeenCalled()
    expect(document.activeElement).toBe(trigger?.element)
    expect(wrapper.text()).toContain('Pilot A, Pilot B')
    expect(wrapper.findAll('label.association-option')).toHaveLength(0)
  })

  it('removes a pilot successfully and refreshes the same selected model', async () => {
    mocks.getModel.mockResolvedValue(modelShared)
    const wrapper = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === 'Edit pilot associations')?.trigger('click')
    await flushPromises()
    await wrapper.findAll('label.association-option').at(1)?.get('input').setValue(false)
    mocks.removePilot.mockResolvedValueOnce(undefined)
    mocks.getModel.mockResolvedValueOnce(modelA)
    await wrapper.findAll('button').find((button) => button.text() === 'Save associations')?.trigger('click')
    await flushPromises()
    expect(mocks.removePilot).toHaveBeenCalledWith(7, 2)
    expect(mocks.getModel).toHaveBeenCalledWith(7)
    expect(route.params.id).toBe('7')
    expect(wrapper.text()).toContain('Pilot A')
    expect(wrapper.text()).not.toContain('Pilot A, Pilot B')
    expect(wrapper.find('button[aria-label="Edit pilot associations"]').exists()).toBe(true)
  })

  it('surfaces a mutation failure and refreshes authoritative model state', async () => {
    mocks.getModel.mockResolvedValue(modelA)
    mocks.addPilot.mockRejectedValueOnce(new Error('association rejected'))
    const wrapper = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === 'Edit pilot associations')?.trigger('click')
    await flushPromises()
    await wrapper.findAll('label.association-option').at(1)?.get('input').setValue(true)
    await wrapper.findAll('button').find((button) => button.text() === 'Save associations')?.trigger('click')
    await flushPromises()
    expect(wrapper.find('[role="alert"]').text()).toContain('Unable to update pilot associations')
    expect(mocks.getModel).toHaveBeenCalledWith(7)
    expect(wrapper.text()).not.toContain('Pilot A, Pilot B')
  })

  it('ignores a delayed association response after navigation selects another model', async () => {
    let finish!: (value: typeof modelShared) => void
    mocks.addPilot.mockImplementationOnce(() => new Promise((resolve) => { finish = resolve }))
    const wrapper = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === 'Edit pilot associations')?.trigger('click')
    await flushPromises()
    await wrapper.findAll('label.association-option').at(1)?.get('input').setValue(true)
    await wrapper.findAll('button').find((button) => button.text() === 'Save associations')?.trigger('click')
    await flushPromises()
    const modelSevenReads = mocks.getModel.mock.calls.filter(([id]) => id === 7).length
    expect(mocks.addPilot).toHaveBeenCalledOnce()
    route.params.id = '8'
    await flushPromises()
    finish(modelShared)
    await flushPromises()
    expect(wrapper.text()).toContain('Other model')
    expect(wrapper.text()).not.toContain('Shared Glider')
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)
    expect(mocks.getModel.mock.calls.filter(([id]) => id === 7)).toHaveLength(modelSevenReads)
  })

  it('ignores a delayed failed-mutation refresh after navigation selects another model', async () => {
    let finishRefresh!: (value: typeof modelShared) => void
    let modelSevenReads = 0
    mocks.getModel.mockImplementation(async (id: number) => {
      if (id === 8) return { ...modelA, id: 8, name: 'Other model' }
      modelSevenReads += 1
      if (modelSevenReads === 1) return modelA
      return new Promise((resolve) => { finishRefresh = resolve })
    })
    mocks.addPilot.mockRejectedValueOnce(new Error('association rejected'))
    const wrapper = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === 'Edit pilot associations')?.trigger('click')
    await flushPromises()
    await wrapper.findAll('label.association-option').at(1)?.get('input').setValue(true)
    await wrapper.findAll('button').find((button) => button.text() === 'Save associations')?.trigger('click')
    await flushPromises()
    expect(mocks.getModel).toHaveBeenCalledWith(7)
    route.params.id = '8'
    await flushPromises()
    finishRefresh(modelShared)
    await flushPromises()
    expect(wrapper.text()).toContain('Other model')
    expect(wrapper.text()).not.toContain('Shared Glider')
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)
  })

  it('keeps a newly opened model editor open when an earlier model mutation resolves late', async () => {
    let finishMutation!: (value: typeof modelShared) => void
    mocks.addPilot.mockImplementationOnce(() => new Promise((resolve) => { finishMutation = resolve }))
    const wrapper = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === 'Edit pilot associations')?.trigger('click')
    await flushPromises()
    await wrapper.findAll('label.association-option').at(1)?.get('input').setValue(true)
    await wrapper.findAll('button').find((button) => button.text() === 'Save associations')?.trigger('click')
    await flushPromises()
    route.params.id = '8'
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === 'Edit pilot associations')?.trigger('click')
    await flushPromises()
    expect(wrapper.find('[role="dialog"]').exists()).toBe(true)
    finishMutation(modelShared)
    await flushPromises()
    expect(wrapper.text()).toContain('Other model')
    expect(wrapper.find('[role="dialog"]').exists()).toBe(true)
    expect(wrapper.findAll('label.association-option')).toHaveLength(2)
  })

  it('gives an associated pilot manager model actions but not association controls', async () => {
    mocks.role = 'PILOT'
    mocks.getModel.mockResolvedValue(modelShared)
    const wrapper = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    const editTrigger = wrapper.find('button[aria-label="Edit details"]')
    expect(editTrigger.exists()).toBe(true)
    expect(editTrigger.text()).toBe('')
    expect(wrapper.text()).toContain('Add entry')
    expect(wrapper.find('button[aria-label="Edit pilot associations"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('Edit pilot associations')
    await editTrigger.trigger('click')
    await flushPromises()
    expect(wrapper.find('[role="dialog"]').attributes('aria-modal')).toBe('true')
    expect(wrapper.get('#edit-resource-title').text()).toBe('Edit model')
  })

  it('hides association controls from viewers while keeping them available to administrators', async () => {
    mocks.role = 'VIEWER'
    const viewer = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    expect(viewer.find('button[aria-label="Edit pilot associations"]').exists()).toBe(false)
    expect(viewer.text()).not.toContain('Edit pilot associations')
    viewer.unmount()
    mocks.role = 'ADMIN'
    const admin = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    const trigger = admin.find('button[aria-label="Edit pilot associations"]')
    expect(trigger.exists()).toBe(true)
    expect((trigger.element as HTMLButtonElement).disabled).toBe(false)
  })
})

describe('model metadata detail visibility', () => {
  const metadataModel = {
    ...modelShared,
    wingspanMm: 2400, lengthMm: 1180, weightGrams: 1234.5,
    manufacturer: 'Glider Works', sourceUrl: 'https://Example.COM/Product/Glider-1?ref=A',
    notes: 'Line one\nLine two',
  }
  const emptyMetadataModel = {
    ...modelShared, wingspanMm: null, lengthMm: null, weightGrams: null,
    manufacturer: null, sourceUrl: null, notes: null,
  }
  const badgeSummary = (wrapper: ReturnType<typeof mount>) =>
    wrapper.findAll('.model-header-meta .detail-badge').map((badge) => ({
      label: badge.attributes('aria-label'), text: badge.text(),
    }))

  it('model-detail-badges-refresh shows formatted badges, a safe source link, and Not recorded to every role that reads the model', async () => {
    for (const role of ['ADMIN', 'PILOT', 'VIEWER'] as const) {
      mocks.role = role
      mocks.getModel.mockResolvedValue(metadataModel)
      const wrapper = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
      await flushPromises()
      expect(wrapper.find('.detail-title-copy .model-header-meta').exists(), role).toBe(true)
      expect(wrapper.find('.detail-title h1 + p').exists(), role).toBe(true)
      expect(badgeSummary(wrapper), role).toEqual([
        { label: 'Type: Plane', text: 'Plane' },
        { label: 'Wingspan: 2400 mm', text: '2400 mm' },
        { label: 'Status: Ready', text: 'Ready' },
        { label: 'Build date: Not recorded', text: 'Not recorded' },
        { label: 'Manufacturer: Glider Works', text: 'Glider Works' },
      ])
      expect(wrapper.find('.detail-heading .status-chip').exists(), role).toBe(false)
      expect(wrapper.find('.detail-heading > .status-chip').exists(), role).toBe(false)
      const cell = (label: string) => wrapper.findAll('.detail-cell')
        .find((item) => item.get('span').text().trim() === label)
      for (const label of ['Type', 'Build date', 'Wingspan', 'Rotor diameter', 'Manufacturer']) {
        expect(cell(label), `${role} ${label}`).toBeUndefined()
      }
      expect(cell('Length')?.get('strong').text(), role).toBe('1180 mm')
      expect(cell('Empty weight')?.get('strong').text(), role).toBe('1234.5 g')
      const link = cell('Source URL')?.get('a')
      expect(link?.text(), role).toBe(metadataModel.sourceUrl)
      expect(link?.attributes('href'), role).toBe(metadataModel.sourceUrl)
      expect(link?.attributes('target'), role).toBe('_blank')
      expect(link?.attributes('rel'), role).toBe('noopener noreferrer')
      expect(cell('Notes')?.get('strong').text(), role).toBe('Line one\nLine two')

      for (const type of ['DRONE', 'OTHER'] as const) {
        mocks.getModel.mockResolvedValue({ ...metadataModel, type })
        const typed = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
        await flushPromises()
        const expectedTypeLabel = type === 'DRONE' ? 'Drone' : 'Other'
        expect(badgeSummary(typed), `${role} ${type}`).toEqual([
          { label: `Type: ${expectedTypeLabel}`, text: expectedTypeLabel },
          { label: 'Wingspan: 2400 mm', text: '2400 mm' },
          { label: 'Status: Ready', text: 'Ready' },
          { label: 'Build date: Not recorded', text: 'Not recorded' },
          { label: 'Manufacturer: Glider Works', text: 'Glider Works' },
        ])
        const typedCell = (label: string) => typed.findAll('.detail-cell')
          .find((item) => item.get('span').text().trim() === label)
        expect(typedCell('Wingspan'), `${role} ${type}`).toBeUndefined()
        expect(typedCell('Rotor diameter'), `${role} ${type}`).toBeUndefined()
      }

      mocks.getModel.mockResolvedValue({ ...metadataModel, type: 'HELICOPTER' })
      const helicopter = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
      await flushPromises()
      expect(badgeSummary(helicopter), role).toEqual([
        { label: 'Type: Helicopter', text: 'Helicopter' },
        { label: 'Rotor diameter: 2400 mm', text: '2400 mm' },
        { label: 'Status: Ready', text: 'Ready' },
        { label: 'Build date: Not recorded', text: 'Not recorded' },
        { label: 'Manufacturer: Glider Works', text: 'Glider Works' },
      ])
      const helicopterCell = (label: string) => helicopter.findAll('.detail-cell')
        .find((item) => item.get('span').text().trim() === label)
      expect(helicopterCell('Rotor diameter'), role).toBeUndefined()
      expect(helicopterCell('Wingspan'), role).toBeUndefined()

      mocks.getModel.mockResolvedValue(emptyMetadataModel)
      const empty = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
      await flushPromises()
      expect(badgeSummary(empty), role).toEqual([
        { label: 'Type: Plane', text: 'Plane' },
        { label: 'Wingspan: Not recorded', text: 'Not recorded' },
        { label: 'Status: Ready', text: 'Ready' },
        { label: 'Build date: Not recorded', text: 'Not recorded' },
        { label: 'Manufacturer: Not recorded', text: 'Not recorded' },
      ])
      const emptyCell = (label: string) => empty.findAll('.detail-cell')
        .find((item) => item.get('span').text().trim() === label)
      for (const label of ['Length', 'Empty weight', 'Source URL', 'Notes']) {
        expect(emptyCell(label)?.get('strong').text(), `${role} ${label}`).toBe('Not recorded')
      }
      for (const label of ['Type', 'Build date', 'Wingspan', 'Rotor diameter', 'Manufacturer']) {
        expect(emptyCell(label), `${role} ${label}`).toBeUndefined()
      }
      expect(emptyCell('Source URL')?.find('a').exists()).toBe(false)

      mocks.getModel.mockResolvedValue({ ...emptyMetadataModel, type: 'HELICOPTER' })
      const emptyHelicopter = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
      await flushPromises()
      expect(emptyHelicopter.get('.model-header-meta [aria-label="Rotor diameter: Not recorded"]').text(), role)
        .toBe('Not recorded')
      const emptyHelicopterCell = (label: string) => emptyHelicopter.findAll('.detail-cell')
        .find((item) => item.get('span').text().trim() === label)
      expect(emptyHelicopterCell('Rotor diameter'), role).toBeUndefined()
      expect(emptyHelicopterCell('Wingspan'), role).toBeUndefined()
    }
    mocks.role = 'ADMIN'
  })
})

describe('complete async selector references', () => {
  it('creates for a pilot on a later page after all profiles load', async () => {
    const wrapper = trackedMount(ResourceEditor, { props: { open: true, kind: 'models' } })
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenCalledWith(1)
    const options = wrapper.get('#model-pilot').findAll('option').map((option) => option.text())
    expect(options).toContain('Pilot B')
    const pilotBOptions = wrapper.get('#model-pilot').findAll('option')
      .filter((option) => option.text() === 'Pilot B')
    expect(pilotBOptions).toHaveLength(1)
    expect((pilotBOptions[0].element as HTMLOptionElement).disabled).toBe(false)
    await wrapper.get('#model-pilot').setValue('2')
    await wrapper.get('#model-name').setValue('Shared Glider')
    await wrapper.get('#model-type').setValue('PLANE')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.createModel).toHaveBeenCalledWith({
      pilotId: 2, name: 'Shared Glider', buildDate: undefined, status: 'BUILDING', type: 'PLANE',
      wingspanMm: null, lengthMm: null, weightGrams: null, manufacturer: null, sourceUrl: null, notes: null,
    })
  })

  it('keeps pilot selectors disabled until all pages load and reports duplicate or missing pilot names', async () => {
    let finishFirst!: (value: ReturnType<typeof pageOf>) => void
    let finishSecond!: (value: ReturnType<typeof pageOf>) => void
    mocks.listPilots.mockImplementation((page = 0) => new Promise((resolve) => {
      if (page === 0) finishFirst = resolve
      else finishSecond = resolve
    }))
    const wrapper = trackedMount(ResourceEditor, { props: { open: true, kind: 'models' } })
    await flushPromises()
    expect((wrapper.get('#model-pilot').element as HTMLSelectElement).disabled).toBe(true)
    finishFirst(pageOf([pilotA], 2))
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenCalledWith(1)
    expect((wrapper.get('#model-pilot').element as HTMLSelectElement).disabled).toBe(true)
    finishSecond(pageOf([pilotB], 2))
    await flushPromises()
    expect((wrapper.get('#model-pilot').element as HTMLSelectElement).disabled).toBe(false)
    expect(wrapper.get('#model-pilot').findAll('option').filter((option) => option.text() === 'Pilot B')).toHaveLength(1)

    mocks.listPilots.mockReset().mockResolvedValue(pageOf([pilotA, { ...pilotA, id: 3 }]))
    const duplicate = trackedMount(ResourceEditor, { props: { open: true, kind: 'models' } })
    await flushPromises()
    expect(duplicate.get('[role="alert"]').text()).toContain('same visible name')
    expect((duplicate.get('#model-pilot').element as HTMLSelectElement).disabled).toBe(true)

    mocks.listPilots.mockResolvedValue(pageOf([], 1))
    const empty = trackedMount(ResourceEditor, { props: { open: true, kind: 'models' } })
    await flushPromises()
    expect(empty.text()).toContain('No pilot profiles are available')
    expect(empty.get('#model-pilot').findAll('option').filter((option) => option.text() === 'Pilot A')).toHaveLength(0)
  })

  it('waits for all pilot/model pages and offers the shared model once for its selected pilot', async () => {
    let finish!: (value: ReturnType<typeof pageOf>) => void
    mocks.listModels.mockImplementation(async (page = 0, _size = 20, pilotId?: number) => {
      if (pilotId === 2) {
        if (page === 0) return new Promise((resolve) => { finish = resolve })
        return pageOf([modelBOnly], 2, 2, 1)
      }
      if (pilotId === 1) return page === 0
        ? pageOf([modelAOnly], 2, 2, 0)
        : pageOf([modelShared], 2, 2, 1)
      return pageOf([])
    })
    const wrapper = trackedMount(ResourceEditor, { props: { open: true, kind: 'flights' } })
    await flushPromises()
    expect((wrapper.get('#flight-model').element as HTMLSelectElement).disabled).toBe(true)
    await wrapper.get('#flight-pilot').setValue('2')
    await flushPromises()
    expect(mocks.listModels).toHaveBeenCalledWith(0, 20, 2)
    expect((wrapper.get('#flight-model').element as HTMLSelectElement).disabled).toBe(true)
    finish(pageOf([modelShared], 2, 2, 0))
    await flushPromises()
    expect(mocks.listModels).toHaveBeenCalledWith(1, 20, 2)
    const modelOptions = wrapper.get('#flight-model').findAll('option')
      .filter((option) => option.text().includes('Shared Glider'))
    expect(modelOptions).toHaveLength(1)
    expect((modelOptions[0].element as HTMLOptionElement).disabled).toBe(false)
    expect(wrapper.get('#flight-model').findAll('option').some((option) =>
      option.text().includes('Pilot A only model'))).toBe(false)

    await wrapper.get('#flight-pilot').setValue('1')
    await flushPromises()
    const pilotAModelOptions = wrapper.get('#flight-model').findAll('option')
    expect(pilotAModelOptions.filter((option) => option.text().includes('Pilot A only model'))).toHaveLength(1)
    expect(pilotAModelOptions.filter((option) => option.text().includes('Shared Glider'))).toHaveLength(1)
    expect(mocks.listModels).toHaveBeenCalledWith(0, 20, 1)
    expect(mocks.listModels).toHaveBeenCalledWith(1, 20, 1)
  })

  it('surfaces ambiguous visible model names instead of allowing an ID selection', async () => {
    mocks.listModels.mockResolvedValue(pageOf([modelShared, { ...modelShared, id: 9 }]))
    const wrapper = trackedMount(ResourceEditor, { props: { open: true, kind: 'flights' } })
    await flushPromises()
    await wrapper.get('#flight-pilot').setValue('2')
    expect((wrapper.get('#flight-model').element as HTMLSelectElement).disabled).toBe(true)
    expect(wrapper.text()).toContain('same visible name')
  })

  it('shows an explicit empty state and clears model and battery selections when the pilot changes', async () => {
    const batteryA = { id: 11, pilots: [{ id: 1, name: 'Pilot A' }], name: 'Pilot A battery', status: 'ACTIVE' }
    const batteryB = { id: 12, pilots: [{ id: 2, name: 'Pilot B' }], name: 'Pilot B battery', status: 'ACTIVE' }
    mocks.listBatteries.mockResolvedValue(pageOf([batteryA, batteryB]))
    mocks.listPilots.mockResolvedValue(pageOf([pilotA, pilotB, pilotC]))
    mocks.listModels.mockImplementation(async (_page = 0, _size = 20, pilotId?: number) => pilotId === 2
      ? pageOf([modelShared])
      : pageOf([]))
    const wrapper = trackedMount(ResourceEditor, { props: { open: true, kind: 'flights' } })
    await flushPromises()
    await wrapper.get('#flight-pilot').setValue('2')
    await flushPromises()
    const modelOptions = wrapper.get('#flight-model').findAll('option')
    expect(modelOptions.filter((option) => option.text().includes('Shared Glider'))).toHaveLength(1)
    expect(modelOptions.some((option) => option.text().includes('Pilot A only model'))).toBe(false)
    await wrapper.get('#flight-model').setValue('7')
    await wrapper.get('#flight-batteries').setValue(['12'])
    expect((wrapper.get('#flight-model').element as HTMLSelectElement).value).toBe('7')
    await wrapper.get('#flight-pilot').setValue('3')
    await flushPromises()
    expect((wrapper.get('#flight-model').element as HTMLSelectElement).value).toBe('0')
    expect((wrapper.get('#flight-batteries').element as HTMLSelectElement).selectedOptions).toHaveLength(0)
    expect(wrapper.text()).toContain('No models are associated with this pilot')
  })

  it('ignores a deferred stale pilot model response after a later pilot selection', async () => {
    let finishPilotA: ((value: ReturnType<typeof pageOf>) => void) | undefined
    mocks.listModels.mockImplementation((_page = 0, _size = 20, pilotId?: number) => {
      if (pilotId === 1) return new Promise((resolve) => { finishPilotA = resolve })
      if (pilotId === 2) return Promise.resolve(pageOf([modelShared]))
      return Promise.resolve(pageOf([]))
    })
    const wrapper = trackedMount(ResourceEditor, { props: { open: true, kind: 'flights' } })
    await flushPromises()
    await wrapper.get('#flight-pilot').setValue('1')
    expect(wrapper.text()).toContain('Loading models for the selected pilot')
    await wrapper.get('#flight-pilot').setValue('2')
    await flushPromises()
    expect(wrapper.get('#flight-model').findAll('option').some((option) =>
      option.text().includes('Shared Glider'))).toBe(true)
    finishPilotA?.(pageOf([modelAOnly]))
    await flushPromises()
    expect(wrapper.get('#flight-model').findAll('option').map((option) => option.text()))
      .toContain('Shared Glider · Ready')
    expect(wrapper.get('#flight-model').findAll('option').some((option) =>
      option.text().includes('Pilot A only model'))).toBe(false)
    expect(wrapper.text()).not.toContain('Loading models for the selected pilot')
    expect(wrapper.text()).not.toContain('Could not load models')
  })

  it('renders the same evaluated selection when associated options are on page one or later pages', async () => {
    const guideModel = { ...modelA, batteryCompatibility: {
      minCells: 6, maxCells: 6, minCapacity: 2200, maxCapacity: 2200,
      minWeightGrams: 300, maxWeightGrams: 400,
    } }
    const packOne = { id: 21, pilots: [{ id: 1, name: 'Pilot A' }], name: 'Page pair one', cellCount: 3, capacity: 2200,
      cRating: 45, cycles: 0, purchaseDate: '2025-01-01', status: 'ACTIVE', weightGrams: 180 }
    const packTwo = { ...packOne, id: 22, name: 'Page pair two', weightGrams: 190 }
    async function renderPlacement(later: boolean): Promise<string> {
      mocks.listBatteries.mockImplementation(async (page = 0) => {
        const first = later ? [] : [packOne, packTwo]
        const second = later ? [packOne, packTwo] : []
        return pageOf(page === 0 ? first : second, 2, 2, page)
      })
      mocks.listModels.mockImplementation(async (page = 0, _size = 20, pilotId?: number) =>
        pilotId === 1 ? pageOf(page === (later ? 1 : 0) ? [guideModel] : [], 2, 1, page) : pageOf([]))
      const wrapper = trackedMount(ResourceEditor, { props: { open: true, kind: 'flights' } })
      await flushPromises()
      await wrapper.get('#flight-pilot').setValue('1')
      await flushPromises()
      await wrapper.get('#flight-model').setValue(String(guideModel.id))
      await wrapper.get('#flight-batteries').setValue(['21', '22'])
      await wrapper.get('#flight-connection-mode').setValue('SERIES')
      await flushPromises()
      return wrapper.get('.combination-summary').text()
    }

    const firstPageSummary = await renderPlacement(false)
    const laterPageSummary = await renderPlacement(true)
    expect(firstPageSummary).toContain('Combination: compatible')
    expect(firstPageSummary).toContain('Effective cells: 6')
    expect(firstPageSummary).toContain('Capacity: 2200 mAh')
    expect(firstPageSummary).toContain('Combined weight: 370 g')
    expect(laterPageSummary).toEqual(firstPageSummary)
  })

  it('loads all battery pages and keeps Show all inside active actual-pilot ownership', async () => {
    mocks.role = 'PILOT'
    const firstPageBatteries = [
      { id: 21, pilots: [{ id: 1, name: 'Pilot A' }], name: 'First page active', cellCount: 3, capacity: 2200,
        cRating: 45, cycles: 0, purchaseDate: '2025-01-01', status: 'ACTIVE', weightGrams: 180 },
      { id: 22, pilots: [{ id: 1, name: 'Pilot A' }], name: 'Retired own pack', cellCount: 3, capacity: 2200,
        cRating: 45, cycles: 0, purchaseDate: '2025-01-01', status: 'RETIRED', weightGrams: null },
      { id: 23, pilots: [{ id: 2, name: 'Pilot B' }], name: 'Other pilot pack', cellCount: 3, capacity: 2200,
        cRating: 45, cycles: 0, purchaseDate: '2025-01-01', status: 'ACTIVE', weightGrams: 180 },
    ]
    const latePageBatteries = [
      { id: 24, pilots: [{ id: 1, name: 'Pilot A' }], name: 'Later page active', cellCount: 3, capacity: 2200,
        cRating: 45, cycles: 0, purchaseDate: '2025-01-01', status: 'ACTIVE', weightGrams: 190 },
      { id: 25, pilots: [{ id: 3, name: 'Pilot C' }], name: 'Foreign pilot pack', cellCount: 3, capacity: 2200,
        cRating: 45, cycles: 0, purchaseDate: '2025-01-01', status: 'ACTIVE', weightGrams: 180 },
    ]
    mocks.listBatteries.mockImplementation(async (page = 0) => page === 0
      ? pageOf(firstPageBatteries, 2, 5, 0)
      : pageOf(latePageBatteries, 2, 5, 1))
    mocks.listModels.mockImplementation(async (_page = 0, _size = 20, pilotId?: number) =>
      pilotId === 1 ? pageOf([modelA]) : pageOf([]))
    mocks.listAirfields.mockResolvedValue(pageOf([{ id: 4, name: 'Shared field', latitude: 0, longitude: 0 }]))

    const wrapper = trackedMount(ResourceEditor, { props: { open: true, kind: 'flights' } })
    await flushPromises()
    expect(mocks.listBatteries).toHaveBeenCalledWith(0)
    expect(mocks.listBatteries).toHaveBeenCalledWith(1)
    await wrapper.get('#flight-pilot').setValue('1')
    await flushPromises()
    await wrapper.get('#flight-model').setValue('7')
    const availableValues = wrapper.get('#flight-batteries').findAll('option')
      .map((option) => option.attributes('value'))
    expect(availableValues).toEqual(['21', '24'])
    await wrapper.get('#flight-show-all').setValue(true)
    expect(wrapper.get('#flight-batteries').findAll('option').map((option) => option.attributes('value')))
      .toEqual(['21', '24'])
    await wrapper.get('#flight-batteries').setValue(['24'])
    expect((wrapper.get('#flight-batteries').element as HTMLSelectElement).selectedOptions[0].value).toBe('24')
  })

  it('shows the flight-create action to ADMIN and PILOT roles but not VIEWER', async () => {
    route.meta.resource = 'flights'
    for (const [role, visible] of [['ADMIN', true], ['PILOT', true], ['VIEWER', false]] as const) {
      mocks.role = role
      const wrapper = trackedMount(ResourceListView, { global: { stubs: { RouterLink: linkStub } } })
      if (visible) expect(wrapper.text()).toContain('Add flight')
      else expect(wrapper.text()).not.toContain('Add flight')
    }
  })
})

describe('pilot profile shared-model list', () => {
  it('hides Profile ID and offers pilot edit only to permitted managers', async () => {
    route.meta.resource = 'pilots'
    route.params.id = '1'
    mocks.role = 'PILOT'
    const permitted = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    expect(permitted.text()).not.toContain('Profile ID')
    const editTrigger = permitted.find('button[aria-label="Edit details"]')
    expect(editTrigger.exists()).toBe(true)
    await editTrigger.trigger('click')
    await flushPromises()
    expect(permitted.find('[role="dialog"]').attributes('aria-modal')).toBe('true')
    expect(permitted.get('#edit-resource-title').text()).toBe('Edit pilot')
    permitted.unmount()

    mocks.role = 'VIEWER'
    const viewer = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    expect(viewer.text()).not.toContain('Profile ID')
    expect(viewer.find('button[aria-label="Edit details"]').exists()).toBe(false)
  })

  it('loads the complete filtered model collection rather than only its first page', async () => {
    route.meta.resource = 'pilots'
    route.params.id = '2'
    mocks.role = 'VIEWER'
    mocks.listModels.mockImplementation(async (page = 0, _size = 20, pilotId?: number) => {
      if (pilotId === 1 || pilotId === 2) return pageOf(page === 0 ? [] : [modelShared], 2)
      return pageOf([modelA])
    })
    for (const pilotId of [1, 2]) {
      mocks.listModels.mockClear()
      route.params.id = String(pilotId)
      const wrapper = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
      await flushPromises()
      expect(mocks.listModels).toHaveBeenCalledWith(0, 20, pilotId)
      expect(mocks.listModels).toHaveBeenCalledWith(1, 20, pilotId)
      expect(wrapper.text()).toContain('Shared Glider')
      expect(wrapper.text()).toContain('Pilot A, Pilot B')
      expect(wrapper.find('.related-row').attributes('data-record-id')).toBe('7')
    }
  })
})

describe('shared battery association editor', () => {
  it('lists every pilot page, adds from a later page, and refreshes the same battery', async () => {
    route.meta.resource = 'batteries'
    route.params.id = '12'
    mocks.role = 'ADMIN'
    mocks.getBattery.mockResolvedValue(batteryA)
    const wrapper = trackedMount(ResourceDetailView, {
      attachTo: document.body, global: { stubs: { RouterLink: linkStub } },
    })
    await flushPromises()
    expect(wrapper.text()).toContain('Pilot A')
    const trigger = wrapper.find('button[aria-label="Edit pilot associations"]')
    expect(trigger.exists()).toBe(true)
    await trigger.trigger('click')
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenCalledWith(1)
    expect(wrapper.text()).toContain('Pilot B')
    await wrapper.findAll('label.association-option').at(1)?.get('input').setValue(true)
    mocks.getBattery.mockResolvedValueOnce(batteryShared)
    await wrapper.findAll('button').find((button) => button.text() === 'Save associations')?.trigger('click')
    await flushPromises()
    expect(mocks.addBatteryPilot).toHaveBeenCalledWith(12, { pilotId: 2 })
    expect(mocks.getBattery).toHaveBeenCalledWith(12)
    expect(wrapper.text()).toContain('Pilot A, Pilot B')
    expect(wrapper.text()).toContain('Shared Pack')
    expect(document.activeElement).toBe(
      wrapper.find('button[aria-label="Edit pilot associations"]').element)
  })

  it('keeps the editor loading until every pilot page resolves for a battery', async () => {
    route.meta.resource = 'batteries'
    route.params.id = '12'
    mocks.role = 'ADMIN'
    mocks.getBattery.mockResolvedValue(batteryA)
    let finishFirst!: (value: ReturnType<typeof pageOf>) => void
    let finishSecond!: (value: ReturnType<typeof pageOf>) => void
    const wrapper = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    mocks.listPilots.mockReset().mockImplementation((page = 0) => new Promise((resolve) => {
      if (page === 0) finishFirst = resolve
      else finishSecond = resolve
    }))
    await wrapper.find('button[aria-label="Edit pilot associations"]').trigger('click')
    await nextTick()
    expect(wrapper.text()).toContain('Loading all pilot profiles')
    expect(wrapper.find('fieldset.association-options').exists()).toBe(false)
    finishFirst(pageOf([pilotA], 2))
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenCalledWith(1)
    expect(wrapper.text()).toContain('Loading all pilot profiles')
    expect(wrapper.find('fieldset.association-options').exists()).toBe(false)
    finishSecond(pageOf([pilotB], 2))
    await flushPromises()
    expect(wrapper.find('fieldset.association-options').exists()).toBe(true)
    expect(wrapper.text()).toContain('Pilot B')
  })

  it('stages removal on cancel without requests and restores focus to the trigger', async () => {
    route.meta.resource = 'batteries'
    route.params.id = '12'
    mocks.role = 'ADMIN'
    mocks.getBattery.mockResolvedValue(batteryShared)
    const wrapper = trackedMount(ResourceDetailView, {
      attachTo: document.body, global: { stubs: { RouterLink: linkStub } },
    })
    await flushPromises()
    const trigger = wrapper.find('button[aria-label="Edit pilot associations"]')
    await trigger.trigger('click')
    await flushPromises()
    await wrapper.findAll('label.association-option').at(1)?.get('input').setValue(false)
    await wrapper.get('.modal-body button.button-secondary').trigger('click')
    await nextTick()
    expect(mocks.removeBatteryPilot).not.toHaveBeenCalled()
    expect(mocks.addBatteryPilot).not.toHaveBeenCalled()
    expect(document.activeElement).toBe(trigger.element)
    expect(wrapper.text()).toContain('Pilot A, Pilot B')
  })

  it('removes a pilot successfully and refreshes the same battery', async () => {
    route.meta.resource = 'batteries'
    route.params.id = '12'
    mocks.role = 'ADMIN'
    mocks.getBattery.mockResolvedValue(batteryShared)
    const wrapper = trackedMount(ResourceDetailView, {
      attachTo: document.body, global: { stubs: { RouterLink: linkStub } },
    })
    await flushPromises()
    await wrapper.find('button[aria-label="Edit pilot associations"]').trigger('click')
    await flushPromises()
    await wrapper.findAll('label.association-option').at(1)?.get('input').setValue(false)
    mocks.getBattery.mockResolvedValueOnce(batteryA)
    await wrapper.findAll('button').find((button) => button.text() === 'Save associations')?.trigger('click')
    await flushPromises()
    expect(mocks.removeBatteryPilot).toHaveBeenCalledWith(12, 2)
    expect(mocks.getBattery).toHaveBeenCalledWith(12)
    expect(wrapper.text()).toContain('Pilot A')
    expect(wrapper.text()).not.toContain('Pilot A, Pilot B')
    expect(document.activeElement).toBe(
      wrapper.find('button[aria-label="Edit pilot associations"]').element)
  })

  it('reports mutation failure, refreshes authoritative state, and restores focus on recovery', async () => {
    route.meta.resource = 'batteries'
    route.params.id = '12'
    mocks.role = 'ADMIN'
    mocks.getBattery.mockResolvedValue(batteryA)
    mocks.addBatteryPilot.mockRejectedValueOnce(new Error('association rejected'))
    const wrapper = trackedMount(ResourceDetailView, {
      attachTo: document.body, global: { stubs: { RouterLink: linkStub } },
    })
    await flushPromises()
    await wrapper.find('button[aria-label="Edit pilot associations"]').trigger('click')
    await flushPromises()
    await wrapper.findAll('label.association-option').at(1)?.get('input').setValue(true)
    await wrapper.findAll('button').find((button) => button.text() === 'Save associations')?.trigger('click')
    await flushPromises()
    expect(wrapper.find('[role="alert"]').text()).toContain('Unable to update pilot associations')
    expect(mocks.getBattery).toHaveBeenCalledWith(12)
    expect(wrapper.text()).not.toContain('Pilot A, Pilot B')
    await wrapper.get('.modal-body button.button-secondary').trigger('click')
    await nextTick()
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)
    expect(document.activeElement).toBe(
      wrapper.find('button[aria-label="Edit pilot associations"]').element)
  })

  it('ignores a delayed association response after navigation selects another battery', async () => {
    route.meta.resource = 'batteries'
    route.params.id = '12'
    mocks.role = 'ADMIN'
    let finish!: (value: typeof batteryShared) => void
    mocks.addBatteryPilot.mockImplementationOnce(() => new Promise((resolve) => { finish = resolve }))
    const wrapper = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    await wrapper.find('button[aria-label="Edit pilot associations"]').trigger('click')
    await flushPromises()
    await wrapper.findAll('label.association-option').at(1)?.get('input').setValue(true)
    await wrapper.findAll('button').find((button) => button.text() === 'Save associations')?.trigger('click')
    await flushPromises()
    const readsForTwelve = mocks.getBattery.mock.calls.filter(([id]) => id === 12).length
    route.params.id = '13'
    await flushPromises()
    finish(batteryShared)
    await flushPromises()
    expect(wrapper.text()).toContain('Other Pack')
    expect(wrapper.text()).not.toContain('Shared Pack')
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)
    expect(mocks.getBattery.mock.calls.filter(([id]) => id === 12)).toHaveLength(readsForTwelve)
  })

  it('ignores a delayed association response after navigating away and reselecting the same battery', async () => {
    route.meta.resource = 'batteries'
    route.params.id = '12'
    mocks.role = 'ADMIN'
    let finish!: (value: typeof batteryShared) => void
    mocks.addBatteryPilot.mockImplementationOnce(() => new Promise((resolve) => { finish = resolve }))
    const wrapper = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    await wrapper.find('button[aria-label="Edit pilot associations"]').trigger('click')
    await flushPromises()
    await wrapper.findAll('label.association-option').at(1)?.get('input').setValue(true)
    await wrapper.findAll('button').find((button) => button.text() === 'Save associations')?.trigger('click')
    await flushPromises()
    route.params.id = '13'
    await flushPromises()
    route.params.id = '12'
    await flushPromises()
    const readsForTwelve = mocks.getBattery.mock.calls.filter(([id]) => id === 12).length
    finish(batteryShared)
    await flushPromises()
    expect(wrapper.text()).toContain('Shared Pack')
    expect(wrapper.text()).not.toContain('Pilot A, Pilot B')
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)
    expect(mocks.getBattery.mock.calls.filter(([id]) => id === 12)).toHaveLength(readsForTwelve)
  })

  it('allows administrators to edit associations on a retired battery', async () => {
    route.meta.resource = 'batteries'
    route.params.id = '12'
    mocks.role = 'ADMIN'
    const retiredBattery = { ...batteryA, status: 'RETIRED' }
    const retiredShared = { ...batteryShared, status: 'RETIRED' }
    mocks.getBattery.mockResolvedValue(retiredBattery)
    const wrapper = trackedMount(ResourceDetailView, {
      attachTo: document.body, global: { stubs: { RouterLink: linkStub } },
    })
    await flushPromises()
    expect(wrapper.find('.retire-row').exists()).toBe(false)
    const trigger = wrapper.find('button[aria-label="Edit pilot associations"]')
    expect(trigger.exists()).toBe(true)
    await trigger.trigger('click')
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenCalledWith(1)
    expect(wrapper.text()).toContain('Pilot B')
    await wrapper.findAll('label.association-option').at(1)?.get('input').setValue(true)
    mocks.getBattery.mockResolvedValueOnce(retiredShared)
    await wrapper.findAll('button').find((button) => button.text() === 'Save associations')?.trigger('click')
    await flushPromises()
    expect(mocks.addBatteryPilot).toHaveBeenCalledWith(12, { pilotId: 2 })
    expect(mocks.getBattery).toHaveBeenCalledWith(12)
    expect(wrapper.text()).toContain('Pilot A, Pilot B')
    expect(wrapper.text()).toContain('Shared Pack')
    expect(document.activeElement).toBe(
      wrapper.find('button[aria-label="Edit pilot associations"]').element)
  })

  it('shows the association editor only to administrators on battery detail', async () => {
    route.meta.resource = 'batteries'
    route.params.id = '12'
    mocks.role = 'PILOT'
    mocks.getBattery.mockResolvedValue(batteryA)
    const manager = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    expect(manager.find('button[aria-label="Edit details"]').exists()).toBe(true)
    expect(manager.find('button[aria-label="Edit pilot associations"]').exists()).toBe(false)
    manager.unmount()
    mocks.role = 'VIEWER'
    const viewer = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    expect(viewer.find('button[aria-label="Edit details"]').exists()).toBe(false)
    expect(viewer.find('button[aria-label="Edit pilot associations"]').exists()).toBe(false)
    viewer.unmount()
    mocks.role = 'ADMIN'
    const admin = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    expect(admin.find('button[aria-label="Edit pilot associations"]').exists()).toBe(true)
  })
})

describe('shared battery selection and pilot detail lists', () => {
  const fullBattery = (id: number, name: string, pilots: Array<{ id: number; name: string }>,
    status = 'ACTIVE') => ({
    id, pilots, name, cellCount: 3, capacity: 2200, cRating: 45, chargeCRating: null,
    maxDischargeCRating: null, manufacturer: null, batteryType: null, cycles: 0,
    purchaseDate: '2025-01-01', status, weightGrams: 180,
  })

  it('includes shared active batteries for the selected pilot and excludes foreign or retired ones', async () => {
    mocks.role = 'ADMIN'
    mocks.listBatteries.mockResolvedValue(pageOf([
      fullBattery(31, 'Own active', [{ id: 1, name: 'Pilot A' }]),
      fullBattery(32, 'Shared active', [{ id: 1, name: 'Pilot A' }, { id: 2, name: 'Pilot B' }]),
      fullBattery(33, 'Own retired', [{ id: 1, name: 'Pilot A' }], 'RETIRED'),
      fullBattery(34, 'Foreign active', [{ id: 3, name: 'Pilot C' }]),
    ]))
    mocks.listModels.mockImplementation(async (_page = 0, _size = 20, pilotId?: number) =>
      pilotId === 1 || pilotId === 2 ? pageOf([modelA]) : pageOf([]))
    mocks.listAirfields.mockResolvedValue(emptyPage)
    const wrapper = trackedMount(ResourceEditor, { props: { open: true, kind: 'flights' } })
    await flushPromises()
    await wrapper.get('#flight-pilot').setValue('1')
    await flushPromises()
    expect(wrapper.get('#flight-batteries').findAll('option')
      .map((option) => option.attributes('value'))).toEqual(['31', '32'])
    await wrapper.get('#flight-batteries').setValue(['32'])
    await wrapper.get('#flight-pilot').setValue('2')
    await flushPromises()
    expect(wrapper.get('#flight-batteries').findAll('option')
      .map((option) => option.attributes('value'))).toEqual(['32'])
    expect((wrapper.get('#flight-batteries').element as HTMLSelectElement).selectedOptions).toHaveLength(0)
  })

  it('shows every battery associated with a pilot across all pages on pilot detail', async () => {
    route.meta.resource = 'pilots'
    route.params.id = '1'
    mocks.role = 'VIEWER'
    mocks.listModels.mockResolvedValue(emptyPage)
    mocks.listBatteries.mockImplementation(async (page = 0) => page === 0
      ? pageOf([
          fullBattery(31, 'Own pilot battery', [{ id: 1, name: 'Pilot A' }]),
          fullBattery(34, 'Foreign pilot battery', [{ id: 3, name: 'Pilot C' }]),
        ], 2, 3, 0)
      : pageOf([fullBattery(32, 'Shared pilot battery', [
          { id: 1, name: 'Pilot A' }, { id: 2, name: 'Pilot B' },
        ])], 2, 3, 1))
    const wrapper = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    expect(mocks.listBatteries).toHaveBeenCalledWith(0)
    expect(mocks.listBatteries).toHaveBeenCalledWith(1)
    expect(wrapper.text()).toContain('Own pilot battery')
    expect(wrapper.text()).toContain('Shared pilot battery')
    expect(wrapper.text()).not.toContain('Foreign pilot battery')
    expect(wrapper.findAll('.related-row').map((row) => row.attributes('data-record-id')))
      .toEqual(['31', '32'])
  })
})

describe('pilot and model detail read-only flight statistics', () => {
  it('shows Flight statistics immediately after the detail grid for pilot and model detail', async () => {
    mocks.role = 'VIEWER'
    route.meta.resource = 'pilots'
    route.params.id = '1'
    const pilotWrapper = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    expect(pilotWrapper.get('.detail-grid').element.nextElementSibling?.classList
      .contains('detail-statistics')).toBe(true)
    expect(pilotWrapper.get('.detail-statistics h2').text()).toBe('Flight statistics')
    expect(pilotWrapper.text()).toContain('Recorded flights')
    expect(pilotWrapper.text()).toContain('Comments')
    expect(pilotWrapper.text()).toContain('Audit history')
    expect(pilotWrapper.findAll('.detail-grid .detail-cell')
      .some((cell) => cell.text().includes('Flight statistics'))).toBe(false)
    expect(mocks.pilotStatistics).toHaveBeenCalledWith(1)
    pilotWrapper.unmount()

    route.meta.resource = 'models'
    route.params.id = '7'
    const modelWrapper = trackedMount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    expect(modelWrapper.get('.detail-grid').element.nextElementSibling?.classList
      .contains('detail-statistics')).toBe(true)
    expect(modelWrapper.text()).toContain('Flight summary')
    expect(modelWrapper.text()).toContain('PilotFlights')
    expect(modelWrapper.text()).toContain('Pilot A')
    expect(modelWrapper.text()).toContain('Recorded flights')
    expect(modelWrapper.findAll('.detail-grid .detail-cell')
      .some((cell) => cell.text().includes('Flight statistics'))).toBe(false)
    expect(mocks.modelStatistics).toHaveBeenCalledWith(7)
  })
})
