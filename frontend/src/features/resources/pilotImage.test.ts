import { config, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { reactive } from 'vue'
import { ApiError } from '../../api/client'

config.global.stubs.Teleport = true

const mocks = vi.hoisted(() => ({
  createPilot: vi.fn(),
  getPilot: vi.fn(),
  pilotStatistics: vi.fn(),
  modelStatistics: vi.fn(),
  updatePilot: vi.fn(),
  listPilots: vi.fn(),
  uploadPilotImage: vi.fn(),
  removePilotImage: vi.fn(),
  pilotImage: vi.fn(),
  addManager: vi.fn(),
  removeManager: vi.fn(),
  getModel: vi.fn(),
  updateModel: vi.fn(),
  listModels: vi.fn(),
  uploadModelImage: vi.fn(),
  removeModelImage: vi.fn(),
  modelImage: vi.fn(),
  listAirfields: vi.fn(),
  listBatteries: vi.fn(),
  listFlights: vi.fn(),
  listComments: vi.fn(),
  listAudit: vi.fn(),
  attachmentsList: vi.fn(),
  attachmentsUpload: vi.fn(),
  attachmentsRemove: vi.fn(),
  attachmentsContent: vi.fn(),
  listUsers: vi.fn(),
  role: 'ADMIN',
  route: { meta: { resource: 'pilots' }, params: { id: '3' }, query: {} },
}))

vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-router')>()
  return { ...actual, useRoute: () => route, useRouter: () => ({ push: vi.fn(), replace: vi.fn() }) }
})

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    pilots: {
      create: mocks.createPilot,
      get: mocks.getPilot,
      statistics: mocks.pilotStatistics,
      update: mocks.updatePilot,
      list: mocks.listPilots,
      uploadImage: mocks.uploadPilotImage,
      removeImage: mocks.removePilotImage,
      image: mocks.pilotImage,
      addManager: mocks.addManager,
      removeManager: mocks.removeManager,
    },
    models: {
      get: mocks.getModel,
      statistics: mocks.modelStatistics,
      update: mocks.updateModel,
      list: mocks.listModels,
      setStatus: vi.fn(),
      uploadImage: mocks.uploadModelImage,
      removeImage: mocks.removeModelImage,
      image: mocks.modelImage,
      maintenance: vi.fn().mockResolvedValue({ content: [], totalElements: 0, totalPages: 0, page: 0, size: 20 }),
      addMaintenance: vi.fn(),
      correctMaintenance: vi.fn(),
      addPilot: vi.fn(),
      removePilot: vi.fn(),
    },
    airfields: { list: mocks.listAirfields },
    batteries: { list: mocks.listBatteries, charges: vi.fn() },
    flights: { list: mocks.listFlights },
    comments: { list: mocks.listComments, add: vi.fn() },
    audit: { list: mocks.listAudit },
    attachments: {
      list: mocks.attachmentsList, upload: mocks.attachmentsUpload,
      remove: mocks.attachmentsRemove, content: mocks.attachmentsContent,
    },
    users: { list: mocks.listUsers },
  },
}))

vi.mock('../../stores/auth', () => ({
  useAuthStore: () => ({
    hasRole: (...roles: string[]) => roles.includes(mocks.role),
    isAuthenticated: true,
    role: mocks.role,
    username: 'synthetic-user',
    session: { userId: 1 },
  }),
}))

import ResourceDetailView from './ResourceDetailView.vue'
import ResourceEditor from './ResourceEditor.vue'
import ResourceListView from './ResourceListView.vue'

const route = reactive(mocks.route)
const emptyPage = {
  content: [], totalElements: 0, totalPages: 0, number: 0, size: 20, first: true,
  last: true, empty: true, numberOfElements: 0,
}
const pageOf = <T,>(content: T[]) => ({
  ...emptyPage, content, totalElements: content.length, totalPages: 1, empty: content.length === 0,
  numberOfElements: content.length,
})

const pilot = {
  id: 3, name: 'Sam Pilot', description: 'Synthetic pilot', registration: 'REG-3',
  managerIds: [1], imageUrl: '/api/pilots/3/image',
  flightCount: 2, totalDurationSeconds: 180, lastFlightDate: '2025-02-03',
}
const secondPilot = {
  id: 4, name: 'Alex Pilot', description: null, registration: null, managerIds: [],
  imageUrl: '/api/pilots/4/image', flightCount: 0, totalDurationSeconds: 0, lastFlightDate: null,
}
const pilotStatistics = {
  summary: {
    averageDurationSeconds: 90, firstFlightDate: '2025-02-01', lastFlightDate: '2025-02-03',
    currentYear: 2026, currentYearFlightCount: 0,
  },
  activity: {
    monthly: [{ year: 2025, month: 2, flights: 2, totalDurationSeconds: 180 }],
    daily: [{ date: '2025-02-01', flights: 1 }, { date: '2025-02-03', flights: 1 }],
    longestStreakDays: 1, latestStreakDays: 1, busiestDay: { date: '2025-02-01', flights: 1 },
  },
  footprint: {
    distinctModelCount: 1, distinctAirfieldCount: 1,
    mostUsedModel: { id: 7, name: 'Ridge Glider', flights: 2, totalDurationSeconds: 180 },
    mostUsedAirfield: { airfieldId: 9, name: 'Synthetic Field', flights: 2, totalDurationSeconds: 180 },
    totalTakeoffs: 2, totalLandings: 2,
  },
}
const modelStatistics = {
  summary: {
    averageDurationSeconds: 90, firstFlightDate: '2025-02-01', lastFlightDate: '2025-02-03',
    pilotFlights: [{ pilotId: 3, name: 'Sam Pilot', flights: 2 }],
  },
  activity: {
    monthly: [{ year: 2025, month: 2, flights: 2, totalDurationSeconds: 180 }],
    lastMaintenanceDate: null, flightsSinceLastMaintenance: 2,
  },
  footprint: {
    airfields: [{ airfieldId: 9, name: 'Synthetic Field', flights: 2, totalDurationSeconds: 180 }],
    averageBatteryPacksPerFlight: 1, averageTakeoffsPerFlight: 1, averageLandingsPerFlight: 1,
  },
}
const model = {
  id: 7, pilots: [{ id: 3, name: 'Sam Pilot' }], name: 'Ridge Glider', buildDate: '2024-05-01',
  status: 'READY', type: 'PLANE', imageUrl: '/api/models/7/image', batteryCompatibility: null,
}

function png(name = 'pilot.png'): File {
  return new File([new Uint8Array([1, 2, 3])], name, { type: 'image/png' })
}

async function chooseFile(wrapper: ReturnType<typeof mount>, selector: string, file: File): Promise<void> {
  const input = wrapper.get(selector)
  Object.defineProperty(input.element, 'files', { value: [file], configurable: true })
  await input.trigger('change')
}

function saveButton(wrapper: ReturnType<typeof mount>) {
  return wrapper.get('[role="dialog"] form button[type="submit"]')
}

async function openPilotEdit(): Promise<ReturnType<typeof mount>> {
  const detail = mount(ResourceDetailView, { attachTo: document.body,
    global: { stubs: { RouterLink: true } } })
  mounted.push(detail)
  await flushPromises()
  await detail.get('button[aria-label="Edit details"]').trigger('click')
  await flushPromises()
  return detail
}

const mounted: Array<{ unmount: () => void }> = []

beforeEach(() => {
  route.meta.resource = 'pilots'
  route.params.id = '3'
  route.query = {}
  mocks.role = 'ADMIN'
  URL.createObjectURL = vi.fn(() => 'blob:mock-image')
  URL.revokeObjectURL = vi.fn()
  mocks.createPilot.mockReset().mockResolvedValue(pilot)
  mocks.getPilot.mockReset().mockResolvedValue(pilot)
  mocks.pilotStatistics.mockReset().mockResolvedValue(pilotStatistics)
  mocks.modelStatistics.mockReset().mockResolvedValue(modelStatistics)
  mocks.updatePilot.mockReset().mockResolvedValue(pilot)
  mocks.listPilots.mockReset().mockResolvedValue(pageOf([pilot, secondPilot]))
  mocks.uploadPilotImage.mockReset().mockResolvedValue(pilot)
  mocks.removePilotImage.mockReset().mockResolvedValue(pilot)
  mocks.pilotImage.mockReset().mockResolvedValue(new Blob(['pilot'], { type: 'image/png' }))
  mocks.addManager.mockReset()
  mocks.removeManager.mockReset()
  mocks.getModel.mockReset().mockResolvedValue(model)
  mocks.updateModel.mockReset().mockResolvedValue(model)
  mocks.listModels.mockReset().mockResolvedValue(pageOf([model]))
  mocks.uploadModelImage.mockReset()
  mocks.removeModelImage.mockReset()
  mocks.modelImage.mockReset().mockResolvedValue(new Blob(['model'], { type: 'image/png' }))
  mocks.listAirfields.mockReset().mockResolvedValue(emptyPage)
  mocks.listBatteries.mockReset().mockResolvedValue(emptyPage)
  mocks.listFlights.mockReset().mockResolvedValue(emptyPage)
  mocks.listComments.mockReset().mockResolvedValue(emptyPage)
  mocks.attachmentsList.mockReset().mockResolvedValue(emptyPage)
  mocks.listAudit.mockReset().mockResolvedValue(emptyPage)
  mocks.listUsers.mockReset().mockResolvedValue(pageOf([{ id: 1, username: 'synthetic-user', role: 'ADMIN' }]))
})

afterEach(() => {
  mounted.splice(0).forEach((wrapper) => wrapper.unmount())
  vi.restoreAllMocks()
  document.body.innerHTML = ''
})

describe('pilot detail battery list', () => {
  it('shows shared batteries for the pilot across all battery pages', async () => {
    mocks.listPilots.mockResolvedValue(pageOf([pilot, secondPilot]))
    mocks.listModels.mockResolvedValue(emptyPage)
    mocks.listBatteries.mockImplementation(async (page = 0) => page === 0
      ? { ...pageOf([{ id: 31, pilots: [{ id: 3, name: 'Sam Pilot' }], name: 'Own pack', cellCount: 3,
          capacity: 2200, status: 'ACTIVE' }]), totalPages: 2, last: false }
      : pageOf([{ id: 32, pilots: [{ id: 3, name: 'Sam Pilot' }, { id: 4, name: 'Alex Pilot' }],
          name: 'Shared pack', cellCount: 3, capacity: 2200, status: 'ACTIVE' }]))
    const detail = mount(ResourceDetailView, { attachTo: document.body,
      global: { stubs: { RouterLink: { props: ['to'], template: '<a :data-record-id="to?.params?.id"><slot /></a>' } } } })
    mounted.push(detail)
    await flushPromises()
    expect(mocks.listBatteries).toHaveBeenCalledWith(0)
    expect(mocks.listBatteries).toHaveBeenCalledWith(1)
    expect(detail.text()).toContain('Own pack')
    expect(detail.text()).toContain('Shared pack')
    expect(detail.findAll('.related-row').map((row) => row.attributes('data-record-id')))
      .toEqual(['31', '32'])
  })
})

describe('pilot create image flow', () => {
  it('creates a pilot with no image and shows the pilot placeholder hint', async () => {
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'pilots' } })
    await flushPromises()
    const input = wrapper.get('#pilot-image')
    expect(input.attributes()).toMatchObject({ type: 'file', accept: 'image/jpeg,image/png' })
    expect(wrapper.text()).toContain('Without an image, the pilot placeholder is shown.')
    expect(wrapper.text()).not.toContain('default for the selected type')
    await wrapper.get('#pilot-name').setValue('New Pilot')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(mocks.createPilot).toHaveBeenCalledWith({
      name: 'New Pilot', description: '', registration: undefined,
    })
    expect(mocks.uploadPilotImage).not.toHaveBeenCalled()
    expect(wrapper.emitted('saved')).toHaveLength(1)
    expect(wrapper.emitted('close')).toHaveLength(1)
  })

  it('saves the pilot first and then uploads a valid selected image', async () => {
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'pilots' } })
    await flushPromises()
    await wrapper.get('#pilot-name').setValue('Image Pilot')
    const file = png()
    await chooseFile(wrapper, '#pilot-image', file)
    expect(wrapper.get('[data-testid="image-preview"]').attributes('src')).toBe('blob:mock-image')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(mocks.createPilot).toHaveBeenCalledOnce()
    expect(mocks.uploadPilotImage).toHaveBeenCalledWith(3, file)
    expect(mocks.createPilot.mock.invocationCallOrder[0])
      .toBeLessThan(mocks.uploadPilotImage.mock.invocationCallOrder[0])
    expect(wrapper.emitted('close')).toHaveLength(1)
  })

  it('rejects unsupported and oversized selections before any upload', async () => {
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'pilots' } })
    await flushPromises()
    await chooseFile(wrapper, '#pilot-image', new File(['x'], 'notes.txt', { type: 'text/plain' }))
    expect(wrapper.text()).toContain('Choose a JPEG or PNG image.')
    const huge = new File([new Uint8Array(5 * 1024 * 1024 + 1)], 'huge.png', { type: 'image/png' })
    await chooseFile(wrapper, '#pilot-image', huge)
    expect(wrapper.text()).toContain('The image must be 5 MiB or smaller.')
    expect(wrapper.find('[data-testid="image-preview"]').exists()).toBe(false)
    expect(mocks.uploadPilotImage).not.toHaveBeenCalled()
  })

  it('keeps the draft and reports the partial save when the image upload fails', async () => {
    mocks.uploadPilotImage.mockRejectedValueOnce(new ApiError(400, 'Image must be a valid JPEG or PNG file'))
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'pilots' } })
    await flushPromises()
    await wrapper.get('#pilot-name').setValue('Partial Pilot')
    await chooseFile(wrapper, '#pilot-image', png())
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.text()).toContain('The pilot was saved, but its image could not be uploaded')
    expect(wrapper.emitted('saved')).toHaveLength(1)
    expect(wrapper.emitted('close')).toBeUndefined()
    expect((wrapper.get('#pilot-name').element as HTMLInputElement).value).toBe('Partial Pilot')

    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.createPilot).toHaveBeenCalledOnce()
    expect(mocks.uploadPilotImage).toHaveBeenCalledTimes(2)
    expect(wrapper.emitted('close')).toHaveLength(1)
  })
})

describe('pilot detail and edit image flow', () => {
  it('shows the 112 by 112 image in the detail heading and falls back when loading fails', async () => {
    const detail = mount(ResourceDetailView, { attachTo: document.body,
      global: { stubs: { RouterLink: true } } })
    mounted.push(detail)
    await flushPromises()

    expect(mocks.pilotImage).toHaveBeenCalledWith('/api/pilots/3/image')
    const image = detail.get('img[alt="Sam Pilot image"]')
    expect(image.attributes('src')).toBe('blob:mock-image')
    expect(image.element.closest('.model-image')?.classList.contains('model-image-lg')).toBe(true)
    expect(detail.find('.detail-title .model-image-lg').exists()).toBe(true)

    mocks.pilotImage.mockRejectedValueOnce(new Error('offline'))
    const fallback = mount(ResourceDetailView, { attachTo: document.body,
      global: { stubs: { RouterLink: true } } })
    mounted.push(fallback)
    await flushPromises()
    expect(fallback.find('[role="img"][aria-label="Sam Pilot image"]').exists()).toBe(true)
  })

  it('previews a replacement, enables Save for an image-only change, and updates the detail after success', async () => {
    const detail = await openPilotEdit()
    expect(detail.get('#edit-pilot-image').attributes()).toMatchObject({
      type: 'file', accept: 'image/jpeg,image/png',
    })
    expect(detail.get('#edit-pilot-image').element.closest('.form-field')?.textContent)
      .toContain('Without an image, the pilot placeholder is shown.')
    expect(detail.find('img[alt="Current pilot image"]').exists()).toBe(true)
    expect((saveButton(detail).element as HTMLButtonElement).disabled).toBe(true)
    const loadsBefore = mocks.pilotImage.mock.calls.length

    const file = png('replacement.png')
    await chooseFile(detail, '#edit-pilot-image', file)
    expect(detail.get('[data-testid="image-preview"]').attributes('src')).toBe('blob:mock-image')
    expect((saveButton(detail).element as HTMLButtonElement).disabled).toBe(false)
    await detail.get('#edit-pilot-name').setValue('Updated Pilot')
    const updated = { ...pilot, name: 'Updated Pilot' }
    mocks.updatePilot.mockResolvedValueOnce(updated)
    mocks.uploadPilotImage.mockResolvedValueOnce(updated)
    mocks.getPilot.mockResolvedValue(updated)
    await detail.get('[role="dialog"] form').trigger('submit')
    await flushPromises()

    expect(mocks.updatePilot).toHaveBeenCalledWith(3, {
      name: 'Updated Pilot', description: 'Synthetic pilot', registration: 'REG-3',
    })
    expect(mocks.uploadPilotImage).toHaveBeenCalledWith(3, file)
    expect(mocks.updatePilot.mock.invocationCallOrder[0])
      .toBeLessThan(mocks.uploadPilotImage.mock.invocationCallOrder[0])
    expect(detail.find('[role="dialog"]').exists()).toBe(false)
    expect(detail.text()).toContain('Updated Pilot')
    expect(mocks.pilotImage.mock.calls.length).toBeGreaterThan(loadsBefore)
  })

  it('keeps the existing image when only metadata changes and allows restoring the placeholder', async () => {
    const detail = await openPilotEdit()
    await detail.get('#edit-pilot-name').setValue('Renamed Pilot')
    mocks.updatePilot.mockResolvedValueOnce({ ...pilot, name: 'Renamed Pilot' })
    mocks.getPilot.mockResolvedValue({ ...pilot, name: 'Renamed Pilot' })
    await detail.get('[role="dialog"] form').trigger('submit')
    await flushPromises()

    expect(mocks.updatePilot).toHaveBeenCalledOnce()
    expect(mocks.uploadPilotImage).not.toHaveBeenCalled()
    expect(mocks.removePilotImage).not.toHaveBeenCalled()
    expect(detail.find('[role="dialog"]').exists()).toBe(false)

    await detail.get('button[aria-label="Edit details"]').trigger('click')
    await flushPromises()
    const loadsBefore = mocks.pilotImage.mock.calls.length
    const reset = detail.findAll('button').find((button) => button.text().includes('Remove custom image'))
    expect(reset).toBeDefined()
    await reset?.trigger('click')
    await flushPromises()
    expect(mocks.removePilotImage).toHaveBeenCalledWith(3)
    expect(mocks.updatePilot).toHaveBeenCalledOnce()
    expect(mocks.pilotImage.mock.calls.length).toBeGreaterThan(loadsBefore)
  })

  it('keeps the dialog draft and reported error when a replacement upload fails', async () => {
    mocks.uploadPilotImage.mockRejectedValueOnce(new ApiError(400, 'Image must not exceed 16 megapixels'))
    const detail = await openPilotEdit()
    await detail.get('#edit-pilot-name').setValue('Draft Pilot')
    await chooseFile(detail, '#edit-pilot-image', png())
    await detail.get('[role="dialog"] form').trigger('submit')
    await flushPromises()

    expect(mocks.updatePilot).toHaveBeenCalledOnce()
    expect(mocks.uploadPilotImage).toHaveBeenCalledOnce()
    expect(detail.find('[role="dialog"]').exists()).toBe(true)
    expect((detail.get('#edit-pilot-name').element as HTMLInputElement).value).toBe('Draft Pilot')
    expect(detail.text()).toContain('The details were saved, but the image could not be uploaded')
    expect(detail.text()).toContain('Image must not exceed 16 megapixels')
    expect(detail.find('[data-testid="image-preview"]').exists()).toBe(true)
  })
})

describe('pilot and model image presentation baselines', () => {
  it('renders pilot register images with the same 40 by 40 presentation as the model register', async () => {
    const pilotRegister = mount(ResourceListView, {
      global: { stubs: { RouterLink: { template: '<a><slot /></a>' }, ResourceEditor: true } },
    })
    mounted.push(pilotRegister)
    await flushPromises()
    expect(mocks.pilotImage).toHaveBeenCalledWith('/api/pilots/3/image')
    const pilotImage = pilotRegister.get('img[alt="Sam Pilot image"]')
    expect(pilotImage.attributes('src')).toBe('blob:mock-image')
    expect(pilotImage.element.closest('.model-image')?.classList.contains('model-image-sm')).toBe(true)
    expect(pilotRegister.get('.cell-with-image .cell-with-image-text').text()).toContain('Sam Pilot')

    route.meta.resource = 'models'
    route.params.id = '7'
    mocks.role = 'VIEWER'
    const modelRegister = mount(ResourceListView, {
      global: { stubs: { RouterLink: { template: '<a><slot /></a>' }, ResourceEditor: true } },
    })
    mounted.push(modelRegister)
    await flushPromises()
    expect(mocks.modelImage).toHaveBeenCalledWith('/api/models/7/image')
    const modelImage = modelRegister.get('img[alt="Ridge Glider image"]')
    expect(modelImage.attributes('src')).toBe('blob:mock-image')
    expect(modelImage.element.closest('.model-image')?.classList.contains('model-image-sm')).toBe(true)
  })


  it('renders pilot and model detail statistics immediately after the detail grid', async () => {
    route.meta.resource = 'pilots'
    route.params.id = '3'
    const pilotDetail = mount(ResourceDetailView, {
      attachTo: document.body,
      global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } },
    })
    mounted.push(pilotDetail)
    await flushPromises()
    const pilotGrid = pilotDetail.get('.detail-grid')
    expect(pilotGrid.element.nextElementSibling?.classList.contains('detail-statistics')).toBe(true)
    expect(pilotDetail.get('.detail-statistics h2').text()).toBe('Flight statistics')
    expect(pilotDetail.get('.detail-statistics-link').text()).toBe('Open in Statistics')
    expect(pilotDetail.text()).toContain('Recorded flights')
    expect(pilotDetail.findAll('.detail-grid .detail-cell')
      .some((cell) => cell.text().includes('Flight statistics'))).toBe(false)
    expect(mocks.pilotStatistics).toHaveBeenCalledTimes(1)
    expect(mocks.pilotStatistics).toHaveBeenCalledWith(3)
    pilotDetail.unmount()

    route.meta.resource = 'models'
    route.params.id = '7'
    const modelDetail = mount(ResourceDetailView, {
      attachTo: document.body,
      global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } },
    })
    mounted.push(modelDetail)
    await flushPromises()
    const modelGrid = modelDetail.get('.detail-grid')
    expect(modelGrid.element.nextElementSibling?.classList.contains('detail-statistics')).toBe(true)
    expect(modelDetail.text()).toContain('Flight summary')
    expect(modelDetail.text()).toContain('Monthly flights')
    expect(modelDetail.findAll('.detail-grid .detail-cell')
      .some((cell) => cell.text().includes('Flight statistics'))).toBe(false)
    expect(mocks.modelStatistics).toHaveBeenCalledTimes(1)
    expect(mocks.modelStatistics).toHaveBeenCalledWith(7)
    modelDetail.unmount()
  })
})
