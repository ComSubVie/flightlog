import { config, flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { reactive } from 'vue'
import { createMemoryHistory, createRouter } from 'vue-router'
import { ApiError } from '../../api/client'

config.global.stubs.Teleport = true

const mocks = vi.hoisted(() => ({
  createAirfield: vi.fn(),
  getAirfield: vi.fn(),
  updateAirfield: vi.fn(),
  listAirfields: vi.fn(),
  listPilots: vi.fn(),
  listModels: vi.fn(),
  listFlights: vi.fn(),
  listComments: vi.fn(),
  listAudit: vi.fn(),
  getPilot: vi.fn(),
  getModel: vi.fn(),
  pilotStatistics: vi.fn(),
  modelStatistics: vi.fn(),
  listBatteries: vi.fn(),
  push: vi.fn(),
  replace: vi.fn(),
  airfieldConditions: vi.fn(),
  role: 'ADMIN',
  route: { meta: { resource: 'airfields' }, params: { id: '7' }, query: {} },
}))

vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-router')>()
  return { ...actual, useRoute: () => mocks.route, useRouter: () => ({ push: mocks.push, replace: mocks.replace }) }
})

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    airfields: {
      create: mocks.createAirfield,
      get: mocks.getAirfield,
      update: mocks.updateAirfield,
      list: mocks.listAirfields,
    },
    pilots: {
      list: mocks.listPilots, image: vi.fn(), get: mocks.getPilot, statistics: mocks.pilotStatistics,
    },
    models: { list: mocks.listModels, get: mocks.getModel, statistics: mocks.modelStatistics },
    batteries: { list: mocks.listBatteries },
    flights: { list: mocks.listFlights },
    comments: { list: mocks.listComments },
    audit: { list: mocks.listAudit },
    weather: { airfieldConditions: mocks.airfieldConditions },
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
import AirfieldMap from './AirfieldMap.vue'
import ResourceEditor from './ResourceEditor.vue'
import ResourceListView from './ResourceListView.vue'

const emptyConditions = {
  available: false, timezone: 'UTC', stationName: null, observedAt: null,
  temperatureCelsius: null, windSpeedKmh: null, windGustKmh: null, windDirectionDegrees: null,
  airPressureHpa: null, humidityPercent: null, sunDurationSeconds: null, weatherCategory: null,
  weatherCategoryStationName: null, weatherCategoryObservedAt: null, forecast: [],
}
const airfield = { id: 7, name: 'Ridge Field', latitude: 45.25, longitude: -122.6, flightCount: 0,
  lastFlightDate: null }
const emptyPage = { content: [], totalElements: 0, totalPages: 0, number: 0, size: 20, first: true,
  last: true, empty: true, numberOfElements: 0 }
const RouterLinkStub = { props: ['to'], template: '<a><slot /></a>' }

describe('airfield coordinates', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.route = reactive({ meta: { resource: 'airfields' }, params: { id: '7' }, query: {} })
    mocks.role = 'ADMIN'
    mocks.createAirfield.mockResolvedValue(airfield)
    mocks.getAirfield.mockResolvedValue(airfield)
    mocks.updateAirfield.mockResolvedValue(airfield)
    mocks.listAirfields.mockResolvedValue({ ...emptyPage, content: [airfield], totalElements: 1, totalPages: 1,
      empty: false, numberOfElements: 1 })
    mocks.listPilots.mockResolvedValue(emptyPage)
    mocks.listModels.mockResolvedValue(emptyPage)
    mocks.listFlights.mockResolvedValue(emptyPage)
    mocks.listComments.mockResolvedValue(emptyPage)
    mocks.listAudit.mockResolvedValue(emptyPage)
    mocks.listBatteries.mockResolvedValue(emptyPage)
    mocks.airfieldConditions.mockReset().mockResolvedValue(emptyConditions)
    mocks.getPilot.mockResolvedValue({ id: 9, name: 'Synthetic Pilot', description: null, registration: null,
      managerIds: [], imageUrl: '/api/pilots/9/image', flightCount: 0, totalDurationSeconds: 0,
      lastFlightDate: null })
    mocks.getModel.mockResolvedValue({ id: 11, pilots: [], name: 'Synthetic Model', buildDate: null,
      status: 'READY', type: 'PLANE', imageUrl: '/api/models/11/image', batteryCompatibility: null,
      wingspanMm: null, lengthMm: null, weightGrams: null, manufacturer: null, sourceUrl: null, notes: null,
      flightCount: 0, totalDurationSeconds: 0 })
    mocks.pilotStatistics.mockRejectedValue(new Error('statistics unavailable'))
    mocks.modelStatistics.mockRejectedValue(new Error('statistics unavailable'))
  })

  it('returns focus to header Add after saving from an empty register and refreshing', async () => {
    let resolveRefresh: ((value: Omit<typeof emptyPage, 'content'> & { content: typeof airfield[] }) => void) | undefined
    mocks.listAirfields.mockResolvedValueOnce(emptyPage).mockImplementationOnce(() =>
      new Promise((resolve) => { resolveRefresh = resolve }))
    const list = mount(ResourceListView, {
      attachTo: document.body, global: { stubs: { RouterLink: RouterLinkStub } },
    })
    try {
      await flushPromises()
      const addFirst = list.findAll('button').find((button) => button.text() === 'Add first airfield')
      expect(addFirst).toBeDefined()
      await addFirst!.trigger('click')
      await flushPromises()
      await list.get('#airfield-name').setValue(airfield.name)
      await list.get('#airfield-latitude').setValue(String(airfield.latitude))
      await list.get('#airfield-longitude').setValue(String(airfield.longitude))
      await list.get('.modal-body').trigger('submit')
      await flushPromises()
      expect(mocks.createAirfield).toHaveBeenCalledOnce()
      expect(mocks.createAirfield).toHaveBeenCalledWith(expect.objectContaining({
        name: airfield.name, latitude: airfield.latitude, longitude: airfield.longitude,
      }))
      expect(list.find('.modal-panel').exists()).toBe(false)
      const headerAdd = list.get('.page-heading button.button-primary').element
      expect(document.activeElement).toBe(headerAdd)
      expect(addFirst!.element.isConnected).toBe(false)
      expect(resolveRefresh).toBeDefined()
      resolveRefresh!({ ...emptyPage, content: [airfield], totalElements: 1, totalPages: 1,
        empty: false, numberOfElements: 1 })
      await flushPromises()
      expect(list.get('.data-table tbody').text()).toContain('Ridge Field')
      expect(list.get('.data-table tbody').text()).toContain('45.25')
      expect(document.activeElement).toBe(headerAdd)
    } finally {
      list.unmount()
    }
  })

  it('discards a draft opened from Add first without mutation and focuses header Add', async () => {
    mocks.listAirfields.mockResolvedValue(emptyPage)
    const list = mount(ResourceListView, {
      attachTo: document.body, global: { stubs: { RouterLink: RouterLinkStub } },
    })
    try {
      await flushPromises()
      const addFirst = list.findAll('button').find((button) => button.text() === 'Add first airfield')
      expect(addFirst).toBeDefined()
      await addFirst!.trigger('click')
      await flushPromises()
      await list.get('#airfield-name').setValue('Discarded field')
      await list.get('#airfield-latitude').setValue('89')
      await list.get('#airfield-longitude').setValue('12')
      expect(list.text()).toContain('outside Web Mercator imagery coverage')
      await list.get('.form-actions .button-secondary').trigger('click')
      await flushPromises()
      expect(list.find('.modal-panel').exists()).toBe(false)
      expect(mocks.createAirfield).not.toHaveBeenCalled()
      expect(mocks.updateAirfield).not.toHaveBeenCalled()
      expect(list.text()).toContain('No airfields yet')
      expect(document.activeElement).toBe(list.get('.page-heading button.button-primary').element)
      await list.findAll('button').find((button) => button.text() === 'Add first airfield')!.trigger('click')
      await flushPromises()
      expect((list.get('#airfield-name').element as HTMLInputElement).value).toBe('')
      expect((list.get('#airfield-latitude').element as HTMLInputElement).value).toBe('')
      expect(mocks.createAirfield).not.toHaveBeenCalled()
    } finally {
      list.unmount()
    }
  })

  it('creates airfields using required numeric coordinate inputs and JSON numbers', async () => {
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'airfields' } })
    await flushPromises()

    const latitude = wrapper.get('#airfield-latitude')
    const longitude = wrapper.get('#airfield-longitude')
    expect(latitude.attributes()).toMatchObject({ type: 'number', min: '-90', max: '90', required: '' })
    expect(longitude.attributes()).toMatchObject({ type: 'number', min: '-180', max: '180', required: '' })
    await wrapper.get('#airfield-name').setValue('Ridge Field')
    await latitude.setValue('45.25')
    await longitude.setValue('-122.6')
    await wrapper.get('#airfield-elevation').setValue('-7.5')
    await wrapper.get('input[type="checkbox"][value="CONVENTIONAL"]').setValue(true)
    await wrapper.get('input[type="checkbox"][value="WATER_FLYING"]').setValue(true)
    await wrapper.get('#airfield-website').setValue('https://fictional.example/field')
    await wrapper.get('#airfield-madb').setValue('AT4238')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(mocks.createAirfield).toHaveBeenCalledWith({ name: 'Ridge Field', latitude: 45.25, longitude: -122.6,
      elevationMeters: -7.5, types: ['CONVENTIONAL', 'WATER_FLYING'],
      websiteUrl: 'https://fictional.example/field', madbId: 'AT4238' })
    const payload = mocks.createAirfield.mock.calls[0][0]
    expect(typeof payload.latitude).toBe('number')
    expect(typeof payload.longitude).toBe('number')
  })

  it('loads every pilot page and creates a private airfield for a currently managed owner profile', async () => {
    mocks.role = 'PILOT'
    const managedLater = { id: 501, name: 'Later managed profile', managerIds: [20], imageUrl: '/api/pilots/501/image' }
    const unrelated = { id: 502, name: 'Other profile', managerIds: [31], imageUrl: '/api/pilots/502/image' }
    mocks.listPilots.mockImplementation(async (page = 0) => page === 0
      ? { ...emptyPage, content: [unrelated], totalElements: 2, totalPages: 2, empty: false }
      : { ...emptyPage, content: [managedLater], totalElements: 2, totalPages: 2, empty: false })
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'airfields' } })
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenCalledWith(0)
    expect(mocks.listPilots).toHaveBeenCalledWith(1)
    const owner = wrapper.get('#airfield-owner')
    expect(owner.text()).toContain('Later managed profile')
    expect(owner.text()).not.toContain('Other profile')
    expect(wrapper.get('#airfield-visibility').element).toHaveProperty('value', 'PRIVATE')
    await owner.setValue(501)
    await wrapper.get('#airfield-name').setValue('Private synthetic field')
    await wrapper.get('#airfield-latitude').setValue('12')
    await wrapper.get('#airfield-longitude').setValue('34')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.createAirfield).toHaveBeenCalledWith(expect.objectContaining({
      name: 'Private synthetic field', ownerPilotId: 501, visibility: 'PRIVATE',
    }))
    wrapper.unmount()
  })

  it('lets a PILOT create a public airfield and submits the selected privacy values', async () => {
    mocks.role = 'PILOT'
    mocks.listPilots.mockResolvedValue({
      ...emptyPage,
      content: [{ id: 501, name: 'Managed public profile', managerIds: [20], imageUrl: '/api/pilots/501/image' }],
      totalElements: 1,
      totalPages: 1,
      empty: false,
    })
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'airfields' } })
    await flushPromises()

    await wrapper.get('#airfield-owner').setValue(501)
    await wrapper.get('#airfield-visibility').setValue('PUBLIC')
    await wrapper.get('#airfield-name').setValue('Public synthetic field')
    await wrapper.get('#airfield-latitude').setValue('12')
    await wrapper.get('#airfield-longitude').setValue('34')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(mocks.createAirfield).toHaveBeenCalledWith({
      name: 'Public synthetic field', latitude: 12, longitude: 34,
      elevationMeters: null, types: [], websiteUrl: null, madbId: null,
      ownerPilotId: 501, visibility: 'PUBLIC',
    })
    wrapper.unmount()
  })

  it('requires a managed pilot selection instead of creating an ownerless PILOT airfield', async () => {
    mocks.role = 'PILOT'
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'airfields' } })
    await flushPromises()
    await wrapper.get('#airfield-name').setValue('No owner synthetic field')
    await wrapper.get('#airfield-latitude').setValue('12')
    await wrapper.get('#airfield-longitude').setValue('34')
    await wrapper.get('form').trigger('submit')
    expect(mocks.createAirfield).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('Select a pilot profile that you currently manage.')
    wrapper.unmount()
  })

  it('allows an owner manager to edit visibility without an owner reassignment control', async () => {
    mocks.role = 'PILOT'
    const privateField = { ...airfield, ownerPilotId: 501, visibility: 'PRIVATE', canEdit: true }
    mocks.getAirfield.mockResolvedValue(privateField)
    mocks.listPilots.mockResolvedValue({ ...emptyPage,
      content: [{ id: 501, name: 'Managed owner', managerIds: [20], imageUrl: '/api/pilots/501/image' }], totalElements: 1,
      totalPages: 1, empty: false })
    mocks.updateAirfield.mockResolvedValue({ ...privateField, visibility: 'PUBLIC' })
    const detail = mount(ResourceDetailView, { global: { stubs: { RouterLink: true } } })
    await flushPromises()
    await detail.get('button[aria-label="Edit details"]').trigger('click')
    expect(detail.find('#edit-airfield-owner').exists()).toBe(false)
    await detail.get('#edit-airfield-visibility').setValue('PUBLIC')
    await detail.get('.modal-panel form').trigger('submit')
    await flushPromises()
    expect(mocks.updateAirfield).toHaveBeenCalledWith(7, expect.objectContaining({ visibility: 'PUBLIC' }))
    expect(mocks.updateAirfield.mock.calls[0][1]).not.toHaveProperty('ownerPilotId')
    detail.unmount()
  })

  it('submits each supported MADB form on create and edit and renders canonical links', async () => {
    const madbForms = ['4238', 'AT4238', 'DE4238', 'https://ma-db.com/airfield/4238']
    for (const [index, madbId] of madbForms.entries()) {
      const saved = { ...airfield, name: `MADB Form ${index}`, madbId }
      mocks.createAirfield.mockResolvedValueOnce(saved)
      const create = mount(ResourceEditor, { props: { open: true, kind: 'airfields' } })
      await flushPromises()
      await create.get('#airfield-name').setValue(saved.name)
      await create.get('#airfield-latitude').setValue('45.25')
      await create.get('#airfield-longitude').setValue('-122.6')
      await create.get('input[type="checkbox"][value="CONVENTIONAL"]').setValue(true)
      await create.get('input[type="checkbox"][value="WATER_FLYING"]').setValue(true)
      await create.get('#airfield-madb').setValue(madbId)
      await create.get('form').trigger('submit')
      await flushPromises()
      expect(mocks.createAirfield).toHaveBeenLastCalledWith({
        name: saved.name, latitude: 45.25, longitude: -122.6, elevationMeters: null,
        types: ['CONVENTIONAL', 'WATER_FLYING'], websiteUrl: null, madbId,
      })
      expect(create.findAll('a[href^="https://ma-db.com/"]').length).toBe(0)
      create.unmount()

      mocks.listAirfields.mockResolvedValueOnce({ ...emptyPage, content: [saved], totalElements: 1,
        totalPages: 1, empty: false, numberOfElements: 1 })
      const list = mount(ResourceListView, { global: { stubs: { RouterLink: RouterLinkStub } } })
      await flushPromises()
      const listLink = list.get('a[href="https://ma-db.com/airfield/4238"]')
      expect(listLink.attributes()).toMatchObject({
        target: '_blank', rel: 'noopener noreferrer',
      })
      list.unmount()

      const beforeEdit = { ...saved, madbId: null }
      mocks.getAirfield.mockResolvedValueOnce(beforeEdit).mockResolvedValue(saved)
      mocks.updateAirfield.mockResolvedValueOnce(saved)
      const detail = mount(ResourceDetailView, {
        global: { stubs: { RouterLink: true } },
      })
      await flushPromises()
      expect(detail.findAll('a[href^="https://ma-db.com/"]').length).toBe(0)
      await detail.get('button[aria-label="Edit details"]').trigger('click')
      await detail.get('#edit-airfield-madb').setValue(madbId)
      await detail.get('.modal-panel form').trigger('submit')
      await flushPromises()
      expect(mocks.updateAirfield).toHaveBeenLastCalledWith(7, {
        name: saved.name, latitude: 45.25, longitude: -122.6, elevationMeters: null,
        types: [], websiteUrl: null, madbId,
      })
      const detailLink = detail.get('a[href="https://ma-db.com/airfield/4238"]')
      expect(detailLink.attributes()).toMatchObject({
        target: '_blank', rel: 'noopener noreferrer',
      })
      detail.unmount()
    }
  })

  it('retains invalid MADB drafts and renders no link for invalid saved values', async () => {
    for (const invalid of ['.', '..']) {
      mocks.createAirfield.mockRejectedValueOnce(
        new ApiError(400, 'Invalid MADB ID', { madbId: 'Enter a valid MA-DB reference.' }),
      )
      const create = mount(ResourceEditor, { props: { open: true, kind: 'airfields' } })
      await flushPromises()
      await create.get('#airfield-name').setValue('Invalid MADB Field')
      await create.get('#airfield-latitude').setValue('45.25')
      await create.get('#airfield-longitude').setValue('-122.6')
      await create.get('#airfield-madb').setValue(invalid)
      await create.get('form').trigger('submit')
      await flushPromises()
      expect(mocks.createAirfield).toHaveBeenLastCalledWith(expect.objectContaining({ madbId: invalid }))
      expect(create.get('#airfield-madb').element).toHaveProperty('value', invalid)
      expect(create.text()).toContain('Enter a valid MA-DB reference.')
      expect(create.findAll('a[href^="https://ma-db.com/"]').length).toBe(0)
      create.unmount()
    }

    mocks.listAirfields.mockResolvedValueOnce({ ...emptyPage, content: [{ ...airfield, madbId: '..' }],
      totalElements: 1, totalPages: 1, empty: false, numberOfElements: 1 })
    const list = mount(ResourceListView, { global: { stubs: { RouterLink: RouterLinkStub } } })
    await flushPromises()
    expect(list.findAll('a[href^="https://ma-db.com/"]').length).toBe(0)
    list.unmount()
  })

  it('uses the same Unicode whitespace semantics for MADB draft changes and submission', async () => {
    const saved = { ...airfield, madbId: 'AT4238', types: [], elevationMeters: null, websiteUrl: null }
    mocks.getAirfield.mockResolvedValue(saved)
    const detail = mount(ResourceDetailView, { global: { stubs: { RouterLink: true } } })
    await flushPromises()
    await detail.get('button[aria-label="Edit details"]').trigger('click')
    await flushPromises()
    const save = () => detail.findAll('button').find((button) => button.text().includes('Save changes'))
    await detail.get('#edit-airfield-madb').setValue('\u00a0AT4238\u00a0')
    expect(save()?.attributes('disabled')).toBeDefined()
    await detail.get('#edit-airfield-madb').setValue('\u00a0')
    expect(save()?.attributes('disabled')).toBeUndefined()
    await detail.get('.modal-panel form').trigger('submit')
    await flushPromises()
    expect(mocks.updateAirfield).toHaveBeenCalledWith(7, expect.objectContaining({ madbId: '\u00a0' }))
    detail.unmount()
  })

  it('shows coordinates in list and detail and edits them as numeric values', async () => {
    const list = mount(ResourceListView, { global: { stubs: { RouterLink: true } } })
    await flushPromises()
    expect(list.text()).toContain('45.25')
    expect(list.text()).toContain('-122.6')

    const updatedAirfield = { ...airfield, latitude: 47.5, longitude: -123.25 }
    mocks.getAirfield.mockResolvedValueOnce(airfield).mockResolvedValue(updatedAirfield)
    mocks.updateAirfield.mockResolvedValue(updatedAirfield)
    const detail = mount(ResourceDetailView, { global: { stubs: { RouterLink: true } } })
    await flushPromises()
    expect(detail.text()).toContain('45.25')
    expect(detail.text()).toContain('-122.6')
    const editButton = detail.get('.detail-heading button[aria-label="Edit details"]')
    await editButton.trigger('click')
    await detail.get('#edit-airfield-latitude').setValue('47.5')
    await detail.get('#edit-airfield-longitude').setValue('-123.25')
    await detail.get('.modal-panel form').trigger('submit')
    await flushPromises()

    expect(mocks.updateAirfield).toHaveBeenCalledWith(7, { name: 'Ridge Field', latitude: 47.5, longitude: -123.25,
      elevationMeters: null, types: [], websiteUrl: null, madbId: null })
    const payload = mocks.updateAirfield.mock.calls[0][1]
    expect(typeof payload.latitude).toBe('number')
    expect(typeof payload.longitude).toBe('number')
    expect(detail.find('.map-marker-static').attributes('aria-label')).toContain('47.5, -123.25')
    list.unmount()
    detail.unmount()
  })

  it('displays safe links and metadata, discards cancelled drafts, refreshes after save, and restores focus', async () => {
    const enriched = { ...airfield, name: 'Metadata Ridge', elevationMeters: -25.5,
      types: ['CONVENTIONAL', 'SLOPE_SOARING'], websiteUrl: 'https://fictional.example/club',
      madbId: 'AT4238' }
    const updated = { ...enriched, elevationMeters: 12, types: ['INDOOR'],
      websiteUrl: 'https://fictional.example/updated', madbId: '4238' }
    mocks.listAirfields.mockResolvedValue({ ...emptyPage, content: [enriched], totalElements: 1,
      totalPages: 1, empty: false, numberOfElements: 1 })
    mocks.getAirfield.mockResolvedValueOnce(enriched).mockResolvedValue(updated)
    mocks.updateAirfield.mockResolvedValue(updated)

    const list = mount(ResourceListView, { global: { stubs: { RouterLink: RouterLinkStub } } })
    await flushPromises()
    expect(list.text()).toContain('-25.5 m')
    expect(list.text()).toContain('Conventional, Slope Soaring')
    expect(list.find('a[aria-label="Open airfield"]').exists()).toBe(true)
    expect(list.get('a[href="https://fictional.example/club"]').attributes('rel')).toBe('noopener noreferrer')
    expect(list.get('a[href="https://ma-db.com/airfield/4238"]').text()).toContain('Open MADB')
    expect(list.get('a[href="https://ma-db.com/airfield/4238"]').attributes()).toMatchObject({
      target: '_blank', rel: 'noopener noreferrer',
    })
    list.unmount()

    const detail = mount(ResourceDetailView, {
      attachTo: document.body,
      global: { stubs: { RouterLink: true } },
    })
    await flushPromises()
    expect(detail.text()).toContain('-25.5 m above sea level')
    expect(detail.get('a[href="https://fictional.example/club"]').attributes('rel')).toBe('noopener noreferrer')
    expect(detail.get('a[href="https://ma-db.com/airfield/4238"]').attributes('href'))
      .toBe('https://ma-db.com/airfield/4238')
    expect(detail.get('a[href="https://ma-db.com/airfield/4238"]').attributes()).toMatchObject({
      target: '_blank', rel: 'noopener noreferrer',
    })

    const edit = () => detail.find('button[aria-label="Edit details"]')
    await edit()?.trigger('click')
    await detail.get('#edit-airfield-elevation').setValue('999')
    await detail.get('input[type="checkbox"][value="INDOOR"]').setValue(true)
    await detail.get('#edit-airfield-website').setValue('javascript:alert(1)')
    const cancel = detail.findAll('button').find((button) => button.text() === 'Cancel')
    await cancel?.trigger('click')
    await flushPromises()
    expect(mocks.updateAirfield).not.toHaveBeenCalled()
    expect(document.activeElement).toBe(edit()?.element)
    expect(detail.get('h1').text()).toBe('Metadata Ridge')

    await edit()?.trigger('click')
    await flushPromises()
    const saveButton = () => detail.findAll('button').find((button) => button.text().includes('Save changes'))
    expect(saveButton()?.attributes('disabled')).toBeDefined()
    await detail.get('#edit-airfield-elevation').setValue('12')
    await flushPromises()
    expect(saveButton()?.attributes('disabled')).toBeUndefined()
    await detail.get('input[type="checkbox"][value="CONVENTIONAL"]').setValue(false)
    await detail.get('input[type="checkbox"][value="SLOPE_SOARING"]').setValue(false)
    await detail.get('input[type="checkbox"][value="INDOOR"]').setValue(true)
    await detail.get('#edit-airfield-website').setValue(updated.websiteUrl)
    await detail.get('#edit-airfield-madb').setValue(updated.madbId)
    await detail.get('.modal-panel form').trigger('submit')
    await flushPromises()
    expect(mocks.updateAirfield).toHaveBeenCalledWith(7, {
      name: 'Metadata Ridge', latitude: 45.25, longitude: -122.6, elevationMeters: 12,
      types: ['INDOOR'], websiteUrl: 'https://fictional.example/updated', madbId: '4238',
    })
    expect(detail.text()).toContain('12 m above sea level')
    expect(detail.get('a[href="https://ma-db.com/airfield/4238"]').attributes('href'))
      .toBe('https://ma-db.com/airfield/4238')
    expect(document.activeElement).toBe(edit()?.element)
    expect(mocks.createAirfield).not.toHaveBeenCalled()
    detail.unmount()
  })

  it('ignores a stale airfield detail response after selecting another record', async () => {
    let resolveOriginal: ((value: typeof airfield) => void) | undefined
    mocks.getAirfield.mockImplementation((id: number) => id === 7
      ? new Promise((resolve) => { resolveOriginal = resolve })
      : Promise.resolve({ ...airfield, id: 8, name: 'Current Field', latitude: 12, longitude: 34 }))
    const wrapper = mount(ResourceDetailView, { global: { stubs: { RouterLink: true } } })
    await flushPromises()

    mocks.route.params.id = '8'
    await flushPromises()
    expect(wrapper.get('h1').text()).toContain('Current Field')
    expect(wrapper.get('.map-marker-static').attributes('aria-label')).toContain('12, 34')

    resolveOriginal?.(airfield)
    await flushPromises()
    expect(wrapper.get('h1').text()).toContain('Current Field')
    expect(wrapper.get('.map-marker-static').attributes('aria-label')).toContain('12, 34')
    wrapper.unmount()
  })

  it('ignores a stale airfield edit response after navigating to another record', async () => {
    let resolveEdit: ((value: typeof airfield) => void) | undefined
    mocks.getAirfield.mockImplementation(async (id: number) => id === 7
      ? airfield
      : { ...airfield, id: 8, name: 'Current Field', latitude: 12, longitude: 34 })
    mocks.updateAirfield.mockImplementationOnce(() =>
      new Promise((resolve) => { resolveEdit = resolve }))
    const wrapper = mount(ResourceDetailView, { global: { stubs: { RouterLink: true } } })
    await flushPromises()
    await wrapper.get('button[aria-label="Edit details"]').trigger('click')
    await wrapper.get('#edit-airfield-latitude').setValue('80')
    await wrapper.get('#edit-airfield-longitude').setValue('140')
    await wrapper.get('.modal-panel form').trigger('submit')

    mocks.route.params.id = '8'
    await flushPromises()
    expect(wrapper.get('h1').text()).toContain('Current Field')
    resolveEdit?.({ ...airfield, latitude: 80, longitude: 140 })
    await flushPromises()
    expect(wrapper.get('h1').text()).toContain('Current Field')
    expect(wrapper.get('.map-marker-static').attributes('aria-label')).toContain('12, 34')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    wrapper.unmount()
  })

  it('loads every airfield page before mapping and keeps duplicate locations independently addressable', async () => {
    const fields = Array.from({ length: 22 }, (_, index) => ({
      id: index + 100,
      name: index === 21 ? 'Polar field' : index === 20 ? 'Airfield 100' : `Airfield ${index + 100}`,
      latitude: index === 21 ? 90 : index === 20 ? 0 : index / 10,
      longitude: index === 21 ? 180 : index === 20 ? 0 : -index,
    }))
    const page = (number: number) => ({
      ...emptyPage,
      content: number === 0 ? fields.slice(0, 20) : fields.slice(20),
      totalElements: fields.length,
      totalPages: 2,
      number,
      empty: false,
      numberOfElements: number === 0 ? 20 : fields.length - 20,
    })
    mocks.listAirfields.mockImplementation(async (number = 0) => page(number))

    const wrapper = mount(ResourceListView, { global: { stubs: { RouterLink: RouterLinkStub } } })
    await flushPromises()
    expect(wrapper.findAll('.data-table tbody tr')).toHaveLength(20)
    await wrapper.get('button[aria-pressed="false"]').trigger('click')
    await flushPromises()

    const markers = wrapper.findAll('.map-marker')
    expect(markers).toHaveLength(21)
    expect(markers.map((marker) => marker.attributes('aria-label'))).toEqual(fields.slice(0, 21)
      .map((field) => `Airfield ${field.name}, ${field.latitude}, ${field.longitude}, record ${field.id}`))
    const links = wrapper.findAllComponents(RouterLinkStub).filter((link) =>
      link.element.closest('.airfield-map-locations'))
    expect(links.map((link) => link.text())).toEqual(fields
      .map((field) => `${field.name} · ${field.latitude}, ${field.longitude} · record ${field.id}`))
    expect(links.map((link) => (link.props('to') as { params: { id: string } }).params.id))
      .toEqual(fields.map((field) => String(field.id)))
    expect(wrapper.findAll('.airfield-map-fallback li').map((item) => item.text()))
      .toEqual(['Polar field · 90, 180 · record 121'])
    await markers[0].trigger('click')
    await markers[20].trigger('click')
    expect(mocks.push.mock.calls.map(([target]) => target.params.id)).toEqual(['100', '120'])
    expect(wrapper.findAll('.data-table tbody tr')).toHaveLength(20)
    wrapper.unmount()
  })

  it('navigates both coincident chooser links to their own record IDs', async () => {
    const fields = Array.from({ length: 21 }, (_, index) => ({
      id: index + 100, name: index === 20 ? 'Same name' : index === 0 ? 'Same name' : `Other ${index}`,
      latitude: index === 20 ? 0 : index, longitude: index === 20 ? 0 : -index,
    }))
    mocks.listAirfields.mockImplementation(async (number = 0) => ({
      ...emptyPage, content: fields.slice(number * 20, (number + 1) * 20),
      totalElements: 21, totalPages: 2, number, empty: false,
      numberOfElements: number ? 1 : 20,
    }))
    const router = createRouter({ history: createMemoryHistory(), routes: [
      { path: '/airfields', name: 'airfields', component: { template: '<div />' } },
      { path: '/airfields/:id', name: 'airfield-detail', component: { template: '<div />' } },
    ] })
    await router.push('/airfields')
    await router.isReady()
    const wrapper = mount(ResourceListView, { global: { plugins: [router] } })
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === 'Map')!.trigger('click')
    await flushPromises()
    for (const id of [100, 120]) {
      const link = wrapper.findAll('.airfield-map-locations a').find((element) => element.text().includes(`record ${id}`))
      expect(link?.text()).toContain('Same name · 0, 0')
      await link!.trigger('click')
      await flushPromises()
      expect(router.currentRoute.value.path).toBe(`/airfields/${id}`)
      await router.push('/airfields')
    }
    wrapper.unmount()
  })

  it('does not present a partial map after later-page failure and retries the complete collection', async () => {
    const fields = Array.from({ length: 21 }, (_, index) => ({
      id: index + 1, name: `Synthetic ${index + 1}`, latitude: index, longitude: index,
    }))
    const first = { ...emptyPage, content: fields.slice(0, 20), totalElements: 21, totalPages: 2,
      empty: false, numberOfElements: 20 }
    const last = { ...emptyPage, content: fields.slice(20), totalElements: 21, totalPages: 2,
      number: 1, empty: false, numberOfElements: 1 }
    let failed = false
    mocks.listAirfields.mockImplementation(async (number = 0) => {
      if (number === 1 && !failed) {
        failed = true
        throw new Error('synthetic later-page failure')
      }
      return number === 0 ? first : last
    })
    const wrapper = mount(ResourceListView, { global: { stubs: { RouterLink: true } } })
    await flushPromises()
    await wrapper.get('button[aria-pressed="false"]').trigger('click')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('No partial collection is shown')
    expect(wrapper.findAll('.map-marker')).toHaveLength(0)
    expect(wrapper.findAll('.data-table tbody tr')).toHaveLength(20)
    const retry = wrapper.findAll('button').find((button) => button.text().includes('Retry complete map'))
    await retry?.trigger('click')
    await flushPromises()
    expect(wrapper.findAll('.map-marker')).toHaveLength(21)
    wrapper.unmount()
  })

  it('retains a nonzero register page through map, detail and creation refresh', async () => {
      const fields = Array.from({ length: 22 }, (_, index) => ({
        id: index + 1, name: `Page field ${index + 1}`, latitude: index, longitude: -index,
      }))
      mocks.listAirfields.mockImplementation(async (number = 0) => ({
        ...emptyPage, content: fields.slice(number * 20, (number + 1) * 20),
        totalElements: fields.length, totalPages: 2, number, empty: false,
        numberOfElements: fields.slice(number * 20, (number + 1) * 20).length,
      }))
      let wrapper = mount(ResourceListView, { global: { stubs: { RouterLink: RouterLinkStub, Teleport: true } } })
      await flushPromises()
      await wrapper.get('button[aria-label="Next page"]').trigger('click')
      await flushPromises()
      expect(wrapper.get('.pager').text()).toContain('PAGE 2 OF 2')
      expect(wrapper.get('.data-table').text()).toContain('Page field 21')
      Object.assign(mocks.route.query, { page: 1 })
      await wrapper.findAll('button').find((button) => button.text() === 'Map')!.trigger('click')
      Object.assign(mocks.route.query, { view: 'map' })
      await flushPromises()
      await wrapper.findAll('.map-marker')[20].trigger('click')
      const target = mocks.push.mock.lastCall![0]
      expect(target.params.id).toBe('21')
      expect(target.query).toEqual({ page: 1, view: 'map' })
      wrapper.unmount()
      mocks.route.params.id = '21'
      mocks.getAirfield.mockResolvedValue(fields[20])
      const detail = mount(ResourceDetailView, { global: { stubs: { RouterLink: RouterLinkStub } } })
      await flushPromises()
      expect(detail.get('h1').text()).toContain('Page field 21')
      await detail.findAll('button').find((button) => button.text().includes('Back to airfields'))!.trigger('click')
      expect(mocks.push.mock.lastCall![0]).toMatchObject({ query: { page: 1, view: 'map' } })
      detail.unmount()
      wrapper = mount(ResourceListView, { global: { stubs: { RouterLink: RouterLinkStub, Teleport: true } } })
      await flushPromises()
      expect(wrapper.get('.pager').text()).toContain('PAGE 2 OF 2')
      expect(wrapper.find('.airfield-overview').exists()).toBe(true)
      await wrapper.get('.page-heading button.button-primary').trigger('click')
      await wrapper.get('#airfield-name').setValue('Created on page two')
      await wrapper.get('#airfield-latitude').setValue('10')
      await wrapper.get('#airfield-longitude').setValue('11')
      fields.push({ id: 23, name: 'Created on page two', latitude: 10, longitude: 11 })
      await wrapper.get('form.modal-body').trigger('submit')
      await flushPromises()
      expect(wrapper.get('.pager').text()).toContain('PAGE 2 OF 2')
      expect(wrapper.get('.data-table').text()).toContain('Created on page two')
      expect(wrapper.get('.airfield-map-locations').text()).toContain('Created on page two · 10, 11 · record 23')
      expect(wrapper.find('.airfield-overview').exists()).toBe(true)
      wrapper.unmount()
  })

  it('ignores a complete-overview response after returning to the list', async () => {
    const first = { ...emptyPage, content: [airfield], totalElements: 2, totalPages: 2,
      empty: false, numberOfElements: 1 }
    const last = { ...emptyPage, content: [], totalElements: 2, totalPages: 2,
      number: 1, empty: true, numberOfElements: 0 }
    let resolveOverview: ((value: typeof last) => void) | undefined
    mocks.listAirfields.mockImplementation(async (number = 0) => {
      if (number === 1) return new Promise((resolve) => { resolveOverview = resolve })
      return first
    })
    const wrapper = mount(ResourceListView, { global: { stubs: { RouterLink: true } } })
    await flushPromises()
    await wrapper.get('button[aria-pressed="false"]').trigger('click')
    expect(wrapper.text()).toContain('Loading every airfield page')
    await wrapper.findAll('button').find((button) => button.text() === 'List')?.trigger('click')
    resolveOverview?.(last)
    await flushPromises()
    expect(wrapper.find('.airfield-overview').exists()).toBe(false)
    expect(wrapper.find('.data-table').exists()).toBe(true)
    wrapper.unmount()
  })

  it('shows a completed empty-map state separately from a page loading failure', async () => {
    mocks.listAirfields.mockResolvedValue(emptyPage)
    const wrapper = mount(ResourceListView, { global: { stubs: { RouterLink: RouterLinkStub } } })
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === 'Map')?.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('No airfields are available to map.')
    expect(wrapper.find('.airfield-map').exists()).toBe(false)
    expect(wrapper.find('.table-shell').exists()).toBe(true)
    wrapper.unmount()
  })

  it('applies a deliberate picker point as numeric fields without submitting the form', async () => {
    const wrapper = mount(ResourceEditor, {
      props: { open: true, kind: 'airfields' },
      global: { stubs: { Teleport: true } },
      attachTo: document.body,
    })
    await flushPromises()
    await wrapper.get('#airfield-name').setValue('Draft name')
    await wrapper.get('#airfield-latitude').setValue('0')
    await wrapper.get('#airfield-longitude').setValue('-0.0000001')
    const invoker = wrapper.findAll('button').find((button) => button.text().includes('Choose coordinates on map'))
    await invoker?.trigger('click')
    await flushPromises()
    const map = wrapper.findComponent(AirfieldMap)
    map.vm.$emit('select-point', { latitude: -37.25, longitude: 144.5 })
    await flushPromises()
    expect(wrapper.text()).toContain('Candidate: -37.25, 144.5')
    expect(mocks.createAirfield).not.toHaveBeenCalled()
    expect(mocks.updateAirfield).not.toHaveBeenCalled()

    const apply = wrapper.findAll('button.button-primary')
      .find((button) => button.text().includes('Use these coordinates'))
    await apply?.trigger('click')
    await flushPromises()
    expect((wrapper.get('#airfield-name').element as HTMLInputElement).value).toBe('Draft name')
    expect((wrapper.get('#airfield-latitude').element as HTMLInputElement).value).toBe('-37.25')
    expect((wrapper.get('#airfield-longitude').element as HTMLInputElement).value).toBe('144.5')
    expect(document.activeElement?.textContent).toContain('Choose coordinates on map')
    expect(mocks.createAirfield).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('cancels the nested picker with Escape without changing the exact parent draft or focus', async () => {
    const wrapper = mount(ResourceEditor, {
      props: { open: true, kind: 'airfields' },
      global: { stubs: { Teleport: true } },
      attachTo: document.body,
    })
    await flushPromises()
    await wrapper.get('#airfield-name').setValue('Keep this name')
    await wrapper.get('#airfield-latitude').setValue('0.0000000000003')
    await wrapper.get('#airfield-longitude').setValue('-122.6000000000001')
    const invoker = wrapper.findAll('button').find((button) => button.text().includes('Choose coordinates on map'))
    await invoker?.trigger('click')
    await flushPromises()
    wrapper.findComponent(AirfieldMap).vm.$emit('select-point', { latitude: 12, longitude: 13 })
    await flushPromises()
    await wrapper.get('[aria-labelledby="airfield-map-picker-title"]').trigger('keydown', { key: 'Escape' })
    await flushPromises()

    expect(wrapper.find('[aria-labelledby="airfield-map-picker-title"]').exists()).toBe(false)
    expect(wrapper.find('[aria-labelledby^="editor-title-"]').exists()).toBe(true)
    expect((wrapper.get('#airfield-name').element as HTMLInputElement).value).toBe('Keep this name')
    expect(Number((wrapper.get('#airfield-latitude').element as HTMLInputElement).value)).toBe(3e-13)
    expect((wrapper.get('#airfield-longitude').element as HTMLInputElement).value).toBe('-122.6000000000001')
    expect(document.activeElement?.textContent).toContain('Choose coordinates on map')
    expect(mocks.createAirfield).not.toHaveBeenCalled()
    expect(mocks.updateAirfield).not.toHaveBeenCalled()
    await wrapper.findAll('button').find((button) => button.text() === 'Cancel')?.trigger('click')
    expect(wrapper.emitted('close')).toBeDefined()
    expect(mocks.createAirfield).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('preserves manual polar coordinates and rejects blanks or values outside the inclusive API range', async () => {
    const wrapper = mount(ResourceEditor, {
      props: { open: true, kind: 'airfields' },
      global: { stubs: { Teleport: true } },
    })
    await flushPromises()
    await wrapper.get('#airfield-name').setValue('Polar field')
    await wrapper.get('#airfield-latitude').setValue('')
    await wrapper.get('#airfield-longitude').setValue('180')
    await wrapper.get('form').trigger('submit')
    expect(wrapper.text()).toContain('Enter a latitude from -90 to 90.')
    expect(mocks.createAirfield).not.toHaveBeenCalled()

    await wrapper.get('#airfield-latitude').setValue('90')
    await wrapper.get('#airfield-longitude').setValue('-180')
    await flushPromises()
    expect(wrapper.get('.map-coverage-message').text()).toContain('outside Web Mercator imagery coverage')
    expect(wrapper.get('.map-coverage-message').text()).toContain('can be saved')
    const invoker = wrapper.findAll('button').find((button) => button.text().includes('Choose coordinates on map'))
    await invoker?.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('No location selected')
    expect(wrapper.get('.map-picker-actions button.button-primary').attributes('disabled')).toBeDefined()
    await wrapper.get('button[aria-label="Close map picker"]').trigger('click')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.createAirfield).toHaveBeenCalledWith({
      name: 'Polar field', latitude: 90, longitude: -180,
      elevationMeters: null, types: [], websiteUrl: null, madbId: null,
    })
    wrapper.unmount()
  })

  it('retains the numeric draft and server error when an airfield save fails', async () => {
    mocks.createAirfield.mockRejectedValueOnce(new ApiError(400, 'Synthetic server validation error'))
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'airfields' } })
    await flushPromises()
    await wrapper.get('#airfield-name').setValue('Keep after failure')
    await wrapper.get('#airfield-latitude').setValue('-45.125')
    await wrapper.get('#airfield-longitude').setValue('0')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toContain('Synthetic server validation error')
    expect((wrapper.get('#airfield-name').element as HTMLInputElement).value).toBe('Keep after failure')
    expect((wrapper.get('#airfield-latitude').element as HTMLInputElement).value).toBe('-45.125')
    expect((wrapper.get('#airfield-longitude').element as HTMLInputElement).value).toBe('0')
    expect(wrapper.emitted('close')).toBeUndefined()
    wrapper.unmount()
  })

  it('ignores a pending airfield creation completion after editor disposal', async () => {
    let resolveCreate: ((value: typeof airfield) => void) | undefined
    mocks.createAirfield.mockImplementationOnce(() =>
      new Promise((resolve) => { resolveCreate = resolve }))
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'airfields' } })
    await flushPromises()
    await wrapper.get('#airfield-name').setValue('Pending field')
    await wrapper.get('#airfield-latitude').setValue('1')
    await wrapper.get('#airfield-longitude').setValue('2')
    await wrapper.get('form').trigger('submit')
    expect(mocks.createAirfield).toHaveBeenCalledWith({
      name: 'Pending field', latitude: 1, longitude: 2,
      elevationMeters: null, types: [], websiteUrl: null, madbId: null,
    })

    wrapper.unmount()
    resolveCreate?.(airfield)
    await flushPromises()
    expect(wrapper.emitted('saved')).toBeUndefined()
    expect(wrapper.emitted('close')).toBeUndefined()
  })

  it.each(['success', 'failure'])('isolates a reopened parent editor from an older %s save', async (outcome) => {
    let resolveCreate!: (value: typeof airfield) => void
    let rejectCreate!: (reason: Error) => void
    const oldPayload = {
      name: 'Old draft', latitude: 1, longitude: 2,
      elevationMeters: null, types: [], websiteUrl: null, madbId: null,
    }
    const createdRecord = { id: 8, ...oldPayload, flightCount: 0, lastFlightDate: null }
    mocks.createAirfield.mockImplementationOnce(() => new Promise((resolve, reject) => {
      resolveCreate = resolve
      rejectCreate = reject
    }))
    const wrapper = mount(ResourceListView, { global: { stubs: { RouterLink: RouterLinkStub, Teleport: true } } })
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === 'Map')!.trigger('click')
    await flushPromises()
    await wrapper.get('.page-heading button.button-primary').trigger('click')
    await wrapper.get('#airfield-name').setValue(oldPayload.name)
    await wrapper.get('#airfield-latitude').setValue(String(oldPayload.latitude))
    await wrapper.get('#airfield-longitude').setValue(String(oldPayload.longitude))
    await wrapper.get('form.modal-body').trigger('submit')
    expect(mocks.createAirfield).toHaveBeenCalledWith(oldPayload)
    expect(wrapper.get('form.modal-body button[type="submit"]').attributes('disabled')).toBeDefined()
    await wrapper.get('button[aria-label="Close form"]').trigger('click')
    await wrapper.get('.page-heading button.button-primary').trigger('click')
    await wrapper.get('#airfield-name').setValue('New draft')
    await wrapper.get('#airfield-latitude').setValue('-30')
    await wrapper.get('#airfield-longitude').setValue('40')
    expect(wrapper.get('form.modal-body button[type="submit"]').attributes('disabled')).toBeUndefined()
    const callsBefore = mocks.listAirfields.mock.calls.length
    if (outcome === 'success') {
      mocks.listAirfields.mockResolvedValue({ ...emptyPage, content: [airfield, createdRecord],
        totalElements: 2, totalPages: 1, empty: false, numberOfElements: 2 })
      resolveCreate(createdRecord)
    } else rejectCreate(new ApiError(400, 'Old error'))
    await flushPromises()
    expect(wrapper.get('#airfield-name').element).toHaveProperty('value', 'New draft')
    expect(wrapper.get('#airfield-latitude').element).toHaveProperty('value', '-30')
    expect(wrapper.get('#airfield-longitude').element).toHaveProperty('value', '40')
    expect(wrapper.get('form.modal-body button[type="submit"]').attributes('disabled')).toBeUndefined()
    expect(wrapper.text()).not.toContain('Old error')
    if (outcome === 'success') {
      expect(mocks.listAirfields.mock.calls.length).toBeGreaterThan(callsBefore)
      expect(wrapper.get('.airfield-map-locations').text()).toContain(
        `${createdRecord.name} · ${createdRecord.latitude}, ${createdRecord.longitude} · record ${createdRecord.id}`,
      )
      expect(wrapper.get('.data-table').text()).toContain(createdRecord.name)
      expect(wrapper.find(`button.map-marker[aria-label*="record ${createdRecord.id}"]`).exists()).toBe(true)
    } else expect(mocks.listAirfields.mock.calls.length).toBe(callsBefore)
    wrapper.unmount()
  })

  it('does not clear a newer pending save when an earlier closed draft succeeds', async () => {
    let resolveOld!: (value: typeof airfield) => void
    let resolveNew!: (value: typeof airfield) => void
    mocks.createAirfield.mockImplementationOnce(() => new Promise((resolve) => { resolveOld = resolve }))
      .mockImplementationOnce(() => new Promise((resolve) => { resolveNew = resolve }))
    const wrapper = mount(ResourceListView, { global: { stubs: { RouterLink: RouterLinkStub } } })
    await flushPromises()
    await wrapper.get('.page-heading button.button-primary').trigger('click')
    await wrapper.get('#airfield-name').setValue('Old')
    await wrapper.get('#airfield-latitude').setValue('1')
    await wrapper.get('#airfield-longitude').setValue('2')
    await wrapper.get('form.modal-body').trigger('submit')
    await wrapper.get('button[aria-label="Close form"]').trigger('click')
    await wrapper.get('.page-heading button.button-primary').trigger('click')
    await wrapper.get('#airfield-name').setValue('New')
    await wrapper.get('#airfield-latitude').setValue('3')
    await wrapper.get('#airfield-longitude').setValue('4')
    await wrapper.get('form.modal-body').trigger('submit')
    resolveOld(airfield)
    await flushPromises()
    expect(wrapper.get('form.modal-body button[type="submit"]').attributes('disabled')).toBeDefined()
    expect(wrapper.get('#airfield-name').element).toHaveProperty('value', 'New')
    expect(wrapper.text()).toContain('Saving…')
    resolveNew(airfield)
    await flushPromises()
    expect(wrapper.find('#airfield-name').exists()).toBe(false)
    wrapper.unmount()
  })

  it.each([
    [-90, 180, true], [90, -180, true], [85.05112877, 12, false],
    [85.05112879, -12, true], [-85.05112877, -12, false], [-85.05112879, 12, true],
  ])('submits manual latitude %s longitude %s unchanged', async (latitude, longitude, outside) => {
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'airfields' } })
    await wrapper.get('#airfield-name').setValue('Boundary')
    await wrapper.get('#airfield-latitude').setValue(String(latitude))
    await wrapper.get('#airfield-longitude').setValue(String(longitude))
    expect(wrapper.find('.map-coverage-message').exists()).toBe(outside)
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.createAirfield).toHaveBeenCalledWith({
      name: 'Boundary', latitude, longitude,
      elevationMeters: null, types: [], websiteUrl: null, madbId: null,
    })
    wrapper.unmount()
  })

  it.each(['', '-', '1e', '1e309', 'Infinity', 'NaN'])('rejects incomplete or nonfinite numeric input %s', async (value) => {
    const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'airfields' } })
    await wrapper.get('#airfield-name').setValue('Invalid')
    await wrapper.get('#airfield-latitude').setValue(value)
    await wrapper.get('#airfield-longitude').setValue('0')
    await wrapper.get('form').trigger('submit')
    expect(wrapper.text()).toContain('Enter a latitude from -90 to 90.')
    expect(mocks.createAirfield).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it.each([[90.000001, 0], [-90.000001, 0], [0, 180.000001], [0, -180.000001]])(
    'rejects out-of-range manual coordinates %s, %s', async (latitude, longitude) => {
      const wrapper = mount(ResourceEditor, { props: { open: true, kind: 'airfields' } })
      await wrapper.get('#airfield-latitude').setValue(String(latitude))
      await wrapper.get('#airfield-longitude').setValue(String(longitude))
      await wrapper.get('form').trigger('submit')
      expect(wrapper.text()).toContain(latitude < -90 || latitude > 90
        ? 'Enter a latitude from -90 to 90.' : 'Enter a longitude from -180 to 180.')
      expect(mocks.createAirfield).not.toHaveBeenCalled()
      wrapper.unmount()
    },
  )

  it('shows compact header badges and one exact coordinates cell', async () => {
    const field = {
      ...airfield, ownerPilotId: 501, visibility: 'PRIVATE', elevationMeters: 320.5,
      types: ['CONVENTIONAL', 'WATER_FLYING'], canEdit: false,
    }
    mocks.getAirfield.mockResolvedValue(field)
    mocks.listPilots.mockResolvedValue({
      ...emptyPage, content: [{ id: 501, name: 'Owner Pilot' }], totalElements: 1, totalPages: 1, empty: false,
    })
    const detail = mount(ResourceDetailView, { global: { stubs: { RouterLink: true } } })
    await flushPromises()
    const header = detail.get('.detail-heading')
    expect(header.get('[aria-label="Owner profile: Owner Pilot"]').text()).toBe('Owner Pilot')
    expect(header.get('[aria-label="Visibility: Private"]').text()).toBe('Private')
    expect(header.get('[aria-label="Airfield ID: 7"]').text()).toBe('7')
    const cells = detail.get('.detail-heading + .detail-grid').findAll('.detail-cell').map((cell) => ({
      label: cell.get('span').text().trim(), value: cell.get('strong').text().trim(),
    }))
    expect(cells.map((cell) => cell.label).sort()).toEqual([
      'Coordinates', 'Elevation', 'Flying types', 'Last flight', 'Recorded flights',
    ])
    expect(cells.map((cell) => cell.label)).toEqual([
      'Coordinates', 'Elevation', 'Flying types', 'Recorded flights', 'Last flight',
    ])
    expect(cells.find((cell) => cell.label === 'Recorded flights')?.value).toBe('0')
    expect(cells.find((cell) => cell.label === 'Last flight')?.value).toBe('—')
    expect(cells.filter((cell) => cell.label === 'Coordinates')).toEqual([
      { label: 'Coordinates', value: '45.25, -122.6' },
    ])
    expect(cells.find((cell) => cell.label === 'Elevation')?.value).toContain('320.5')
    expect(cells.find((cell) => cell.label === 'Flying types')?.value).toContain('Conventional')
    expect(cells.find((cell) => cell.label === 'Flying types')?.value).toContain('Water Flying')
    expect(detail.text()).not.toContain('Manage this airfield')
    expect(detail.findAll('button').some((button) => button.text().includes('Edit details'))).toBe(false)
    detail.unmount()
  })

  it('airfield-flight-summary-detail-component: reads usage cells from the airfield record without extra flight requests', async () => {
    const cases = [
      { flightCount: 0, lastFlightDate: null, count: '0', date: '—' },
      { flightCount: 1, lastFlightDate: '2026-02-03', count: '1', date: '2026-02-03' },
      { flightCount: 23, lastFlightDate: '2026-04-05', count: '23', date: '2026-04-05' },
    ]
    for (const item of cases) {
      mocks.getAirfield.mockReset().mockResolvedValue({ ...airfield, canEdit: false,
        flightCount: item.flightCount, lastFlightDate: item.lastFlightDate })
      mocks.listFlights.mockReset().mockResolvedValue({ ...emptyPage, totalElements: 99, totalPages: 5 })
      const detail = mount(ResourceDetailView, { global: { stubs: { RouterLink: true } } })
      await flushPromises()
      const cells = detail.findAll('.detail-grid .detail-cell').map((cell) => ({
        label: cell.get('span').text().trim(), value: cell.get('strong').text().trim(),
      }))
      expect(cells.map((cell) => cell.label)).toEqual([
        'Coordinates', 'Elevation', 'Flying types', 'Recorded flights', 'Last flight',
      ])
      expect(cells.find((cell) => cell.label === 'Recorded flights')?.value).toBe(item.count)
      expect(cells.find((cell) => cell.label === 'Last flight')?.value).toBe(item.date)
      expect(mocks.getAirfield).toHaveBeenCalledTimes(1)
      expect(mocks.listFlights).toHaveBeenCalledTimes(1)
      expect(mocks.listFlights).toHaveBeenCalledWith({ airfieldId: 7, page: 0 })
      expect(detail.find('.detail-statistics').exists()).toBe(false)
      expect(detail.find('.detail-statistics-loading').exists()).toBe(false)
      detail.unmount()
    }

    mocks.role = 'VIEWER'
    for (const [kind, id, get] of [['pilots', '9', mocks.getPilot],
      ['models', '11', mocks.getModel]] as const) {
      mocks.route.meta.resource = kind
      mocks.route.params.id = id
      const detail = mount(ResourceDetailView, { global: { stubs: { RouterLink: true } } })
      await flushPromises()
      expect(get, kind).toHaveBeenCalledWith(Number(id))
      expect(detail.findAll('.detail-grid .detail-cell')
        .some((cell) => cell.get('span').text().trim() === 'Last flight'), kind).toBe(false)
      expect(detail.find('.detail-statistics').exists(), kind).toBe(true)
      detail.unmount()
    }
    mocks.route.meta.resource = 'airfields'
    mocks.route.params.id = '7'
    mocks.role = 'ADMIN'
  })

  it('uses owner fallback badge values for ownerless and missing pilot profiles', async () => {
    mocks.getAirfield.mockResolvedValue({ ...airfield, ownerPilotId: null, canEdit: false })
    const ownerless = mount(ResourceDetailView, { global: { stubs: { RouterLink: true } } })
    await flushPromises()
    expect(ownerless.get('[aria-label="Owner profile: ADMIN only"]').text()).toBe('ADMIN only')
    ownerless.unmount()

    mocks.getAirfield.mockResolvedValue({ ...airfield, ownerPilotId: 999, canEdit: false })
    mocks.listPilots.mockResolvedValue(emptyPage)
    const missing = mount(ResourceDetailView, { global: { stubs: { RouterLink: true } } })
    await flushPromises()
    expect(missing.get('[aria-label="Owner profile: Pilot profile #999"]').text()).toBe('Pilot profile #999')
    missing.unmount()
  })

  it('renders exact polar coordinates in the single coordinates cell', async () => {
    mocks.getAirfield.mockResolvedValue({ ...airfield, latitude: 90, longitude: -180, canEdit: false })
    const detail = mount(ResourceDetailView, { global: { stubs: { RouterLink: true } } })
    await flushPromises()
    const cells = detail.findAll('.detail-grid .detail-cell')
      .filter((cell) => cell.get('span').text().trim() === 'Coordinates')
    expect(cells).toHaveLength(1)
    expect(cells[0].get('strong').text().trim()).toBe('90, -180')
    detail.unmount()
  })

  it('renders a safe website as an icon-only header link with an accessible tooltip', async () => {
    const website = 'https://fictional.example/club'
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response('', { status: 200 }))
    try {
      mocks.getAirfield.mockResolvedValue({ ...airfield, websiteUrl: website, madbId: 'AT4238', canEdit: false })
      const detail = mount(ResourceDetailView, { global: { stubs: { RouterLink: true } } })
      await flushPromises()
      expect(detail.findAll('.detail-grid .detail-cell')
        .some((cell) => cell.get('span').text().trim() === 'Website')).toBe(false)
      const link = detail.get(`.detail-heading a[aria-label="Website: ${website}"]`)
      expect(link.attributes()).toMatchObject({
        href: website, target: '_blank', rel: 'noopener noreferrer',
        'aria-describedby': 'airfield-website-tooltip',
      })
      expect(link.text().trim()).toBe('')
      const tooltip = () => detail.get('#airfield-website-tooltip')
      expect((tooltip().element as HTMLElement).style.display).toBe('none')
      await link.trigger('mouseenter')
      expect((tooltip().element as HTMLElement).style.display).not.toBe('none')
      expect(tooltip().text()).toContain(website)
      await link.trigger('mouseleave')
      expect((tooltip().element as HTMLElement).style.display).toBe('none')
      await link.trigger('focus')
      expect((tooltip().element as HTMLElement).style.display).not.toBe('none')
      await link.trigger('blur')
      expect((tooltip().element as HTMLElement).style.display).toBe('none')
      await link.trigger('focus')
      await link.trigger('keydown', { key: 'Escape' })
      expect((tooltip().element as HTMLElement).style.display).toBe('none')
      const madb = detail.get('a[href="https://ma-db.com/airfield/4238"]')
      expect(madb.attributes()).toMatchObject({ target: '_blank', rel: 'noopener noreferrer' })
      expect(detail.get('.airfield-metadata').text()).toContain('Open manual MADB link')
      expect(fetchSpy).not.toHaveBeenCalled()
      detail.unmount()
    } finally {
      fetchSpy.mockRestore()
    }
  })

  it('omits the external links panel for a website-only airfield and refuses unsafe website URLs', async () => {
    mocks.getAirfield.mockResolvedValue({
      ...airfield, websiteUrl: 'https://fictional.example/club', madbId: null, canEdit: false,
    })
    const websiteOnly = mount(ResourceDetailView, { global: { stubs: { RouterLink: true } } })
    await flushPromises()
    expect(websiteOnly.find('.airfield-metadata').exists()).toBe(false)
    websiteOnly.unmount()

    for (const unsafe of ['javascript:alert(1)', 'https://user:pass@example.com/x', 'not a url', 'ftp://example.com/x']) {
      mocks.getAirfield.mockResolvedValue({ ...airfield, websiteUrl: unsafe, madbId: null, canEdit: false })
      const detail = mount(ResourceDetailView, { global: { stubs: { RouterLink: true } } })
      await flushPromises()
      expect(detail.find('a[aria-label^="Website:"]').exists()).toBe(false)
      expect(detail.get('.airfield-metadata').text()).toContain('No external links recorded.')
      detail.unmount()
    }
  })

  it('shows the header edit icon only for eligible callers and hides it while editing', async () => {
    mocks.getAirfield.mockResolvedValue({ ...airfield, canEdit: false })
    const readOnly = mount(ResourceDetailView, { global: { stubs: { RouterLink: true } } })
    await flushPromises()
    expect(readOnly.find('button[aria-label="Edit details"]').exists()).toBe(false)
    expect(readOnly.text()).not.toContain('Manage this airfield')
    readOnly.unmount()

    mocks.getAirfield.mockResolvedValue({ ...airfield, canEdit: true })
    const editable = mount(ResourceDetailView, {
      attachTo: document.body, global: { stubs: { RouterLink: true } },
    })
    await flushPromises()
    const icon = editable.get('.detail-heading button[aria-label="Edit details"]')
    const tooltip = editable.get('#airfield-edit-tooltip')
    expect(tooltip.text()).toBe('Edit details')
    expect((tooltip.element as HTMLElement).style.display).toBe('none')
    await icon.trigger('mouseenter')
    expect((tooltip.element as HTMLElement).style.display).not.toBe('none')
    await icon.trigger('mouseleave')
    expect((tooltip.element as HTMLElement).style.display).toBe('none')
    await icon.trigger('focus')
    expect((tooltip.element as HTMLElement).style.display).not.toBe('none')
    await icon.trigger('click')
    expect(editable.find('#edit-airfield-name').exists()).toBe(true)
    expect(editable.find('button[aria-label="Edit details"]').exists()).toBe(false)
    editable.unmount()
  })

  it('retains the airfield edit draft in the modal and shows server and field errors when saving fails', async () => {
    mocks.getAirfield.mockResolvedValue({
      ...airfield, canEdit: true, websiteUrl: 'https://fictional.example/modal',
    })
    mocks.updateAirfield.mockRejectedValueOnce(new ApiError(400, 'Coordinate rejected', {
      websiteUrl: 'Website rejected.',
    }))
    const detail = mount(ResourceDetailView, {
      attachTo: document.body, global: { stubs: { RouterLink: true } },
    })
    await flushPromises()
    await detail.get('button[aria-label="Edit details"]').trigger('click')
    await flushPromises()
    const dialog = () => detail.get('[role="dialog"]')
    await dialog().get('#edit-airfield-latitude').setValue('47.5')
    await dialog().get('#edit-airfield-website').setValue('https://fictional.example/rejected')
    await dialog().get('.modal-body').trigger('submit')
    await flushPromises()
    expect(detail.find('[role="dialog"]').exists()).toBe(true)
    expect(dialog().text()).toContain('Coordinate rejected')
    expect(dialog().text()).toContain('Website rejected.')
    expect((dialog().get('#edit-airfield-latitude').element as HTMLInputElement).value).toBe('47.5')
    expect((dialog().get('#edit-airfield-website').element as HTMLInputElement).value).toBe('https://fictional.example/rejected')
    expect(dialog().find('#edit-airfield-name').exists()).toBe(true)
    expect(detail.find('button[aria-label="Edit details"]').exists()).toBe(false)
    detail.unmount()
  })

  it('refreshes badges, coordinates, website, MADB, and Aeroclub info from the authoritative record after save', async () => {
    const initial = {
      ...airfield, canEdit: true, ownerPilotId: 501, visibility: 'PRIVATE', elevationMeters: 10,
      types: ['CONVENTIONAL'], websiteUrl: 'https://fictional.example/old', madbId: '4238',
      aeroclub: {
        clubId: '100', vereinsnummer: null, zvr: null, odaLink: null, homepage: null,
        baseline: { name: 'Old source', latitude: 45.25, longitude: -122.6, websiteUrl: null },
      },
    }
    const saved = {
      ...initial, ownerPilotId: 502, visibility: 'PUBLIC', latitude: 47.5, longitude: -123.25,
      elevationMeters: 320, types: ['INDOOR'], websiteUrl: 'https://fictional.example/new',
      madbId: 'AT4238',
      aeroclub: {
        ...initial.aeroclub, clubId: '200',
        baseline: { name: 'New source', latitude: 47.5, longitude: -123.25, websiteUrl: null },
      },
    }
    mocks.listPilots.mockResolvedValue({
      ...emptyPage, content: [{ id: 501, name: 'Original Owner' }, { id: 502, name: 'Authoritative Owner' }],
      totalElements: 2, totalPages: 1, empty: false,
    })
    mocks.getAirfield.mockResolvedValueOnce(initial).mockResolvedValue(saved)
    mocks.updateAirfield.mockResolvedValue(saved)
    const detail = mount(ResourceDetailView, {
      attachTo: document.body, global: { stubs: { RouterLink: true } },
    })
    await flushPromises()
    expect(detail.find('[aria-label="Owner profile: Original Owner"]').exists()).toBe(true)
    expect(detail.find('[aria-label="Visibility: Private"]').exists()).toBe(true)
    await detail.get('button[aria-label="Edit details"]').trigger('click')
    await detail.get('#edit-airfield-latitude').setValue('47.5')
    await detail.get('#edit-airfield-longitude').setValue('-123.25')
    await detail.get('#edit-airfield-visibility').setValue('PUBLIC')
    await detail.get('#edit-airfield-owner').setValue(502)
    await detail.get('.modal-panel form').trigger('submit')
    await flushPromises()
    expect(mocks.updateAirfield).toHaveBeenCalledWith(7, expect.objectContaining({
      latitude: 47.5, longitude: -123.25, visibility: 'PUBLIC', ownerPilotId: 502,
    }))
    expect(detail.find('[aria-label="Owner profile: Authoritative Owner"]').exists()).toBe(true)
    expect(detail.find('[aria-label="Visibility: Public"]').exists()).toBe(true)
    const detailCells = detail.findAll('.detail-grid .detail-cell')
    const coordinateCell = detailCells
      .find((cell) => cell.get('span').text().trim() === 'Coordinates')
    expect(coordinateCell?.get('strong').text().trim()).toBe('47.5, -123.25')
    const elevationCell = detailCells
      .find((cell) => cell.get('span').text().trim() === 'Elevation')
    expect(elevationCell?.get('strong').text().trim()).toBe('320 m above sea level')
    const flyingTypesCell = detailCells
      .find((cell) => cell.get('span').text().trim() === 'Flying types')
    expect(flyingTypesCell?.get('strong').text().trim()).toBe('Indoor')
    expect(detail.find('a[aria-label="Website: https://fictional.example/new"]').exists()).toBe(true)
    expect(detail.find('a[href="https://ma-db.com/airfield/4238"]').exists()).toBe(true)
    expect(document.activeElement).toBe(detail.get('button[aria-label="Edit details"]').element)
    const info = detail.get('button[aria-label="Aeroclub source details"]')
    await info.trigger('mouseenter')
    expect(detail.get('#airfield-aeroclub-popover').text()).toContain('200')
    expect(detail.get('#airfield-aeroclub-popover').text()).toContain('New source')
    await info.trigger('mouseleave')
    detail.unmount()
  })

  it('airfield-edit-modal-open-save-cancel-focus: opens title, dismisses actions, saves, and restores focus', async () => {
    const modalRecord = {
      ...airfield, name: 'Modal Ridge', latitude: 45.25, longitude: -122.6, elevationMeters: -12.5,
      types: ['CONVENTIONAL', 'WATER_FLYING'], websiteUrl: 'https://fictional.example/modal',
      madbId: 'AT4238', ownerPilotId: 501, visibility: 'PRIVATE', canEdit: true,
    }
    const savedRecord = { ...modalRecord, latitude: 47.5, longitude: -123.25, elevationMeters: 320 }
    mocks.listPilots.mockResolvedValue({
      ...emptyPage, content: [{ id: 501, name: 'Modal Owner' }], totalElements: 1, totalPages: 1,
      empty: false, numberOfElements: 1,
    })
    mocks.getAirfield.mockReset().mockResolvedValueOnce(modalRecord).mockResolvedValue(savedRecord)
    mocks.updateAirfield.mockReset().mockResolvedValueOnce(savedRecord)
    const detail = mount(ResourceDetailView, {
      attachTo: document.body, global: { stubs: { RouterLink: true } },
    })
    try {
      await flushPromises()
      const editIcon = () => detail.get('button[aria-label="Edit details"]')
      const openDialog = async () => {
        await editIcon().trigger('click')
        await flushPromises()
      }
      const dialog = () => detail.get('[role="dialog"]')
      await openDialog()
      expect(dialog().element.isConnected).toBe(true)
      expect(dialog().isVisible()).toBe(true)
      expect(detail.find('.modal-backdrop').exists()).toBe(true)
      expect(dialog().classes()).toEqual(expect.arrayContaining(['modal-panel']))
      expect(dialog().attributes()).toMatchObject({
        role: 'dialog', 'aria-modal': 'true', 'aria-labelledby': 'edit-airfield-title',
      })
      expect(dialog().find('.modal-header').exists()).toBe(true)
      expect(dialog().find('.modal-body').exists()).toBe(true)
      expect(dialog().get('#edit-airfield-title').text()).toBe('Edit airfield')
      expect(dialog().get('button.modal-close').attributes('aria-label')).toBe('Close form')
      expect(dialog().findAll('button').some((button) => button.text().trim() === 'Cancel')).toBe(true)
      expect(dialog().findAll('button').some((button) => button.text().includes('Save changes'))).toBe(true)
      expect(detail.find('.edit-panel').exists()).toBe(false)
      expect(detail.find('.airfield-edit-panel').exists()).toBe(false)
      expect(detail.findAll('[id^="edit-airfield-"]')
        .filter((field) => !field.element.closest('[role="dialog"]'))).toHaveLength(0)
      expect(detail.find('.airfield-detail-map').exists()).toBe(true)
      expect(dialog().findAll('form [id^="edit-airfield-"]').map((field) => field.attributes('id'))).toEqual([
        'edit-airfield-name', 'edit-airfield-visibility', 'edit-airfield-owner',
        'edit-airfield-latitude', 'edit-airfield-longitude', 'edit-airfield-elevation',
        'edit-airfield-website', 'edit-airfield-madb',
      ])
      expect((dialog().get('#edit-airfield-name').element as HTMLInputElement).value).toBe('Modal Ridge')
      expect((dialog().get('#edit-airfield-visibility').element as HTMLSelectElement).value).toBe('PRIVATE')
      expect((dialog().get('#edit-airfield-owner').element as HTMLSelectElement).value).toBe('501')
      expect((dialog().get('#edit-airfield-latitude').element as HTMLInputElement).value).toBe('45.25')
      expect((dialog().get('#edit-airfield-longitude').element as HTMLInputElement).value).toBe('-122.6')
      expect((dialog().get('#edit-airfield-elevation').element as HTMLInputElement).value).toBe('-12.5')
      expect(dialog().findAll('input[type="checkbox"]:checked').map((input) =>
        (input.element as HTMLInputElement).value).sort()).toEqual(['CONVENTIONAL', 'WATER_FLYING'])
      expect((dialog().get('#edit-airfield-website').element as HTMLInputElement).value)
        .toBe('https://fictional.example/modal')
      expect((dialog().get('#edit-airfield-madb').element as HTMLInputElement).value).toBe('AT4238')
      expect(document.activeElement).toBe(dialog().get('#edit-airfield-name').element)
      const saveButton = () => dialog().findAll('button').find((button) => button.text().includes('Save changes'))!
      expect(saveButton().attributes('disabled')).toBeDefined()
      await dialog().get('#edit-airfield-elevation').setValue('-10')
      expect(saveButton().attributes('disabled')).toBeUndefined()
      await dialog().findAll('button').find((button) => button.text().trim() === 'Cancel')!.trigger('click')
      await flushPromises()
      expect(detail.find('[role="dialog"]').exists()).toBe(false)

      const dismissActions: Array<[string, () => Promise<void>]> = [
        ['Cancel', () => dialog().findAll('button')
          .find((button) => button.text().trim() === 'Cancel')!.trigger('click')],
        ['Close form', () => dialog().get('button[aria-label="Close form"]').trigger('click')],
        ['Escape', () => dialog().trigger('keydown', { key: 'Escape' })],
        ['backdrop', () => detail.get('.modal-backdrop').trigger('click')],
      ]
      for (const [, dismiss] of dismissActions) {
        await openDialog()
        await dialog().get('#edit-airfield-latitude').setValue('47.75')
        expect(dialog().findAll('button').find((button) => button.text().includes('Save changes'))
          ?.attributes('disabled')).toBeUndefined()
        await dismiss()
        await flushPromises()
        expect(detail.find('[role="dialog"]').exists()).toBe(false)
        expect(detail.find('#edit-airfield-name').exists()).toBe(false)
        expect(mocks.updateAirfield).not.toHaveBeenCalled()
        expect(document.activeElement).toBe(editIcon().element)
        await openDialog()
        expect((dialog().get('#edit-airfield-latitude').element as HTMLInputElement).value).toBe('45.25')
        await dialog().findAll('button').find((button) => button.text().trim() === 'Cancel')!.trigger('click')
        await flushPromises()
        expect(detail.find('[role="dialog"]').exists()).toBe(false)
      }

      await openDialog()
      await dialog().get('#edit-airfield-latitude').setValue('47.5')
      await dialog().get('#edit-airfield-longitude').setValue('-123.25')
      await dialog().get('#edit-airfield-elevation').setValue('320')
      await dialog().get('.modal-body').trigger('submit')
      await flushPromises()
      expect(mocks.updateAirfield).toHaveBeenCalledWith(7, {
        name: 'Modal Ridge', latitude: 47.5, longitude: -123.25, elevationMeters: 320,
        types: ['CONVENTIONAL', 'WATER_FLYING'], websiteUrl: 'https://fictional.example/modal',
        madbId: 'AT4238',
      })
      expect(detail.find('[role="dialog"]').exists()).toBe(false)
      expect(mocks.getAirfield).toHaveBeenCalledTimes(2)
      const coordinateCell = detail.findAll('.detail-grid .detail-cell')
        .find((cell) => cell.get('span').text().trim() === 'Coordinates')
      expect(coordinateCell?.get('strong').text().trim()).toBe('47.5, -123.25')
      const elevationCell = detail.findAll('.detail-grid .detail-cell')
        .find((cell) => cell.get('span').text().trim() === 'Elevation')
      expect(elevationCell?.get('strong').text().trim()).toBe('320 m above sea level')
      expect(detail.find('.edit-panel').exists()).toBe(false)
      expect(document.activeElement).toBe(editIcon().element)
    } finally {
      detail.unmount()
    }
  })

  it('hides the edit icon when refreshed airfield permissions remove editing after save', async () => {
    const initial = { ...airfield, elevationMeters: 10, canEdit: true }
    const readOnly = { ...initial, elevationMeters: 20, canEdit: false }
    mocks.getAirfield.mockReset().mockResolvedValueOnce(initial).mockResolvedValue(readOnly)
    mocks.updateAirfield.mockReset().mockResolvedValueOnce(readOnly)
    const detail = mount(ResourceDetailView, {
      attachTo: document.body, global: { stubs: { RouterLink: true } },
    })
    try {
      await flushPromises()
      await detail.get('button[aria-label="Edit details"]').trigger('click')
      await flushPromises()
      const dialog = () => detail.get('[role="dialog"]')
      await dialog().get('#edit-airfield-elevation').setValue('20')
      await dialog().get('.modal-body').trigger('submit')
      await flushPromises()
      expect(mocks.updateAirfield).toHaveBeenCalledWith(7, expect.objectContaining({ elevationMeters: 20 }))
      expect(detail.find('[role="dialog"]').exists()).toBe(false)
      expect(detail.find('button[aria-label="Edit details"]').exists()).toBe(false)
      expect(detail.text()).not.toContain('Manage this airfield')
    } finally {
      detail.unmount()
    }
  })

  it('does not dismiss a pending airfield edit save or start a second save', async () => {
    const initial = { ...airfield, elevationMeters: 10, canEdit: true }
    const saved = { ...initial, elevationMeters: 33 }
    let resolveUpdate!: (value: typeof saved) => void
    mocks.getAirfield.mockReset().mockResolvedValueOnce(initial).mockResolvedValue(saved)
    mocks.updateAirfield.mockReset().mockImplementationOnce(() =>
      new Promise((resolve) => { resolveUpdate = resolve }))
    const detail = mount(ResourceDetailView, {
      attachTo: document.body, global: { stubs: { RouterLink: true } },
    })
    try {
      await flushPromises()
      const editIcon = () => detail.get('button[aria-label="Edit details"]')
      await editIcon().trigger('click')
      await flushPromises()
      const dialog = () => detail.get('[role="dialog"]')
      await dialog().get('#edit-airfield-elevation').setValue('33')
      await dialog().get('.modal-body').trigger('submit')
      expect(mocks.updateAirfield).toHaveBeenCalledTimes(1)
      const submit = dialog().findAll('button').find((button) => button.text().includes('Save changes'))!
      expect(submit.attributes('disabled')).toBeDefined()
      await dialog().get('.modal-body').trigger('submit')
      expect(mocks.updateAirfield).toHaveBeenCalledTimes(1)
      await dialog().findAll('button').find((button) => button.text().trim() === 'Cancel')!.trigger('click')
      await dialog().get('button[aria-label="Close form"]').trigger('click')
      await dialog().trigger('keydown', { key: 'Escape' })
      await detail.get('.modal-backdrop').trigger('click')
      await flushPromises()
      expect(detail.find('[role="dialog"]').exists()).toBe(true)
      expect((detail.get('#edit-airfield-elevation').element as HTMLInputElement).value).toBe('33')
      expect(mocks.updateAirfield).toHaveBeenCalledTimes(1)
      resolveUpdate(saved)
      await flushPromises()
      expect(detail.find('[role="dialog"]').exists()).toBe(false)
      expect(mocks.updateAirfield).toHaveBeenCalledTimes(1)
      expect(document.activeElement).toBe(editIcon().element)
    } finally {
      detail.unmount()
    }
  })
})
