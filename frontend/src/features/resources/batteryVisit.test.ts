import { config, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { reactive } from 'vue'

config.global.stubs.Teleport = true

const mocks = vi.hoisted(() => ({
  get: vi.fn(), update: vi.fn(), charge: vi.fn(), charges: vi.fn(),
  pilots: vi.fn(), models: vi.fn(), airfields: vi.fn(), flights: vi.fn(),
  comments: vi.fn(), audit: vi.fn(),
  route: { meta: { resource: 'batteries' }, params: { id: '12' }, query: {} },
}))

vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-router')>()
  return { ...actual, useRoute: () => route, useRouter: () => ({ push: vi.fn() }) }
})
vi.mock('../../stores/auth', () => ({
  useAuthStore: () => ({ hasRole: (role: string) => role === 'ADMIN', role: 'ADMIN',
    isAuthenticated: true, session: { userId: 1 } }),
}))
vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    batteries: { get: mocks.get, update: mocks.update, charge: mocks.charge, charges: mocks.charges },
    pilots: { list: mocks.pilots, image: vi.fn() }, models: { list: mocks.models }, airfields: { list: mocks.airfields },
    flights: { list: mocks.flights }, comments: { list: mocks.comments }, audit: { list: mocks.audit },
  },
}))

import ResourceDetailView from './ResourceDetailView.vue'

const route = reactive(mocks.route)
const page = { content: [], totalElements: 0, totalPages: 0, number: 0, size: 20,
  first: true, last: true, empty: true, numberOfElements: 0 }
const a = { id: 12, pilots: [{ id: 3, name: 'Pilot' }, { id: 4, name: 'Shared Pilot' }], name: 'Current A', cellCount: 1, capacity: 1000,
  cRating: 20, chargeCRating: 2, maxDischargeCRating: null, manufacturer: 'Current maker',
  batteryType: null, cycles: 4, purchaseDate: '2025-01-01', status: 'ACTIVE', weightGrams: null }
const b = { ...a, id: 13, name: 'Battery B' }
const mounted: Array<{ unmount: () => void }> = []

function deferred<T>() {
  let resolve!: (value: T) => void
  const promise = new Promise<T>((done) => { resolve = done })
  return { promise, resolve }
}

function button(wrapper: ReturnType<typeof mount>, text: string) {
  return wrapper.findAll('button').find((item) => item.text().includes(text))!
}

function editButton(wrapper: ReturnType<typeof mount>) {
  return wrapper.find('button[aria-label="Edit details"]')
}

beforeEach(() => {
  route.params.id = '12'
  mocks.get.mockReset().mockImplementation(async (id: number) => id === 12 ? a : b)
  mocks.update.mockReset()
  mocks.charge.mockReset()
  mocks.charges.mockReset().mockResolvedValue(page)
  mocks.pilots.mockReset().mockResolvedValue({ ...page, content: [{ id: 3, name: 'Pilot', managerIds: [1], imageUrl: '/api/pilots/3/image' }] })
  for (const fn of [mocks.models, mocks.airfields, mocks.flights, mocks.comments, mocks.audit]) {
    fn.mockReset().mockResolvedValue(page)
  }
})
afterEach(() => mounted.splice(0).forEach((wrapper) => wrapper.unmount()))

async function open() {
  const wrapper = mount(ResourceDetailView, { attachTo: document.body, global: { stubs: { RouterLink: true } } })
  mounted.push(wrapper)
  await flushPromises()
  return wrapper
}

describe('battery visit isolation', () => {
  it('restores edit focus on cancel and after an authoritative save refresh', async () => {
    const wrapper = await open()
    const trigger = editButton(wrapper)
    await trigger.trigger('click')
    await flushPromises()
    expect(wrapper.find('[role="dialog"]').attributes('aria-modal')).toBe('true')
    expect(wrapper.find('.modal-panel').text()).toContain('Edit battery')
    expect(document.activeElement).toBe(wrapper.get('#edit-battery-name').element)
    await wrapper.get('#edit-battery-name').setValue('Discarded draft')
    expect(wrapper.get('[role="dialog"] form button[type="submit"]').attributes('disabled')).toBeUndefined()
    await button(wrapper, 'Cancel').trigger('click')
    await flushPromises()
    expect(mocks.update).not.toHaveBeenCalled()
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)
    expect(wrapper.text()).toContain('Current A')
    expect(wrapper.text()).toContain('Pilot, Shared Pilot')
    expect(document.activeElement).toBe(editButton(wrapper).element)

    await editButton(wrapper).trigger('click')
    await flushPromises()
    await wrapper.get('#edit-battery-name').setValue('Saved battery')
    const saved = { ...a, name: 'Saved battery' }
    mocks.update.mockResolvedValueOnce(saved)
    mocks.get.mockResolvedValueOnce(saved)
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(mocks.update).toHaveBeenCalledWith(12, expect.objectContaining({ name: 'Saved battery' }))
    expect(mocks.update.mock.calls[0][1]).not.toHaveProperty('pilotId')
    expect(wrapper.text()).toContain('Saved battery')
    expect(wrapper.find('#edit-battery-name').exists()).toBe(false)
    expect(document.activeElement).toBe(editButton(wrapper).element)
  })

  it('ignores an earlier charge completion after A to B to A while the current detail is loading', async () => {
    const oldCharge = deferred<unknown>()
    mocks.charge.mockReturnValueOnce(oldCharge.promise)
    const wrapper = await open()
    await button(wrapper, 'Record charge').trigger('click')
    await wrapper.get('#charge-capacity').setValue('500')
    await wrapper.get('#cell-voltage-1').setValue('3.7')
    await wrapper.get('.charge-panel form').trigger('submit')
    expect(mocks.charge).toHaveBeenCalledWith(12, expect.anything())

    mocks.charges.mockResolvedValueOnce({ ...page, totalElements: 1, totalPages: 1, content: [{
      id: 33, batteryId: 13, chargedAt: '2025-01-01T10:00:00Z', capacityCharged: 999,
      cellVoltages: [3.7], cellResistances: null,
    }] })
    route.params.id = '13'
    await flushPromises()
    expect(wrapper.text()).toContain('Battery B')
    expect(wrapper.text()).toContain('999 mAh added')
    const currentRead = deferred<typeof a>()
    mocks.get.mockReturnValueOnce(currentRead.promise)
    route.params.id = '12'
    await flushPromises()
    expect(wrapper.find('.detail-back-row .mono').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('RECORD /')
    expect(wrapper.get('[role="status"]').text()).toContain('Loading records')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('Current A')
    expect(wrapper.find('.detail-cell').exists()).toBe(false)
    const readsBeforeCompletion = mocks.get.mock.calls.length
    oldCharge.resolve({})
    await flushPromises()
    expect(mocks.get).toHaveBeenCalledTimes(readsBeforeCompletion)
    expect(wrapper.find('.detail-back-row .mono').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('RECORD /')
    expect(wrapper.get('[role="status"]').text()).toContain('Loading records')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('Current A')
    expect(wrapper.find('.detail-cell').exists()).toBe(false)
    const currentCharges = deferred<typeof page>()
    mocks.charges.mockReturnValueOnce(currentCharges.promise)
    currentRead.resolve({ ...a, cycles: 9, manufacturer: 'Authoritative maker' })
    await flushPromises()
    expect(wrapper.find('.detail-back-row .mono').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('RECORD /')
    expect(wrapper.text()).toContain('Current A')
    expect(wrapper.text()).toContain('Authoritative maker')
    expect(wrapper.text()).toContain('Lifetime cycles9')
    expect(wrapper.text()).toContain('Recorded charge entriesUnknown')
    expect(wrapper.text()).not.toContain('999 mAh added')
    expect(wrapper.findAll('[role="status"]').some((status) => status.text().includes('Loading records'))).toBe(true)
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    expect(button(wrapper, 'Record charge').exists()).toBe(true)
    expect(editButton(wrapper).exists()).toBe(true)
    expect(wrapper.text()).not.toContain('Stale update')
    currentCharges.resolve({ ...page, totalElements: 3 })
    await flushPromises()
    expect(wrapper.text()).toContain('Current A')
    expect(wrapper.text()).toContain('Authoritative maker')
    expect(wrapper.text()).toContain('Lifetime cycles9')
    expect(wrapper.text()).toContain('Recorded charge entries3')
    expect(button(wrapper, 'Record charge').exists()).toBe(true)
    expect(wrapper.find('.charge-panel').exists()).toBe(false)
  })

  it('ignores an earlier edit response after A to B to A', async () => {
    const oldUpdate = deferred<typeof a>()
    mocks.update.mockReturnValueOnce(oldUpdate.promise)
    const wrapper = await open()
    await editButton(wrapper).trigger('click')
    await flushPromises()
    await wrapper.get('#edit-battery-name').setValue('Old draft')
    await wrapper.get('[role="dialog"] form').trigger('submit')
    expect(mocks.update).toHaveBeenCalledWith(12, expect.objectContaining({ name: 'Old draft' }))
    route.params.id = '13'
    await flushPromises()
    route.params.id = '12'
    await flushPromises()
    expect(wrapper.text()).toContain('Current A')
    oldUpdate.resolve({ ...a, name: 'Stale update' })
    await flushPromises()
    expect(wrapper.text()).toContain('Current A')
    expect(wrapper.text()).not.toContain('Stale update')
    expect(editButton(wrapper).exists()).toBe(true)
  })
})
