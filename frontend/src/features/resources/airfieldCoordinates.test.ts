import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { reactive } from 'vue'
import { ApiError } from '../../api/client'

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
  route: { meta: { resource: 'airfields' }, params: { id: '7' }, query: {} },
}))

vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-router')>()
  return { ...actual, useRoute: () => mocks.route, useRouter: () => ({ push: vi.fn(), replace: vi.fn() }) }
})

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    airfields: {
      create: mocks.createAirfield,
      get: mocks.getAirfield,
      update: mocks.updateAirfield,
      list: mocks.listAirfields,
    },
    pilots: { list: mocks.listPilots },
    models: { list: mocks.listModels },
    flights: { list: mocks.listFlights },
    comments: { list: mocks.listComments },
    audit: { list: mocks.listAudit },
  },
}))

vi.mock('../../stores/auth', () => ({
  useAuthStore: () => ({ hasRole: (role: string) => role === 'ADMIN', isAuthenticated: false }),
}))

import ResourceDetailView from './ResourceDetailView.vue'
import AirfieldMap from './AirfieldMap.vue'
import ResourceEditor from './ResourceEditor.vue'
import ResourceListView from './ResourceListView.vue'

const airfield = { id: 7, name: 'Ridge Field', latitude: 45.25, longitude: -122.6 }
const emptyPage = { content: [], totalElements: 0, totalPages: 0, number: 0, size: 20, first: true,
  last: true, empty: true, numberOfElements: 0 }
const RouterLinkStub = { template: '<a><slot /></a>' }

describe('airfield coordinates', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.route = reactive({ meta: { resource: 'airfields' }, params: { id: '7' }, query: {} })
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
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(mocks.createAirfield).toHaveBeenCalledWith({ name: 'Ridge Field', latitude: 45.25, longitude: -122.6 })
    const payload = mocks.createAirfield.mock.calls[0][0]
    expect(typeof payload.latitude).toBe('number')
    expect(typeof payload.longitude).toBe('number')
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
    const editButton = detail.findAll('button').find((button) => button.text().includes('Edit details'))
    expect(editButton).toBeDefined()
    await editButton?.trigger('click')
    await detail.get('#edit-airfield-latitude').setValue('47.5')
    await detail.get('#edit-airfield-longitude').setValue('-123.25')
    await detail.get('form.form-grid').trigger('submit')
    await flushPromises()

    expect(mocks.updateAirfield).toHaveBeenCalledWith(7, { name: 'Ridge Field', latitude: 47.5, longitude: -123.25 })
    const payload = mocks.updateAirfield.mock.calls[0][1]
    expect(typeof payload.latitude).toBe('number')
    expect(typeof payload.longitude).toBe('number')
    expect(detail.find('.map-marker-static').attributes('aria-label')).toContain('47.5, -123.25')
    list.unmount()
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
    await wrapper.findAll('button').find((button) => button.text().includes('Edit details'))?.trigger('click')
    await wrapper.get('#edit-airfield-latitude').setValue('80')
    await wrapper.get('#edit-airfield-longitude').setValue('140')
    await wrapper.get('form.form-grid').trigger('submit')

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
      latitude: index === 21 ? 90 : index === 20 ? 10 : index / 10,
      longitude: index === 21 ? 180 : index === 20 ? 20 : -index,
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
    expect(markers.some((marker) => marker.attributes('aria-label')?.includes('record 120'))).toBe(true)
    expect(markers.filter((marker) => marker.attributes('aria-label')?.includes('Airfield Airfield 100'))).toHaveLength(2)
    expect(wrapper.findAll('.airfield-map-locations li')).toHaveLength(22)
    expect(wrapper.findAll('.airfield-map-locations li')
      .some((item) => item.text().includes('10, 20') && item.text().includes('record 120'))).toBe(true)
    expect(wrapper.findAll('.airfield-map-fallback li')
      .some((item) => item.text().includes('90, 180') && item.text().includes('record 121'))).toBe(true)
    expect(wrapper.findAll('.data-table tbody tr')).toHaveLength(20)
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
    expect(document.activeElement).toBe(invoker?.element)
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
    expect(document.activeElement).toBe(invoker?.element)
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
    expect(mocks.createAirfield).toHaveBeenCalledWith({ name: 'Polar field', latitude: 90, longitude: -180 })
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
    expect(mocks.createAirfield).toHaveBeenCalledWith({ name: 'Pending field', latitude: 1, longitude: 2 })

    wrapper.unmount()
    resolveCreate?.(airfield)
    await flushPromises()
    expect(wrapper.emitted('saved')).toBeUndefined()
    expect(wrapper.emitted('close')).toBeUndefined()
  })
})
