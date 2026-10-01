import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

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
import ResourceEditor from './ResourceEditor.vue'
import ResourceListView from './ResourceListView.vue'

const airfield = { id: 7, name: 'Ridge Field', latitude: 45.25, longitude: -122.6 }
const emptyPage = { content: [], totalElements: 0, totalPages: 0, number: 0, size: 20, first: true,
  last: true, empty: true, numberOfElements: 0 }

describe('airfield coordinates', () => {
  beforeEach(() => {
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

    const detail = mount(ResourceDetailView, { global: { stubs: { RouterLink: true } } })
    await flushPromises()
    expect(detail.text()).toContain('45.25')
    expect(detail.text()).toContain('-122.6')
    const editButton = detail.findAll('button').find((button) => button.text().includes('Edit details'))
    expect(editButton).toBeDefined()
    await editButton?.trigger('click')
    await detail.get('#edit-airfield-latitude').setValue('90')
    await detail.get('#edit-airfield-longitude').setValue('-180')
    await detail.get('form.form-grid').trigger('submit')
    await flushPromises()

    expect(mocks.updateAirfield).toHaveBeenCalledWith(7, { name: 'Ridge Field', latitude: 90, longitude: -180 })
    const payload = mocks.updateAirfield.mock.calls[0][1]
    expect(typeof payload.latitude).toBe('number')
    expect(typeof payload.longitude).toBe('number')
    list.unmount()
    detail.unmount()
  })
})