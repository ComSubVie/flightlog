import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { nextTick, reactive } from 'vue'

const mocks = vi.hoisted(() => ({
  route: { meta: { resource: 'airfields' }, params: { id: '1' }, query: {} },
  get: vi.fn(), shares: vi.fn(), add: vi.fn(), remove: vi.fn(),
  pilots: vi.fn(), models: vi.fn(), fields: vi.fn(), flights: vi.fn(),
  comments: vi.fn(), audit: vi.fn(), airfieldConditions: vi.fn(),
}))
vi.mock('vue-router', () => ({
  useRoute: () => route,
  useRouter: () => ({ push: vi.fn() }),
}))
vi.mock('../../stores/auth', () => ({
  useAuthStore: () => ({ hasRole: (...roles: string[]) => roles.includes('PILOT'), session: { userId: 20 } }),
}))
vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    airfields: { get: mocks.get, list: mocks.fields, shares: mocks.shares, addShare: mocks.add, removeShare: mocks.remove },
    pilots: { list: mocks.pilots, image: vi.fn() }, models: { list: mocks.models }, flights: { list: mocks.flights },
    comments: { list: mocks.comments }, audit: { list: mocks.audit },
    weather: { airfieldConditions: mocks.airfieldConditions },
  },
}))
import ResourceDetailView from './ResourceDetailView.vue'

const emptyConditions = {
  available: false, timezone: 'UTC', stationName: null, observedAt: null,
  temperatureCelsius: null, windSpeedKmh: null, windGustKmh: null, windDirectionDegrees: null,
  airPressureHpa: null, humidityPercent: null, sunDurationSeconds: null, weatherCategory: null,
  weatherCategoryStationName: null, weatherCategoryObservedAt: null, forecast: [],
}
const route = reactive(mocks.route)
const page = <T,>(content: T[], totalPages = 1) => ({
  content, totalElements: content.length, totalPages, page: 0, size: 20,
})
const field = (id: number, canEdit = true) => ({
  id, name: `Field ${id}`, latitude: 1, longitude: 2, types: [], ownerPilotId: 4,
  visibility: 'PRIVATE', canEdit,
})
function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (error: Error) => void
  const promise = new Promise<T>((yes, no) => { resolve = yes; reject = no })
  return { promise, resolve, reject }
}
const mounted: Array<{ unmount: () => void }> = []
function render() {
  const wrapper = mount(ResourceDetailView, {
    attachTo: document.body,
    global: { stubs: { RouterLink: { template: '<a><slot /></a>' }, AirfieldMap: true, Teleport: true } },
  })
  mounted.push(wrapper)
  return wrapper
}
afterEach(() => mounted.splice(0).forEach((wrapper) => wrapper.unmount()))
beforeEach(() => {
  route.params.id = '1'
  mocks.get.mockReset().mockImplementation(async (id: number) => field(id))
  mocks.pilots.mockReset().mockImplementation(async (index = 0) => index === 0
    ? page([{ id: 4, name: 'Owner', managerIds: [20], imageUrl: '/api/pilots/4/image' }], 2)
    : page([{ id: 8, name: 'Later recipient', managerIds: [], imageUrl: '/api/pilots/8/image' }], 2))
  mocks.fields.mockReset().mockResolvedValue(page([field(1)]))
  mocks.models.mockReset().mockResolvedValue(page([]))
  mocks.flights.mockReset().mockResolvedValue(page([]))
  mocks.comments.mockReset().mockResolvedValue(page([]))
  mocks.audit.mockReset().mockResolvedValue(page([]))
  mocks.shares.mockReset().mockImplementation(async (_id: number, index: number) => index === 0
    ? page([], 2) : page([{ pilotId: 8, pilotName: 'Later recipient' }], 2))
  mocks.airfieldConditions.mockReset().mockResolvedValue(emptyConditions)
  mocks.add.mockReset().mockResolvedValue({})
  mocks.remove.mockReset().mockResolvedValue(undefined)
})

describe('airfield share controls', () => {
  it('loads later pages, cancels without a request and restores focus', async () => {
    const wrapper = render()
    await flushPromises()
    expect(mocks.pilots).toHaveBeenCalledWith(1)
    expect(mocks.shares).toHaveBeenCalledWith(1, 1, 100)
    expect(wrapper.get('[aria-label="Shared pilot profiles"]').text()).toContain('Later recipient')
    const select = wrapper.get<HTMLSelectElement>('#airfield-share-pilot')
    const shareLabel = wrapper.get('label[for="airfield-share-pilot"]')
    expect(shareLabel.text()).toBe('Share with pilot profile')
    expect(shareLabel.element.compareDocumentPosition(select.element) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(select.classes()).toContain('form-control')
    await select.setValue('8')
    await wrapper.findAll('button').find((button) => button.text() === 'Cancel')!.trigger('click')
    await nextTick()
    expect(document.activeElement).toBe(select.element)
    expect(select.element.value).toBe('0')
    expect(mocks.add).not.toHaveBeenCalled()
    expect(mocks.remove).not.toHaveBeenCalled()
  })

  it('retains failed input and refreshes authoritative shares after grant and revoke', async () => {
    const wrapper = render()
    await flushPromises()
    const select = wrapper.get<HTMLSelectElement>('#airfield-share-pilot')
    await select.setValue('8')
    mocks.add.mockRejectedValueOnce(new Error('failed'))
    await wrapper.findAll('button').find((button) => button.text() === 'Grant view access')!.trigger('click')
    await flushPromises()
    expect(select.element.value).toBe('8')
    expect(wrapper.text()).toContain('Unable to grant share.')
    mocks.shares.mockResolvedValue(page([{ pilotId: 8, pilotName: 'Authoritative recipient' }]))
    await wrapper.findAll('button').find((button) => button.text() === 'Grant view access')!.trigger('click')
    await flushPromises()
    expect(mocks.add).toHaveBeenLastCalledWith(1, 8)
    expect(wrapper.get('[aria-label="Shared pilot profiles"]').text()).toContain('Authoritative recipient')
    mocks.shares.mockResolvedValue(page([]))
    await wrapper.get('[aria-label="Revoke access for Authoritative recipient"]').trigger('click')
    await flushPromises()
    expect(mocks.remove).toHaveBeenCalledWith(1, 8)
    expect(wrapper.text()).toContain('No pilot shares.')
  })

  it('retries a failed share-list read and displays the authoritative later page', async () => {
    mocks.shares.mockRejectedValueOnce(new Error('offline'))
    const wrapper = render()
    await flushPromises()
    expect(wrapper.text()).toContain('Unable to load shares.')
    await wrapper.findAll('button').find((button) => button.text() === 'Retry loading shares')!.trigger('click')
    await flushPromises()
    expect(mocks.shares).toHaveBeenCalledTimes(3)
    expect(wrapper.get('[aria-label="Shared pilot profiles"]').text()).toContain('Later recipient')
    expect(wrapper.text()).not.toContain('Unable to load shares.')
  })

  it('retains the authoritative recipient after a failed revoke', async () => {
    const wrapper = render()
    await flushPromises()
    mocks.remove.mockRejectedValueOnce(new Error('revoke failed'))
    await wrapper.get('[aria-label="Revoke access for Later recipient"]').trigger('click')
    await flushPromises()
    expect(mocks.remove).toHaveBeenCalledWith(1, 8)
    expect(wrapper.get('[aria-label="Shared pilot profiles"]').text()).toContain('Later recipient')
    expect(wrapper.text()).toContain('Unable to revoke share.')
  })

  it('does not refresh or overwrite an away-and-back visit when an old mutation settles', async () => {
    const wrapper = render()
    await flushPromises()
    const old = deferred<unknown>()
    mocks.add.mockReturnValueOnce(old.promise)
    await wrapper.get('#airfield-share-pilot').setValue('8')
    await wrapper.findAll('button').find((button) => button.text() === 'Grant view access')!.trigger('click')
    route.params.id = '2'
    await nextTick()
    await flushPromises()
    const pending = deferred<ReturnType<typeof field>>()
    mocks.get.mockReturnValueOnce(pending.promise)
    route.params.id = '1'
    await nextTick()
    const getCount = mocks.get.mock.calls.length
    old.reject(new Error('old error'))
    await flushPromises()
    expect(mocks.get).toHaveBeenCalledTimes(getCount)
    expect(wrapper.text()).not.toContain('Unable to grant share.')
    pending.resolve(field(1, false))
    await flushPromises()
    expect(wrapper.text()).toContain('Field 1')
    expect(wrapper.find('#airfield-share-pilot').exists()).toBe(false)
    expect(wrapper.find('button[aria-label="Edit details"]').exists()).toBe(false)
  })

  it.each(['grant', 'revoke'] as const)('ignores a late successful %s while the newer visit is pending', async (action) => {
    const wrapper = render()
    await flushPromises()
    const old = deferred<unknown>()
    if (action === 'grant') {
      mocks.add.mockReturnValueOnce(old.promise)
      await wrapper.get('#airfield-share-pilot').setValue('8')
      await wrapper.findAll('button').find((button) => button.text() === 'Grant view access')!.trigger('click')
    } else {
      mocks.remove.mockReturnValueOnce(old.promise)
      await wrapper.get('[aria-label="Revoke access for Later recipient"]').trigger('click')
    }
    route.params.id = '2'
    await nextTick()
    await flushPromises()
    const pending = deferred<ReturnType<typeof field>>()
    mocks.get.mockReturnValueOnce(pending.promise)
    route.params.id = '1'
    await nextTick()
    const getCount = mocks.get.mock.calls.length
    old.resolve({})
    await flushPromises()
    expect(mocks.get).toHaveBeenCalledTimes(getCount)
    expect(wrapper.text()).not.toContain('Unable to')
    pending.resolve(field(1))
    await flushPromises()
    expect(wrapper.get('[aria-label="Shared pilot profiles"]').text()).toContain('Later recipient')
    expect(wrapper.get<HTMLButtonElement>('[aria-label="Revoke access for Later recipient"]').element.disabled).toBe(false)
  })

  it.each(['grant', 'revoke'] as const)('ignores a late failed %s error/finally while an away-and-back read is pending', async (action) => {
    const wrapper = render()
    await flushPromises()
    const old = deferred<unknown>()
    if (action === 'grant') {
      mocks.add.mockReturnValueOnce(old.promise)
      await wrapper.get('#airfield-share-pilot').setValue('8')
      await wrapper.findAll('button').find((button) => button.text() === 'Grant view access')!.trigger('click')
    } else {
      mocks.remove.mockReturnValueOnce(old.promise)
      await wrapper.get('[aria-label="Revoke access for Later recipient"]').trigger('click')
    }

    route.params.id = '2'
    await nextTick()
    await flushPromises()
    const pending = deferred<ReturnType<typeof field>>()
    mocks.get.mockReturnValueOnce(pending.promise)
    route.params.id = '1'
    await nextTick()
    await flushPromises()
    expect(wrapper.get('[role="status"]').text()).toContain('Loading records')

    old.reject(new Error('old visit failure'))
    await flushPromises()
    expect(wrapper.get('[role="status"]').text()).toContain('Loading records')
    expect(wrapper.text()).not.toContain('Unable to grant share.')
    expect(wrapper.text()).not.toContain('Unable to revoke share.')

    pending.resolve(field(1))
    await flushPromises()
    expect(wrapper.get('[aria-label="Shared pilot profiles"]').text()).toContain('Later recipient')
    expect((wrapper.get('[aria-label="Revoke access for Later recipient"]').element as HTMLButtonElement).disabled).toBe(false)
    expect(wrapper.text()).not.toContain('old visit failure')
    if (action === 'grant') {
      await wrapper.get('#airfield-share-pilot').setValue('8')
      const grant = wrapper.findAll('button').find((button) => button.text() === 'Grant view access')!
      expect((grant.element as HTMLButtonElement).disabled).toBe(false)
    }
  })

  it('airfield-edit-modal-permissions-and-shares: keeps share loading, recipients, and mutations unchanged across the edit modal', async () => {
    let resolveShares!: (value: ReturnType<typeof page>) => void
    mocks.shares.mockRejectedValueOnce(new Error('offline'))
      .mockImplementationOnce(() => new Promise((resolve) => { resolveShares = resolve }))
    const wrapper = render()
    await flushPromises()
    expect(wrapper.text()).toContain('Unable to load shares.')
    const editIcon = () => wrapper.get('button[aria-label="Edit details"]')
    await editIcon().trigger('click')
    await flushPromises()
    expect(wrapper.find('[role="dialog"][aria-labelledby="edit-airfield-title"] #edit-airfield-name').exists())
      .toBe(true)
    expect(wrapper.text()).toContain('Unable to load shares.')
    await wrapper.get('[role="dialog"]').findAll('button')
      .find((button) => button.text().trim() === 'Cancel')!.trigger('click')
    await flushPromises()
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)
    expect(document.activeElement).toBe(editIcon().element)

    await wrapper.findAll('button').find((button) => button.text() === 'Retry loading shares')!.trigger('click')
    expect(wrapper.get('[role="status"]').text()).toContain('Loading shares')
    await editIcon().trigger('click')
    await flushPromises()
    expect(wrapper.find('[role="dialog"]').exists()).toBe(true)
    expect(wrapper.get('[role="status"]').text()).toContain('Loading shares')
    resolveShares(page([], 2))
    await flushPromises()
    expect(wrapper.get('[aria-label="Shared pilot profiles"]').text()).toContain('Later recipient')
    expect(wrapper.find('[role="dialog"] #edit-airfield-name').exists()).toBe(true)
    await wrapper.get('[role="dialog"]').findAll('button')
      .find((button) => button.text().trim() === 'Cancel')!.trigger('click')
    await flushPromises()
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)
    expect(document.activeElement).toBe(editIcon().element)

    await wrapper.get('#airfield-share-pilot').setValue('8')
    await wrapper.findAll('button').find((button) => button.text() === 'Grant view access')!.trigger('click')
    await flushPromises()
    expect(mocks.add).toHaveBeenLastCalledWith(1, 8)
    expect(wrapper.get('[aria-label="Shared pilot profiles"]').text()).toContain('Later recipient')

    await wrapper.get('#airfield-share-pilot').setValue('8')
    await wrapper.findAll('button').find((button) => button.text() === 'Cancel')!.trigger('click')
    await nextTick()
    expect(document.activeElement).toBe(wrapper.get('#airfield-share-pilot').element)
    expect(wrapper.get('#airfield-share-pilot').element).toHaveProperty('value', '0')

    mocks.shares.mockResolvedValue(page([]))
    await wrapper.get('[aria-label="Revoke access for Later recipient"]').trigger('click')
    await flushPromises()
    expect(mocks.remove).toHaveBeenCalledWith(1, 8)
    expect(wrapper.text()).toContain('No pilot shares.')

    await editIcon().trigger('click')
    await flushPromises()
    expect(wrapper.find('[role="dialog"] #edit-airfield-name').exists()).toBe(true)
    await wrapper.get('[role="dialog"]').trigger('keydown', { key: 'Escape' })
    await flushPromises()
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)
    expect(document.activeElement).toBe(editIcon().element)
    expect(wrapper.text()).toContain('No pilot shares.')
  })
})
