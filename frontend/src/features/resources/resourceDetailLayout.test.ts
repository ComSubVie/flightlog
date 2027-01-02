import { config, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { reactive } from 'vue'
import { ApiError } from '../../api/client'

config.global.stubs.Teleport = true

const mocks = vi.hoisted(() => ({
  getPilot: vi.fn(),
  pilotStatistics: vi.fn(),
  modelStatistics: vi.fn(),
  updatePilot: vi.fn(),
  addManager: vi.fn(),
  removeManager: vi.fn(),
  getModel: vi.fn(),
  updateModel: vi.fn(),
  setStatus: vi.fn(),
  uploadImage: vi.fn(),
  removeImage: vi.fn(),
  image: vi.fn(),
  pilotImage: vi.fn(),
  pilotUploadImage: vi.fn(),
  pilotRemoveImage: vi.fn(),
  maintenance: vi.fn(),
  addMaintenance: vi.fn(),
  correctMaintenance: vi.fn(),
  addPilot: vi.fn(),
  removePilot: vi.fn(),
  getAirfield: vi.fn(),
  updateAirfield: vi.fn(),
  shares: vi.fn(),
  addShare: vi.fn(),
  removeShare: vi.fn(),
  getBattery: vi.fn(),
  updateBattery: vi.fn(),
  addBatteryPilot: vi.fn(),
  removeBatteryPilot: vi.fn(),
  charge: vi.fn(),
  charges: vi.fn(),
  retire: vi.fn(),
  getFlight: vi.fn(),
  correctFlight: vi.fn(),
  createFlight: vi.fn(),
  listPilots: vi.fn(),
  listModels: vi.fn(),
  listAirfields: vi.fn(),
  listFlights: vi.fn(),
  listBatteries: vi.fn(),
  listUsers: vi.fn(),
  listComments: vi.fn(),
  addComment: vi.fn(),
  listAudit: vi.fn(),
  attachmentsList: vi.fn(),
  attachmentsUpload: vi.fn(),
  attachmentsRemove: vi.fn(),
  attachmentsContent: vi.fn(),
  airfieldConditions: vi.fn(),
  role: 'ADMIN',
  route: { meta: { resource: 'pilots' }, params: { id: '101' }, query: {} },
  push: vi.fn(),
  replace: vi.fn(),
}))

vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-router')>()
  return {
    ...actual,
    useRoute: () => route,
    useRouter: () => ({ push: mocks.push, replace: mocks.replace }),
  }
})

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    pilots: {
      get: mocks.getPilot, statistics: mocks.pilotStatistics, update: mocks.updatePilot,
      addManager: mocks.addManager, removeManager: mocks.removeManager, list: mocks.listPilots,
      image: mocks.pilotImage, uploadImage: mocks.pilotUploadImage, removeImage: mocks.pilotRemoveImage,
    },
    models: {
      get: mocks.getModel, statistics: mocks.modelStatistics, update: mocks.updateModel,
      setStatus: mocks.setStatus, uploadImage: mocks.uploadImage, removeImage: mocks.removeImage,
      image: mocks.image, maintenance: mocks.maintenance, addMaintenance: mocks.addMaintenance,
      correctMaintenance: mocks.correctMaintenance, addPilot: mocks.addPilot,
      removePilot: mocks.removePilot, list: mocks.listModels,
    },
    airfields: {
      get: mocks.getAirfield, update: mocks.updateAirfield, shares: mocks.shares,
      addShare: mocks.addShare, removeShare: mocks.removeShare, list: mocks.listAirfields,
    },
    batteries: {
      get: mocks.getBattery, update: mocks.updateBattery, charge: mocks.charge,
      charges: mocks.charges, retire: mocks.retire, list: mocks.listBatteries,
      addPilot: mocks.addBatteryPilot, removePilot: mocks.removeBatteryPilot,
    },
    flights: {
      get: mocks.getFlight, correct: mocks.correctFlight, create: mocks.createFlight, list: mocks.listFlights,
    },
    users: { list: mocks.listUsers },
    comments: { list: mocks.listComments, add: mocks.addComment },
    audit: { list: mocks.listAudit },
    attachments: {
      list: mocks.attachmentsList, upload: mocks.attachmentsUpload,
      remove: mocks.attachmentsRemove, content: mocks.attachmentsContent,
    },
    weather: { airfieldConditions: mocks.airfieldConditions },
  },
}))

vi.mock('../../stores/auth', () => ({
  useAuthStore: () => ({
    hasRole: (...roles: string[]) => roles.includes(mocks.role),
    role: mocks.role,
    isAuthenticated: true,
    session: { userId: 20 },
  }),
}))

import ResourceDetailView from './ResourceDetailView.vue'

const emptyConditions = {
  available: false, timezone: 'UTC', stationName: null, observedAt: null,
  temperatureCelsius: null, windSpeedKmh: null, windGustKmh: null, windDirectionDegrees: null,
  airPressureHpa: null, humidityPercent: null, sunDurationSeconds: null, weatherCategory: null,
  weatherCategoryStationName: null, weatherCategoryObservedAt: null, forecast: [],
}
const route = reactive(mocks.route)

const pilot = {
  id: 101, name: 'Mara Feldner', registration: 'REG-101',
  description: 'Fictional pilot profile', managerIds: [20], imageUrl: '/api/pilots/101/image',
  flightCount: 3, totalDurationSeconds: 3725, lastFlightDate: '2026-01-02',
}
const model = {
  id: 102, name: 'Ridge Glider', pilots: [{ id: 101, name: 'Mara Feldner' }],
  buildDate: '2024-05-01', status: 'READY', type: 'PLANE', imageUrl: '/api/models/102/image',
  wingspanMm: 2400, lengthMm: 1180, weightGrams: 1234.5, manufacturer: 'Glider Works',
  sourceUrl: 'https://example.com/model?ref=1', notes: 'Line one\nLine two',
  batteryCompatibility: {
    minCells: 3, maxCells: 6, minCapacity: 2200, maxCapacity: 4400,
    minWeightGrams: 100, maxWeightGrams: 500,
  },
  flightCount: 3, totalDurationSeconds: 3725,
}
const battery = {
  id: 103, pilots: [{ id: 101, name: 'Mara Feldner' }, { id: 202, name: 'Shared Pilot' }], name: 'Guide Battery', cellCount: 3, capacity: 2200,
  cRating: 35, chargeCRating: 2, maxDischargeCRating: null, manufacturer: 'Maker',
  batteryType: 'LiPo', cycles: 7, purchaseDate: '2026-02-01', status: 'ACTIVE', weightGrams: 180,
}
const batteryOther = { ...battery, id: 203, name: 'Other Battery' }
const airfield = {
  id: 105, name: 'Guide Airfield', latitude: 48.10422, longitude: 14.82294,
  elevationMeters: null, types: ['CONVENTIONAL'], visibility: 'PUBLIC',
}
const pilotStatistics = {
  summary: {
    averageDurationSeconds: 1242, firstFlightDate: '2026-01-02', lastFlightDate: '2026-01-02',
    currentYear: 2026, currentYearFlightCount: 3,
  },
  activity: {
    monthly: [{ year: 2026, month: 1, flights: 3, totalDurationSeconds: 3725 }],
    daily: [{ date: '2026-01-02', flights: 3 }], longestStreakDays: 1, latestStreakDays: 1,
    busiestDay: { date: '2026-01-02', flights: 3 },
  },
  footprint: {
    distinctModelCount: 1, distinctAirfieldCount: 1,
    mostUsedModel: { id: 102, name: 'Ridge Glider', flights: 3, totalDurationSeconds: 3725 },
    mostUsedAirfield: { airfieldId: 105, name: 'Guide Airfield', flights: 3, totalDurationSeconds: 3725 },
    totalTakeoffs: 12, totalLandings: 12,
  },
}
const modelStatistics = {
  summary: {
    averageDurationSeconds: 1242, firstFlightDate: '2026-01-02', lastFlightDate: '2026-01-02',
    pilotFlights: [{ pilotId: 101, name: 'Mara Feldner', flights: 3 }],
  },
  activity: { monthly: [{ year: 2026, month: 1, flights: 3, totalDurationSeconds: 3725 }],
    lastMaintenanceDate: null, flightsSinceLastMaintenance: 3 },
  footprint: { airfields: [{ airfieldId: 105, name: 'Guide Airfield', flights: 3, totalDurationSeconds: 3725 }],
    averageBatteryPacksPerFlight: 1, averageTakeoffsPerFlight: 4, averageLandingsPerFlight: 4 },
}
const flight = {
  id: 104, pilotId: 101, modelId: 102, airfieldId: 105, batteryIds: [103],
  takeoffAt: '2026-01-02T10:00:00Z', durationSeconds: 300, takeoffLandingCount: 4,
  event: 'Practice flight', batteryConnectionMode: 'PARALLEL',
}

const emptyPage = {
  content: [], totalElements: 0, totalPages: 1, number: 0, size: 20, first: true,
  last: true, empty: true, numberOfElements: 0,
}
const pageOf = <T,>(content: T[]) => ({
  ...emptyPage, content, totalElements: content.length, empty: content.length === 0,
  numberOfElements: content.length,
})

const mounted: Array<{ unmount: () => void }> = []

function editButton(wrapper: ReturnType<typeof mount>) {
  return wrapper.find('button[aria-label="Edit details"]')
}

function dialog(wrapper: ReturnType<typeof mount>) {
  return wrapper.find('[role="dialog"]')
}

function saveButton(wrapper: ReturnType<typeof mount>) {
  return wrapper.get('[role="dialog"] form button[type="submit"]')
}

async function renderDetail(kind: string, id: number) {
  route.meta.resource = kind
  route.params.id = String(id)
  const wrapper = mount(ResourceDetailView, {
    attachTo: document.body,
    global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } },
  })
  mounted.push(wrapper)
  await flushPromises()
  return wrapper
}

async function openEdit(wrapper: ReturnType<typeof mount>) {
  await editButton(wrapper).trigger('click')
  await flushPromises()
  expect(dialog(wrapper).exists()).toBe(true)
}

beforeEach(() => {
  mocks.route.meta.resource = 'pilots'
  mocks.route.params.id = '101'
  mocks.route.query = {}
  mocks.role = 'ADMIN'
  mocks.getPilot.mockReset().mockResolvedValue(pilot)
  mocks.pilotStatistics.mockReset().mockResolvedValue(pilotStatistics)
  mocks.modelStatistics.mockReset().mockResolvedValue(modelStatistics)
  mocks.updatePilot.mockReset()
  mocks.addManager.mockReset()
  mocks.removeManager.mockReset()
  mocks.getModel.mockReset().mockResolvedValue(model)
  mocks.updateModel.mockReset()
  mocks.setStatus.mockReset()
  mocks.uploadImage.mockReset()
  mocks.removeImage.mockReset()
  mocks.image.mockReset().mockResolvedValue(new Blob(['image'], { type: 'image/png' }))
  mocks.pilotImage.mockReset().mockResolvedValue(new Blob(['pilot'], { type: 'image/png' }))
  mocks.pilotUploadImage.mockReset().mockResolvedValue(pilot)
  mocks.pilotRemoveImage.mockReset().mockResolvedValue(pilot)
  mocks.maintenance.mockReset().mockResolvedValue(emptyPage)
  mocks.addMaintenance.mockReset()
  mocks.correctMaintenance.mockReset()
  mocks.addPilot.mockReset()
  mocks.removePilot.mockReset()
  mocks.getAirfield.mockReset().mockResolvedValue(airfield)
  mocks.airfieldConditions.mockReset().mockResolvedValue(emptyConditions)
  mocks.updateAirfield.mockReset()
  mocks.shares.mockReset().mockResolvedValue(emptyPage)
  mocks.addShare.mockReset()
  mocks.removeShare.mockReset()
  mocks.getBattery.mockReset().mockImplementation(async (id: number) => id === 203 ? batteryOther : battery)
  mocks.updateBattery.mockReset()
  mocks.addBatteryPilot.mockReset()
  mocks.removeBatteryPilot.mockReset()
  mocks.charge.mockReset()
  mocks.charges.mockReset().mockResolvedValue(emptyPage)
  mocks.retire.mockReset()
  mocks.getFlight.mockReset().mockResolvedValue(flight)
  mocks.correctFlight.mockReset()
  mocks.createFlight.mockReset()
  mocks.push.mockReset()
  mocks.replace.mockReset()
  mocks.listPilots.mockReset().mockResolvedValue(pageOf([pilot]))
  mocks.listModels.mockReset().mockResolvedValue(pageOf([model]))
  mocks.listAirfields.mockReset().mockResolvedValue(pageOf([airfield]))
  mocks.listFlights.mockReset().mockResolvedValue(emptyPage)
  mocks.listBatteries.mockReset().mockResolvedValue(pageOf([battery]))
  mocks.listUsers.mockReset().mockResolvedValue(pageOf([{ id: 20, username: 'manager', role: 'PILOT' }]))
  mocks.listComments.mockReset().mockResolvedValue(emptyPage)
  mocks.addComment.mockReset()
  mocks.attachmentsList.mockReset().mockResolvedValue(emptyPage)
  mocks.listAudit.mockReset().mockResolvedValue(emptyPage)
  URL.createObjectURL = vi.fn(() => 'blob:model-image')
  URL.revokeObjectURL = vi.fn()
})

afterEach(() => {
  mounted.splice(0).forEach((wrapper) => wrapper.unmount())
  document.body.innerHTML = ''
})

describe('resource-detail-no-internal-ids', () => {
  it('removes record markers, ID cells, numeric fallbacks, and numeric flight titles', async () => {
    const pilotWrapper = await renderDetail('pilots', 101)
    expect(pilotWrapper.find('.detail-back-row .mono').exists()).toBe(false)
    expect(pilotWrapper.text()).not.toMatch(/RECORD \//)
    expect(pilotWrapper.text()).not.toContain('Profile ID')
    expect(pilotWrapper.text()).not.toMatch(/Pilot #|Model #|Airfield #/)
    expect(pilotWrapper.text()).not.toContain('0101')
    expect(pilotWrapper.text()).toContain('Mara Feldner')
    expect(pilotWrapper.text()).toContain('REG-101')
    expect(pilotWrapper.text()).toContain('Assigned managers')
    pilotWrapper.unmount()

    const modelWrapper = await renderDetail('models', 102)
    expect(modelWrapper.find('.detail-back-row .mono').exists()).toBe(false)
    expect(modelWrapper.text()).not.toMatch(/RECORD \//)
    expect(modelWrapper.text()).not.toContain('Model ID')
    expect(modelWrapper.text()).not.toMatch(/Pilot #|Model #|Airfield #/)
    expect(modelWrapper.text()).not.toContain('0102')
    expect(modelWrapper.text()).toContain('Plane')
    expect(modelWrapper.text()).toContain('2024-05-01')
    expect(modelWrapper.text()).toContain('Battery guide')
    modelWrapper.unmount()

    const batteryWrapper = await renderDetail('batteries', 103)
    expect(batteryWrapper.find('.detail-back-row .mono').exists()).toBe(false)
    expect(batteryWrapper.text()).not.toMatch(/RECORD \//)
    expect(batteryWrapper.text()).not.toMatch(/Pilot #|Model #|Airfield #/)
    expect(batteryWrapper.text()).not.toContain('0103')
    expect(batteryWrapper.findAll('.detail-cell').some((cell) => cell.text().startsWith('Profile ID'))).toBe(false)
    expect(batteryWrapper.text()).toContain('2200 mAh')
    expect(batteryWrapper.text()).toContain('180 g')
    expect(batteryWrapper.text()).toContain('Maker')
    expect(batteryWrapper.text()).toContain('Mara Feldner, Shared Pilot')
    batteryWrapper.unmount()

    const flightWrapper = await renderDetail('flights', 104)
    expect(flightWrapper.find('.detail-back-row .mono').exists()).toBe(false)
    expect(flightWrapper.text()).not.toMatch(/RECORD \//)
    expect(flightWrapper.text()).not.toMatch(/Pilot #|Model #|Airfield #/)
    expect(flightWrapper.get('.detail-heading h1').text()).toBe('Flight')
    expect(flightWrapper.text()).not.toMatch(/Flight \d{4}/)
    expect(flightWrapper.text()).not.toContain('0104')
    expect(flightWrapper.get('.detail-heading .detail-title h1 + p').text()).toContain(new Intl.DateTimeFormat('en', {
      dateStyle: 'medium', timeStyle: 'short',
    }).format(new Date(flight.takeoffAt)))
    expect(flightWrapper.get('.detail-heading .detail-title h1 + p').text()).toContain('5m 00s')
    expect(flightWrapper.text()).toContain('Practice flight')
    expect(flightWrapper.text()).toContain('4 each')
    expect(flightWrapper.text()).toContain('PARALLEL')
  })

  it('keeps Hidden airfield and uses named fallbacks for missing related records', async () => {
    mocks.getFlight.mockResolvedValueOnce({ ...flight, airfieldId: null })
    const hiddenWrapper = await renderDetail('flights', 104)
    expect(hiddenWrapper.findAll('.detail-cell').find((cell) => cell.text().startsWith('Airfield'))?.text())
      .toContain('Hidden airfield')
    expect(hiddenWrapper.text()).not.toContain('Airfield #')
    hiddenWrapper.unmount()

    mocks.listPilots.mockResolvedValue(pageOf([]))
    mocks.listModels.mockResolvedValue(pageOf([]))
    mocks.listAirfields.mockResolvedValue(pageOf([]))
    mocks.getFlight.mockResolvedValue({
      ...flight, pilotId: 901, modelId: 902, airfieldId: 903,
    })
    const missingWrapper = await renderDetail('flights', 104)
    const fields = missingWrapper.findAll('.detail-cell').map((cell) => cell.text())
    expect(fields.find((text) => text.startsWith('Pilot'))).toContain('Unnamed pilot')
    expect(fields.find((text) => text.startsWith('Model'))).toContain('Unnamed model')
    expect(fields.find((text) => text.startsWith('Airfield'))).toContain('Unnamed airfield')
    expect(missingWrapper.text()).not.toMatch(/Pilot #|Model #|Airfield #/)
    missingWrapper.unmount()

    mocks.listPilots.mockResolvedValue(pageOf([pilot]))
    mocks.listModels.mockResolvedValue(pageOf([model]))
    mocks.listAirfields.mockResolvedValue(pageOf([airfield]))
    mocks.listFlights.mockResolvedValue(pageOf([{ ...flight, pilotId: 901, modelId: 902 }]))
    const relatedWrapper = await renderDetail('pilots', 101)
    expect(relatedWrapper.findAll('.related-row').some((row) => row.text().includes('Unnamed model'))).toBe(true)
    expect(relatedWrapper.text()).not.toContain('Model #')
  })

  it('inserts Flight statistics immediately after the detail grid only for pilots and models', async () => {
    for (const [kind, id, expectedLabel, expectedValue] of [
      ['pilots', 101, 'Average duration', '20m 42s'],
      ['models', 102, 'Average duration', '20m 42s'],
    ] as const) {
      const wrapper = await renderDetail(kind, id)
      const grid = wrapper.get('.detail-grid')
      const next = grid.element.nextElementSibling as HTMLElement | null
      expect(next?.classList.contains('detail-statistics')).toBe(true)
      expect(next?.querySelector('h2')?.textContent).toBe('Flight statistics')
      expect(next?.querySelector('.detail-statistics-link')?.textContent).toBe('Open in Statistics')
      expect(wrapper.text()).toContain('Recorded flights')
      expect(wrapper.text()).toContain('Comments')
      expect(wrapper.text()).toContain('Audit history')
      expect(editButton(wrapper).exists()).toBe(true)
      const statsCells = wrapper.findAll('.detail-statistics .statistics-cell')
      expect(statsCells.length).toBeGreaterThan(0)
      expect(statsCells.find((cell) => cell.get('span').text() === expectedLabel)?.get('strong').text())
        .toBe(expectedValue)
      expect(wrapper.findAll('.detail-grid .detail-cell')
        .some((cell) => cell.text().includes('Flight statistics'))).toBe(false)
      expect(wrapper.findAll('.detail-grid .statistics-cell')).toHaveLength(0)
      expect(wrapper.text()).toContain(kind === 'pilots' ? 'Flight calendar heatmap' : 'Monthly flights')
      expect(wrapper.text()).toContain('Monthly flight hours')
      wrapper.unmount()
    }
    expect(mocks.pilotStatistics).toHaveBeenCalledWith(101)
    expect(mocks.modelStatistics).toHaveBeenCalledWith(102)

    for (const [kind, id] of [['airfields', 105], ['flights', 104], ['batteries', 103]] as const) {
      const wrapper = await renderDetail(kind, id)
      expect(wrapper.find('.detail-statistics').exists(), kind).toBe(false)
      expect(wrapper.find('.detail-statistics-loading').exists(), kind).toBe(false)
      expect(wrapper.text(), kind).not.toContain('Flight statistics')
      wrapper.unmount()
    }
    expect(mocks.pilotStatistics).toHaveBeenCalledTimes(1)
    expect(mocks.modelStatistics).toHaveBeenCalledTimes(1)
  })
})

describe('resource-detail-header-edit-icon-and-h1-p', () => {
  const headerCases = [
    { kind: 'pilots', id: 101, heading: 'Mara Feldner', field: '#edit-pilot-name' },
    { kind: 'models', id: 102, heading: 'Ridge Glider', field: '#edit-model-name' },
    { kind: 'batteries', id: 103, heading: 'Guide Battery', field: '#edit-battery-name' },
    { kind: 'flights', id: 104, heading: 'Flight', field: '#edit-flight-takeoff' },
  ]

  it.each(headerCases)('keeps the header icon, tooltip, and h1 + p adjacency for $kind', async ({ kind, id, field }) => {
    const wrapper = await renderDetail(kind, id)
    const header = wrapper.get('.detail-heading')
    const trigger = editButton(wrapper)
    expect(trigger.exists()).toBe(true)
    expect(trigger.text()).toBe('')
    expect(trigger.classes()).toContain('detail-header-icon')
    expect(trigger.attributes('type')).toBe('button')
    expect(trigger.attributes('aria-label')).toBe('Edit details')
    expect(trigger.element.closest('.detail-title-copy')).not.toBeNull()
    expect(trigger.element.parentElement?.classList.contains('detail-edit-slot')).toBe(true)
    expect(header.find('.detail-title h1 + p').exists()).toBe(true)
    expect(trigger.element.parentElement?.previousElementSibling?.tagName).toBe('P')

    const tooltip = wrapper.get('#detail-edit-tooltip')
    expect(tooltip.attributes('role')).toBe('tooltip')
    expect(tooltip.text()).toBe('Edit details')
    expect(tooltip.isVisible()).toBe(false)
    await trigger.trigger('mouseenter')
    expect(tooltip.isVisible()).toBe(true)
    await trigger.trigger('mouseleave')
    expect(tooltip.isVisible()).toBe(false)
    await trigger.trigger('focus')
    expect(tooltip.isVisible()).toBe(true)
    await trigger.trigger('keydown', { key: 'Escape' })
    expect(tooltip.isVisible()).toBe(false)
    await trigger.trigger('focus')
    await trigger.trigger('blur')
    expect(tooltip.isVisible()).toBe(false)

    expect(wrapper.findAll('button').filter((button) => button.text().trim() === 'Edit details')).toHaveLength(0)
    expect(wrapper.find(field).exists()).toBe(false)
    await trigger.trigger('click')
    await flushPromises()
    expect(dialog(wrapper).exists()).toBe(true)
    expect(dialog(wrapper).find(field).exists()).toBe(true)
    expect(wrapper.findAll(field)).toHaveLength(1)
    expect(wrapper.findAll('form').some((form) => form.find(field).exists()
      && !dialog(wrapper).element.contains(form.element))).toBe(false)
    expect(editButton(wrapper).exists()).toBe(false)
    expect(wrapper.find('.edit-panel').exists()).toBe(false)
  })

  it.each(headerCases)('omits the header edit icon for read-only callers on $kind', async ({ kind, id }) => {
    mocks.role = 'VIEWER'
    const wrapper = await renderDetail(kind, id)
    expect(editButton(wrapper).exists()).toBe(false)
    expect(wrapper.find('#detail-edit-tooltip').exists()).toBe(false)
  })
})

describe('resource-detail-edit-modal-behavior', () => {
  const modalCases = [
    {
      kind: 'pilots', id: 101, title: 'Edit pilot', firstField: 'edit-pilot-name',
      changeSelector: '#edit-pilot-name', changeValue: 'Updated Pilot',
      updated: { ...pilot, name: 'Updated Pilot' }, mutation: 'updatePilot',
      getMock: () => mocks.getPilot, fieldValue: (wrapper: ReturnType<typeof mount>) =>
        (wrapper.get('#edit-pilot-registration').element as HTMLInputElement).value === 'REG-101',
    },
    {
      kind: 'models', id: 102, title: 'Edit model', firstField: 'edit-model-name',
      changeSelector: '#edit-model-name', changeValue: 'Updated Model',
      updated: { ...model, name: 'Updated Model' }, mutation: 'updateModel',
      getMock: () => mocks.getModel, fieldValue: (wrapper: ReturnType<typeof mount>) =>
        (wrapper.get('#edit-model-type').element as HTMLSelectElement).value === 'PLANE',
    },
    {
      kind: 'batteries', id: 103, title: 'Edit battery', firstField: 'edit-battery-name',
      changeSelector: '#edit-battery-name', changeValue: 'Updated Battery',
      updated: { ...battery, name: 'Updated Battery' }, mutation: 'updateBattery',
      getMock: () => mocks.getBattery, fieldValue: (wrapper: ReturnType<typeof mount>) =>
        (wrapper.get('#edit-battery-cells').element as HTMLInputElement).value === '3',
    },
    {
      kind: 'flights', id: 104, title: 'Edit flight', firstField: 'edit-flight-takeoff',
      changeSelector: '#edit-flight-event', changeValue: 'Updated event',
      updated: { ...flight, event: 'Updated event' }, mutation: 'correctFlight',
      getMock: () => mocks.getFlight, fieldValue: (wrapper: ReturnType<typeof mount>) =>
        (wrapper.get('#edit-flight-takeoff-landing-count').element as HTMLInputElement).value === '4',
    },
  ]

  it.each(modalCases)('opens the $kind dialog with its title, prefilled fields, and first-field focus', async (testCase) => {
    const wrapper = await renderDetail(testCase.kind, testCase.id)
    await openEdit(wrapper)
    const panel = dialog(wrapper)
    expect(panel.attributes('role')).toBe('dialog')
    expect(panel.attributes('aria-modal')).toBe('true')
    expect(panel.attributes('aria-labelledby')).toBe('edit-resource-title')
    expect(wrapper.get('#edit-resource-title').text()).toBe(testCase.title)
    expect(panel.find('button[aria-label="Close form"]').exists()).toBe(true)
    expect(panel.findAll('button').some((button) => button.text() === 'Cancel')).toBe(true)
    expect(panel.findAll('button').some((button) => button.text().includes('Save changes'))).toBe(true)
    expect(document.activeElement?.id).toBe(testCase.firstField)
    expect(testCase.fieldValue(wrapper)).toBe(true)
    expect((saveButton(wrapper).element as HTMLButtonElement).disabled).toBe(true)
    await wrapper.get(testCase.changeSelector).setValue(testCase.changeValue)
    expect((saveButton(wrapper).element as HTMLButtonElement).disabled).toBe(false)
  })

  const dismissals = [
    { action: 'Cancel', run: async (wrapper: ReturnType<typeof mount>) => {
      await wrapper.findAll('[role="dialog"] button').find((button) => button.text() === 'Cancel')!.trigger('click')
    } },
    { action: 'Close', run: async (wrapper: ReturnType<typeof mount>) => {
      await wrapper.get('[role="dialog"] button[aria-label="Close form"]').trigger('click')
    } },
    { action: 'Escape', run: async (_wrapper: ReturnType<typeof mount>) => {
      document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true }))
      await flushPromises()
    } },
    { action: 'backdrop', run: async (wrapper: ReturnType<typeof mount>) => {
      await wrapper.get('.modal-backdrop').trigger('click')
    } },
  ]

  it.each(modalCases)('discards the $kind draft through Cancel, Close, Escape, and backdrop with no mutation', async (testCase) => {
    for (const dismissal of dismissals) {
      const wrapper = await renderDetail(testCase.kind, testCase.id)
      await openEdit(wrapper)
      await wrapper.get(testCase.changeSelector).setValue(testCase.changeValue)
      await dismissal.run(wrapper)
      await flushPromises()
      expect(dialog(wrapper).exists()).toBe(false)
      expect(mocks[testCase.mutation as keyof typeof mocks]).not.toHaveBeenCalled()
      expect(wrapper.text()).not.toContain(testCase.changeValue)
      expect(document.activeElement).toBe(editButton(wrapper).element)
      wrapper.unmount()
    }
  })

  it.each(modalCases)('saves a changed $kind draft, refreshes authoritative values, and restores edit focus', async (testCase) => {
    const wrapper = await renderDetail(testCase.kind, testCase.id)
    await openEdit(wrapper)
    await wrapper.get(testCase.changeSelector).setValue(testCase.changeValue)
    const mutation = mocks[testCase.mutation as keyof typeof mocks] as ReturnType<typeof vi.fn>
    mutation.mockResolvedValueOnce(testCase.updated)
    testCase.getMock().mockResolvedValueOnce(testCase.updated)
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(mutation).toHaveBeenCalledTimes(1)
    expect(dialog(wrapper).exists()).toBe(false)
    expect(wrapper.text()).toContain(testCase.changeValue)
    expect(document.activeElement).toBe(editButton(wrapper).element)
  })

  it('retains the draft and field error after a failed save while Save enables only after an allowed change', async () => {
    const wrapper = await renderDetail('models', 102)
    await openEdit(wrapper)
    expect((saveButton(wrapper).element as HTMLButtonElement).disabled).toBe(true)
    await wrapper.get('#edit-model-name').setValue('Draft model name')
    expect((saveButton(wrapper).element as HTMLButtonElement).disabled).toBe(false)
    mocks.updateModel.mockRejectedValueOnce(new ApiError(400, 'Validation failed', {
      name: 'Model name was rejected',
    }))
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(dialog(wrapper).exists()).toBe(true)
    expect((wrapper.get('#edit-model-name').element as HTMLInputElement).value).toBe('Draft model name')
    expect(dialog(wrapper).text()).toContain('Validation failed')
    expect(dialog(wrapper).text()).toContain('Model name was rejected')
  })

  it('does not dismiss or discard a pending save through Escape, Close, Cancel, or backdrop', async () => {
    let resolveUpdate!: (value: typeof model) => void
    mocks.updateModel.mockImplementationOnce(() => new Promise((resolve) => { resolveUpdate = resolve }))
    const wrapper = await renderDetail('models', 102)
    mocks.getModel.mockResolvedValueOnce({ ...model, name: 'Pending saved model' })
    await openEdit(wrapper)
    await wrapper.get('#edit-model-name').setValue('Pending saved model')
    await wrapper.get('[role="dialog"] form').trigger('submit')
    expect(mocks.updateModel).toHaveBeenCalledTimes(1)
    expect((saveButton(wrapper).element as HTMLButtonElement).disabled).toBe(true)
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true }))
    await flushPromises()
    expect(dialog(wrapper).exists()).toBe(true)
    await wrapper.get('[role="dialog"] button[aria-label="Close form"]').trigger('click')
    await flushPromises()
    expect(dialog(wrapper).exists()).toBe(true)
    expect((wrapper.get('#edit-model-name').element as HTMLInputElement).value).toBe('Pending saved model')
    expect(mocks.updateModel).toHaveBeenCalledTimes(1)
    await wrapper.get('.modal-backdrop').trigger('click')
    await wrapper.findAll('[role="dialog"] button').find((button) => button.text() === 'Cancel')!.trigger('click')
    await flushPromises()
    expect(dialog(wrapper).exists()).toBe(true)
    expect((wrapper.get('#edit-model-name').element as HTMLInputElement).value).toBe('Pending saved model')
    expect(mocks.updateModel).toHaveBeenCalledTimes(1)
    resolveUpdate({ ...model, name: 'Pending saved model' })
    await flushPromises()
    expect(dialog(wrapper).exists()).toBe(false)
    expect(wrapper.text()).toContain('Pending saved model')
    expect(document.activeElement).toBe(editButton(wrapper).element)
  })

  it('ignores a stale in-flight edit response after the selected record changes', async () => {
    let resolveUpdate!: (value: typeof battery) => void
    mocks.updateBattery.mockImplementationOnce(() => new Promise((resolve) => { resolveUpdate = resolve }))
    const wrapper = await renderDetail('batteries', 103)
    await openEdit(wrapper)
    await wrapper.get('#edit-battery-name').setValue('Stale battery response')
    await wrapper.get('[role="dialog"] form').trigger('submit')
    route.params.id = '203'
    await flushPromises()
    expect(wrapper.text()).toContain('Other Battery')
    resolveUpdate({ ...battery, name: 'Stale battery response' })
    await flushPromises()
    expect(wrapper.text()).toContain('Other Battery')
    expect(wrapper.text()).not.toContain('Stale battery response')
  })

  it('closes the dialog and removes edit access when a save reveals revoked permission', async () => {
    mocks.role = 'PILOT'
    mocks.correctFlight.mockRejectedValueOnce(new ApiError(403, 'Pilot management access is required'))
    const wrapper = await renderDetail('flights', 104)
    await openEdit(wrapper)
    await wrapper.get('#edit-flight-event').setValue('Draft after revocation')
    mocks.listPilots.mockResolvedValue(pageOf([]))
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(dialog(wrapper).exists()).toBe(false)
    expect(editButton(wrapper).exists()).toBe(false)
    expect(wrapper.get('[role="alert"]').text()).toContain('Pilot management access is required')
  })
})

describe('resource-detail-retained-management-controls', () => {
  it('keeps model status and ADMIN association controls while hiding them from viewers', async () => {
    const admin = await renderDetail('models', 102)
    expect(admin.find('.manage-panel').exists()).toBe(true)
    expect(admin.find('#model-status-quick').exists()).toBe(true)
    expect(admin.find('button[aria-label="Edit pilot associations"]').exists()).toBe(true)
    expect(admin.text()).toContain('Manage this model')
    admin.unmount()

    mocks.role = 'VIEWER'
    const viewer = await renderDetail('models', 102)
    expect(viewer.find('.manage-panel').exists()).toBe(false)
    expect(viewer.find('#model-status-quick').exists()).toBe(false)
    expect(viewer.find('button[aria-label="Edit pilot associations"]').exists()).toBe(false)
    expect(viewer.text()).not.toContain('Manage this model')
  })

  it('offers every model status on the quick control and shows Retired after saving it', async () => {
    mocks.setStatus.mockResolvedValueOnce({ ...model, status: 'RETIRED' })
    const wrapper = await renderDetail('models', 102)
    const select = wrapper.get('#model-status-quick')
    expect(select.findAll('option').map((option) => [option.attributes('value'), option.text()]))
      .toEqual([
        ['BUILDING', 'Building'], ['READY', 'Ready'], ['MAINTENANCE_NEEDED', 'Maintenance Needed'],
        ['CRASHED', 'Crashed'], ['RETIRED', 'Retired'],
      ])
    expect((select.element as HTMLSelectElement).value).toBe('READY')
    await select.setValue('RETIRED')
    await flushPromises()
    expect(mocks.setStatus).toHaveBeenCalledWith(102, { status: 'RETIRED' })
    const badge = wrapper.get('.model-header-meta [aria-label="Status: Retired"]')
    expect(badge.text()).toBe('Retired')
    expect(badge.classes()).toContain('detail-badge')
    expect(badge.classes()).not.toContain('status-danger')
    expect(wrapper.find('.detail-heading .status-chip').exists()).toBe(false)
  })

  it('keeps the displayed status and shows the error when a quick status request fails', async () => {
    mocks.setStatus.mockRejectedValueOnce(new ApiError(409, 'Model status was rejected'))
    const wrapper = await renderDetail('models', 102)
    await wrapper.get('#model-status-quick').setValue('RETIRED')
    await flushPromises()
    expect(mocks.setStatus).toHaveBeenCalledWith(102, { status: 'RETIRED' })
    expect(wrapper.get('[role="alert"]').text()).toContain('Model status was rejected')
    expect(wrapper.find('.detail-heading .status-chip').exists()).toBe(false)
    await wrapper.get('[role="alert"] button').trigger('click')
    await flushPromises()
    expect(wrapper.get('.model-header-meta [aria-label="Status: Ready"]').text()).toBe('Ready')
    expect(wrapper.find('.detail-heading .status-chip').exists()).toBe(false)
    expect((wrapper.get('#model-status-quick').element as HTMLSelectElement).value).toBe('READY')
  })

  it('keeps ADMIN manager assignment for pilots and hides the empty panel from pilot managers', async () => {
    const admin = await renderDetail('pilots', 101)
    expect(admin.find('.manager-assignment').exists()).toBe(true)
    expect(admin.find('select[aria-label="Select pilot manager"]').exists()).toBe(true)
    expect(admin.findAll('.manager-assignment button').some((button) => button.text().includes('Assign'))).toBe(true)
    admin.unmount()

    mocks.role = 'PILOT'
    const manager = await renderDetail('pilots', 101)
    expect(manager.find('.manage-panel').exists()).toBe(false)
    expect(manager.find('.manager-assignment').exists()).toBe(false)
    expect(manager.text()).not.toContain('Manage this pilot')
    expect(editButton(manager).exists()).toBe(true)
  })

  it('keeps active battery retirement and the ADMIN association control on retired batteries', async () => {
    const active = await renderDetail('batteries', 103)
    expect(active.find('.retire-row').exists()).toBe(true)
    expect(active.findAll('.retire-row button').some((button) => button.text().includes('Retire'))).toBe(true)
    expect(active.find('button[aria-label="Edit pilot associations"]').exists()).toBe(true)
    active.unmount()

    mocks.getBattery.mockResolvedValue({ ...battery, status: 'RETIRED' })
    const retired = await renderDetail('batteries', 103)
    expect(retired.find('.manage-panel').exists()).toBe(true)
    expect(retired.find('.retire-row').exists()).toBe(false)
    expect(retired.find('button[aria-label="Edit pilot associations"]').exists()).toBe(true)
    retired.unmount()

    mocks.role = 'PILOT'
    const retiredManager = await renderDetail('batteries', 103)
    expect(retiredManager.find('.manage-panel').exists()).toBe(false)
    expect(retiredManager.find('button[aria-label="Edit pilot associations"]').exists()).toBe(false)
    expect(retiredManager.text()).not.toContain('Manage this battery')
  })

  it('renders no empty manage panel for flights and no controls or edit icon for viewers', async () => {
    const flightAdmin = await renderDetail('flights', 104)
    expect(flightAdmin.find('.manage-panel').exists()).toBe(false)
    expect(flightAdmin.text()).not.toContain('Manage this flight')
    flightAdmin.unmount()

    for (const [kind, id] of [['pilots', 101], ['models', 102], ['batteries', 103], ['flights', 104]] as const) {
      mocks.role = 'VIEWER'
      const viewer = await renderDetail(kind, id)
      expect(editButton(viewer).exists()).toBe(false)
      expect(viewer.find('.manage-panel').exists()).toBe(false)
      expect(viewer.find('#model-status-quick').exists()).toBe(false)
      expect(viewer.find('button[aria-label="Edit pilot associations"]').exists()).toBe(false)
      expect(viewer.find('.manager-assignment').exists()).toBe(false)
      expect(viewer.find('.retire-row').exists()).toBe(false)
      expect(viewer.text()).not.toMatch(/Manage this (pilot|model|battery|flight)/)
      viewer.unmount()
    }
  })
})

describe('flight-copy-detail', () => {
  function copyFlightButton(wrapper: ReturnType<typeof mount>) {
    return wrapper.find('button[aria-label="Copy flight"]')
  }

  it('shows Copy flight for ADMIN and a manager of the flight pilot and hides it for VIEWER and an unmanaged PILOT', async () => {
    const admin = await renderDetail('flights', 104)
    expect(copyFlightButton(admin).exists()).toBe(true)
    expect(copyFlightButton(admin).attributes('aria-label')).toBe('Copy flight')
    expect(copyFlightButton(admin).element.closest('.detail-heading')).not.toBeNull()
    admin.unmount()

    mocks.role = 'PILOT'
    const manager = await renderDetail('flights', 104)
    expect(copyFlightButton(manager).exists()).toBe(true)
    expect(editButton(manager).exists()).toBe(true)
    manager.unmount()

    mocks.listPilots.mockResolvedValue(pageOf([
      { ...pilot, managerIds: [] },
      { ...pilot, id: 202, name: 'Other pilot', managerIds: [20] },
    ]))
    const unmanaged = await renderDetail('flights', 104)
    expect(copyFlightButton(unmanaged).exists()).toBe(false)
    expect(editButton(unmanaged).exists()).toBe(false)
    unmanaged.unmount()

    mocks.role = 'VIEWER'
    const viewer = await renderDetail('flights', 104)
    expect(copyFlightButton(viewer).exists()).toBe(false)
    expect(editButton(viewer).exists()).toBe(false)
  })

  it('hides Copy flight while the edit dialog is open and navigates with copyFrom without a create request', async () => {
    const wrapper = await renderDetail('flights', 104)
    expect(copyFlightButton(wrapper).exists()).toBe(true)

    await openEdit(wrapper)
    expect(copyFlightButton(wrapper).exists()).toBe(false)
    expect(editButton(wrapper).exists()).toBe(false)
    await wrapper.findAll('[role="dialog"] button').find((button) => button.text() === 'Cancel')!.trigger('click')
    await flushPromises()
    expect(dialog(wrapper).exists()).toBe(false)
    expect(copyFlightButton(wrapper).exists()).toBe(true)

    await copyFlightButton(wrapper).trigger('click')
    await flushPromises()
    expect(mocks.push).toHaveBeenCalledTimes(1)
    expect(mocks.push).toHaveBeenCalledWith({ name: 'flights', query: { copyFrom: '104' } })
    expect(mocks.createFlight).not.toHaveBeenCalled()
    expect(mocks.correctFlight).not.toHaveBeenCalled()
    expect(mocks.replace).not.toHaveBeenCalled()
  })
})

describe('resource-detail-battery-summary-layout', () => {
  const badgeSummary = (wrapper: ReturnType<typeof mount>) =>
    wrapper.findAll('.battery-header-meta .detail-badge').map((badge) => ({
      label: badge.attributes('aria-label'), text: badge.text(),
    }))
  const detailCells = (wrapper: ReturnType<typeof mount>) =>
    wrapper.findAll('.detail-grid .detail-cell').map((cell) => ({
      label: cell.get('span').text().trim(), value: cell.get('strong').text().trim(),
    }))

  it('battery-detail-summary-badges-component renders compact badges and the reduced grid for every role', async () => {
    const active = { ...battery }
    const retired = { ...battery, status: 'RETIRED' }
    const unknownType = { ...battery, id: 303, batteryType: null, pilots: [] }
    for (const role of ['ADMIN', 'PILOT', 'VIEWER'] as const) {
      mocks.role = role
      for (const [record, statusLabel] of [[active, 'Active'], [retired, 'Retired']] as const) {
        mocks.getBattery.mockResolvedValue(record)
        const wrapper = await renderDetail('batteries', 103)
        expect(wrapper.find('.battery-header-meta').exists()).toBe(true)
        expect(badgeSummary(wrapper)).toEqual([
          { label: 'Pilots: Mara Feldner, Shared Pilot', text: 'Mara Feldner, Shared Pilot' },
          { label: 'Cells: 3', text: '3 cells' },
          { label: 'Capacity: 2200 mAh', text: '2200 mAh' },
          { label: 'Type: LiPo', text: 'LiPo' },
          { label: `Status: ${statusLabel}`, text: statusLabel },
        ])
        const cells = detailCells(wrapper)
        expect(cells.map((cell) => cell.label)).toEqual([
          'Manufacturer', 'C-ratings', 'Lifetime cycles', 'Health', 'Recorded charge entries', 'Weight', 'Purchase date',
        ])
        expect(cells.find((cell) => cell.label === 'Health')?.value).toBe('Unknown')
        expect(cells.find((cell) => cell.label === 'Manufacturer')?.value).toBe('Maker')
        expect(cells.find((cell) => cell.label === 'Lifetime cycles')?.value).toBe('7')
        expect(cells.find((cell) => cell.label === 'Recorded charge entries')?.value).toBe('0')
        expect(cells.find((cell) => cell.label === 'Weight')?.value).toBe('180 g')
        expect(cells.find((cell) => cell.label === 'Purchase date')?.value).toBe('2026-02-01')
        expect(wrapper.text()).toContain('Mara Feldner, Shared Pilot')
        expect(wrapper.text()).toContain('2200 mAh')
        expect(wrapper.find('.detail-back-row .mono').exists()).toBe(false)
        expect(wrapper.text()).not.toMatch(/RECORD \//)
        expect(wrapper.text()).not.toContain('0103')
        expect(wrapper.text()).not.toMatch(/Pilot #|Model #|Airfield #/)
        wrapper.unmount()
      }
      mocks.getBattery.mockResolvedValue(unknownType)
      const unknownWrapper = await renderDetail('batteries', 303)
      expect(badgeSummary(unknownWrapper)).toEqual([
        { label: 'Pilots: Unnamed pilot', text: 'Unnamed pilot' },
        { label: 'Cells: 3', text: '3 cells' },
        { label: 'Capacity: 2200 mAh', text: '2200 mAh' },
        { label: 'Type: Unknown', text: 'Unknown' },
        { label: 'Status: Active', text: 'Active' },
      ])
      expect(unknownWrapper.text()).not.toContain('0303')
      unknownWrapper.unmount()
      mocks.role = 'ADMIN'
    }
  })

  it('battery-detail-c-ratings-cell-component combines the exact C-ratings with Unknown for null values', async () => {
    const cases = [
      [battery, 'Continuous discharge: 35 C · Charge: 2 C · Maximum discharge: Unknown'],
      [{ ...battery, cRating: 25.5, chargeCRating: 1.25, maxDischargeCRating: 50 },
        'Continuous discharge: 25.5 C · Charge: 1.25 C · Maximum discharge: 50 C'],
      [{ ...battery, cRating: null, chargeCRating: null, maxDischargeCRating: null },
        'Continuous discharge: Unknown · Charge: Unknown · Maximum discharge: Unknown'],
    ] as const
    for (const [record, expected] of cases) {
      mocks.getBattery.mockResolvedValue(record)
      const wrapper = await renderDetail('batteries', 103)
      const cells = detailCells(wrapper)
      const cRatings = cells.filter((cell) => cell.label === 'C-ratings')
      expect(cRatings).toEqual([{ label: 'C-ratings', value: expected }])
      for (const label of ['Continuous discharge (C)', 'Charge (C)', 'Maximum discharge (C)']) {
        expect(cells.some((cell) => cell.label === label)).toBe(false)
      }
      if (record.cRating == null && record.chargeCRating == null && record.maxDischargeCRating == null) {
        expect(cRatings[0].value).not.toContain('0 C')
      }
      wrapper.unmount()
    }
  })

  it('battery-detail-status-placement-component moves battery status below the name and keeps other detail kinds', async () => {
    for (const role of ['ADMIN', 'PILOT', 'VIEWER'] as const) {
      mocks.role = role
      mocks.getBattery.mockResolvedValue(battery)
      const wrapper = await renderDetail('batteries', 103)
      const header = wrapper.get('.detail-heading')
      expect(wrapper.find('.detail-heading > .status-chip').exists()).toBe(false)
      expect(header.findAll('.status-chip')).toHaveLength(0)
      const statusBadge = wrapper.get('.battery-header-meta [aria-label="Status: Active"]')
      expect(statusBadge.classes()).toContain('detail-badge')
      expect(statusBadge.text()).toBe('Active')
      expect(header.find('.detail-title h1 + p').exists()).toBe(true)
      const trigger = editButton(wrapper)
      if (role === 'VIEWER') {
        expect(trigger.exists()).toBe(false)
        expect(wrapper.find('.manage-panel').exists()).toBe(false)
      } else {
        expect(trigger.exists()).toBe(true)
        expect(trigger.attributes('aria-label')).toBe('Edit details')
        expect(trigger.element.parentElement?.classList.contains('detail-edit-slot')).toBe(true)
        expect(wrapper.get('#detail-edit-tooltip').text()).toBe('Edit details')
      }
      if (role === 'ADMIN') {
        expect(wrapper.find('.retire-row').exists()).toBe(true)
        expect(wrapper.find('button[aria-label="Edit pilot associations"]').exists()).toBe(true)
      }
      wrapper.unmount()
    }

    mocks.role = 'ADMIN'
    mocks.getBattery.mockResolvedValue({ ...battery, status: 'RETIRED' })
    const retiredAdmin = await renderDetail('batteries', 103)
    expect(retiredAdmin.get('.battery-header-meta [aria-label="Status: Retired"]').text()).toBe('Retired')
    expect(retiredAdmin.find('.detail-heading .status-chip').exists()).toBe(false)
    expect(retiredAdmin.find('.retire-row').exists()).toBe(false)
    expect(retiredAdmin.find('button[aria-label="Edit pilot associations"]').exists()).toBe(true)
    retiredAdmin.unmount()

    mocks.role = 'PILOT'
    const retiredPilot = await renderDetail('batteries', 103)
    expect(retiredPilot.get('.battery-header-meta [aria-label="Status: Retired"]').text()).toBe('Retired')
    expect(retiredPilot.find('.manage-panel').exists()).toBe(false)
    expect(retiredPilot.find('button[aria-label="Edit pilot associations"]').exists()).toBe(false)
    expect(editButton(retiredPilot).exists()).toBe(true)
    retiredPilot.unmount()

    mocks.role = 'ADMIN'
    const modelWrapper = await renderDetail('models', 102)
    expect(modelWrapper.get('.model-header-meta [aria-label="Status: Ready"]').text()).toBe('Ready')
    expect(modelWrapper.find('.detail-heading .status-chip').exists()).toBe(false)
    expect(modelWrapper.find('.detail-heading > .status-chip').exists()).toBe(false)
    expect(modelWrapper.find('.battery-header-meta').exists()).toBe(false)
    expect(modelWrapper.findAll('.detail-grid .detail-cell').some((cell) => cell.get('span').text().trim() === 'Pilots')).toBe(true)
    modelWrapper.unmount()

    const pilotWrapper = await renderDetail('pilots', 101)
    expect(pilotWrapper.find('.battery-header-meta').exists()).toBe(false)
    expect(pilotWrapper.text()).toContain('Assigned managers')
    pilotWrapper.unmount()

    const airfieldWrapper = await renderDetail('airfields', 105)
    expect(airfieldWrapper.find('.battery-header-meta').exists()).toBe(false)
    expect(airfieldWrapper.get('.airfield-header-meta [aria-label="Visibility: Public"]').text()).toBe('Public')
    airfieldWrapper.unmount()

    const flightWrapper = await renderDetail('flights', 104)
    expect(flightWrapper.find('.battery-header-meta').exists()).toBe(false)
    expect(flightWrapper.text()).toContain('Practice flight')
    flightWrapper.unmount()
  })

  it('battery-detail-health-summary-component renders the Health cell for every role and health state', async () => {
    const knownCases = [
      {
        health: { score: 86, status: 'GOOD', trend: 'STABLE' },
        expected: { badge: 'Good', badgeClass: '', score: '86', trend: 'Trend: Stable' },
      },
      {
        health: { score: 0, status: 'POOR', trend: 'IMPROVING' },
        expected: { badge: 'Poor', badgeClass: 'status-danger', score: '0', trend: 'Trend: Improving' },
      },
      {
        health: { score: 65, status: 'FAIR', trend: 'DECLINING' },
        expected: { badge: 'Fair', badgeClass: 'status-warning', score: '65', trend: 'Trend: Declining' },
      },
      {
        health: { score: 90, status: 'GOOD', trend: 'UNKNOWN' },
        expected: { badge: 'Good', badgeClass: '', score: '90', trend: 'Trend: Unknown' },
      },
    ] as const
    const unknownCases = [
      { score: null, status: 'UNKNOWN', trend: 'UNKNOWN' },
      { score: null, status: 'GOOD', trend: 'STABLE' },
      { score: 50, status: 'UNKNOWN', trend: 'STABLE' },
      undefined,
    ] as const
    const healthCell = (wrapper: ReturnType<typeof mount>) =>
      wrapper.findAll('.detail-grid .detail-cell')
        .find((cell) => cell.get('span').text().trim() === 'Health')!
    for (const role of ['ADMIN', 'PILOT', 'VIEWER'] as const) {
      mocks.role = role
      for (const testCase of knownCases) {
        mocks.getBattery.mockResolvedValue({ ...battery, health: testCase.health })
        const wrapper = await renderDetail('batteries', 103)
        const cell = healthCell(wrapper)
        expect(cell.exists()).toBe(true)
        const structured = cell.get('.health-cell')
        const badge = structured.get('.status-chip')
        expect(badge.text()).toBe(testCase.expected.badge)
        if (testCase.expected.badgeClass) {
          expect(badge.classes()).toContain(testCase.expected.badgeClass)
        } else {
          expect(badge.classes()).not.toContain('status-warning')
          expect(badge.classes()).not.toContain('status-danger')
        }
        expect(structured.get('.health-score').text()).toBe(testCase.expected.score)
        const trend = structured.get('.health-trend')
        expect(trend.attributes('role')).toBe('img')
        expect(trend.attributes('aria-label')).toBe(testCase.expected.trend)
        expect(trend.find('svg').exists()).toBe(true)
        expect(structured.text()).not.toContain('·')
        expect(wrapper.find('.battery-detail-health').exists()).toBe(true)
        expect(wrapper.find('.battery-detail-health').findAll('button').length).toBe(0)
        wrapper.unmount()
      }
      for (const health of unknownCases) {
        mocks.getBattery.mockResolvedValue({ ...battery, health })
        const wrapper = await renderDetail('batteries', 103)
        const cell = healthCell(wrapper)
        expect(cell.exists()).toBe(true)
        const structured = cell.get('.health-cell')
        expect(structured.text()).toBe('Unknown')
        expect(structured.find('.status-chip').exists()).toBe(false)
        expect(structured.find('.health-score').exists()).toBe(false)
        expect(structured.find('.health-trend').exists()).toBe(false)
        expect(structured.find('svg').exists()).toBe(false)
        wrapper.unmount()
      }
    }
    mocks.role = 'ADMIN'
    mocks.getBattery.mockResolvedValue({ ...battery, health: { score: 86, status: 'GOOD', trend: 'STABLE' } })
    const adminWrapper = await renderDetail('batteries', 103)
    expect(editButton(adminWrapper).exists()).toBe(true)
    expect(adminWrapper.find('.retire-row').exists()).toBe(true)
    expect(adminWrapper.text()).toContain('Record charge')
    expect(adminWrapper.find('button[aria-label="Edit pilot associations"]').exists()).toBe(true)
    expect(adminWrapper.find('.battery-detail-health').findAll('button').length).toBe(0)
    adminWrapper.unmount()

    mocks.role = 'VIEWER'
    const viewerWrapper = await renderDetail('batteries', 103)
    expect(healthCell(viewerWrapper).exists()).toBe(true)
    expect(editButton(viewerWrapper).exists()).toBe(false)
    expect(viewerWrapper.find('.manage-panel').exists()).toBe(false)
    expect(viewerWrapper.find('.retire-row').exists()).toBe(false)
    expect(viewerWrapper.find('button[aria-label="Edit pilot associations"]').exists()).toBe(false)
    expect(viewerWrapper.text()).not.toContain('Record charge')
    viewerWrapper.unmount()
    mocks.role = 'ADMIN'
  })
})

describe('resource-detail-model-summary-layout', () => {
  const badgeSummary = (wrapper: ReturnType<typeof mount>) =>
    wrapper.findAll('.model-header-meta .detail-badge').map((badge) => ({
      label: badge.attributes('aria-label'), text: badge.text(),
    }))
  const detailCells = (wrapper: ReturnType<typeof mount>) =>
    wrapper.findAll('.detail-grid .detail-cell').map((cell) => ({
      label: cell.get('span').text().trim(), value: cell.get('strong').text().trim(),
    }))
  const removedModelCells = ['Type', 'Build date', 'Wingspan', 'Rotor diameter', 'Manufacturer']

  it('model-detail-badges-component renders the ordered header badges for every role with the reduced detail grid', async () => {
    for (const role of ['ADMIN', 'PILOT', 'VIEWER'] as const) {
      mocks.role = role
      mocks.getModel.mockResolvedValue(model)
      const wrapper = await renderDetail('models', 102)
      const copy = wrapper.get('.detail-title-copy')
      const meta = copy.get('.model-header-meta')
      const subtitle = copy.get('h1 + p')
      expect(copy.element.contains(meta.element)).toBe(true)
      const children = [...copy.element.children]
      expect(children.indexOf(meta.element), role).toBeGreaterThan(children.indexOf(subtitle.element))
      expect(children.slice(children.indexOf(subtitle.element) + 1, children.indexOf(meta.element))
        .every((child) => child.classList.contains('detail-edit-slot')), role).toBe(true)
      expect(badgeSummary(wrapper)).toEqual([
        { label: 'Type: Plane', text: 'Plane' },
        { label: 'Wingspan: 2400 mm', text: '2400 mm' },
        { label: 'Status: Ready', text: 'Ready' },
        { label: 'Build date: 2024-05-01', text: '2024-05-01' },
        { label: 'Manufacturer: Glider Works', text: 'Glider Works' },
      ])
      expect(wrapper.find('.detail-heading .status-chip').exists()).toBe(false)
      expect(wrapper.find('.detail-heading > .status-chip').exists()).toBe(false)
      const cells = detailCells(wrapper)
      expect(cells.map((cell) => cell.label)).toEqual([
        'Pilots', 'Battery guide', 'Length', 'Empty weight', 'Source URL', 'Notes',
        'Recorded flights', 'Total flight time',
      ])
      for (const label of removedModelCells) {
        expect(cells.some((cell) => cell.label === label), `${role} ${label}`).toBe(false)
      }
      expect(cells.find((cell) => cell.label === 'Length')?.value).toBe('1180 mm')
      expect(cells.find((cell) => cell.label === 'Empty weight')?.value).toBe('1234.5 g')
      const sourceCell = wrapper.findAll('.detail-grid .detail-cell')
        .find((cell) => cell.get('span').text().trim() === 'Source URL')
      const link = sourceCell!.get('a')
      expect(link.text()).toBe('https://example.com/model?ref=1')
      expect(link.attributes('target')).toBe('_blank')
      expect(link.attributes('rel')).toBe('noopener noreferrer')
      expect(cells.find((cell) => cell.label === 'Notes')?.value).toBe('Line one\nLine two')
      expect(editButton(wrapper).exists()).toBe(role !== 'VIEWER')
      if (role !== 'VIEWER') {
        expect(editButton(wrapper).attributes('aria-label')).toBe('Edit details')
        expect(wrapper.get('#detail-edit-tooltip').text()).toBe('Edit details')
      }
      wrapper.unmount()
    }
    mocks.role = 'ADMIN'
  })

  it('model-detail-badges-component renders distinct decorative type icons, defaults absent types to Other, and shows type-dependent size wording', async () => {
    const iconSignatures = new Set<string>()
    for (const [type, label] of [
      ['PLANE', 'Plane'], ['HELICOPTER', 'Helicopter'], ['DRONE', 'Drone'], ['OTHER', 'Other'],
    ] as const) {
      mocks.getModel.mockResolvedValue({ ...model, type })
      const wrapper = await renderDetail('models', 102)
      const typeBadge = wrapper.get('.model-header-meta .detail-badge')
      expect(typeBadge.attributes('aria-label')).toBe(`Type: ${label}`)
      expect(typeBadge.text()).toBe(label)
      const icons = typeBadge.findAll('svg')
      expect(icons, type).toHaveLength(1)
      expect(icons[0].attributes('aria-hidden'), type).toBe('true')
      iconSignatures.add(icons[0].html())
      const sizeLabel = type === 'HELICOPTER' ? 'Rotor diameter' : 'Wingspan'
      const sizeBadge = wrapper.get('.model-header-meta .detail-badge:nth-child(2)')
      expect(sizeBadge.attributes('aria-label')).toBe(`${sizeLabel}: 2400 mm`)
      expect(sizeBadge.text()).toBe('2400 mm')
      expect(wrapper.find('.detail-grid').text()).not.toContain('2400 mm')
      wrapper.unmount()
    }
    expect(iconSignatures.size).toBe(4)

    mocks.getModel.mockResolvedValue({ ...model, type: undefined } as unknown as typeof model)
    const absent = await renderDetail('models', 102)
    expect(absent.get('.model-header-meta .detail-badge').attributes('aria-label')).toBe('Type: Other')
    expect(absent.get('.model-header-meta .detail-badge').text()).toBe('Other')
    absent.unmount()

    for (const type of ['PLANE', 'HELICOPTER'] as const) {
      for (const wingspanMm of [2400, null] as const) {
        mocks.getModel.mockResolvedValue({ ...model, type, wingspanMm })
        const wrapper = await renderDetail('models', 102)
        const sizeLabel = type === 'HELICOPTER' ? 'Rotor diameter' : 'Wingspan'
        const value = wingspanMm == null ? 'Not recorded' : `${wingspanMm} mm`
        const badge = wrapper.get('.model-header-meta .detail-badge:nth-child(2)')
        expect(badge.attributes('aria-label')).toBe(`${sizeLabel}: ${value}`)
        expect(badge.text()).toBe(value)
        wrapper.unmount()
      }
    }
    mocks.getModel.mockResolvedValue(model)
  })

  it('model-detail-badges-component renders all five statuses with neutral badges and Not recorded fallbacks', async () => {
    for (const [status, label] of [
      ['BUILDING', 'Building'], ['READY', 'Ready'], ['MAINTENANCE_NEEDED', 'Maintenance Needed'],
      ['CRASHED', 'Crashed'], ['RETIRED', 'Retired'],
    ] as const) {
      mocks.getModel.mockResolvedValue({ ...model, status })
      const wrapper = await renderDetail('models', 102)
      const badge = wrapper.get('.model-header-meta .detail-badge:nth-child(3)')
      expect(badge.attributes('aria-label')).toBe(`Status: ${label}`)
      expect(badge.text()).toBe(label)
      expect(badge.classes()).toContain('detail-badge')
      expect(badge.classes()).not.toContain('status-warning')
      expect(badge.classes()).not.toContain('status-danger')
      expect(badge.find('svg').exists()).toBe(false)
      wrapper.unmount()
    }

    mocks.getModel.mockResolvedValue({
      ...model, buildDate: null, manufacturer: null, wingspanMm: null, lengthMm: null,
      weightGrams: null, sourceUrl: null, notes: null,
    })
    const nulls = await renderDetail('models', 102)
    expect(badgeSummary(nulls)).toEqual([
      { label: 'Type: Plane', text: 'Plane' },
      { label: 'Wingspan: Not recorded', text: 'Not recorded' },
      { label: 'Status: Ready', text: 'Ready' },
      { label: 'Build date: Not recorded', text: 'Not recorded' },
      { label: 'Manufacturer: Not recorded', text: 'Not recorded' },
    ])
    const cells = detailCells(nulls)
    expect(cells.map((cell) => cell.label)).toEqual([
      'Pilots', 'Battery guide', 'Length', 'Empty weight', 'Source URL', 'Notes',
      'Recorded flights', 'Total flight time',
    ])
    for (const cell of cells.filter((item) => ['Length', 'Empty weight', 'Source URL', 'Notes'].includes(item.label))) {
      expect(cell.value, cell.label).toBe('Not recorded')
    }
    expect(nulls.findAll('.detail-grid .detail-cell a')).toHaveLength(0)
    for (const label of removedModelCells) {
      expect(cells.some((cell) => cell.label === label), label).toBe(false)
    }
    nulls.unmount()
    mocks.getModel.mockResolvedValue(model)
  })
})

describe('resource-detail-flight-summary-cells', () => {
  const detailCells = (wrapper: ReturnType<typeof mount>) =>
    wrapper.findAll('.detail-grid .detail-cell').map((cell) => ({
      label: cell.get('span').text().trim(), value: cell.get('strong').text().trim(),
    }))
  const cases = [
    { flightCount: 0, totalDurationSeconds: 0, countText: '0', durationText: '—' },
    { flightCount: 3, totalDurationSeconds: 45, countText: '3', durationText: '0m 45s' },
    { flightCount: 761, totalDurationSeconds: 3725, countText: '761', durationText: '1h 02m' },
    { flightCount: 3, totalDurationSeconds: 3600, countText: '3', durationText: '1h 00m' },
  ] as const

  it('pilot-detail-flight-summary-component renders the exact cells for every role', async () => {
    for (const role of ['ADMIN', 'PILOT', 'VIEWER'] as const) {
      mocks.role = role
      for (const item of cases) {
        mocks.getPilot.mockResolvedValue({
          ...pilot, flightCount: item.flightCount, totalDurationSeconds: item.totalDurationSeconds,
        })
        const wrapper = await renderDetail('pilots', 101)
        const cells = detailCells(wrapper)
        expect(cells.map((cell) => cell.label), role).toEqual([
          'Registration', 'Assigned managers', 'Recorded flights', 'Total flight time',
        ])
        expect(cells.find((cell) => cell.label === 'Recorded flights')?.value, role).toBe(item.countText)
        expect(cells.find((cell) => cell.label === 'Total flight time')?.value, role)
          .toBe(item.durationText)
        wrapper.unmount()
      }
    }
    mocks.role = 'ADMIN'
    mocks.getPilot.mockResolvedValue(pilot)
  })

  it('model-detail-flight-summary-component renders the exact cells for every role', async () => {
    for (const role of ['ADMIN', 'PILOT', 'VIEWER'] as const) {
      mocks.role = role
      for (const item of cases) {
        mocks.getModel.mockResolvedValue({
          ...model, flightCount: item.flightCount, totalDurationSeconds: item.totalDurationSeconds,
        })
        const wrapper = await renderDetail('models', 102)
        const cells = detailCells(wrapper)
        expect(cells.map((cell) => cell.label), role).toEqual([
          'Pilots', 'Battery guide', 'Length', 'Empty weight', 'Source URL', 'Notes',
          'Recorded flights', 'Total flight time',
        ])
        expect(cells.find((cell) => cell.label === 'Recorded flights')?.value, role).toBe(item.countText)
        expect(cells.find((cell) => cell.label === 'Total flight time')?.value, role)
          .toBe(item.durationText)
        wrapper.unmount()
      }
    }
    mocks.role = 'ADMIN'
    mocks.getModel.mockResolvedValue(model)
  })

  it('detail flight summary cells use the detail record instead of the related-flights page total', async () => {
    mocks.getPilot.mockResolvedValue({ ...pilot, flightCount: 761, totalDurationSeconds: 3725 })
    mocks.listFlights.mockResolvedValue({ ...pageOf([flight]), totalElements: 99, totalPages: 5 })
    const pilotWrapper = await renderDetail('pilots', 101)
    const pilotCells = detailCells(pilotWrapper)
    expect(pilotCells.find((cell) => cell.label === 'Recorded flights')?.value).toBe('761')
    expect(pilotCells.find((cell) => cell.label === 'Total flight time')?.value).toBe('1h 02m')
    expect(mocks.listFlights).toHaveBeenCalledTimes(1)
    expect(mocks.listFlights).toHaveBeenCalledWith({ pilotId: 101, page: 0 })
    pilotWrapper.unmount()

    mocks.listFlights.mockClear()
    mocks.getModel.mockResolvedValue({ ...model, flightCount: 3, totalDurationSeconds: 3600 })
    mocks.listFlights.mockResolvedValue({ ...pageOf([flight]), totalElements: 42, totalPages: 3 })
    const modelWrapper = await renderDetail('models', 102)
    const modelCells = detailCells(modelWrapper)
    expect(modelCells.find((cell) => cell.label === 'Recorded flights')?.value).toBe('3')
    expect(modelCells.find((cell) => cell.label === 'Total flight time')?.value).toBe('1h 00m')
    expect(mocks.listFlights).toHaveBeenCalledTimes(1)
    expect(mocks.listFlights).toHaveBeenCalledWith({ modelId: 102, page: 0 })
    modelWrapper.unmount()
  })

  it('renders flight detail and related-flight durations with the shared hour-aware formatter', async () => {
    mocks.getFlight.mockResolvedValue({ ...flight, durationSeconds: 259620 })
    const flightWrapper = await renderDetail('flights', 104)
    expect(flightWrapper.get('.detail-heading .detail-title h1 + p').text()).toContain('72h 07m')
    expect(detailCells(flightWrapper).find((cell) => cell.label === 'Duration')?.value).toBe('72h 07m')
    flightWrapper.unmount()

    mocks.listFlights.mockResolvedValue(pageOf([{ ...flight, durationSeconds: 3725 }]))
    const relatedWrapper = await renderDetail('pilots', 101)
    const relatedRow = relatedWrapper.findAll('.related-row')
      .find((row) => row.text().includes('battery packs'))
    expect(relatedRow?.text()).toContain('1h 02m')
    expect(relatedRow?.text()).not.toContain('62m 05s')
  })
})
