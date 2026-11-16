import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { nextTick, reactive } from 'vue'
import { ApiError } from '../../api/client'

const mocks = vi.hoisted(() => ({
  correctFlight: vi.fn(),
  getFlight: vi.fn(),
  listFlights: vi.fn(),
  listPilots: vi.fn(),
  listModels: vi.fn(),
  listAirfields: vi.fn(),
  listComments: vi.fn(),
  listAudit: vi.fn(),
  route: { meta: { resource: 'flights' }, params: { id: '10' }, query: { page: '2', pilotId: '5' } },
  role: 'PILOT',
  push: vi.fn(),
}))

vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-router')>()
  return {
    ...actual,
    useRoute: () => route,
    useRouter: () => ({ push: mocks.push, replace: vi.fn() }),
  }
})

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    flights: { correct: mocks.correctFlight, get: mocks.getFlight, list: mocks.listFlights },
    pilots: { list: mocks.listPilots },
    models: { list: mocks.listModels, maintenance: vi.fn() },
    airfields: { list: mocks.listAirfields },
    batteries: { list: vi.fn(), charges: vi.fn() },
    comments: { list: mocks.listComments, add: vi.fn() },
    audit: { list: mocks.listAudit },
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

const route = reactive(mocks.route)
const emptyPage = {
  content: [], totalElements: 0, totalPages: 1, number: 0, size: 20, first: true,
  last: true, empty: true, numberOfElements: 0,
}
const pageOf = <T,>(content: T[], totalPages = 1) => ({
  ...emptyPage, content, totalElements: content.length, totalPages, empty: content.length === 0,
  first: true, last: true, numberOfElements: content.length,
})
const originalFlight = {
  id: 10,
  pilotId: 5,
  modelId: 6,
  airfieldId: 7,
  batteryIds: [8, 9],
  takeoffAt: '2026-01-02T10:00:00Z',
  durationSeconds: 300,
  event: 'Original event',
  modelImageUrl: '/api/models/6/image',
}
const otherFlight = { ...originalFlight, id: 11, pilotId: 99, event: 'Other selected flight' }
const managedPilot = { id: 5, name: 'Managed actual pilot', managerIds: [20] }
const differentManagedPilot = { id: 42, name: 'Different model pilot', managerIds: [20] }
const routerLinkStub = { template: '<a><slot /></a>' }
const mounted: Array<{ unmount: () => void }> = []

function trackedMount() {
  const wrapper = mount(ResourceDetailView, {
    attachTo: document.body,
    global: { stubs: { RouterLink: routerLinkStub } },
  })
  mounted.push(wrapper)
  return wrapper
}

function button(wrapper: ReturnType<typeof trackedMount>, name: string) {
  return wrapper.findAll('button').find((candidate) => candidate.text().includes(name))
}

afterEach(() => {
  mounted.splice(0).forEach((wrapper) => wrapper.unmount())
})

beforeEach(() => {
  route.meta.resource = 'flights'
  route.params.id = '10'
  route.query = { page: '2', pilotId: '5' }
  mocks.role = 'PILOT'
  mocks.push.mockReset()
  mocks.getFlight.mockReset().mockImplementation(async (id: number) => id === 11 ? otherFlight : originalFlight)
  mocks.correctFlight.mockReset().mockResolvedValue({ ...originalFlight, durationSeconds: 420, event: 'Saved event' })
  mocks.listFlights.mockReset().mockResolvedValue(emptyPage)
  mocks.listPilots.mockReset().mockResolvedValue(pageOf([managedPilot]))
  mocks.listModels.mockReset().mockResolvedValue(emptyPage)
  mocks.listAirfields.mockReset().mockResolvedValue(emptyPage)
  mocks.listComments.mockReset().mockResolvedValue(emptyPage)
  mocks.listAudit.mockReset().mockResolvedValue(pageOf([{
    id: 80, action: 'FLIGHT_CORRECTED', summary: 'Flight corrected',
    actorUsername: 'manager-user', createdAt: '2026-01-02T10:10:00Z',
  }]))
})

describe('flight correction detail view', () => {
  it('grants edit only to ADMIN or the manager of the actual pilot, including later pilot pages', async () => {
    mocks.listPilots.mockImplementation(async (page = 0) => page === 0
      ? pageOf([], 2) : pageOf([managedPilot], 2))
    const wrapper = trackedMount()
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenCalledWith(1)
    expect(button(wrapper, 'Edit details')).toBeDefined()

    route.params.id = '11'
    mocks.listPilots.mockResolvedValue(pageOf([differentManagedPilot]))
    await nextTick()
    await flushPromises()
    expect(wrapper.text()).toContain('Other selected flight')
    expect(button(wrapper, 'Edit details')).toBeUndefined()

  })

  it('keeps administrator correction available for any actual pilot', async () => {
    mocks.role = 'ADMIN'
    const wrapper = trackedMount()
    await flushPromises()
    expect(button(wrapper, 'Edit details')).toBeDefined()
  })

  it('submits only editable flight fields, refreshes authoritative flight/audit, preserves register query, and focuses the trigger', async () => {
    let authoritativeFlight = { ...originalFlight }
    mocks.correctFlight.mockImplementation(async (_id: number, request: Record<string, unknown>) => {
      expect(request).toMatchObject({
        pilotId: 5, modelId: 6, airfieldId: 7, batteryIds: [8, 9],
        durationSeconds: 420, event: 'Corrected event',
      })
      authoritativeFlight = {
        ...originalFlight,
        takeoffAt: request.takeoffAt as string,
        durationSeconds: request.durationSeconds as number,
        event: request.event as string,
      }
      return authoritativeFlight
    })
    mocks.getFlight.mockImplementation(async () => authoritativeFlight)
    const wrapper = trackedMount()
    await flushPromises()
    const trigger = button(wrapper, 'Edit details')
    expect(trigger).toBeDefined()
    await trigger!.trigger('click')
    await wrapper.get('#edit-flight-duration').setValue('420')
    await wrapper.get('#edit-flight-event').setValue('Corrected event')
    await wrapper.get('form.form-grid').trigger('submit')
    await flushPromises()

    expect(mocks.correctFlight).toHaveBeenCalledTimes(1)
    expect(mocks.correctFlight.mock.calls[0][0]).toBe(10)
    expect(mocks.getFlight).toHaveBeenCalledTimes(2)
    expect(wrapper.text()).toContain('7m 00s')
    expect(wrapper.text()).toContain('Corrected event')
    expect(wrapper.text()).toContain('Flight Corrected')
    expect(wrapper.text()).toContain('Flight corrected · manager-user')
    expect(document.activeElement).toBe(button(wrapper, 'Edit details')!.element)

    await button(wrapper, 'Back to flights')!.trigger('click')
    expect(mocks.push).toHaveBeenCalledWith({ name: 'flights', query: { page: '2', pilotId: '5' } })
  })

  it('cancels the draft without correction requests and restores focus', async () => {
    const wrapper = trackedMount()
    await flushPromises()
    const trigger = button(wrapper, 'Edit details')!
    await trigger.trigger('click')
    await wrapper.get('#edit-flight-event').setValue('Uncommitted draft')
    await button(wrapper, 'Cancel')!.trigger('click')
    await flushPromises()
    expect(mocks.correctFlight).not.toHaveBeenCalled()
    expect(mocks.getFlight).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('Original event')
    expect(wrapper.text()).not.toContain('Uncommitted draft')
    expect(document.activeElement).toBe(button(wrapper, 'Edit details')!.element)
  })

  it('keeps a failed save draft and error, but removes edit controls after current permission revocation', async () => {
    const wrapper = trackedMount()
    await flushPromises()
    await button(wrapper, 'Edit details')!.trigger('click')
    await wrapper.get('#edit-flight-event').setValue('Draft retained on failure')
    mocks.correctFlight.mockRejectedValueOnce(new ApiError(400, 'Flight correction rejected'))
    await wrapper.get('form.form-grid').trigger('submit')
    await flushPromises()
    expect(wrapper.get('#edit-flight-event').element).toHaveProperty('value', 'Draft retained on failure')
    expect(wrapper.get('[role="alert"]').text()).toContain('Flight correction rejected')
    expect(wrapper.text()).not.toContain('Saved event')

    mocks.correctFlight.mockRejectedValueOnce(new ApiError(403, 'Pilot management access is required'))
    mocks.listPilots.mockResolvedValue(pageOf([]))
    await wrapper.get('form.form-grid').trigger('submit')
    await flushPromises()
    expect(button(wrapper, 'Edit details')).toBeUndefined()
    expect(wrapper.find('#edit-flight-event').exists()).toBe(false)
    expect(wrapper.get('[role="alert"]').text()).toContain('Pilot management access is required')
  })

  it('ignores a deferred save completion and stale error after navigation changes flight identity', async () => {
    let resolveCorrection!: (value: typeof otherFlight) => void
    mocks.correctFlight.mockImplementation(() => new Promise((resolve) => {
      resolveCorrection = resolve
    }))
    const wrapper = trackedMount()
    await flushPromises()
    await button(wrapper, 'Edit details')!.trigger('click')
    await wrapper.get('#edit-flight-event').setValue('Old flight draft')
    await wrapper.get('form.form-grid').trigger('submit')
    expect((button(wrapper, 'Save changes')!.element as HTMLButtonElement).disabled).toBe(true)

    route.params.id = '11'
    await nextTick()
    await flushPromises()
    expect(wrapper.text()).toContain('Other selected flight')
    expect(button(wrapper, 'Edit details')).toBeUndefined()
    resolveCorrection({ ...otherFlight, event: 'Stale response from flight 10' })
    await flushPromises()
    expect(wrapper.text()).toContain('Other selected flight')
    expect(wrapper.text()).not.toContain('Stale response from flight 10')
    expect(wrapper.text()).not.toContain('Old flight draft')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })

  it('ignores a delayed detail-load failure from the previous route', async () => {
    let rejectOldDetail!: (cause: Error) => void
    mocks.getFlight.mockImplementation((id: number) => id === 10
      ? new Promise((_resolve, reject) => { rejectOldDetail = reject })
      : Promise.resolve(otherFlight))
    const wrapper = trackedMount()
    await nextTick()
    route.params.id = '11'
    await nextTick()
    await flushPromises()
    expect(wrapper.text()).toContain('Other selected flight')
    rejectOldDetail(new Error('stale previous-flight load failure'))
    await flushPromises()
    expect(wrapper.text()).toContain('Other selected flight')
    expect(wrapper.text()).not.toContain('stale previous-flight load failure')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })
})
