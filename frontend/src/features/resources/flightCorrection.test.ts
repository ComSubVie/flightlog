import { config, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { nextTick, reactive } from 'vue'

config.global.stubs.Teleport = true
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
  attachmentsList: vi.fn(),
  attachmentsUpload: vi.fn(),
  attachmentsRemove: vi.fn(),
  attachmentsContent: vi.fn(),
  weatherSuggestion: vi.fn(),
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
    pilots: { list: mocks.listPilots, image: vi.fn() },
    models: { list: mocks.listModels, maintenance: vi.fn() },
    airfields: { list: mocks.listAirfields },
    batteries: { list: vi.fn(), charges: vi.fn() },
    comments: { list: mocks.listComments, add: vi.fn() },
    audit: { list: mocks.listAudit },
    attachments: {
      list: mocks.attachmentsList, upload: mocks.attachmentsUpload,
      remove: mocks.attachmentsRemove, content: mocks.attachmentsContent,
    },
    users: { list: vi.fn() },
    weather: { suggestion: mocks.weatherSuggestion },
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
  takeoffLandingCount: 4,
  event: 'Original event',
  modelImageUrl: '/api/models/6/image',
}
const otherFlight = { ...originalFlight, id: 11, pilotId: 99, event: 'Other selected flight' }
const managedPilot = { id: 5, name: 'Managed actual pilot', managerIds: [20], imageUrl: '/api/pilots/5/image' }
const differentManagedPilot = { id: 42, name: 'Different model pilot', managerIds: [20], imageUrl: '/api/pilots/42/image' }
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

function editButton(wrapper: ReturnType<typeof trackedMount>) {
  const trigger = wrapper.find('button[aria-label="Edit details"]')
  return trigger.exists() ? trigger : undefined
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
  mocks.weatherSuggestion.mockReset()
  mocks.listFlights.mockReset().mockResolvedValue(emptyPage)
  mocks.listPilots.mockReset().mockResolvedValue(pageOf([managedPilot]))
  mocks.listModels.mockReset().mockResolvedValue(emptyPage)
  mocks.listAirfields.mockReset().mockResolvedValue(emptyPage)
  mocks.listComments.mockReset().mockResolvedValue(emptyPage)
  mocks.attachmentsList.mockReset().mockResolvedValue(emptyPage)
  mocks.listAudit.mockReset().mockResolvedValue(pageOf([{
    id: 80, action: 'FLIGHT_CORRECTED', summary: 'Flight corrected',
    actorUsername: 'manager-user', createdAt: '2026-01-02T10:10:00Z',
  }]))
})

describe('flight correction detail view', () => {
  it('renders an unspecified legacy connection mode on a saved flight', async () => {
    const wrapper = trackedMount()
    await flushPromises()
    const mode = wrapper.findAll('.detail-cell').find((field) => field.text().startsWith('Connection mode'))
    expect(mode?.text()).toContain('Unspecified (legacy)')
  })

  it('grants edit only to ADMIN or the manager of the actual pilot, including later pilot pages', async () => {
    mocks.listPilots.mockImplementation(async (page = 0) => page === 0
      ? pageOf([], 2) : pageOf([managedPilot], 2))
    const wrapper = trackedMount()
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenCalledWith(1)
    expect(editButton(wrapper)).toBeDefined()

    route.params.id = '11'
    mocks.listPilots.mockResolvedValue(pageOf([differentManagedPilot]))
    await nextTick()
    await flushPromises()
    expect(wrapper.text()).toContain('Other selected flight')
    expect(editButton(wrapper)).toBeUndefined()

  })

  it('keeps administrator correction available for any actual pilot', async () => {
    mocks.role = 'ADMIN'
    const wrapper = trackedMount()
    await flushPromises()
    expect(editButton(wrapper)).toBeDefined()
  })

  it('keeps VIEWER and managers of a different model pilot read-only on the actual flight', async () => {
    const wrapper = trackedMount()
    await flushPromises()
    expect(editButton(wrapper)).toBeDefined()

    mocks.role = 'PILOT'
    mocks.listPilots.mockResolvedValue(pageOf([differentManagedPilot]))
    route.params.id = '11'
    await nextTick()
    await flushPromises()
    expect(wrapper.text()).toContain('Other selected flight')
    expect(editButton(wrapper)).toBeUndefined()

    mocks.role = 'VIEWER'
    route.params.id = '10'
    await nextTick()
    await flushPromises()
    expect(wrapper.text()).toContain('Original event')
    expect(editButton(wrapper)).toBeUndefined()
  })

  it('submits only editable flight fields, refreshes authoritative flight/audit, preserves register query, and focuses the trigger', async () => {
    let authoritativeFlight: Record<string, unknown> = { ...originalFlight }
    const correctedTakeoffInput = '2026-03-04T11:15'
    const correctedTakeoffAt = new Date(correctedTakeoffInput).toISOString()
    mocks.correctFlight.mockImplementation(async (_id: number, request: Record<string, unknown>) => {
      expect(request).toEqual({
        pilotId: 5, airfieldId: 7, modelId: 6, batteryIds: [8, 9],
        takeoffAt: correctedTakeoffAt, durationSeconds: 420, event: 'Corrected event',
        takeoffLandingCount: 6, batteryConnectionMode: null,
        purpose: null, weather: null, temperatureCelsius: null, windSpeedKmh: null, windGustKmh: null,
        windDirectionDegrees: null, airPressureHpa: null, humidityPercent: null, sunDurationSeconds: null,
        weatherCategory: 'CLOUDY', energyUsedWh: null, fuelUsedMl: null, motorRunTimeSeconds: null,
      })

      authoritativeFlight = {
        ...originalFlight,
        takeoffAt: request.takeoffAt as string,
        durationSeconds: request.durationSeconds as number,
        takeoffLandingCount: request.takeoffLandingCount as number,
        event: request.event as string,
        weatherCategory: request.weatherCategory as 'CLOUDY',
      }
      return authoritativeFlight
    })
    mocks.getFlight.mockImplementation(async () => authoritativeFlight)
    const wrapper = trackedMount()
    await flushPromises()
    const trigger = editButton(wrapper)
    expect(trigger).toBeDefined()
    await trigger!.trigger('click')
    await flushPromises()
    expect(document.activeElement?.id).toBe('edit-flight-takeoff')
    await wrapper.get('#edit-flight-takeoff').setValue(correctedTakeoffInput)
    await wrapper.get('#edit-flight-duration').setValue('420')
    await wrapper.get('#edit-flight-takeoff-landing-count').setValue('6')
    await wrapper.get('#edit-flight-event').setValue('Corrected event')
    const categorySelect = wrapper.get('#edit-flight-weather-category')
    expect(categorySelect.findAll('option').map((option) => [
      option.text(), (option.element as HTMLOptionElement).value,
    ])).toEqual([
      ['Not recorded', ''],
      ['Sunny', 'SUNNY'],
      ['Cloudy', 'CLOUDY'],
      ['Very cloudy', 'VERY_CLOUDY'],
      ['Fog', 'FOG'],
    ])
    await categorySelect.setValue('CLOUDY')
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()

    expect(mocks.correctFlight).toHaveBeenCalledTimes(1)
    expect(mocks.correctFlight.mock.calls[0][0]).toBe(10)
    expect(mocks.correctFlight.mock.calls[0][1].takeoffAt).toBe(correctedTakeoffAt)
    expect(mocks.getFlight).toHaveBeenCalledTimes(2)
    expect(authoritativeFlight).toMatchObject({
      id: originalFlight.id, takeoffAt: correctedTakeoffAt, durationSeconds: 420, event: 'Corrected event',
      takeoffLandingCount: 6, weatherCategory: 'CLOUDY',
    })
    expect(wrapper.text()).toContain('7m 00s')
    expect(wrapper.text()).toContain('Corrected event')
    expect(wrapper.text()).toContain(new Intl.DateTimeFormat('en', {
      dateStyle: 'medium', timeStyle: 'short',
    }).format(new Date(correctedTakeoffAt)))
    expect(wrapper.text()).toContain('Flight Corrected')
    expect(wrapper.text()).toContain('Flight corrected · manager-user')
    expect(wrapper.text()).toContain('6 each')
    expect(document.activeElement).toBe(editButton(wrapper)!.element)

    await button(wrapper, 'Back to flights')!.trigger('click')
    expect(mocks.push).toHaveBeenCalledWith({ name: 'flights', query: { page: '2', pilotId: '5' } })
  })

  it('preserves shared battery ids when correcting other flight fields', async () => {
    const wrapper = trackedMount()
    await flushPromises()
    await editButton(wrapper)!.trigger('click')
    await flushPromises()
    await wrapper.get('#edit-flight-event').setValue('Shared battery correction')
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(mocks.correctFlight).toHaveBeenCalledWith(10, expect.objectContaining({
      pilotId: 5, airfieldId: 7, modelId: 6, batteryIds: [8, 9], event: 'Shared battery correction',
    }))
  })

  it('labels a redacted airfield accessibly and preserves the hidden relationship during correction', async () => {
    const hiddenFlight = { ...originalFlight, airfieldId: null }
    mocks.getFlight.mockResolvedValue(hiddenFlight)
    mocks.correctFlight.mockResolvedValue({ ...hiddenFlight, event: 'Corrected without airfield access' })
    const wrapper = trackedMount()
    await flushPromises()
    const airfieldField = wrapper.findAll('.detail-cell')
      .find((field) => field.text().startsWith('Airfield'))
    expect(airfieldField?.text()).toContain('Hidden airfield')
    expect(wrapper.text()).not.toContain('Airfield #null')
    expect(wrapper.find('a[href*="airfield"]').exists()).toBe(false)
    await editButton(wrapper)?.trigger('click')
    await flushPromises()
    await wrapper.get('#edit-flight-event').setValue('Corrected without airfield access')
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(mocks.correctFlight).toHaveBeenCalledWith(10, expect.objectContaining({
      pilotId: 5, airfieldId: null, modelId: 6, batteryIds: [8, 9],
    }))
    expect(wrapper.text()).toContain('Hidden airfield')
  })

  it('initializes the correction count and treats a count-only change as a saveable correction', async () => {
    const wrapper = trackedMount()
    await flushPromises()
    await editButton(wrapper)!.trigger('click')
    await flushPromises()
    expect(wrapper.get('#edit-flight-takeoff-landing-count').element).toHaveProperty('value', '4')
    await wrapper.get('#edit-flight-takeoff-landing-count').setValue('8')
    expect((button(wrapper, 'Save changes')!.element as HTMLButtonElement).disabled).toBe(false)
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()

    expect(mocks.correctFlight).toHaveBeenCalledTimes(1)
    expect(mocks.correctFlight.mock.calls[0][1].takeoffLandingCount).toBe(8)
  })

  it('preserves an explicit saved connection mode through an unrelated correction and reopened detail', async () => {
    let authoritativeFlight = { ...originalFlight, batteryConnectionMode: 'PARALLEL' as const }
    mocks.getFlight.mockImplementation(async (id: number) => id === 10 ? authoritativeFlight : otherFlight)
    mocks.correctFlight.mockImplementation(async (_id: number, request: Record<string, unknown>) => {
      expect(request).toMatchObject({
        pilotId: 5, airfieldId: 7, modelId: 6, batteryIds: [8, 9],
        durationSeconds: 420, event: 'Unrelated correction', batteryConnectionMode: 'PARALLEL',
      })
      authoritativeFlight = {
        ...authoritativeFlight,
        durationSeconds: request.durationSeconds as number,
        event: request.event as string,
        batteryConnectionMode: request.batteryConnectionMode as 'PARALLEL',
      }
      return authoritativeFlight
    })
    const wrapper = trackedMount()
    await flushPromises()
    expect(wrapper.findAll('.detail-cell')
      .find((field) => field.text().startsWith('Connection mode'))?.text()).toMatch(/parallel/iu)

    await editButton(wrapper)!.trigger('click')
    await flushPromises()
    await wrapper.get('#edit-flight-duration').setValue('420')
    await wrapper.get('#edit-flight-event').setValue('Unrelated correction')
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()

    expect(mocks.correctFlight).toHaveBeenCalledTimes(1)
    expect(mocks.correctFlight.mock.calls[0][1].batteryConnectionMode).toBe('PARALLEL')
    expect(wrapper.text()).toContain('Unrelated correction')
    expect(wrapper.findAll('.detail-cell')
      .find((field) => field.text().startsWith('Connection mode'))?.text()).toMatch(/parallel/iu)

    route.params.id = '11'
    await nextTick()
    await flushPromises()
    route.params.id = '10'
    await nextTick()
    await flushPromises()
    expect(wrapper.text()).toContain('Unrelated correction')
    expect(wrapper.findAll('.detail-cell')
      .find((field) => field.text().startsWith('Connection mode'))?.text()).toMatch(/parallel/iu)
  })

  it('cancels the draft without correction requests and restores focus', async () => {
    const wrapper = trackedMount()
    await flushPromises()
    const trigger = editButton(wrapper)!
    await trigger.trigger('click')
    await flushPromises()
    expect(document.activeElement?.id).toBe('edit-flight-takeoff')
    expect((button(wrapper, 'Save changes')!.element as HTMLButtonElement).disabled).toBe(true)
    await wrapper.get('#edit-flight-event').setValue('Uncommitted draft')
    expect((button(wrapper, 'Save changes')!.element as HTMLButtonElement).disabled).toBe(false)
    const requestsBeforeCancel = [
      mocks.correctFlight.mock.calls.length,
      mocks.getFlight.mock.calls.length,
      mocks.listFlights.mock.calls.length,
      mocks.listPilots.mock.calls.length,
      mocks.listModels.mock.calls.length,
      mocks.listAirfields.mock.calls.length,
      mocks.listComments.mock.calls.length,
      mocks.listAudit.mock.calls.length,
    ]
    await button(wrapper, 'Cancel')!.trigger('click')
    await flushPromises()
    expect([
      mocks.correctFlight.mock.calls.length,
      mocks.getFlight.mock.calls.length,
      mocks.listFlights.mock.calls.length,
      mocks.listPilots.mock.calls.length,
      mocks.listModels.mock.calls.length,
      mocks.listAirfields.mock.calls.length,
      mocks.listComments.mock.calls.length,
      mocks.listAudit.mock.calls.length,
    ]).toEqual(requestsBeforeCancel)
    expect(wrapper.text()).toContain('Original event')
    expect(wrapper.text()).not.toContain('Uncommitted draft')
    expect(document.activeElement).toBe(editButton(wrapper)!.element)
  })

  it('keeps a failed save draft and error, but removes edit controls after current permission revocation', async () => {
    const wrapper = trackedMount()
    await flushPromises()
    await editButton(wrapper)!.trigger('click')
    await flushPromises()
    await wrapper.get('#edit-flight-event').setValue('Draft retained on failure')
    await wrapper.get('#edit-flight-takeoff-landing-count').setValue('7')
    mocks.correctFlight.mockRejectedValueOnce(new ApiError(400, 'Flight correction rejected'))
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(wrapper.get('#edit-flight-event').element).toHaveProperty('value', 'Draft retained on failure')
    expect(wrapper.get('#edit-flight-takeoff-landing-count').element).toHaveProperty('value', '7')
    expect(wrapper.get('[role="alert"]').text()).toContain('Flight correction rejected')
    expect(wrapper.text()).not.toContain('Saved event')

    mocks.correctFlight.mockRejectedValueOnce(new ApiError(403, 'Pilot management access is required'))
    mocks.listPilots.mockResolvedValue(pageOf([]))
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(mocks.correctFlight.mock.calls[1][1]).toMatchObject({
      pilotId: originalFlight.pilotId,
      modelId: originalFlight.modelId,
      airfieldId: originalFlight.airfieldId,
      batteryIds: originalFlight.batteryIds,
      takeoffLandingCount: 7,
      durationSeconds: originalFlight.durationSeconds,
      event: 'Draft retained on failure',
    })
    expect(editButton(wrapper)).toBeUndefined()
    expect(wrapper.find('#edit-flight-event').exists()).toBe(false)
    expect(wrapper.get('[role="alert"]').text()).toContain('Pilot management access is required')
    expect(wrapper.text()).toContain('Original event')
    expect(wrapper.text()).not.toContain('Saved event')
  })

  it('ignores a deferred save completion and stale error after navigation changes flight identity', async () => {
    let resolveCorrection!: (value: typeof otherFlight) => void
    mocks.correctFlight.mockImplementation(() => new Promise((resolve) => {
      resolveCorrection = resolve
    }))
    const wrapper = trackedMount()
    await flushPromises()
    await editButton(wrapper)!.trigger('click')
    await flushPromises()
    await wrapper.get('#edit-flight-event').setValue('Old flight draft')
    await wrapper.get('[role="dialog"] form').trigger('submit')
    expect((button(wrapper, 'Save changes')!.element as HTMLButtonElement).disabled).toBe(true)
    await wrapper.get('[role="dialog"] form').trigger('submit')
    expect(mocks.correctFlight).toHaveBeenCalledTimes(1)

    route.params.id = '11'
    await nextTick()
    await flushPromises()
    expect(wrapper.text()).toContain('Other selected flight')
    expect(editButton(wrapper)).toBeUndefined()
    resolveCorrection({ ...otherFlight, event: 'Stale response from flight 10' })
    await flushPromises()
    expect(wrapper.text()).toContain('Other selected flight')
    expect(wrapper.text()).not.toContain('Stale response from flight 10')
    expect(wrapper.text()).not.toContain('Old flight draft')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })

  it('keeps current flight reads authoritative while an old save completes', async () => {
    let resolveCorrection!: (value: typeof originalFlight) => void
    let resolveCurrentFlight!: (value: typeof otherFlight) => void
    let markCurrentReadStarted!: () => void
    const currentReadStarted = new Promise<void>((resolve) => {
      markCurrentReadStarted = resolve
    })
    mocks.getFlight.mockImplementation((id: number) => id === 10
      ? Promise.resolve(originalFlight)
      : new Promise((resolve) => {
        resolveCurrentFlight = resolve
        markCurrentReadStarted()
      }))
    mocks.correctFlight.mockImplementation(() => new Promise((resolve) => {
      resolveCorrection = resolve
    }))
    const wrapper = trackedMount()
    await flushPromises()
    await editButton(wrapper)!.trigger('click')
    await flushPromises()
    await wrapper.get('#edit-flight-event').setValue('Stale save result')
    await wrapper.get('[role="dialog"] form').trigger('submit')

    route.params.id = '11'
    await nextTick()
    await currentReadStarted
    resolveCorrection({ ...originalFlight, event: 'Stale save result' })
    await flushPromises()
    expect(wrapper.text()).toContain('Loading records')
    expect(wrapper.text()).not.toContain('Stale save result')

    resolveCurrentFlight(otherFlight)
    await flushPromises()
    expect(wrapper.text()).toContain('Other selected flight')
    expect(wrapper.text()).not.toContain('Stale save result')
    expect(editButton(wrapper)).toBeUndefined()
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })

  it('returns to the actual deferred flight and reads authoritative values and current permission', async () => {
    let resolveCorrection!: (value: typeof originalFlight) => void
    let saved = false
    const authoritativeSavedFlight = {
      ...originalFlight, takeoffAt: '2026-03-05T12:30:00Z',
      durationSeconds: 487, event: 'Deferred flight saved authoritatively',
    }
    mocks.getFlight.mockImplementation((id: number) => id === 11
      ? Promise.resolve(otherFlight)
      : Promise.resolve(saved ? authoritativeSavedFlight : originalFlight))
    mocks.correctFlight.mockImplementation(() => new Promise((resolve) => {
      resolveCorrection = resolve
    }))
    const wrapper = trackedMount()
    await flushPromises()
    await editButton(wrapper)!.trigger('click')
    await flushPromises()
    await wrapper.get('#edit-flight-duration').setValue('487')
    await wrapper.get('#edit-flight-event').setValue('Deferred flight saved authoritatively')
    await wrapper.get('[role="dialog"] form').trigger('submit')

    route.params.id = '11'
    await nextTick()
    await flushPromises()
    expect(wrapper.text()).toContain('Other selected flight')
    expect(editButton(wrapper)).toBeUndefined()
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)

    saved = true
    resolveCorrection(authoritativeSavedFlight)
    await flushPromises()
    expect(wrapper.text()).toContain('Other selected flight')
    expect(wrapper.text()).not.toContain('Deferred flight saved authoritatively')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)

    route.params.id = '10'
    await nextTick()
    await flushPromises()
    expect(mocks.getFlight).toHaveBeenCalledWith(10)
    expect(wrapper.text()).toContain('Deferred flight saved authoritatively')
    expect(wrapper.text()).toContain('8m 07s')
    expect(wrapper.text()).toContain('Flight corrected · manager-user')
    expect(editButton(wrapper)).toBeDefined()
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })

  it('ignores a stale authorization error after navigation during a deferred save', async () => {
    let rejectCorrection!: (cause: Error) => void
    mocks.correctFlight.mockImplementation(() => new Promise((_resolve, reject) => {
      rejectCorrection = reject
    }))
    const wrapper = trackedMount()
    await flushPromises()
    await editButton(wrapper)!.trigger('click')
    await flushPromises()
    await wrapper.get('#edit-flight-event').setValue('Stale authorization draft')
    await wrapper.get('[role="dialog"] form').trigger('submit')

    route.params.id = '11'
    await nextTick()
    await flushPromises()
    rejectCorrection(new ApiError(403, 'Stale authorization failure'))
    await flushPromises()

    expect(wrapper.text()).toContain('Other selected flight')
    expect(editButton(wrapper)).toBeUndefined()
    expect(wrapper.text()).not.toContain('Stale authorization failure')
    expect(wrapper.text()).not.toContain('Stale authorization draft')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })

  it('ignores a deferred authoritative reload after a successful save and navigation', async () => {
    let resolveReload!: (value: typeof originalFlight) => void
    let markReloadStarted!: () => void
    const reloadStarted = new Promise<void>((resolve) => {
      markReloadStarted = resolve
    })
    let detailReads = 0
    mocks.correctFlight.mockResolvedValue({ ...originalFlight, event: 'Saved before deferred reload' })
    mocks.getFlight.mockImplementation(async (id: number) => {
      if (id !== 10) return otherFlight
      detailReads++
      if (detailReads === 2) {
        markReloadStarted()
        return new Promise((resolve) => {
          resolveReload = resolve
        })
      }
      return originalFlight
    })
    const wrapper = trackedMount()
    await flushPromises()
    await editButton(wrapper)!.trigger('click')
    await flushPromises()
    await wrapper.get('#edit-flight-event').setValue('Saved before deferred reload')
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await reloadStarted

    route.params.id = '11'
    await nextTick()
    await flushPromises()
    resolveReload({ ...originalFlight, event: 'Stale reload response' })
    await flushPromises()

    expect(wrapper.text()).toContain('Other selected flight')
    expect(wrapper.text()).not.toContain('Stale reload response')
    expect(editButton(wrapper)).toBeUndefined()
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })

  it('ignores a delayed pilot-prerequisite page after navigation to another flight', async () => {
    let resolvePilots!: (value: ReturnType<typeof pageOf<typeof managedPilot>>) => void
    let markPilotReadStarted!: () => void
    const pilotReadStarted = new Promise<void>((resolve) => {
      markPilotReadStarted = resolve
    })
    mocks.getFlight.mockImplementation(async (id: number) => id === 11 ? otherFlight : originalFlight)
    mocks.listPilots.mockImplementationOnce(() => new Promise((resolve) => {
      resolvePilots = resolve
      markPilotReadStarted()
    }))
    const wrapper = trackedMount()
    await pilotReadStarted
    route.params.id = '11'
    await nextTick()
    await flushPromises()
    expect(wrapper.text()).toContain('Other selected flight')
    expect(editButton(wrapper)).toBeUndefined()
    resolvePilots(pageOf([managedPilot]))
    await flushPromises()
    expect(wrapper.text()).toContain('Other selected flight')
    expect(editButton(wrapper)).toBeUndefined()
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })

  it('keeps the selected flight loading while a previous visit prerequisite completes', async () => {
    let resolvePreviousPilots!: (value: ReturnType<typeof pageOf<typeof managedPilot>>) => void
    let markPreviousPilotReadStarted!: () => void
    const previousPilotReadStarted = new Promise<void>((resolve) => {
      markPreviousPilotReadStarted = resolve
    })
    let resolveCurrentFlight!: (value: typeof otherFlight) => void
    let markCurrentFlightReadStarted!: () => void
    const currentFlightReadStarted = new Promise<void>((resolve) => {
      markCurrentFlightReadStarted = resolve
    })
    mocks.getFlight.mockImplementation((id: number) => id === 11
      ? new Promise((resolve) => {
        resolveCurrentFlight = resolve
        markCurrentFlightReadStarted()
      })
      : Promise.resolve(originalFlight))
    mocks.listPilots.mockImplementationOnce(() => new Promise((resolve) => {
      resolvePreviousPilots = resolve
      markPreviousPilotReadStarted()
    }))
    const wrapper = trackedMount()
    await previousPilotReadStarted

    route.params.id = '11'
    await nextTick()
    await currentFlightReadStarted
    expect(wrapper.get('[role="status"]').text()).toContain('Loading records')

    resolvePreviousPilots(pageOf([managedPilot]))
    await flushPromises()
    expect(wrapper.get('[role="status"]').text()).toContain('Loading records')

    resolveCurrentFlight(otherFlight)
    await flushPromises()
    expect(wrapper.find('[role="status"]').exists()).toBe(false)
    expect(wrapper.text()).toContain('Other selected flight')
    expect(editButton(wrapper)).toBeUndefined()
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })

  it('ignores a previous flight-detail visit after an A to B to A return', async () => {
    let resolveFirstA!: (value: typeof originalFlight) => void
    let detailReads = 0
    const currentA = { ...originalFlight, durationSeconds: 960, event: 'Current A visit' }
    mocks.getFlight.mockImplementation((id: number) => {
      if (id === 11) return Promise.resolve(otherFlight)
      detailReads++
      return detailReads === 1
        ? new Promise((resolve) => { resolveFirstA = resolve })
        : Promise.resolve(currentA)
    })
    const wrapper = trackedMount()
    await nextTick()
    expect(detailReads).toBe(1)

    route.params.id = '11'
    await nextTick()
    await flushPromises()
    expect(wrapper.text()).toContain('Other selected flight')

    route.params.id = '10'
    await nextTick()
    await flushPromises()
    expect(wrapper.text()).toContain('Current A visit')
    expect(wrapper.text()).toContain('16m 00s')

    resolveFirstA({ ...originalFlight, event: 'Stale previous A visit' })
    await flushPromises()
    expect(wrapper.text()).toContain('Current A visit')
    expect(wrapper.text()).not.toContain('Stale previous A visit')
    expect(wrapper.text()).toContain('16m 00s')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })

  it('ignores a deferred prerequisite result from the prior A visit after returning from B', async () => {
    let resolveFirstPilotPage!: (value: ReturnType<typeof pageOf<typeof managedPilot>>) => void
    let pilotReads = 0
    mocks.listPilots.mockImplementation(() => {
      pilotReads++
      return pilotReads === 1
        ? new Promise((resolve) => { resolveFirstPilotPage = resolve })
        : Promise.resolve(pageOf([]))
    })
    const wrapper = trackedMount()
    await nextTick()
    expect(pilotReads).toBe(1)

    route.params.id = '11'
    await nextTick()
    await flushPromises()
    expect(wrapper.text()).toContain('Other selected flight')

    route.params.id = '10'
    await nextTick()
    await flushPromises()
    expect(wrapper.text()).toContain('Original event')
    expect(editButton(wrapper)).toBeUndefined()

    resolveFirstPilotPage(pageOf([managedPilot]))
    await flushPromises()
    expect(editButton(wrapper)).toBeUndefined()
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })

  it('ignores a late audit failure from the prior A visit after a current A audit succeeds', async () => {
    let rejectFirstAudit!: (cause: Error) => void
    let markFirstAuditStarted!: () => void
    const firstAuditStarted = new Promise<void>((resolve) => { markFirstAuditStarted = resolve })
    let auditReads = 0
    mocks.listAudit.mockImplementation(() => {
      auditReads++
      if (auditReads === 1) {
        markFirstAuditStarted()
        return new Promise((_resolve, reject) => { rejectFirstAudit = reject })
      }
      return Promise.resolve(pageOf([{
        id: 81, action: 'FLIGHT_CORRECTED', summary: 'Current visit audit',
        actorUsername: 'current-visit-manager', createdAt: '2026-01-03T10:10:00Z',
      }]))
    })
    const wrapper = trackedMount()
    await firstAuditStarted

    route.params.id = '11'
    await nextTick()
    await flushPromises()
    route.params.id = '10'
    await nextTick()
    await flushPromises()
    expect(wrapper.text()).toContain('Current visit audit')
    expect(wrapper.text()).toContain('current-visit-manager')

    rejectFirstAudit(new ApiError(500, 'Stale previous visit audit failure'))
    await flushPromises()
    expect(wrapper.text()).toContain('Current visit audit')
    expect(wrapper.text()).toContain('current-visit-manager')
    expect(wrapper.text()).not.toContain('Stale previous visit audit failure')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })

  it('ignores a late audit result from the prior A visit after the current A audit succeeds', async () => {
    let resolveFirstAudit!: (value: ReturnType<typeof pageOf>) => void
    let markFirstAuditStarted!: () => void
    const firstAuditStarted = new Promise<void>((resolve) => { markFirstAuditStarted = resolve })
    let auditReads = 0
    mocks.listAudit.mockImplementation(() => {
      auditReads++
      if (auditReads === 1) {
        markFirstAuditStarted()
        return new Promise((resolve) => { resolveFirstAudit = resolve })
      }
      return Promise.resolve(pageOf([{
        id: 82, action: 'FLIGHT_CORRECTED', summary: 'Current visit audit result',
        actorUsername: 'current-visit-manager', createdAt: '2026-01-03T10:10:00Z',
      }]))
    })
    const wrapper = trackedMount()
    await firstAuditStarted

    route.params.id = '11'
    await nextTick()
    await flushPromises()
    route.params.id = '10'
    await nextTick()
    await flushPromises()
    expect(wrapper.text()).toContain('Current visit audit result')

    resolveFirstAudit(pageOf([{
      id: 83, action: 'FLIGHT_CORRECTED', summary: 'Stale previous visit audit result',
      actorUsername: 'stale-visit-manager', createdAt: '2026-01-02T10:10:00Z',
    }]))
    await flushPromises()
    expect(wrapper.text()).toContain('Current visit audit result')
    expect(wrapper.text()).toContain('current-visit-manager')
    expect(wrapper.text()).not.toContain('Stale previous visit audit result')
    expect(wrapper.text()).not.toContain('stale-visit-manager')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })

  it('ignores a previous post-save reload when that flight is revisited before it resolves', async () => {
    let resolveOldReload!: (value: typeof originalFlight) => void
    let markReloadStarted!: () => void
    const reloadStarted = new Promise<void>((resolve) => { markReloadStarted = resolve })
    let detailReads = 0
    const returnedA = { ...originalFlight, durationSeconds: 777, event: 'Returned A authoritative state' }
    mocks.correctFlight.mockResolvedValue({ ...originalFlight, durationSeconds: 420, event: 'Saved before reload' })
    mocks.getFlight.mockImplementation((id: number) => {
      if (id === 11) return Promise.resolve(otherFlight)
      detailReads++
      if (detailReads === 2) {
        markReloadStarted()
        return new Promise((resolve) => { resolveOldReload = resolve })
      }
      return Promise.resolve(detailReads === 1 ? originalFlight : returnedA)
    })
    const wrapper = trackedMount()
    await flushPromises()
    await editButton(wrapper)!.trigger('click')
    await flushPromises()
    await wrapper.get('#edit-flight-duration').setValue('420')
    await wrapper.get('#edit-flight-event').setValue('Saved before reload')
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await reloadStarted

    route.params.id = '11'
    await nextTick()
    await flushPromises()
    route.params.id = '10'
    await nextTick()
    await flushPromises()
    expect(wrapper.text()).toContain('Returned A authoritative state')
    expect(wrapper.text()).toContain('12m 57s')

    resolveOldReload({ ...originalFlight, durationSeconds: 999, event: 'Stale post-save reload' })
    await flushPromises()
    expect(wrapper.text()).toContain('Returned A authoritative state')
    expect(wrapper.text()).not.toContain('Stale post-save reload')
    expect(wrapper.text()).toContain('12m 57s')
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
  it('shows the weather suggestion action in the Edit flight dialog for a managing pilot', async () => {
    const wrapper = trackedMount()
    await flushPromises()
    await editButton(wrapper)!.trigger('click')
    await flushPromises()
    expect(wrapper.findAll('button').some((item) => item.text() === 'Use weather suggestion')).toBe(true)
    expect(wrapper.get('.modal-panel[role="dialog"]').text()).toContain('Edit flight')
  })

  it('fills only the seven weather measurement dialog fields, keeps the draft, and saves overwritten values', async () => {
    const contextFlight = {
      ...originalFlight,
      weather: 'Clear skies', temperatureCelsius: 10, windSpeedKmh: 2, windGustKmh: 3,
      windDirectionDegrees: 4, airPressureHpa: 1000.5, humidityPercent: 50.5, sunDurationSeconds: 60,
      purpose: 'TRAINING', energyUsedWh: 45.5,
    }
    mocks.getFlight.mockResolvedValue(contextFlight)
    mocks.correctFlight.mockImplementation(async (_id: number, request: Record<string, unknown>) => ({
      ...contextFlight, ...request, id: contextFlight.id,
    }))
    mocks.weatherSuggestion.mockResolvedValueOnce({
      available: true, stationName: 'Station One', observedAt: '2026-01-02T10:00:00+00:00',
      temperatureCelsius: 12.3, windSpeedKmh: 4.1, windGustKmh: null, windDirectionDegrees: 0,
      airPressureHpa: 1013.3, humidityPercent: 55.6, sunDurationSeconds: 124,
    })
    const wrapper = trackedMount()
    await flushPromises()
    await editButton(wrapper)!.trigger('click')
    await flushPromises()
    const takeoffValue = (wrapper.get('#edit-flight-takeoff').element as HTMLInputElement).value
    await wrapper.findAll('button').find((item) => item.text() === 'Use weather suggestion')!.trigger('click')
    await flushPromises()

    expect(mocks.weatherSuggestion).toHaveBeenCalledTimes(1)
    expect(mocks.weatherSuggestion).toHaveBeenCalledWith({
      airfieldId: 7, takeoffAt: new Date(takeoffValue).toISOString(),
    })
    expect((wrapper.get('#edit-flight-temperature').element as HTMLInputElement).value).toBe('12.3')
    expect((wrapper.get('#edit-flight-wind-speed').element as HTMLInputElement).value).toBe('4.1')
    expect((wrapper.get('#edit-flight-wind-gust').element as HTMLInputElement).value).toBe('')
    expect((wrapper.get('#edit-flight-wind-direction').element as HTMLInputElement).value).toBe('0')
    expect((wrapper.get('#edit-flight-air-pressure').element as HTMLInputElement).value).toBe('1013.3')
    expect((wrapper.get('#edit-flight-humidity').element as HTMLInputElement).value).toBe('55.6')
    expect((wrapper.get('#edit-flight-sun-duration').element as HTMLInputElement).value).toBe('124')
    expect((wrapper.get('#edit-flight-weather').element as HTMLInputElement).value).toBe('Clear skies')
    expect((wrapper.get('#edit-flight-event').element as HTMLTextAreaElement).value).toBe('Original event')
    expect((wrapper.get('#edit-flight-purpose').element as HTMLSelectElement).value).toBe('TRAINING')
    expect((wrapper.get('#edit-flight-energy-used').element as HTMLInputElement).value).toBe('45.5')
    expect(wrapper.text()).toContain('Weather suggestion from Station One. You can edit the values before saving.')
    expect(document.activeElement).toBe(
      wrapper.findAll('button').find((item) => item.text() === 'Use weather suggestion')!.element,
    )

    await wrapper.get('#edit-flight-temperature').setValue('15.5')
    await wrapper.get('#edit-flight-wind-speed').setValue('5')
    await wrapper.get('#edit-flight-air-pressure').setValue('999.9')
    await wrapper.get('#edit-flight-humidity').setValue('')
    await wrapper.get('#edit-flight-sun-duration').setValue('90')
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(mocks.correctFlight).toHaveBeenCalledTimes(1)
    expect(mocks.correctFlight.mock.calls[0][1]).toMatchObject({
      weather: 'Clear skies', temperatureCelsius: 15.5, windSpeedKmh: 5, windGustKmh: null,
      windDirectionDegrees: 0, airPressureHpa: 999.9, humidityPercent: null, sunDurationSeconds: 90,
      purpose: 'TRAINING', energyUsedWh: 45.5,
    })
  })

  it('sends no dialog suggestion request when the flight has no readable airfield or takeoff time', async () => {
    mocks.getFlight.mockResolvedValue({ ...originalFlight, airfieldId: null })
    const hidden = trackedMount()
    await flushPromises()
    await editButton(hidden)!.trigger('click')
    await flushPromises()
    await hidden.findAll('button').find((item) => item.text() === 'Use weather suggestion')!.trigger('click')
    await flushPromises()
    expect(mocks.weatherSuggestion).not.toHaveBeenCalled()
    expect(hidden.text()).toContain('Select an airfield and takeoff time first.')
    hidden.unmount()
    mounted.splice(mounted.indexOf(hidden), 1)

    mocks.getFlight.mockResolvedValue(originalFlight)
    const noTakeoff = trackedMount()
    await flushPromises()
    await editButton(noTakeoff)!.trigger('click')
    await flushPromises()
    await noTakeoff.get('#edit-flight-takeoff').setValue('')
    await noTakeoff.findAll('button').find((item) => item.text() === 'Use weather suggestion')!.trigger('click')
    await flushPromises()
    expect(mocks.weatherSuggestion).not.toHaveBeenCalled()
    expect(noTakeoff.text()).toContain('Select an airfield and takeoff time first.')
  })

  it('disables the dialog suggestion button while pending and ignores stale responses after a draft or target change', async () => {
    let resolveSuggestion!: (value: Record<string, unknown>) => void
    mocks.weatherSuggestion.mockImplementationOnce(() => new Promise((resolve) => {
      resolveSuggestion = resolve
    }))
    const wrapper = trackedMount()
    await flushPromises()
    await editButton(wrapper)!.trigger('click')
    await flushPromises()
    const suggestionButton = () => wrapper.findAll('button')
      .find((item) => item.text() === 'Use weather suggestion')!
    await suggestionButton().trigger('click')
    await flushPromises()
    expect((suggestionButton().element as HTMLButtonElement).disabled).toBe(true)
    await wrapper.get('#edit-flight-event').setValue('Edited while weather pending')
    expect((suggestionButton().element as HTMLButtonElement).disabled).toBe(true)
    await wrapper.get('#edit-flight-takeoff').setValue('2026-01-03T10:00')
    resolveSuggestion({
      available: true, stationName: 'Station One', observedAt: '2026-01-02T10:00:00+00:00',
      temperatureCelsius: 12.3, windSpeedKmh: 4.1, windGustKmh: 4, windDirectionDegrees: 90,
      airPressureHpa: 1013.3, humidityPercent: 55.6, sunDurationSeconds: 124,
    })
    await flushPromises()
    expect((wrapper.get('#edit-flight-temperature').element as HTMLInputElement).value).toBe('')
    expect(wrapper.text()).not.toContain('Weather suggestion from Station One.')

    let resolveClose!: (value: Record<string, unknown>) => void
    mocks.weatherSuggestion.mockImplementationOnce(() => new Promise((resolve) => {
      resolveClose = resolve
    }))
    await wrapper.get('#edit-flight-takeoff').setValue(
      (wrapper.get('#edit-flight-takeoff').element as HTMLInputElement).value || '2026-01-02T10:00',
    )
    await suggestionButton().trigger('click')
    await flushPromises()
    await button(wrapper, 'Cancel')!.trigger('click')
    await flushPromises()
    resolveClose({
      available: true, stationName: 'Station One', observedAt: '2026-01-02T10:00:00+00:00',
      temperatureCelsius: 12.3, windSpeedKmh: 4.1, windGustKmh: 4, windDirectionDegrees: 90,
      airPressureHpa: 1013.3, humidityPercent: 55.6, sunDurationSeconds: 124,
    })
    await flushPromises()
    expect(wrapper.find('#edit-flight-temperature').exists()).toBe(false)
    await editButton(wrapper)!.trigger('click')
    await flushPromises()
    expect((wrapper.get('#edit-flight-temperature').element as HTMLInputElement).value).toBe('')
    expect(wrapper.text()).not.toContain('Weather suggestion from Station One.')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })

  it('leaves the dialog draft unchanged for unavailable and failed weather responses', async () => {
    const contextFlight = {
      ...originalFlight,
      weather: 'Clear skies', temperatureCelsius: 10, windSpeedKmh: 2, windGustKmh: 3,
      windDirectionDegrees: 4, airPressureHpa: 1000.5, humidityPercent: 50.5, sunDurationSeconds: 60,
    }
    mocks.getFlight.mockResolvedValue(contextFlight)
    mocks.weatherSuggestion
      .mockResolvedValueOnce({
        available: false, stationName: null, observedAt: null, temperatureCelsius: null,
        windSpeedKmh: null, windGustKmh: null, windDirectionDegrees: null, airPressureHpa: null,
        humidityPercent: null, sunDurationSeconds: null,
      })
      .mockRejectedValueOnce(new ApiError(503, 'Weather service unavailable'))
    const wrapper = trackedMount()
    await flushPromises()
    await editButton(wrapper)!.trigger('click')
    await flushPromises()
    const suggestionButton = () => wrapper.findAll('button')
      .find((item) => item.text() === 'Use weather suggestion')!
    await suggestionButton().trigger('click')
    await flushPromises()
    expect((wrapper.get('#edit-flight-temperature').element as HTMLInputElement).value).toBe('10')
    expect((wrapper.get('#edit-flight-wind-speed').element as HTMLInputElement).value).toBe('2')
    expect((wrapper.get('#edit-flight-wind-gust').element as HTMLInputElement).value).toBe('3')
    expect((wrapper.get('#edit-flight-wind-direction').element as HTMLInputElement).value).toBe('4')
    expect((wrapper.get('#edit-flight-air-pressure').element as HTMLInputElement).value).toBe('1000.5')
    expect((wrapper.get('#edit-flight-humidity').element as HTMLInputElement).value).toBe('50.5')
    expect((wrapper.get('#edit-flight-sun-duration').element as HTMLInputElement).value).toBe('60')
    expect(wrapper.text()).toContain('No weather suggestion available. Enter weather values manually.')

    await suggestionButton().trigger('click')
    await flushPromises()
    expect((wrapper.get('#edit-flight-temperature').element as HTMLInputElement).value).toBe('10')
    expect((wrapper.get('#edit-flight-air-pressure').element as HTMLInputElement).value).toBe('1000.5')
    expect((wrapper.get('#edit-flight-weather').element as HTMLInputElement).value).toBe('Clear skies')
    expect(wrapper.find('.weather-suggestion [role="alert"]').text()).toContain('Weather service unavailable')
  })

})
