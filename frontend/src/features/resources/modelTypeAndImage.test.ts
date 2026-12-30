import { config, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../api/client'
import type { BatteryResponse } from '../../api/types'

config.global.stubs.Teleport = true

const mocks = vi.hoisted(() => ({
  createModel: vi.fn(),
  getModel: vi.fn(),
  modelStatistics: vi.fn(),
  pilotStatistics: vi.fn(),
  updateModel: vi.fn(),
  listModels: vi.fn(),
  uploadImage: vi.fn(),
  removeImage: vi.fn(),
  image: vi.fn(),
  pilotImage: vi.fn(),
  pilotUploadImage: vi.fn(),
  pilotRemoveImage: vi.fn(),
  maintenance: vi.fn(),
  listPilots: vi.fn(),
  listAirfields: vi.fn(),
  listBatteries: vi.fn(),
  createBattery: vi.fn(),
  updateBattery: vi.fn(),
  listFlights: vi.fn(),
  createFlight: vi.fn(),
  getFlight: vi.fn(),
  getBattery: vi.fn(),
  charges: vi.fn(),
  charge: vi.fn(),
  listComments: vi.fn(),
  listAudit: vi.fn(),
  attachmentsList: vi.fn(),
  attachmentsUpload: vi.fn(),
  attachmentsRemove: vi.fn(),
  attachmentsContent: vi.fn(),
  getStatistics: vi.fn(),
  route: { meta: { resource: 'models' }, params: { id: '7' }, query: {} },
}))

vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-router')>()
  return { ...actual, useRoute: () => mocks.route, useRouter: () => ({ push: vi.fn(), replace: vi.fn() }) }
})

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    models: {
      create: mocks.createModel,
      get: mocks.getModel,
      statistics: mocks.modelStatistics,
      update: mocks.updateModel,
      list: mocks.listModels,
      uploadImage: mocks.uploadImage,
      removeImage: mocks.removeImage,
      image: mocks.image,
      maintenance: mocks.maintenance,
    },
    pilots: { list: mocks.listPilots, statistics: mocks.pilotStatistics, image: mocks.pilotImage,
      uploadImage: mocks.pilotUploadImage, removeImage: mocks.pilotRemoveImage },
    airfields: { list: mocks.listAirfields },
    batteries: { list: mocks.listBatteries, create: mocks.createBattery, update: mocks.updateBattery,
      get: mocks.getBattery, charges: mocks.charges, charge: mocks.charge },
    flights: { list: mocks.listFlights, create: mocks.createFlight, get: mocks.getFlight },
    statistics: { get: mocks.getStatistics },
    comments: { list: mocks.listComments },
    audit: { list: mocks.listAudit },
    attachments: {
      list: mocks.attachmentsList, upload: mocks.attachmentsUpload,
      remove: mocks.attachmentsRemove, content: mocks.attachmentsContent,
    },
  },
}))

vi.mock('../../stores/auth', () => ({
  useAuthStore: () => ({ hasRole: (role: string) => role === 'ADMIN', isAuthenticated: false, role: 'ADMIN',
    username: 'test-pilot', session: { userId: 1 } }),
}))

import ResourceDetailView from './ResourceDetailView.vue'
import ResourceEditor from './ResourceEditor.vue'
import ResourceListView from './ResourceListView.vue'
import DashboardView from '../dashboard/DashboardView.vue'
import { modelSizeLabel } from './modelSizeLabel'

function emptyStatistics() {
  return {
    summary: { flightCount: 0, totalDurationSeconds: 0, averageDurationSeconds: 0, medianDurationSeconds: 0,
      totalTakeoffs: 0, totalLandings: 0 },
    timeline: { daily: [], monthly: [] },
    durationDistribution: {
      histogram: ['Under 1 min', '1 to under 2 min', '2 to under 5 min', '5 to under 10 min',
        '10 to under 15 min', '15 to under 30 min', '30 to under 60 min', '60 min or more'].map((label, index) => ({
        label, minimumSeconds: 0, maximumSeconds: index === 7 ? null : 60, flights: 0,
      })),
      shortestDurationSeconds: 0, longestDurationSeconds: 0, p10Seconds: 0, p25Seconds: 0, p50Seconds: 0,
      p75Seconds: 0, p90Seconds: 0,
    },
    timePatterns: {
      weekdays: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY']
        .map((key) => ({ key, flights: 0, totalDurationSeconds: 0 })),
      hours: Array.from({ length: 24 }, (_, index) => ({
        key: String(index), flights: 0, totalDurationSeconds: 0,
      })),
      months: Array.from({ length: 12 }, (_, index) => ({
        key: String(index + 1), flights: 0, totalDurationSeconds: 0,
      })),
    },
    rankings: { pilots: [], models: [], airfields: [] },
    batteryUsage: { totalBatteryPacks: 0, averageBatteryPacksPerFlight: 0, batteries: [] },
    yearOverYear: { years: [] },
  }
}

const emptyPage = { content: [], totalElements: 0, totalPages: 0, number: 0, size: 20, first: true,
  last: true, empty: true, numberOfElements: 0 }
const pageOf = <T,>(content: T[]) => ({ ...emptyPage, content, totalElements: content.length, totalPages: 1,
  empty: content.length === 0, numberOfElements: content.length })

const model = { id: 7, pilots: [{ id: 3, name: 'Sam Pilot' }, { id: 4, name: 'Alex Pilot' }], name: 'Ridge Glider', buildDate: '2024-05-01', status: 'READY', type: 'PLANE',
  imageUrl: '/api/models/7/image' }
const modelMetadata = { wingspanMm: 2400, lengthMm: 1180, weightGrams: 1234.5, manufacturer: 'Glider Works',
  sourceUrl: 'https://example.com/glider?ref=1', notes: 'Line one\nLine two' }
const modelWithMetadata = { ...model, ...modelMetadata }
const pilot = { id: 3, name: 'Sam Pilot', managerIds: [1], imageUrl: '/api/pilots/3/image',
  flightCount: 0, totalDurationSeconds: 0, lastFlightDate: null }
const modelStatistics = {
  summary: {
    averageDurationSeconds: 0, firstFlightDate: null, lastFlightDate: null,
    pilotFlights: [{ pilotId: 3, name: 'Sam Pilot', flights: 0 }],
  },
  activity: { monthly: [], lastMaintenanceDate: null, flightsSinceLastMaintenance: 0 },
  footprint: { airfields: [], averageBatteryPacksPerFlight: 0, averageTakeoffsPerFlight: 0,
    averageLandingsPerFlight: 0 },
}
const pilotStatistics = {
  summary: {
    averageDurationSeconds: 0, firstFlightDate: null, lastFlightDate: null,
    currentYear: 2026, currentYearFlightCount: 0,
  },
  activity: { monthly: [], daily: [], longestStreakDays: 0, latestStreakDays: 0, busiestDay: null },
  footprint: { distinctModelCount: 0, distinctAirfieldCount: 0, mostUsedModel: null, mostUsedAirfield: null,
    totalTakeoffs: 0, totalLandings: 0 },
}
const battery: BatteryResponse = { id: 12, pilots: [{ id: 3, name: 'Sam Pilot' }], name: 'Active pack', cellCount: 3, capacity: 2200,
  cRating: 45, chargeCRating: null, maxDischargeCRating: null, manufacturer: null, batteryType: null,
  cycles: 4, purchaseDate: '2025-01-01', status: 'ACTIVE', weightGrams: null,
  health: { score: 86, status: 'GOOD', trend: 'STABLE' } }
const linkStub = { template: '<a><slot /></a>' }
const png = () => new File([new Uint8Array([1, 2, 3])], 'plane.png', { type: 'image/png' })

async function chooseFile(wrapper: ReturnType<typeof mount>, selector: string, file: File): Promise<void> {
  const input = wrapper.get(selector)
  Object.defineProperty(input.element, 'files', { value: [file], configurable: true })
  await input.trigger('change')
}

async function openEditModal(detail: ReturnType<typeof mount>) {
  const trigger = detail.find('button[aria-label="Edit details"]')
  expect(trigger.exists()).toBe(true)
  await trigger.trigger('click')
  await flushPromises()
  expect(detail.find('[role="dialog"]').attributes('aria-modal')).toBe('true')
  expect(detail.get('#edit-resource-title').text()).toMatch(/^Edit (pilot|model|battery|flight)$/)
  return trigger
}

beforeEach(() => {
  mocks.route.meta.resource = 'models'
  mocks.route.params.id = '7'
  URL.createObjectURL = vi.fn(() => 'blob:mock-image')
  URL.revokeObjectURL = vi.fn()
  mocks.createModel.mockResolvedValue(model)
  mocks.getModel.mockResolvedValue(model)
  mocks.modelStatistics.mockReset().mockResolvedValue(modelStatistics)
  mocks.pilotStatistics.mockReset().mockResolvedValue(pilotStatistics)
  mocks.updateModel.mockResolvedValue(model)
  mocks.uploadImage.mockResolvedValue(model)
  mocks.removeImage.mockResolvedValue(model)
  mocks.image.mockResolvedValue(new Blob(['x'], { type: 'image/png' }))
  mocks.pilotImage.mockResolvedValue(new Blob(['pilot'], { type: 'image/png' }))
  mocks.pilotUploadImage.mockResolvedValue(pilot)
  mocks.pilotRemoveImage.mockResolvedValue(pilot)
  mocks.listModels.mockResolvedValue(pageOf([model]))
  mocks.listPilots.mockResolvedValue(pageOf([pilot]))
  mocks.listAirfields.mockResolvedValue(emptyPage)
  mocks.listBatteries.mockResolvedValue(emptyPage)
  mocks.listFlights.mockResolvedValue(emptyPage)
  mocks.createFlight.mockResolvedValue({ id: 11 })
  mocks.getFlight.mockResolvedValue({ ...model, id: 11, pilotId: 3, airfieldId: 2, modelId: 7,
    modelImageUrl: '/api/models/7/image', batteryIds: [], takeoffAt: '2026-01-01T10:00:00Z',
    durationSeconds: 300, event: 'No-pack flight' })
  mocks.getBattery.mockResolvedValue(battery)
  mocks.createBattery.mockResolvedValue(battery)
  mocks.updateBattery.mockResolvedValue(battery)
  mocks.charges.mockResolvedValue(emptyPage)
  mocks.charge.mockResolvedValue({ id: 21, batteryId: 12, chargedAt: '2026-01-01T10:00:00Z',
    capacityCharged: 1250, cellVoltages: [3.71, 3.72, 3.73], cellResistances: null, healthScore: 67 })
  mocks.listComments.mockResolvedValue(emptyPage)
  mocks.attachmentsList.mockReset().mockResolvedValue(emptyPage)
  mocks.listAudit.mockResolvedValue(emptyPage)
  mocks.getStatistics.mockResolvedValue(emptyStatistics())
  mocks.maintenance.mockResolvedValue(emptyPage)
})

async function openBatteryDetail(history: unknown[] = []): Promise<ReturnType<typeof mount>> {
  mocks.route.meta.resource = 'batteries'
  mocks.route.params.id = '12'
  mocks.getBattery.mockResolvedValue(battery)
  mocks.charges.mockResolvedValue(pageOf(history))
  const detail = mount(ResourceDetailView, { attachTo: document.body,
    global: { stubs: { RouterLink: true } } })
  mountedBatteryDetails.push(detail)
  await flushPromises()
  return detail
}

const mountedBatteryDetails: ReturnType<typeof mount>[] = []

afterEach(() => {
  mountedBatteryDetails.forEach((detail) => detail.unmount())
  mountedBatteryDetails.length = 0
})

describe('compatibility detail form feedback', () => {
  it('creates a model without blank bounds and clears a saved guide through the edit form', async () => {
    const create = mount(ResourceEditor, { props: { open: true, kind: 'models' } })
    await flushPromises()
    await create.get('#model-pilot').setValue('3')
    await create.get('#model-name').setValue('No guide model')
    await create.get('#model-type').setValue('DRONE')
    await create.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.createModel).toHaveBeenLastCalledWith(expect.objectContaining({
      name: 'No guide model', type: 'DRONE',
    }))
    expect(mocks.createModel.mock.lastCall?.[0].batteryCompatibility).toBeUndefined()

    mocks.route.meta.resource = 'models'
    mocks.route.params.id = '7'
    const guided = { ...model, batteryCompatibility: { minCells: 3, maxCells: 6,
      minCapacity: 2200, maxCapacity: 4400, minWeightGrams: 100, maxWeightGrams: 500 } }
    const cleared = { ...model, batteryCompatibility: null }
    mocks.getModel.mockResolvedValueOnce(guided).mockResolvedValue(cleared)
    mocks.updateModel.mockResolvedValue(cleared)
    const detail = mount(ResourceDetailView, { attachTo: document.body,
      global: { stubs: { RouterLink: linkStub } } })
    mountedBatteryDetails.push(detail)
    await flushPromises()
    await openEditModal(detail)
    for (const selector of [
      '#edit-model-guide-min-cells', '#edit-model-guide-max-cells',
      '#edit-model-guide-min-capacity', '#edit-model-guide-max-capacity',
      '#edit-model-guide-min-weight', '#edit-model-guide-max-weight',
    ]) await detail.get(selector).setValue('')
    await detail.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(mocks.updateModel).toHaveBeenLastCalledWith(7, expect.objectContaining({
      batteryCompatibility: { minCells: null, maxCells: null, minCapacity: null,
        maxCapacity: null, minWeightGrams: null, maxWeightGrams: null },
    }))
    expect(detail.findAll('.detail-cell').find((field) => field.text().startsWith('Battery guide'))?.text())
      .toContain('No guide')
  })

  it('displays and preserves model guide draft data after a nested field error', async () => {
    mocks.route.meta.resource = 'models'
    mocks.route.params.id = '7'
    mocks.getModel.mockResolvedValue({ ...model, batteryCompatibility: { minCells: 3, maxCells: 6 } })
    mocks.updateModel.mockRejectedValueOnce(new ApiError(400, 'Validation failed', {
      'batteryCompatibility.minCells': 'must be no greater than the maximum',
    }))
    const wrapper = mount(ResourceDetailView, { attachTo: document.body,
      global: { stubs: { RouterLink: linkStub } } })
    mountedBatteryDetails.push(wrapper)
    await flushPromises()
    await openEditModal(wrapper)
    await wrapper.get('#edit-model-name').setValue('Draft model name')
    await wrapper.get('#edit-model-guide-min-cells').setValue('8')
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(wrapper.get('#edit-model-guide-min-cells').element.parentElement?.textContent)
      .toContain('must be no greater than the maximum')
    expect((wrapper.get('#edit-model-name').element as HTMLInputElement).value).toBe('Draft model name')
    expect((wrapper.get('#edit-model-guide-min-cells').element as HTMLInputElement).value).toBe('8')
  })

  it('distinguishes unknown and known battery detail weights and retains weight edit errors', async () => {
    mocks.route.meta.resource = 'batteries'
    mocks.route.params.id = '12'
    mocks.getBattery.mockResolvedValue(battery)
    const unknownDetail = mount(ResourceDetailView, { attachTo: document.body,
      global: { stubs: { RouterLink: linkStub } } })
    mountedBatteryDetails.push(unknownDetail)
    await flushPromises()
    const unknownWeight = unknownDetail.findAll('.detail-cell')
      .find((field) => field.text().startsWith('Weight'))
    expect(unknownWeight?.text()).toContain('Unknown')
    expect(unknownWeight?.text()).not.toContain('0 g')

    mocks.getBattery.mockResolvedValue({ ...battery, weightGrams: 180.25 })
    const knownDetail = mount(ResourceDetailView, { attachTo: document.body,
      global: { stubs: { RouterLink: linkStub } } })
    mountedBatteryDetails.push(knownDetail)
    await flushPromises()
    expect(knownDetail.findAll('.detail-cell').find((field) => field.text().startsWith('Weight'))?.text())
      .toContain('180.25 g')

    mocks.updateBattery.mockRejectedValueOnce(new ApiError(400, 'Validation failed', {
      weightGrams: 'must be greater than 0',
    }))
    await openEditModal(knownDetail)
    await knownDetail.get('#edit-battery-name').setValue('Draft battery name')
    await knownDetail.get('#edit-battery-weight').setValue('0')
    await knownDetail.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(knownDetail.get('#edit-battery-weight').element.parentElement?.textContent).toContain('must be greater than 0')
    expect((knownDetail.get('#edit-battery-name').element as HTMLInputElement).value).toBe('Draft battery name')
    expect((knownDetail.get('#edit-battery-weight').element as HTMLInputElement).value).toBe('0')
    mocks.getBattery.mockResolvedValue({ ...battery, name: 'Draft battery name', weightGrams: null })
    mocks.updateBattery.mockResolvedValueOnce({ ...battery, name: 'Draft battery name', weightGrams: null })
    await knownDetail.get('#edit-battery-weight').setValue('')
    await knownDetail.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(mocks.updateBattery).toHaveBeenLastCalledWith(12, expect.objectContaining({ weightGrams: null }))
    expect(knownDetail.findAll('.detail-cell').find((field) => field.text().startsWith('Weight'))?.text())
      .toContain('Unknown')
  })
})

describe('model size label', () => {
  it('uses Rotor diameter only for helicopters and adds the unit on request', () => {
    expect(modelSizeLabel('HELICOPTER')).toBe('Rotor diameter')
    expect(modelSizeLabel('HELICOPTER', { includeUnit: true })).toBe('Rotor diameter (mm)')
    for (const type of ['PLANE', 'DRONE', 'OTHER', '', null, undefined] as const) {
      expect(modelSizeLabel(type), String(type)).toBe('Wingspan')
      expect(modelSizeLabel(type, { includeUnit: true }), String(type)).toBe('Wingspan (mm)')
    }
  })
})

describe('model create form', () => {
  async function fillCreate(wrapper: ReturnType<typeof mount>, type?: string): Promise<void> {
    await wrapper.get('#model-pilot').setValue('3')
    await wrapper.get('#model-name').setValue('Ridge Glider')
    if (type) await wrapper.get('#model-type').setValue(type)
  }

  it('requires a type selector offering every model type', async () => {
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'models' } })
    await flushPromises()

    const select = wrapper.get('#model-type')
    expect(select.attributes('required')).toBeDefined()
    expect(select.findAll('option').map((option) => option.attributes('value')))
      .toEqual(['', 'PLANE', 'HELICOPTER', 'DRONE', 'OTHER'])
    expect(wrapper.get('#model-image').attributes()).toMatchObject({ type: 'file', accept: 'image/jpeg,image/png' })

    await fillCreate(wrapper)
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.createModel).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('Select a model type.')
  })

  it('offers every model status and submits RETIRED through the create path', async () => {
    mocks.createModel.mockClear()
    mocks.createModel.mockResolvedValueOnce({ ...model, status: 'RETIRED' })
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'models' } })
    await flushPromises()
    const status = wrapper.get('#model-status')
    expect(status.findAll('option').map((option) => [option.attributes('value'), option.text()]))
      .toEqual([
        ['BUILDING', 'Building'], ['READY', 'Ready'], ['MAINTENANCE_NEEDED', 'Maintenance Needed'],
        ['CRASHED', 'Crashed'], ['RETIRED', 'Retired'],
      ])
    expect((status.element as HTMLSelectElement).value).toBe('BUILDING')
    await fillCreate(wrapper, 'PLANE')
    await status.setValue('RETIRED')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.createModel).toHaveBeenCalledWith(expect.objectContaining({
      status: 'RETIRED', type: 'PLANE',
    }))
  })

  it('submits blank guide bounds as no guide and renders nested create validation errors without losing drafts', async () => {
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'models' } })
    await flushPromises()
    await fillCreate(wrapper, 'PLANE')
    mocks.createModel.mockRejectedValueOnce(new ApiError(400, 'Validation failed', {
      'batteryCompatibility.minCells': 'Must not exceed maximum cells',
    }))
    await wrapper.get('#model-guide-min-cells').setValue('7')
    await wrapper.get('#model-guide-max-cells').setValue('6')
    await wrapper.get('#model-guide-max-capacity').setValue('4400')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.createModel).toHaveBeenLastCalledWith(expect.objectContaining({
      batteryCompatibility: { minCells: 7, maxCells: 6, minCapacity: null,
        maxCapacity: 4400, minWeightGrams: null, maxWeightGrams: null },
    }))
    expect(wrapper.get('#model-guide-min-cells').element).toHaveProperty('value', '7')
    expect(wrapper.get('#model-guide-max-capacity').element).toHaveProperty('value', '4400')
    expect(wrapper.get('#model-guide-min-cells').element.parentElement?.textContent)
      .toContain('Must not exceed maximum cells')
    await wrapper.get('#model-guide-min-cells').setValue('3')
    for (const selector of ['#model-guide-min-weight', '#model-guide-max-weight']) {
      await wrapper.get(selector).setValue('0.001')
      expect((wrapper.get(selector).element as HTMLInputElement).checkValidity()).toBe(true)
    }
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.createModel).toHaveBeenLastCalledWith(expect.objectContaining({
      batteryCompatibility: { minCells: 3, maxCells: 6, minCapacity: null,
        maxCapacity: 4400, minWeightGrams: 0.001, maxWeightGrams: 0.001 },
    }))
    expect(wrapper.emitted('saved')).toHaveLength(1)
  })

  it('requires an initial pilot selector on the battery create form', async () => {
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'batteries' } })
    await flushPromises()
    const pilotSelector = wrapper.get('#battery-pilot')
    expect(pilotSelector.attributes('required')).toBeDefined()
    expect((pilotSelector.element as HTMLSelectElement).value).toBe('')
    await wrapper.get('#battery-name').setValue('Pilotless pack')
    await wrapper.get('#battery-cells').setValue('2')
    await wrapper.get('#battery-capacity').setValue('2000')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.createBattery).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('Select a pilot.')
  })

  it('renders battery weight create errors and keeps other entered fields', async () => {
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'batteries' } })
    await flushPromises()
    await wrapper.get('#battery-pilot').setValue('3')
    await wrapper.get('#battery-name').setValue('Draft weighted pack')
    await wrapper.get('#battery-cells').setValue('3')
    await wrapper.get('#battery-capacity').setValue('2200')
    await wrapper.get('#battery-c-rating').setValue('45')
    await wrapper.get('#battery-date').setValue('2025-01-01')
    await wrapper.get('#battery-weight').setValue('0')
    mocks.createBattery.mockRejectedValueOnce(new ApiError(400, 'Validation failed', {
      weightGrams: 'must be greater than 0',
    }))
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(wrapper.get('#battery-weight').element.parentElement?.textContent).toContain('must be greater than 0')
    expect((wrapper.get('#battery-name').element as HTMLInputElement).value).toBe('Draft weighted pack')
    expect((wrapper.get('#battery-weight').element as HTMLInputElement).value).toBe('0')
  })

  it('creates an unknown-weight battery from a blank optional value', async () => {
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'batteries' } })
    await flushPromises()
    await wrapper.get('#battery-pilot').setValue('3')
    await wrapper.get('#battery-name').setValue('Unknown-weight pack')
    await wrapper.get('#battery-cells').setValue('3')
    await wrapper.get('#battery-capacity').setValue('2200')
    await wrapper.get('#battery-c-rating').setValue('45')
    await wrapper.get('#battery-date').setValue('2025-01-01')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.createBattery).toHaveBeenLastCalledWith(expect.objectContaining({
      name: 'Unknown-weight pack', weightGrams: null,
    }))
  })

  it('keeps continuous discharge and charge ratings independent of a blank maximum', async () => {
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'batteries' } })
    await flushPromises()
    await wrapper.get('#battery-pilot').setValue('3')
    await wrapper.get('#battery-name').setValue('Earlier charges')
    await wrapper.get('#battery-cells').setValue('3')
    await wrapper.get('#battery-capacity').setValue('2200')
    await wrapper.get('#battery-c-rating').setValue('45')
    await wrapper.get('#battery-charge-rating').setValue('2')
    await wrapper.get('#battery-cycles').setValue('7')
    expect((wrapper.get('#battery-max-rating').element as HTMLInputElement).value).toBe('')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.createBattery).toHaveBeenLastCalledWith(expect.objectContaining({
      cRating: 45, chargeCRating: 2, maxDischargeCRating: null, cycles: 7,
      purchaseDate: null, manufacturer: null, batteryType: null,
    }))
  })

  it('shows an earlier lifetime count separately from empty history and saves edited metadata', async () => {
    mocks.route.meta.resource = 'batteries'
    mocks.route.params.id = '12'
    const earlier = { ...battery, cycles: 7, chargeCRating: 2, manufacturer: 'Maker', batteryType: 'LiHV' }
    mocks.getBattery.mockResolvedValue(earlier)
    mocks.charges.mockResolvedValue(emptyPage)
    const detail = mount(ResourceDetailView, { attachTo: document.body, global: { stubs: { RouterLink: true } } })
    mountedBatteryDetails.push(detail)
    await flushPromises()
    const field = (label: string) => detail.findAll('.detail-cell')
      .find((item) => item.text().startsWith(label))?.text()
    expect(field('Lifetime cycles')).toContain('7')
    expect(field('Recorded charge entries')).toContain('0')
    expect(detail.get('.detail-title p').text()).toContain('0 recorded charge entries')
    expect(field('C-ratings')).toContain('Continuous discharge: 45 C · Charge: 2 C · Maximum discharge: Unknown')
    await openEditModal(detail)
    expect((detail.get('#edit-battery-max-rating').element as HTMLInputElement).value).toBe('')
    await detail.get('#edit-battery-charge-rating').setValue('')
    await detail.get('#edit-battery-cycles').setValue('0')
    const saved = { ...earlier, chargeCRating: null, cycles: 0 }
    mocks.updateBattery.mockResolvedValueOnce(saved)
    mocks.getBattery.mockResolvedValue(saved)
    await detail.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(mocks.updateBattery).toHaveBeenLastCalledWith(12, expect.objectContaining({
      cRating: 45, chargeCRating: null, maxDischargeCRating: null, cycles: 0,
    }))
    expect(field('Lifetime cycles')).toContain('0')
    expect(field('C-ratings')).toContain('Charge: Unknown')
  })

  it('creates the model with its type and skips the upload when no image is chosen', async () => {
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'models' } })
    await flushPromises()
    await fillCreate(wrapper, 'DRONE')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(mocks.createModel).toHaveBeenCalledWith({ pilotId: 3, name: 'Ridge Glider', buildDate: undefined,
      status: 'BUILDING', type: 'DRONE', wingspanMm: null, lengthMm: null, weightGrams: null,
      manufacturer: null, sourceUrl: null, notes: null })
    expect(mocks.uploadImage).not.toHaveBeenCalled()
    expect(wrapper.emitted('saved')).toHaveLength(1)
    expect(wrapper.emitted('close')).toHaveLength(1)
  })

  it('saves the model first and then uploads the chosen image', async () => {
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'models' } })
    await flushPromises()
    await fillCreate(wrapper, 'HELICOPTER')
    const file = png()
    await chooseFile(wrapper, '#model-image', file)
    expect(wrapper.find('[data-testid="image-preview"]').attributes('src')).toBe('blob:mock-image')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(mocks.createModel).toHaveBeenCalledOnce()
    expect(mocks.uploadImage).toHaveBeenCalledWith(7, file)
    expect(mocks.createModel.mock.invocationCallOrder[0]).toBeLessThan(mocks.uploadImage.mock.invocationCallOrder[0])
    expect(wrapper.emitted('close')).toHaveLength(1)
  })

  it('keeps the form open and retries only the upload after an upload failure', async () => {
    const { ApiError } = await import('../../api/client')
    mocks.uploadImage.mockRejectedValueOnce(new ApiError(400, 'Image must be a valid JPEG or PNG file'))
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'models' } })
    await flushPromises()
    await fillCreate(wrapper, 'PLANE')
    await chooseFile(wrapper, '#model-image', png())
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.text()).toContain('The model was saved, but its image could not be uploaded')
    expect(wrapper.emitted('saved')).toHaveLength(1)
    expect(wrapper.emitted('close')).toBeUndefined()

    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.createModel).toHaveBeenCalledOnce()
    expect(mocks.uploadImage).toHaveBeenCalledTimes(2)
    expect(wrapper.emitted('close')).toHaveLength(1)
  })

  it('rejects unsupported or oversized files before upload', async () => {
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'models' } })
    await flushPromises()
    await chooseFile(wrapper, '#model-image', new File(['x'], 'notes.txt', { type: 'text/plain' }))
    expect(wrapper.text()).toContain('Choose a JPEG or PNG image.')
    const huge = new File([new Uint8Array(5 * 1024 * 1024 + 1)], 'huge.png', { type: 'image/png' })
    await chooseFile(wrapper, '#model-image', huge)
    expect(wrapper.text()).toContain('The image must be 5 MiB or smaller.')
    expect(wrapper.find('[data-testid="image-preview"]').exists()).toBe(false)
  })

  it('exposes metadata fields with labels, ids, and documented constraints', async () => {
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'models' } })
    await flushPromises()
    for (const [id, label] of [
      ['model-length', 'Length (mm)'],
      ['model-weight', 'Empty weight (g)'],
      ['model-manufacturer', 'Manufacturer'],
      ['model-source-url', 'Source URL'],
      ['model-notes', 'Notes'],
    ] as const) {
      expect(wrapper.get(`label[for="${id}"]`).text()).toBe(label)
      expect(wrapper.find(`#${id}`).exists()).toBe(true)
    }
    expect(wrapper.find('#model-wingspan').exists()).toBe(true)
    for (const [type, label] of [
      ['PLANE', 'Wingspan (mm)'],
      ['DRONE', 'Wingspan (mm)'],
      ['OTHER', 'Wingspan (mm)'],
      ['HELICOPTER', 'Rotor diameter (mm)'],
    ] as const) {
      await wrapper.get('#model-type').setValue(type)
      expect(wrapper.get('label[for="model-wingspan"]').text(), type).toBe(label)
    }
    for (const id of ['model-wingspan', 'model-length']) {
      expect(wrapper.get(`#${id}`).attributes()).toMatchObject({
        type: 'number', min: '1', max: '2147483647', step: '1',
      })
    }
    expect(wrapper.get('#model-weight').attributes()).toMatchObject({
      type: 'number', min: '0', step: 'any',
    })
    const weightHint = wrapper.get('#model-weight').element.parentElement?.textContent ?? ''
    expect(weightHint).toContain('Empty weight must be greater than zero')
    expect(weightHint).toContain('excludes the battery')
    expect(weightHint).toContain('empty fuel tank for IC engines')
    expect(wrapper.get('#model-manufacturer').attributes('maxlength')).toBe('120')
    expect(wrapper.get('#model-source-url').attributes()).toMatchObject({
      type: 'url', maxlength: '2048',
    })
    expect(wrapper.get('#model-notes').element.tagName).toBe('TEXTAREA')
    expect(wrapper.get('#model-notes').attributes('maxlength')).toBe('2000')
  })

  it('relabels the size field for helicopters and keeps the value through live type changes', async () => {
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'models' } })
    await flushPromises()
    await fillCreate(wrapper, 'PLANE')
    const sizeInput = () => wrapper.get('#model-wingspan')
    expect(wrapper.get('label[for="model-wingspan"]').text()).toBe('Wingspan (mm)')
    await sizeInput().setValue('2400')
    await wrapper.get('#model-type').setValue('HELICOPTER')
    expect(wrapper.get('label[for="model-wingspan"]').text()).toBe('Rotor diameter (mm)')
    expect((sizeInput().element as HTMLInputElement).value).toBe('2400')
    await wrapper.get('#model-type').setValue('OTHER')
    expect(wrapper.get('label[for="model-wingspan"]').text()).toBe('Wingspan (mm)')
    expect((sizeInput().element as HTMLInputElement).value).toBe('2400')
    await wrapper.get('#model-type').setValue('HELICOPTER')
    expect(wrapper.get('label[for="model-wingspan"]').text()).toBe('Rotor diameter (mm)')
    expect(sizeInput().attributes()).toMatchObject({
      id: 'model-wingspan', type: 'number', min: '1', max: '2147483647', step: '1',
    })
    expect(sizeInput().attributes('name')).toBeUndefined()
    expect(sizeInput().attributes('required')).toBeUndefined()
    mocks.createModel.mockClear()
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.createModel).toHaveBeenCalledWith(expect.objectContaining({
      type: 'HELICOPTER', wingspanMm: 2400,
    }))
  })

  it('submits blank metadata as null and trims text and URL metadata', async () => {
    mocks.createModel.mockClear()
    const blank = mount(ResourceEditor, { props: { open: true, kind: 'models' } })
    await flushPromises()
    await fillCreate(blank, 'PLANE')
    await blank.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.createModel).toHaveBeenLastCalledWith(expect.objectContaining({
      wingspanMm: null, lengthMm: null, weightGrams: null,
      manufacturer: null, sourceUrl: null, notes: null,
    }))

    const filled = mount(ResourceEditor, { props: { open: true, kind: 'models' } })
    await flushPromises()
    await fillCreate(filled, 'PLANE')
    await filled.get('#model-wingspan').setValue('2400')
    await filled.get('#model-length').setValue('1180')
    await filled.get('#model-weight').setValue('1234.5')
    await filled.get('#model-manufacturer').setValue('  Glider Works  ')
    await filled.get('#model-source-url').setValue('  https://example.com/glider?ref=1  ')
    await filled.get('#model-notes').setValue('  First line\nSecond line  ')
    await filled.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.createModel).toHaveBeenLastCalledWith(expect.objectContaining({
      wingspanMm: 2400, lengthMm: 1180, weightGrams: 1234.5,
      manufacturer: 'Glider Works', sourceUrl: 'https://example.com/glider?ref=1',
      notes: 'First line\nSecond line',
    }))
  })
})

describe('model detail and edit form', () => {
  async function openEdit(): Promise<ReturnType<typeof mount>> {
    const detail = mount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    await openEditModal(detail)
    return detail
  }

  function detailCell(detail: ReturnType<typeof mount>, label: string) {
    return detail.findAll('.detail-cell').find((item) => item.get('span').text().trim() === label)
  }

  function badgeSummary(detail: ReturnType<typeof mount>) {
    return detail.findAll('.model-header-meta .detail-badge').map((badge) => ({
      label: badge.attributes('aria-label'), text: badge.text(),
    }))
  }

  it('shows the type and the model image from imageUrl', async () => {
    const detail = mount(ResourceDetailView, { global: { stubs: { RouterLink: true } } })
    await flushPromises()

    expect(detail.text()).toContain('Plane')
    expect(detail.text()).toContain('Sam Pilot')
    expect(detail.text()).toContain('Alex Pilot')
    expect(detail.text()).not.toContain('Model ID')
    expect(mocks.image).toHaveBeenCalledWith('/api/models/7/image')
    expect(detail.find('img[alt="Ridge Glider image"]').attributes('src')).toBe('blob:mock-image')
  })

  it('retains the existing image when only details change', async () => {
    const detail = await openEdit()
    expect((detail.get('#edit-model-type').element as HTMLSelectElement).value).toBe('PLANE')
    await detail.get('#edit-model-type').setValue('DRONE')
    await detail.get('[role="dialog"] form').trigger('submit')
    await flushPromises()

    expect(mocks.updateModel).toHaveBeenCalledWith(7, { name: 'Ridge Glider', buildDate: '2024-05-01',
      status: 'READY', type: 'DRONE', batteryCompatibility: {
        minCells: null, maxCells: null, minCapacity: null, maxCapacity: null,
        minWeightGrams: null, maxWeightGrams: null,
      }, wingspanMm: null, lengthMm: null, weightGrams: null, manufacturer: null, sourceUrl: null, notes: null })
    expect(mocks.uploadImage).not.toHaveBeenCalled()
    expect(mocks.removeImage).not.toHaveBeenCalled()
  })

  it('offers every model status, saves RETIRED in the edit dialog, and keeps unchanged drafts disabled', async () => {
    const updated = { ...model, status: 'RETIRED' }
    mocks.updateModel.mockClear()
    mocks.updateModel.mockResolvedValueOnce(updated)
    mocks.getModel.mockResolvedValueOnce(model).mockResolvedValue(updated)
    const detail = mount(ResourceDetailView, { attachTo: document.body,
      global: { stubs: { RouterLink: linkStub } } })
    mountedBatteryDetails.push(detail)
    await flushPromises()
    await openEditModal(detail)
    const status = detail.get('#edit-model-status')
    expect(status.findAll('option').map((option) => [option.attributes('value'), option.text()]))
      .toEqual([
        ['BUILDING', 'Building'], ['READY', 'Ready'], ['MAINTENANCE_NEEDED', 'Maintenance Needed'],
        ['CRASHED', 'Crashed'], ['RETIRED', 'Retired'],
      ])
    const saveButton = () => detail.get('[role="dialog"]').findAll('button')
      .find((button) => button.text() === 'Save changes')!
    expect(saveButton().attributes('disabled')).toBeDefined()
    await status.setValue('RETIRED')
    expect(saveButton().attributes('disabled')).toBeUndefined()
    await status.setValue('READY')
    expect(saveButton().attributes('disabled')).toBeDefined()
    await saveButton().trigger('click')
    await flushPromises()
    expect(mocks.updateModel).not.toHaveBeenCalled()
    await status.setValue('RETIRED')
    await detail.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(mocks.updateModel).toHaveBeenCalledWith(7, expect.objectContaining({ status: 'RETIRED' }))
    expect(detail.find('[role="dialog"]').exists()).toBe(false)
    expect(detail.get('.model-header-meta [aria-label="Status: Retired"]').text()).toBe('Retired')
    expect(detail.find('.detail-heading .status-chip').exists()).toBe(false)
    expect(document.activeElement).toBe(detail.find('button[aria-label="Edit details"]').element)
  })

  it('model-detail-badges-refresh updates every badge after a saved edit reloads the record', async () => {
    const updated = {
      ...modelWithMetadata, type: 'HELICOPTER', wingspanMm: 2500, buildDate: '2025-06-02',
      manufacturer: 'Rotor Works', status: 'MAINTENANCE_NEEDED',
    }
    mocks.getModel.mockResolvedValueOnce(modelWithMetadata).mockResolvedValue(updated)
    mocks.updateModel.mockClear()
    mocks.updateModel.mockResolvedValue(updated)
    const detail = mount(ResourceDetailView, { attachTo: document.body,
      global: { stubs: { RouterLink: linkStub } } })
    mountedBatteryDetails.push(detail)
    await flushPromises()
    expect(badgeSummary(detail)).toEqual([
      { label: 'Type: Plane', text: 'Plane' },
      { label: 'Wingspan: 2400 mm', text: '2400 mm' },
      { label: 'Status: Ready', text: 'Ready' },
      { label: 'Build date: 2024-05-01', text: '2024-05-01' },
      { label: 'Manufacturer: Glider Works', text: 'Glider Works' },
    ])
    await openEditModal(detail)
    await detail.get('#edit-model-type').setValue('HELICOPTER')
    await detail.get('#edit-model-wingspan').setValue('2500')
    await detail.get('#edit-model-date').setValue('2025-06-02')
    await detail.get('#edit-model-manufacturer').setValue('Rotor Works')
    await detail.get('#edit-model-status').setValue('MAINTENANCE_NEEDED')
    await detail.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(detail.find('[role="dialog"]').exists()).toBe(false)
    expect(mocks.updateModel).toHaveBeenCalledWith(7, expect.objectContaining({
      type: 'HELICOPTER', wingspanMm: 2500, buildDate: '2025-06-02',
      manufacturer: 'Rotor Works', status: 'MAINTENANCE_NEEDED',
    }))
    expect(badgeSummary(detail)).toEqual([
      { label: 'Type: Helicopter', text: 'Helicopter' },
      { label: 'Rotor diameter: 2500 mm', text: '2500 mm' },
      { label: 'Status: Maintenance Needed', text: 'Maintenance Needed' },
      { label: 'Build date: 2025-06-02', text: '2025-06-02' },
      { label: 'Manufacturer: Rotor Works', text: 'Rotor Works' },
    ])
    for (const label of ['Type', 'Build date', 'Wingspan', 'Rotor diameter', 'Manufacturer']) {
      expect(detailCell(detail, label), label).toBeUndefined()
    }
    expect(detailCell(detail, 'Length')?.get('strong').text()).toBe('1180 mm')
    expect(detailCell(detail, 'Empty weight')?.get('strong').text()).toBe('1234.5 g')
    expect(detailCell(detail, 'Source URL')?.get('a').text()).toBe(modelMetadata.sourceUrl)
    expect(detailCell(detail, 'Notes')?.get('strong').text()).toBe('Line one\nLine two')
  })

  it('uploads a replacement image after saving the details', async () => {
    const detail = await openEdit()
    const file = png()
    await chooseFile(detail, '#edit-model-image', file)
    await detail.get('[role="dialog"] form').trigger('submit')
    await flushPromises()

    expect(mocks.updateModel).toHaveBeenCalledOnce()
    expect(mocks.uploadImage).toHaveBeenCalledWith(7, file)
    expect(mocks.updateModel.mock.invocationCallOrder[0]).toBeLessThan(mocks.uploadImage.mock.invocationCallOrder[0])
  })

  it('restores the default image on request and refreshes the displayed image', async () => {
    const detail = await openEdit()
    const loadsBefore = mocks.image.mock.calls.length
    const reset = detail.findAll('button').find((button) => button.text().includes('Restore default image'))
    expect(reset).toBeDefined()
    await reset?.trigger('click')
    await flushPromises()

    expect(mocks.removeImage).toHaveBeenCalledWith(7)
    expect(mocks.updateModel).not.toHaveBeenCalled()
    expect(mocks.image.mock.calls.length).toBeGreaterThan(loadsBefore)
  })

  it('reports an upload failure while keeping the saved details', async () => {
    const { ApiError } = await import('../../api/client')
    mocks.uploadImage.mockRejectedValueOnce(new ApiError(400, 'Image must not exceed 16 megapixels'))
    const detail = await openEdit()
    await chooseFile(detail, '#edit-model-image', png())
    await detail.get('[role="dialog"] form').trigger('submit')
    await flushPromises()

    expect(detail.text()).toContain('The details were saved, but the image could not be uploaded')
    expect(detail.text()).toContain('Image must not exceed 16 megapixels')
  })

  it('exposes metadata fields in the edit dialog with labels, ids, and documented constraints', async () => {
    const detail = await openEdit()
    for (const [id, label] of [
      ['edit-model-length', 'Length (mm)'],
      ['edit-model-weight', 'Empty weight (g)'],
      ['edit-model-manufacturer', 'Manufacturer'],
      ['edit-model-source-url', 'Source URL'],
      ['edit-model-notes', 'Notes'],
    ] as const) {
      expect(detail.get(`label[for="${id}"]`).text()).toBe(label)
      expect(detail.find(`#${id}`).exists()).toBe(true)
    }
    expect(detail.find('#edit-model-wingspan').exists()).toBe(true)
    for (const [type, label] of [
      ['PLANE', 'Wingspan (mm)'],
      ['DRONE', 'Wingspan (mm)'],
      ['OTHER', 'Wingspan (mm)'],
      ['HELICOPTER', 'Rotor diameter (mm)'],
    ] as const) {
      mocks.getModel.mockResolvedValue({ ...model, type })
      const labelled = await openEdit()
      expect(labelled.get('label[for="edit-model-wingspan"]').text(), type).toBe(label)
      labelled.unmount()
    }
    for (const id of ['edit-model-wingspan', 'edit-model-length']) {
      expect(detail.get(`#${id}`).attributes()).toMatchObject({
        type: 'number', min: '1', max: '2147483647', step: '1',
      })
    }
    expect(detail.get('#edit-model-weight').attributes()).toMatchObject({
      type: 'number', min: '0', step: 'any',
    })
    const weightHint = detail.get('#edit-model-weight').element.parentElement?.textContent ?? ''
    expect(weightHint).toContain('Empty weight must be greater than zero')
    expect(weightHint).toContain('excludes the battery')
    expect(weightHint).toContain('empty fuel tank for IC engines')
    expect(detail.get('#edit-model-manufacturer').attributes('maxlength')).toBe('120')
    expect(detail.get('#edit-model-source-url').attributes()).toMatchObject({
      type: 'url', maxlength: '2048',
    })
    expect(detail.get('#edit-model-notes').element.tagName).toBe('TEXTAREA')
    expect(detail.get('#edit-model-notes').attributes('maxlength')).toBe('2000')
  })

  it('relabels the edit size field for helicopters and saves the unchanged draft value', async () => {
    mocks.getModel.mockResolvedValue(modelWithMetadata)
    mocks.updateModel.mockClear()
    mocks.updateModel.mockResolvedValue({ ...modelWithMetadata, type: 'HELICOPTER' })
    const detail = await openEdit()
    expect(detail.get('label[for="edit-model-wingspan"]').text()).toBe('Wingspan (mm)')
    expect((detail.get('#edit-model-wingspan').element as HTMLInputElement).value).toBe('2400')
    await detail.get('#edit-model-type').setValue('HELICOPTER')
    expect(detail.get('label[for="edit-model-wingspan"]').text()).toBe('Rotor diameter (mm)')
    expect((detail.get('#edit-model-wingspan').element as HTMLInputElement).value).toBe('2400')
    await detail.get('#edit-model-type').setValue('OTHER')
    expect(detail.get('label[for="edit-model-wingspan"]').text()).toBe('Wingspan (mm)')
    expect((detail.get('#edit-model-wingspan').element as HTMLInputElement).value).toBe('2400')
    await detail.get('#edit-model-type').setValue('HELICOPTER')
    expect(detail.get('label[for="edit-model-wingspan"]').text()).toBe('Rotor diameter (mm)')
    const sizeInput = detail.get('#edit-model-wingspan')
    expect(sizeInput.attributes()).toMatchObject({
      id: 'edit-model-wingspan', type: 'number', min: '1', max: '2147483647', step: '1',
    })
    expect(sizeInput.attributes('name')).toBeUndefined()
    expect(sizeInput.attributes('required')).toBeUndefined()
    await detail.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(mocks.updateModel).toHaveBeenCalledWith(7, expect.objectContaining({
      type: 'HELICOPTER', wingspanMm: 2400,
    }))
    detail.unmount()
  })

  it('prefills saved metadata and leaves null metadata blank in the edit dialog', async () => {
    mocks.getModel.mockResolvedValueOnce(modelWithMetadata)
    const saved = await openEdit()
    expect((saved.get('#edit-model-wingspan').element as HTMLInputElement).value).toBe('2400')
    expect((saved.get('#edit-model-length').element as HTMLInputElement).value).toBe('1180')
    expect((saved.get('#edit-model-weight').element as HTMLInputElement).value).toBe('1234.5')
    expect((saved.get('#edit-model-manufacturer').element as HTMLInputElement).value).toBe('Glider Works')
    expect((saved.get('#edit-model-source-url').element as HTMLInputElement).value)
      .toBe('https://example.com/glider?ref=1')
    expect((saved.get('#edit-model-notes').element as HTMLTextAreaElement).value).toBe('Line one\nLine two')
    saved.unmount()

    mocks.getModel.mockResolvedValue({ ...model, wingspanMm: null, lengthMm: null, weightGrams: null,
      manufacturer: null, sourceUrl: null, notes: null })
    const blank = await openEdit()
    for (const selector of ['#edit-model-wingspan', '#edit-model-length', '#edit-model-weight',
      '#edit-model-manufacturer', '#edit-model-source-url', '#edit-model-notes']) {
      expect((blank.get(selector).element as HTMLInputElement | HTMLTextAreaElement).value, selector).toBe('')
    }
    blank.unmount()
  })

  it('enables Save changes when only a new metadata field changes', async () => {
    const changes = [
      ['#edit-model-wingspan', '2500'],
      ['#edit-model-length', '1200'],
      ['#edit-model-weight', '1300.5'],
      ['#edit-model-manufacturer', 'Another Maker'],
      ['#edit-model-source-url', 'https://example.com/other'],
      ['#edit-model-notes', 'Different notes'],
    ] as const
    for (const [selector, value] of changes) {
      mocks.getModel.mockResolvedValue(modelWithMetadata)
      const detail = await openEdit()
      const saveButton = () => detail.get('[role="dialog"]').findAll('button')
        .find((button) => button.text() === 'Save changes')!
      expect(saveButton().attributes('disabled'), selector).toBeDefined()
      await detail.get(selector).setValue(value)
      expect(saveButton().attributes('disabled'), selector).toBeUndefined()
      detail.unmount()
    }
  })

  it('saves trimmed metadata, closes the dialog, refreshes the display, and restores focus', async () => {
    const updated = { ...modelWithMetadata, wingspanMm: 2500, manufacturer: 'New Maker',
      sourceUrl: 'https://example.com/new', notes: 'Updated notes' }
    mocks.getModel.mockResolvedValueOnce(modelWithMetadata).mockResolvedValue(updated)
    mocks.updateModel.mockClear()
    mocks.updateModel.mockResolvedValue(updated)
    const detail = mount(ResourceDetailView, { attachTo: document.body,
      global: { stubs: { RouterLink: linkStub } } })
    mountedBatteryDetails.push(detail)
    await flushPromises()
    await openEditModal(detail)
    await detail.get('#edit-model-wingspan').setValue('2500')
    await detail.get('#edit-model-manufacturer').setValue('  New Maker  ')
    await detail.get('#edit-model-source-url').setValue('  https://example.com/new  ')
    await detail.get('#edit-model-notes').setValue('  Updated notes  ')
    await detail.get('[role="dialog"] form').trigger('submit')
    await flushPromises()

    expect(mocks.updateModel).toHaveBeenCalledWith(7, {
      name: 'Ridge Glider', buildDate: '2024-05-01', status: 'READY', type: 'PLANE',
      batteryCompatibility: { minCells: null, maxCells: null, minCapacity: null, maxCapacity: null,
        minWeightGrams: null, maxWeightGrams: null },
      wingspanMm: 2500, lengthMm: 1180, weightGrams: 1234.5, manufacturer: 'New Maker',
      sourceUrl: 'https://example.com/new', notes: 'Updated notes',
    })
    expect(detail.find('[role="dialog"]').exists()).toBe(false)
    expect(detail.get('.model-header-meta [aria-label="Wingspan: 2500 mm"]').text()).toBe('2500 mm')
    expect(detail.get('.model-header-meta [aria-label="Manufacturer: New Maker"]').text()).toBe('New Maker')
    expect(detailCell(detail, 'Wingspan')).toBeUndefined()
    expect(detailCell(detail, 'Manufacturer')).toBeUndefined()
    expect(detailCell(detail, 'Length')?.get('strong').text()).toBe('1180 mm')
    expect(detailCell(detail, 'Empty weight')?.get('strong').text()).toBe('1234.5 g')
    expect(detailCell(detail, 'Source URL')?.get('a').text()).toBe('https://example.com/new')
    expect(detailCell(detail, 'Notes')?.get('strong').text()).toBe('Updated notes')
    expect(document.activeElement).toBe(detail.find('button[aria-label="Edit details"]').element)
  })

  it('submits blank metadata updates as null and refreshes displayed metadata', async () => {
    const cleared = { ...model, wingspanMm: null, lengthMm: null, weightGrams: null,
      manufacturer: null, sourceUrl: null, notes: 'Edited note' }
    mocks.getModel.mockResolvedValueOnce(modelWithMetadata).mockResolvedValue(cleared)
    mocks.updateModel.mockClear()
    mocks.updateModel.mockResolvedValue(cleared)
    const detail = await openEdit()
    await detail.get('#edit-model-wingspan').setValue('')
    await detail.get('#edit-model-length').setValue('')
    await detail.get('#edit-model-weight').setValue('')
    await detail.get('#edit-model-manufacturer').setValue('   ')
    await detail.get('#edit-model-source-url').setValue('   ')
    await detail.get('#edit-model-notes').setValue('  Edited note  ')
    await detail.get('[role="dialog"] form').trigger('submit')
    await flushPromises()

    expect(mocks.updateModel).toHaveBeenCalledWith(7, expect.objectContaining({
      wingspanMm: null, lengthMm: null, weightGrams: null,
      manufacturer: null, sourceUrl: null, notes: 'Edited note',
    }))
    expect(detail.get('.model-header-meta [aria-label="Wingspan: Not recorded"]').text()).toBe('Not recorded')
    expect(detail.get('.model-header-meta [aria-label="Manufacturer: Not recorded"]').text()).toBe('Not recorded')
    for (const label of ['Length', 'Empty weight', 'Source URL']) {
      expect(detailCell(detail, label)?.get('strong').text(), label).toBe('Not recorded')
    }
    for (const label of ['Type', 'Build date', 'Wingspan', 'Rotor diameter', 'Manufacturer']) {
      expect(detailCell(detail, label), label).toBeUndefined()
    }
    expect(detailCell(detail, 'Notes')?.get('strong').text()).toBe('Edited note')
    detail.unmount()
  })

  it('keeps the metadata draft and displays a server field error', async () => {
    mocks.getModel.mockResolvedValueOnce(modelWithMetadata)
    mocks.updateModel.mockClear()
    mocks.updateModel.mockRejectedValueOnce(new ApiError(400, 'Validation failed', {
      sourceUrl: 'Source URL must use a domain-name host.',
    }))
    const detail = await openEdit()
    await detail.get('#edit-model-source-url').setValue('https://192.168.0.1/product')
    await detail.get('#edit-model-notes').setValue('Draft note')
    await detail.get('[role="dialog"] form').trigger('submit')
    await flushPromises()

    expect(detail.find('[role="dialog"]').exists()).toBe(true)
    expect(detail.get('#edit-model-source-url').element.parentElement?.textContent)
      .toContain('Source URL must use a domain-name host.')
    expect((detail.get('#edit-model-source-url').element as HTMLInputElement).value)
      .toBe('https://192.168.0.1/product')
    expect((detail.get('#edit-model-notes').element as HTMLTextAreaElement).value).toBe('Draft note')
    expect(detail.get('.model-header-meta [aria-label="Type: Plane"]').text()).toBe('Plane')
    expect(detail.get('.model-header-meta [aria-label="Wingspan: 2400 mm"]').text()).toBe('2400 mm')
    expect(detail.get('.model-header-meta [aria-label="Manufacturer: Glider Works"]').text()).toBe('Glider Works')
    expect(detailCell(detail, 'Wingspan')).toBeUndefined()
    expect(detailCell(detail, 'Manufacturer')).toBeUndefined()
    expect(detailCell(detail, 'Source URL')?.get('a').text()).toBe(modelMetadata.sourceUrl)
    detail.unmount()
  })

  it('cancels metadata edits without a mutation request and restores focus', async () => {
    mocks.getModel.mockResolvedValueOnce(modelWithMetadata)
    mocks.updateModel.mockClear()
    const detail = mount(ResourceDetailView, { attachTo: document.body,
      global: { stubs: { RouterLink: linkStub } } })
    mountedBatteryDetails.push(detail)
    await flushPromises()
    await openEditModal(detail)
    await detail.get('#edit-model-wingspan').setValue('9999')
    await detail.get('#edit-model-manufacturer').setValue('Draft Maker')
    const cancel = detail.get('[role="dialog"]').findAll('button')
      .find((button) => button.text() === 'Cancel')
    expect(cancel).toBeDefined()
    await cancel!.trigger('click')
    await flushPromises()

    expect(mocks.updateModel).not.toHaveBeenCalled()
    expect(detail.find('[role="dialog"]').exists()).toBe(false)
    expect(badgeSummary(detail)).toEqual([
      { label: 'Type: Plane', text: 'Plane' },
      { label: 'Wingspan: 2400 mm', text: '2400 mm' },
      { label: 'Status: Ready', text: 'Ready' },
      { label: 'Build date: 2024-05-01', text: '2024-05-01' },
      { label: 'Manufacturer: Glider Works', text: 'Glider Works' },
    ])
    expect(detailCell(detail, 'Wingspan')).toBeUndefined()
    expect(detailCell(detail, 'Manufacturer')).toBeUndefined()
    expect(document.activeElement).toBe(detail.find('button[aria-label="Edit details"]').element)
  })

  it('shows formatted metadata, a safe external source link, and Not recorded for nulls', async () => {
    mocks.getModel.mockResolvedValue(modelWithMetadata)
    const detail = mount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    mountedBatteryDetails.push(detail)
    await flushPromises()
    expect(detail.get('.model-header-meta [aria-label="Wingspan: 2400 mm"]').text()).toBe('2400 mm')
    expect(detail.get('.model-header-meta [aria-label="Manufacturer: Glider Works"]').text()).toBe('Glider Works')
    for (const label of ['Type', 'Build date', 'Wingspan', 'Rotor diameter', 'Manufacturer']) {
      expect(detailCell(detail, label), label).toBeUndefined()
    }
    expect(detailCell(detail, 'Length')?.get('strong').text()).toBe('1180 mm')
    expect(detailCell(detail, 'Empty weight')?.get('strong').text()).toBe('1234.5 g')
    const link = detailCell(detail, 'Source URL')!.get('a')
    expect(link.text()).toBe('https://example.com/glider?ref=1')
    expect(link.attributes('href')).toBe('https://example.com/glider?ref=1')
    expect(link.attributes('target')).toBe('_blank')
    expect(link.attributes('rel')).toBe('noopener noreferrer')
    expect(detailCell(detail, 'Notes')?.get('strong').text()).toBe('Line one\nLine two')

    mocks.getModel.mockResolvedValue({ ...model, wingspanMm: null, lengthMm: null, weightGrams: null,
      manufacturer: null, sourceUrl: null, notes: null })
    const nulls = mount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    mountedBatteryDetails.push(nulls)
    await flushPromises()
    expect(nulls.get('.model-header-meta [aria-label="Wingspan: Not recorded"]').text()).toBe('Not recorded')
    expect(nulls.get('.model-header-meta [aria-label="Manufacturer: Not recorded"]').text()).toBe('Not recorded')
    expect(nulls.get('.model-header-meta [aria-label="Build date: 2024-05-01"]').text()).toBe('2024-05-01')
    for (const label of ['Length', 'Empty weight', 'Source URL', 'Notes']) {
      expect(detailCell(nulls, label)?.get('strong').text(), label).toBe('Not recorded')
    }
    for (const label of ['Type', 'Build date', 'Wingspan', 'Rotor diameter', 'Manufacturer']) {
      expect(detailCell(nulls, label), label).toBeUndefined()
    }
    expect(detailCell(nulls, 'Source URL')?.find('a').exists()).toBe(false)
  })

  it('labels the size badge by model type and keeps the value format', async () => {
    for (const [type, label] of [
      ['PLANE', 'Wingspan'],
      ['DRONE', 'Wingspan'],
      ['OTHER', 'Wingspan'],
      ['HELICOPTER', 'Rotor diameter'],
    ] as const) {
      mocks.getModel.mockResolvedValue({ ...modelWithMetadata, type })
      const detail = mount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
      mountedBatteryDetails.push(detail)
      await flushPromises()
      const badge = detail.get(`.model-header-meta [aria-label="${label}: 2400 mm"]`)
      expect(badge.text(), type).toBe('2400 mm')
      expect(detailCell(detail, 'Wingspan'), type).toBeUndefined()
      expect(detailCell(detail, 'Rotor diameter'), type).toBeUndefined()
    }

    mocks.getModel.mockResolvedValue({ ...model, type: 'HELICOPTER', wingspanMm: null })
    const empty = mount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    mountedBatteryDetails.push(empty)
    await flushPromises()
    expect(empty.get('.model-header-meta [aria-label="Rotor diameter: Not recorded"]').text()).toBe('Not recorded')
    expect(detailCell(empty, 'Wingspan')).toBeUndefined()
    expect(detailCell(empty, 'Rotor diameter')).toBeUndefined()
  })
})

describe('battery charge form and history', () => {
  const existingCharge = { id: 20, batteryId: 12, chargedAt: '2025-12-01T10:00:00Z',
    capacityCharged: 900, cellVoltages: [3.7, 3.8, 3.9], cellResistances: null, healthScore: 86 }
  const recordedCharge = { id: 21, batteryId: 12, chargedAt: '2026-01-01T10:00:00Z',
    capacityCharged: 1250, cellVoltages: [3.71, 3.72, 3.73], cellResistances: [8.25, 9.5, 10.75],
    healthScore: 67 }

  async function fillCharge(detail: ReturnType<typeof mount>, resistances?: string[]): Promise<void> {
    await detail.get('#charge-capacity').setValue('1250')
    for (const [index, voltage] of ['3.71', '3.72', '3.73'].entries()) {
      await detail.get(`#cell-voltage-${index + 1}`).setValue(voltage)
    }
    if (resistances) {
      for (const [index, resistance] of resistances.entries()) {
        await detail.get(`#cell-resistance-${index + 1}`).setValue(resistance)
      }
    }
  }

  function chargeTrigger(detail: ReturnType<typeof mount>) {
    return detail.findAll('button').find((button) => button.text().includes('Record charge'))
  }

  it('keeps an unknown lifetime total distinct from a nonzero recorded total after charging', async () => {
    mocks.route.meta.resource = 'batteries'
    mocks.route.params.id = '12'
    mocks.getBattery.mockResolvedValue({ ...battery, cycles: null, chargeCRating: 2 })
    mocks.charges.mockResolvedValue({ ...pageOf([existingCharge]), totalElements: 3 })
    const detail = mount(ResourceDetailView, { attachTo: document.body, global: { stubs: { RouterLink: true } } })
    mountedBatteryDetails.push(detail)
    await flushPromises()
    const field = (label: string) => detail.findAll('.detail-cell')
      .find((item) => item.text().startsWith(label))?.text()
    expect(field('Lifetime cycles')).toContain('Unknown')
    expect(field('Recorded charge entries')).toContain('3')
    expect(field('C-ratings')).toContain('Continuous discharge: 45 C · Charge: 2 C · Maximum discharge: Unknown')
    await chargeTrigger(detail)?.trigger('click')
    await fillCharge(detail)
    mocks.charges.mockResolvedValue({ ...pageOf([existingCharge, recordedCharge]), totalElements: 4 })
    await detail.get('.charge-panel form').trigger('submit')
    await flushPromises()
    expect(field('Lifetime cycles')).toContain('Unknown')
    expect(field('Recorded charge entries')).toContain('4')
    expect(document.activeElement).toBe(chargeTrigger(detail)?.element)
  })

  it('submits null for all-blank readings, refreshes the battery and history, and restores focus', async () => {
    const detail = await openBatteryDetail([existingCharge])
    expect(detail.get('.detail-title p').text()).toContain('1 recorded charge entry')
    const existingText = detail.find('.charge-row').text()
    mocks.getBattery.mockResolvedValue({ ...battery, cycles: 5,
      health: { score: 65, status: 'FAIR', trend: 'DECLINING' } })
    mocks.charges.mockResolvedValue(pageOf([existingCharge, { ...recordedCharge, cellResistances: null }]))
    await chargeTrigger(detail)?.trigger('click')
    await flushPromises()
    const batteryReadsBeforeSave = mocks.getBattery.mock.calls.length

    expect(detail.findAll('#cell-resistance-1, #cell-resistance-2, #cell-resistance-3')).toHaveLength(3)
    for (const cell of [1, 2, 3]) {
      expect(detail.get(`label[for="cell-resistance-${cell}"]`).text()).toContain(`Cell ${cell} resistance (mΩ)`)
    }
    await fillCharge(detail)
    await detail.get('.charge-panel form').trigger('submit')
    await flushPromises()

    expect(mocks.charge).toHaveBeenCalledWith(12, expect.objectContaining({
      capacityCharged: 1250, cellVoltages: [3.71, 3.72, 3.73], cellResistances: null,
    }))
    expect(mocks.getBattery).toHaveBeenCalledTimes(batteryReadsBeforeSave + 1)
    expect(mocks.charges).toHaveBeenCalledTimes(4)
    expect(mocks.charges).toHaveBeenLastCalledWith(12, 0)
    const cyclesField = detail.findAll('.detail-cell').find((field) => field.text().startsWith('Lifetime cycles'))
    expect(cyclesField?.text()).toContain('5')
    const recordedField = detail.findAll('.detail-cell').find((field) => field.text().startsWith('Recorded charge entries'))
    expect(recordedField?.text()).toContain('2')
    const healthCell = detail.findAll('.detail-cell').find((field) => field.get('span').text().trim() === 'Health')!
    expect(healthCell.get('.health-cell .status-chip').text()).toBe('Fair')
    expect(healthCell.get('.health-cell .health-score').text()).toBe('65')
    expect(healthCell.get('.health-cell .health-trend').attributes('aria-label')).toBe('Trend: Declining')
    const scoreFigure = detail.get('.battery-detail-health')
      .findAll('figure.battery-chart')
      .find((figure) => figure.attributes('data-chart-title') === 'Health score over time')!
    expect(scoreFigure.findAll('tbody tr').map((row) =>
      row.findAll('th, td').map((cell) => cell.text()))).toEqual([
      ['Active pack', '2025-12-01', '86'],
      ['Active pack', '2026-01-01', '67'],
    ])
    expect(detail.get('.detail-title p').text()).toContain('2 recorded charge entries')
    expect(detail.findAll('.charge-row')).toHaveLength(2)
    expect(detail.findAll('.charge-row')[0].text()).toBe(existingText)
    expect(detail.text()).not.toContain('0 mΩ')
    expect(detail.find('.charge-panel').exists()).toBe(false)
    expect(document.activeElement).toBe(chargeTrigger(detail)?.element)
  })

  it('submits resistance values in cell order and displays each milliohm value beside its cell', async () => {
    const detail = await openBatteryDetail([existingCharge])
    mocks.charges.mockResolvedValue(pageOf([existingCharge, recordedCharge]))
    mocks.charge.mockResolvedValue(recordedCharge)
    await chargeTrigger(detail)?.trigger('click')
    await flushPromises()
    await fillCharge(detail, ['8.25', '9.5', '10.75'])
    await detail.get('.charge-panel form').trigger('submit')
    await flushPromises()

    expect(mocks.charge).toHaveBeenCalledWith(12, expect.objectContaining({
      cellResistances: [8.25, 9.5, 10.75],
    }))
    const rows = detail.findAll('.charge-row')
    expect(rows[1].text()).toContain('C1 3.710V · 8.25 mΩ')
    expect(rows[1].text()).toContain('C2 3.720V · 9.5 mΩ')
    expect(rows[1].text()).toContain('C3 3.730V · 10.75 mΩ')
    expect(rows[0].text()).not.toContain('mΩ')
    expect(document.activeElement).toBe(chargeTrigger(detail)?.element)
  })

  it('shows field errors and submits nothing for partial or non-positive resistance input', async () => {
    for (const [readings, expectedError] of [
      [['8.25', '', '10.75'], 'every cell'],
      [['8.25', '0', '10.75'], 'greater than zero'],
      [['8.25', '-1', '10.75'], 'greater than zero'],
    ] as const) {
      const detail = await openBatteryDetail()
      await chargeTrigger(detail)?.trigger('click')
      await flushPromises()
      await fillCharge(detail, [...readings])
      await detail.get('.charge-panel form').trigger('submit')
      expect(detail.get('#charge-resistance-error').text()).toContain(expectedError)
      expect(mocks.charge).not.toHaveBeenCalled()
      detail.unmount()
      mocks.charge.mockClear()
    }
  })

  it('cancels without submitting or changing history and restores focus', async () => {
    const detail = await openBatteryDetail([existingCharge])
    const initialHistory = detail.find('.charge-row').text()
    await chargeTrigger(detail)?.trigger('click')
    await flushPromises()
    await fillCharge(detail, ['8.25', '9.5', '10.75'])
    await detail.get('.charge-panel button.button-secondary').trigger('click')
    await flushPromises()

    expect(mocks.charge).not.toHaveBeenCalled()
    expect(detail.find('.charge-row').text()).toBe(initialHistory)
    expect(detail.find('.charge-panel').exists()).toBe(false)
    expect(document.activeElement).toBe(chargeTrigger(detail)?.element)
  })
})

describe('model and flight lists', () => {
  it('shows type and image for every model row', async () => {
    const list = mount(ResourceListView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()

    expect(list.text()).toContain('TYPE')
    expect(list.text()).toContain('Plane')
    expect(list.text()).toContain('Sam Pilot')
    expect(list.text()).toContain('Alex Pilot')
    expect(mocks.image).toHaveBeenCalledWith('/api/models/7/image')
    expect(list.find('img[alt="Ridge Glider image"]').attributes('src')).toBe('blob:mock-image')
  })

  it('shows the model image in the flights list using the flight modelImageUrl', async () => {
    mocks.route.meta.resource = 'flights'
    mocks.listFlights.mockResolvedValue(pageOf([{ id: 11, pilotId: 3, airfieldId: 2, modelId: 7,
      modelImageUrl: '/api/models/7/image', batteryIds: [1], takeoffAt: '2026-01-01T10:00:00Z',
      durationSeconds: 300, takeoffLandingCount: 6 }]))
    const list = mount(ResourceListView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()

    expect(mocks.image).toHaveBeenCalledWith('/api/models/7/image')
    expect(list.find('img[alt="Ridge Glider image"]').attributes('src')).toBe('blob:mock-image')
    expect(list.text()).toContain('Ridge Glider')
    expect(list.text()).toContain('6 takeoffs and 6 landings')
  })

  it('renders an empty battery assignment as 0 packs in the flight register', async () => {
    mocks.route.meta.resource = 'flights'
    mocks.listFlights.mockResolvedValue(pageOf([{ id: 11, pilotId: 3, airfieldId: 2, modelId: 7,
      modelImageUrl: '/api/models/7/image', batteryIds: [], takeoffAt: '2026-01-01T10:00:00Z',
      durationSeconds: 300, takeoffLandingCount: 3, event: 'No-pack flight' }]))
    const list = mount(ResourceListView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()

    expect(list.text()).toContain('No-pack flight')
    expect(list.text()).toContain('0 packs')
    expect(list.text()).toContain('3 takeoffs and 3 landings')
  })

  it('falls back to a placeholder when the image cannot be loaded', async () => {
    mocks.image.mockRejectedValue(new Error('offline'))
    const list = mount(ResourceListView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()

    expect(list.find('img').exists()).toBe(false)
    expect(list.find('[role="img"][aria-label="Ridge Glider image"]').exists()).toBe(true)
  })

  describe('flight create form', () => {
    const activeBattery: BatteryResponse = { id: 12, pilots: [{ id: 3, name: 'Sam Pilot' }], name: 'Active pack', cellCount: 3,
      capacity: 2200, cRating: 45, chargeCRating: null, maxDischargeCRating: null, manufacturer: null, batteryType: null,
      cycles: 0, purchaseDate: '2025-01-01', status: 'ACTIVE', weightGrams: null,
      health: { score: 86, status: 'GOOD', trend: 'STABLE' } }

    it('keeps pilot-specific airfields disabled on failure and ignores a late previous pilot response', async () => {
      let resolveOld!: (value: ReturnType<typeof pageOf>) => void
      const old = new Promise<ReturnType<typeof pageOf>>((resolve) => { resolveOld = resolve })
      const otherPilot = { id: 4, name: 'Other pilot', managerIds: [1], imageUrl: '/api/pilots/4/image' }
      mocks.listPilots.mockResolvedValue(pageOf([pilot, otherPilot]))
      mocks.listModels.mockResolvedValue(pageOf([model]))
      mocks.listBatteries.mockResolvedValue(emptyPage)
      mocks.listAirfields.mockImplementation(async (index = 0, _size = 20, pilotId?: number) => {
        if (pilotId === 3) return old
        if (pilotId === 4 && index === 0) return { ...pageOf([]), totalPages: 2 }
        if (pilotId === 4) return pageOf([{ id: 10, name: 'Later field' }])
        return emptyPage
      })
      const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'flights' } })
      await flushPromises()
      await wrapper.get('#flight-pilot').setValue('3')
      await flushPromises()
      await wrapper.get('#flight-pilot').setValue('4')
      await flushPromises()
      expect(wrapper.get('#flight-airfield').text()).toContain('Later field')
      await wrapper.get('#flight-airfield').setValue('10')
      resolveOld(pageOf([{ id: 9, name: 'Obsolete field' }]))
      await flushPromises()
      expect(wrapper.get<HTMLSelectElement>('#flight-airfield').element.value).toBe('10')
      expect(wrapper.get('#flight-airfield').text()).not.toContain('Obsolete field')
      mocks.listAirfields.mockImplementation(async (_page = 0, _size = 20, pilotId?: number) => {
        if (pilotId === undefined) return pageOf([])
        throw new Error('offline')
      })
      await wrapper.get('#flight-pilot').setValue('3')
      await flushPromises()
      expect(wrapper.get<HTMLSelectElement>('#flight-airfield').element.disabled).toBe(true)
      expect(wrapper.text()).toContain('Retry airfield loading')
      wrapper.unmount()
    })

    it('shows an explicit empty-airfields state after a successful pilot-specific load', async () => {
      mocks.listPilots.mockResolvedValue(pageOf([pilot]))
      mocks.listModels.mockResolvedValue(pageOf([model]))
      mocks.listBatteries.mockResolvedValue(emptyPage)
      mocks.listAirfields.mockResolvedValue(emptyPage)
      const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'flights' } })
      await flushPromises()
      await wrapper.get('#flight-pilot').setValue('3')
      await flushPromises()

      expect(wrapper.text()).toContain('No airfields are available for this pilot.')
      expect(wrapper.text()).not.toContain('Retry airfield loading')
      expect(wrapper.get<HTMLSelectElement>('#flight-airfield').element.disabled).toBe(false)
      wrapper.unmount()
    })

    it('retries the selected pilot after failure and rejects late options from the previous pilot', async () => {
      let resolvePreviousPilot!: (value: ReturnType<typeof pageOf>) => void
      const previousPilotRequest = new Promise<ReturnType<typeof pageOf>>((resolve) => {
        resolvePreviousPilot = resolve
      })
      let selectedPilotAttempts = 0
      mocks.listPilots.mockResolvedValue(pageOf([pilot, { id: 4, name: 'Previous pilot', managerIds: [1], imageUrl: '/api/pilots/4/image' }]))
      mocks.listModels.mockResolvedValue(pageOf([model]))
      mocks.listBatteries.mockResolvedValue(emptyPage)
      mocks.listAirfields.mockImplementation(async (_page = 0, _size = 20, pilotId?: number) => {
        if (pilotId === 4) return previousPilotRequest
        if (pilotId === 3 && selectedPilotAttempts++ === 0) throw new Error('pilot-specific read failed')
        if (pilotId === 3) return pageOf([{ id: 30, name: 'Recovered current pilot field' }])
        return emptyPage
      })
      const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'flights' } })
      await flushPromises()

      await wrapper.get('#flight-pilot').setValue('4')
      await wrapper.get('#flight-pilot').setValue('3')
      await flushPromises()
      expect(wrapper.text()).toContain('Could not load selection options.')
      const retry = wrapper.findAll('button').find((button) => button.text() === 'Retry airfield loading')
      expect(retry).toBeDefined()
      await retry!.trigger('click')
      await flushPromises()

      expect(wrapper.get<HTMLSelectElement>('#flight-pilot').element.value).toBe('3')
      expect(wrapper.get('#flight-airfield').text()).toContain('Recovered current pilot field')
      expect(wrapper.get('#flight-airfield').text()).not.toContain('Previous pilot field')
      expect(wrapper.text()).not.toContain('Could not load selection options.')
      expect(wrapper.get<HTMLSelectElement>('#flight-airfield').element.disabled).toBe(false)

      resolvePreviousPilot(pageOf([{ id: 40, name: 'Previous pilot field' }]))
      await flushPromises()
      expect(wrapper.get<HTMLSelectElement>('#flight-pilot').element.value).toBe('3')
      expect(wrapper.get('#flight-airfield').text()).toContain('Recovered current pilot field')
      expect(wrapper.get('#flight-airfield').text()).not.toContain('Previous pilot field')
      wrapper.unmount()
    })

    it('clears a previous pilot-specific airfield error when the editor closes and reopens', async () => {
      mocks.listPilots.mockResolvedValue(pageOf([pilot]))
      mocks.listModels.mockResolvedValue(pageOf([model]))
      mocks.listBatteries.mockResolvedValue(emptyPage)
      mocks.listAirfields.mockImplementation(async (_page = 0, _size = 20, pilotId?: number) => {
        if (pilotId === undefined) return pageOf([])
        throw new Error('offline')
      })
      const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'flights' } })
      await flushPromises()
      await wrapper.get('#flight-pilot').setValue('3')
      await flushPromises()
      expect(wrapper.text()).toContain('Retry airfield loading')

      await wrapper.setProps({ open: false })
      await wrapper.setProps({ open: true })
      await flushPromises()
      expect(wrapper.text()).not.toContain('Retry airfield loading')
      expect(wrapper.text()).not.toContain('offline')
      expect(wrapper.get<HTMLSelectElement>('#flight-airfield').element.disabled).toBe(true)
      wrapper.unmount()
    })

    it('keeps a reopened editor loading when the previous visit finishes late', async () => {
      let resolveOld!: (value: ReturnType<typeof pageOf>) => void
      let resolveCurrent!: (value: ReturnType<typeof pageOf>) => void
      const old = new Promise<ReturnType<typeof pageOf>>((resolve) => { resolveOld = resolve })
      const current = new Promise<ReturnType<typeof pageOf>>((resolve) => { resolveCurrent = resolve })
      let requests = 0
      mocks.listPilots.mockResolvedValue(pageOf([pilot]))
      mocks.listModels.mockResolvedValue(pageOf([model]))
      mocks.listBatteries.mockResolvedValue(emptyPage)
      mocks.listAirfields.mockImplementation(async (_page = 0, _size = 20, pilotId?: number) => {
        if (pilotId === 3) return ++requests === 1 ? old : current
        return emptyPage
      })
      const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'flights' } })
      await flushPromises()
      await wrapper.get('#flight-pilot').setValue('3')
      await flushPromises()
      await wrapper.setProps({ open: false })
      await wrapper.setProps({ open: true })
      await flushPromises()
      await wrapper.get('#flight-pilot').setValue('3')
      await flushPromises()
      resolveOld(pageOf([{ id: 9, name: 'Old visit field' }]))
      await flushPromises()
      expect(wrapper.get<HTMLSelectElement>('#flight-airfield').element.disabled).toBe(true)
      expect(wrapper.text()).not.toContain('Old visit field')
      resolveCurrent(pageOf([{ id: 10, name: 'Current field' }]))
      await flushPromises()
      expect(wrapper.get<HTMLSelectElement>('#flight-airfield').element.disabled).toBe(false)
      expect(wrapper.get('#flight-airfield').text()).toContain('Current field')
      wrapper.unmount()
    })

    async function openFlightEditor(
      batteryOptions: BatteryResponse[],
      modelOptions: Array<typeof model & { batteryCompatibility?: unknown }> = [model],
    ): Promise<ReturnType<typeof mount>> {
      mocks.listAirfields.mockResolvedValue(pageOf([{ id: 9, name: 'North Field', latitude: 0, longitude: 0 }]))
      mocks.listBatteries.mockResolvedValue(pageOf(batteryOptions))
      mocks.listPilots.mockResolvedValue(pageOf([pilot]))
      mocks.listModels.mockResolvedValue(pageOf(modelOptions))
      const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'flights' } })
      await flushPromises()
      await wrapper.get('#flight-pilot').setValue('3')
      await flushPromises()
      await wrapper.get('#flight-model').setValue('7')
      await wrapper.get('#flight-airfield').setValue('9')
      return wrapper
    }

    it('allows an active battery to remain unselected and still submits an empty array', async () => {
      mocks.createFlight.mockClear()
      const wrapper = await openFlightEditor([
        activeBattery,
        { ...activeBattery, id: 13, name: 'Retired pack', status: 'RETIRED' },
        { ...activeBattery, id: 14, pilots: [{ id: 4, name: 'Alex Pilot' }], name: 'Other pilot pack' },
        { ...activeBattery, id: 15, name: 'Shared pilot pack',
          pilots: [{ id: 3, name: 'Sam Pilot' }, { id: 4, name: 'Alex Pilot' }] },
      ])
      for (const selector of ['#flight-pilot', '#flight-model', '#flight-airfield', '#flight-takeoff',
        '#flight-duration']) {
        expect(wrapper.get(selector).attributes('required')).toBeDefined()
      }
      const batteries = wrapper.get('#flight-batteries')
      expect(batteries.attributes('required')).toBeUndefined()
      expect(batteries.findAll('option').map((option) => option.attributes('value'))).toEqual(['12', '15'])
      expect(wrapper.text()).toContain('Battery selection is optional.')
      expect(wrapper.get('#flight-takeoff-landing-count').element).toHaveProperty('value', '1')
      expect(wrapper.get('label[for="flight-takeoff-landing-count"]').text()).toContain('Takeoffs and landings')
      await wrapper.get('form').trigger('submit')
      await flushPromises()

      expect(mocks.createFlight).toHaveBeenCalledWith(expect.objectContaining({ pilotId: 3, modelId: 7,
        airfieldId: 9, batteryIds: [], takeoffLandingCount: 1 }))
      expect(wrapper.text()).not.toContain('Select at least one active battery.')
      expect(wrapper.emitted('saved')).toHaveLength(1)
      expect(wrapper.emitted('close')).toHaveLength(1)
    })

    it('rejects non-positive, fractional, and out-of-range counts and submits a valid larger count', async () => {
      mocks.createFlight.mockClear()
      const wrapper = await openFlightEditor([])
      const count = wrapper.get('#flight-takeoff-landing-count')
      for (const invalid of ['0', '1.5', '2147483648']) {
        await count.setValue(invalid)
        await wrapper.get('form').trigger('submit')
        await flushPromises()
        expect(mocks.createFlight, `count ${invalid}`).not.toHaveBeenCalled()
        expect(wrapper.text()).toContain('Enter a whole number from 1 to 2147483647.')
      }

      await count.setValue('9')
      await wrapper.get('form').trigger('submit')
      await flushPromises()
      expect(mocks.createFlight).toHaveBeenCalledWith(expect.objectContaining({ takeoffLandingCount: 9 }))
    })

    it('allows a pilot with no active battery options to submit a flight', async () => {
      mocks.createFlight.mockClear()
      const wrapper = await openFlightEditor([
        { ...activeBattery, status: 'RETIRED' },
        { ...activeBattery, pilots: [{ id: 4, name: 'Alex Pilot' }], name: 'Other pilot pack' },
      ])
      expect(wrapper.get('#flight-batteries').findAll('option')).toHaveLength(0)
      await wrapper.get('form').trigger('submit')
      await flushPromises()

      expect(mocks.createFlight).toHaveBeenCalledWith(expect.objectContaining({ batteryIds: [] }))
      expect(wrapper.emitted('close')).toHaveLength(1)
    })

    it('still submits the selected active battery ID', async () => {
      mocks.createFlight.mockClear()
      const wrapper = await openFlightEditor([activeBattery])
      await wrapper.get('#flight-batteries').setValue(['12'])
      await wrapper.get('form').trigger('submit')
      await flushPromises()

      expect(mocks.createFlight).toHaveBeenCalledWith(expect.objectContaining({ batteryIds: [12] }))
    })

    it('assembles incomplete selections, filters definite mismatches, preserves selections, and warns on Show all save', async () => {
      const guide = { minCells: 6, maxCells: 6, minCapacity: 2200, maxCapacity: 3000,
        minWeightGrams: 300, maxWeightGrams: 400 }
      const guidedModel = { ...model, batteryCompatibility: guide }
      const packs: BatteryResponse[] = [
        { ...activeBattery, weightGrams: 180 },
        { ...activeBattery, id: 13, name: 'Second matched pack', weightGrams: 190 },
        { ...activeBattery, id: 14, name: 'Four-cell mismatch', cellCount: 4, weightGrams: 200 },
      ]
      const wrapper = await openFlightEditor(packs, [guidedModel, { ...guidedModel, id: 8, name: 'Alternate Glider',
        batteryCompatibility: { maxCells: 3 } }])

      expect(wrapper.text()).toContain('Combination: incomplete')
      await wrapper.get('#flight-batteries').setValue(['12'])
      expect(wrapper.text()).toContain('Combination: incomplete')
      expect(wrapper.text()).toContain('Effective cells: 3')
      expect((wrapper.get('form button[type="submit"]').element as HTMLButtonElement).disabled).toBe(true)
      mocks.createFlight.mockClear()
      await wrapper.get('form').trigger('submit')
      expect(mocks.createFlight).not.toHaveBeenCalled()
      expect(wrapper.text()).toContain('Adjust the selection or enable Show all')
      await wrapper.get('#flight-show-all').setValue(true)
      expect(wrapper.text()).toContain('This combination conflicts with a model guide or parallel cell-count requirement.')
      expect((wrapper.get('form button[type="submit"]').element as HTMLButtonElement).disabled).toBe(false)
      mocks.createFlight.mockRejectedValueOnce(new ApiError(400, 'Synthetic save failure'))
      await wrapper.get('form').trigger('submit')
      await flushPromises()
      expect(mocks.createFlight).toHaveBeenLastCalledWith(expect.objectContaining({ batteryIds: [12] }))
      expect(wrapper.text()).toContain('Synthetic save failure')
      expect((wrapper.get('#flight-batteries').element as HTMLSelectElement).selectedOptions[0]?.value).toBe('12')
      await wrapper.get('#flight-show-all').setValue(false)
      await wrapper.get('#flight-batteries').setValue(['12', '13'])
      expect(wrapper.text()).toContain('Choose Series or Parallel for two or more batteries.')
      expect((wrapper.get('#flight-connection-mode').element as HTMLSelectElement).disabled).toBe(false)
      mocks.createFlight.mockClear()
      await wrapper.get('form').trigger('submit')
      expect(mocks.createFlight).not.toHaveBeenCalled()
      await wrapper.get('#flight-connection-mode').setValue('SERIES')
      expect(wrapper.text()).toContain('Effective cells: 6')
      expect(wrapper.text()).toContain('Capacity: 2200 mAh')
      expect(wrapper.text()).toContain('Combined weight: 370 g')
      expect(wrapper.get('#flight-batteries').findAll('option').map((option) => option.attributes('value')))
        .toEqual(['12', '13'])
      await wrapper.get('#flight-show-all').setValue(true)
      expect(wrapper.get('#flight-batteries').findAll('option').map((option) => option.attributes('value')))
        .toContain('14')
      await wrapper.get('#flight-show-all').setValue(false)

      await wrapper.get('#flight-connection-mode').setValue('PARALLEL')
      expect(wrapper.text()).toContain('Effective cells: 3')
      expect(wrapper.text()).toContain('Capacity: 4400 mAh')
      expect(wrapper.text()).toContain('incompatible')
      expect(wrapper.get('#flight-batteries').findAll('option').map((option) => option.attributes('value')))
        .not.toContain('14')
      expect((wrapper.get('form button[type="submit"]').element as HTMLButtonElement).disabled).toBe(true)
      await wrapper.get('form').trigger('submit')
      expect(mocks.createFlight).not.toHaveBeenCalled()
      await wrapper.get('#flight-show-all').setValue(true)
      expect(wrapper.text()).toContain('This combination conflicts with a model guide or parallel cell-count requirement.')
      const incompatibleOption = wrapper.get('#flight-batteries').findAll('option')
        .find((option) => option.attributes('value') === '14')
      expect(incompatibleOption?.text()).toContain('incompatible with current selection')
      expect(incompatibleOption?.element).toHaveProperty('disabled', false)
      expect(wrapper.get('#flight-batteries').findAll('option').map((option) => option.attributes('value')))
        .toContain('14')
      expect((wrapper.get('form button[type="submit"]').element as HTMLButtonElement).disabled).toBe(false)
      expect((wrapper.get('#flight-batteries').element as HTMLSelectElement).selectedOptions).toHaveLength(2)
      await wrapper.get('#flight-model').setValue('8')
      expect((wrapper.get('#flight-batteries').element as HTMLSelectElement).selectedOptions).toHaveLength(2)
      await wrapper.get('#flight-connection-mode').setValue('SERIES')
      expect((wrapper.get('#flight-batteries').element as HTMLSelectElement).selectedOptions).toHaveLength(2)
      await wrapper.get('#flight-show-all').setValue(false)
      expect((wrapper.get('#flight-batteries').element as HTMLSelectElement).selectedOptions).toHaveLength(2)

      await wrapper.get('#flight-show-all').setValue(true)
      await wrapper.get('#flight-connection-mode').setValue('PARALLEL')
      await wrapper.get('form').trigger('submit')
      await flushPromises()
      expect(mocks.createFlight).toHaveBeenCalledWith(expect.objectContaining({
        batteryIds: [12, 13], batteryConnectionMode: 'PARALLEL',
      }))
    })

    it('keeps unknown-weight combinations selectable and saveable without Show all', async () => {
      const guidedModel = { ...model, batteryCompatibility: {
        minCells: 6, maxCells: 6, minCapacity: 2200, maxCapacity: 2200,
        minWeightGrams: 200, maxWeightGrams: 400,
      } }
      const known = { ...activeBattery, weightGrams: 180 }
      const unknown = { ...activeBattery, id: 14, name: 'Unknown weight pack', weightGrams: null }
      const wrapper = await openFlightEditor([known, unknown], [guidedModel])
      await wrapper.get('#flight-batteries').setValue(['12', '14'])
      await wrapper.get('#flight-connection-mode').setValue('SERIES')

      expect(wrapper.text()).toContain('Combined weight: unknown')
      expect(wrapper.text()).toContain('weight guide cannot be evaluated')
      expect(wrapper.text()).not.toContain('outside the model guide')
      expect((wrapper.get('form button[type="submit"]').element as HTMLButtonElement).disabled).toBe(false)
      await wrapper.get('form').trigger('submit')
      await flushPromises()
      expect(mocks.createFlight).toHaveBeenCalledWith(expect.objectContaining({
        batteryIds: [12, 14], batteryConnectionMode: 'SERIES',
      }))
    })

    it('saves a warned final below-minimum selection only with Show all and resets new-flight drafts', async () => {
      const wrapper = await openFlightEditor([activeBattery],
        [{ ...model, batteryCompatibility: { minCells: 6 } }])
      await wrapper.get('#flight-batteries').setValue(['12'])
      mocks.createFlight.mockClear()
      await wrapper.get('form').trigger('submit')
      expect(mocks.createFlight).not.toHaveBeenCalled()
      expect(wrapper.get('.combination-summary').text()).toContain('Combination: incomplete')
      await wrapper.get('#flight-show-all').setValue(true)
      expect(wrapper.text()).toContain('It can still be saved because Show all is enabled.')
      await wrapper.get('form').trigger('submit')
      await flushPromises()
      expect(mocks.createFlight).toHaveBeenLastCalledWith(expect.objectContaining({ batteryIds: [12] }))
      expect(wrapper.emitted('saved')).toHaveLength(1)
      await wrapper.setProps({ open: false })
      await wrapper.setProps({ open: true })
      await flushPromises()
      expect(wrapper.get('#flight-show-all').element).toHaveProperty('checked', false)
      expect((wrapper.get('#flight-batteries').element as HTMLSelectElement).selectedOptions).toHaveLength(0)
      expect(wrapper.get('#flight-connection-mode').element).toHaveProperty('value', '')
    })

    it('truthfully warns and permits saving a no-guide parallel cell mismatch through Show all', async () => {
      const wrapper = await openFlightEditor([
        { ...activeBattery, cellCount: 3, weightGrams: 180 },
        { ...activeBattery, id: 14, name: 'Four-cell pack', cellCount: 4, weightGrams: 200 },
      ], [{ ...model, batteryCompatibility: null }])
      await wrapper.get('#flight-batteries').setValue(['12', '14'])
      await wrapper.get('#flight-connection-mode').setValue('PARALLEL')
      expect(wrapper.text()).toContain('Parallel batteries must have the same cell count.')
      await wrapper.get('#flight-show-all').setValue(true)
      expect(wrapper.text()).toContain('This combination conflicts with a model guide or parallel cell-count requirement.')
      expect(wrapper.text()).not.toContain('outside the model guide')
      expect((wrapper.get('form button[type="submit"]').element as HTMLButtonElement).disabled).toBe(false)
      await wrapper.get('form').trigger('submit')
      await flushPromises()
      expect(mocks.createFlight).toHaveBeenCalledWith(expect.objectContaining({
        batteryIds: [12, 14], batteryConnectionMode: 'PARALLEL',
      }))
    })
  })

  describe('empty battery flight detail summaries', () => {
    const emptyBatteryFlight = { id: 11, pilotId: 3, airfieldId: 2, modelId: 7,
      modelImageUrl: '/api/models/7/image', batteryIds: [], takeoffAt: '2026-01-01T10:00:00Z',
      durationSeconds: 300, takeoffLandingCount: 4, event: 'No-pack flight' }

    it('shows 0 packs in flight detail and a model related-flight row', async () => {
      mocks.route.meta.resource = 'flights'
      mocks.route.params.id = '11'
      mocks.getFlight.mockResolvedValue(emptyBatteryFlight)
      const detail = mount(ResourceDetailView, { global: { stubs: { RouterLink: true } } })
      await flushPromises()

      const batteryField = detail.findAll('.detail-cell')
        .find((field) => field.text().startsWith('Batteries'))
      expect(batteryField?.text()).toContain('0 packs')
      expect(detail.text()).toContain('4 each')

      mocks.route.meta.resource = 'models'
      mocks.route.params.id = '7'
      mocks.listFlights.mockResolvedValue(pageOf([emptyBatteryFlight]))
      const modelDetail = mount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
      await flushPromises()
      expect(mocks.listFlights).toHaveBeenLastCalledWith({ modelId: 7, page: 0 })
      expect(modelDetail.find('.related-list').text()).toContain('4 takeoffs and landings')
    })
  })

  it('shows the shared count in the dashboard flight summary', async () => {
    mocks.listFlights.mockResolvedValue(pageOf([{ id: 11, pilotId: 3, airfieldId: 2, modelId: 7,
      batteryIds: [], takeoffAt: '2026-01-01T10:00:00Z', durationSeconds: 300,
      takeoffLandingCount: 5 }]))
    mocks.listModels.mockResolvedValue(pageOf([model]))
    mocks.listPilots.mockResolvedValue(pageOf([pilot]))
    const dashboard = mount(DashboardView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()

    expect(dashboard.text()).toContain('5 takeoffs and 5 landings')
  })


  it('renders model detail statistics and keeps detail content when statistics fail', async () => {
    mocks.route.meta.resource = 'models'
    mocks.route.params.id = '7'
    const detail = mount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    const grid = detail.get('.detail-grid')
    expect(grid.element.nextElementSibling?.classList.contains('detail-statistics')).toBe(true)
    expect(detail.get('.detail-statistics h2').text()).toBe('Flight statistics')
    expect(detail.text()).toContain('Pilot')
    expect(detail.text()).toContain('Sam Pilot')
    expect(detail.text()).toContain('Recorded flights')
    expect(detail.text()).toContain('Maintenance history')
    expect(detail.findAll('.detail-grid .detail-cell')
      .some((cell) => cell.text().includes('Flight statistics'))).toBe(false)
    expect(mocks.modelStatistics).toHaveBeenCalledTimes(1)
    expect(mocks.modelStatistics).toHaveBeenCalledWith(7)

    mocks.modelStatistics.mockRejectedValueOnce(new ApiError(500, 'Model statistics unavailable'))
    const failed = mount(ResourceDetailView, { global: { stubs: { RouterLink: linkStub } } })
    await flushPromises()
    expect(failed.get('[role="alert"]').text()).toContain('Model statistics unavailable')
    expect(failed.text()).toContain('Ridge Glider')
    expect(failed.text()).toContain('Recorded flights')
    expect(failed.text()).toContain('Retry statistics')
    expect(failed.findAll('.detail-grid .detail-cell')
      .some((cell) => cell.text().includes('Flight statistics'))).toBe(false)
  })
})
