import { config, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { defineComponent, nextTick } from 'vue'
import { createMemoryHistory, createRouter } from 'vue-router'
import { ApiError } from '../../api/client'

config.global.stubs.Teleport = true

const mocks = vi.hoisted(() => ({
  getFlight: vi.fn(),
  deleteFlight: vi.fn(),
  correctFlight: vi.fn(),
  listFlights: vi.fn(),
  listPilots: vi.fn(),
  listModels: vi.fn(),
  listAirfields: vi.fn(),
  listBatteries: vi.fn(),
  listComments: vi.fn(),
  listAudit: vi.fn(),
  weatherSuggestion: vi.fn(),
  role: 'ADMIN',
  sessionUserId: 20,
}))

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    flights: {
      get: mocks.getFlight, delete: mocks.deleteFlight, correct: mocks.correctFlight,
      list: mocks.listFlights,
    },
    pilots: { list: mocks.listPilots },
    models: { list: mocks.listModels },
    airfields: { list: mocks.listAirfields },
    batteries: { list: mocks.listBatteries },
    comments: { list: mocks.listComments },
    audit: { list: mocks.listAudit },
    weather: { suggestion: mocks.weatherSuggestion },
  },
}))

vi.mock('../../stores/auth', () => ({
  useAuthStore: () => ({
    hasRole: (...roles: string[]) => roles.includes(mocks.role),
    role: mocks.role,
    isAuthenticated: true,
    session: { userId: mocks.sessionUserId },
  }),
}))

import ResourceDetailView from './ResourceDetailView.vue'
import ResourceListView from './ResourceListView.vue'

const emptyPage = {
  content: [], totalElements: 0, totalPages: 0, number: 0, size: 20,
  first: true, last: true, empty: true, numberOfElements: 0,
}
const pageOf = <T,>(content: T[]) => ({
  ...emptyPage, content, totalElements: content.length, totalPages: content.length ? 1 : 0,
  empty: content.length === 0, numberOfElements: content.length,
})
const managedPilot = {
  id: 5, name: 'Managed actual pilot', managerIds: [20], imageUrl: '/api/pilots/5/image',
}
const unmanagedPilot = { ...managedPilot, managerIds: [99] }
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
const mounted: Array<{ unmount: () => void }> = []

async function mountFlightDetail(path = '/flights/10?page=2&pilotId=5') {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/flights', name: 'flights', component: ResourceListView, meta: { resource: 'flights' } },
      { path: '/flights/:id', name: 'flight-detail', component: ResourceDetailView, meta: { resource: 'flights' } },
    ],
  })
  await router.push(path)
  await router.isReady()
  const Root = defineComponent({ template: '<RouterView />' })
  const wrapper = mount(Root, {
    attachTo: document.body,
    global: { plugins: [router], stubs: { Teleport: true } },
  })
  mounted.push(wrapper)
  await flushPromises()
  await nextTick()
  return { router, wrapper }
}

function headerDeleteButton(wrapper: Awaited<ReturnType<typeof mountFlightDetail>>['wrapper']) {
  return wrapper.findAll('.detail-heading button')
    .find((candidate) => candidate.text().trim() === 'Delete flight')
}

function deleteDialog(wrapper: Awaited<ReturnType<typeof mountFlightDetail>>['wrapper']) {
  return wrapper.find('[role="alertdialog"]')
}

function dialogButton(wrapper: Awaited<ReturnType<typeof mountFlightDetail>>['wrapper'], name: string) {
  return deleteDialog(wrapper).findAll('button').find((candidate) => candidate.text().trim() === name)
}

async function openDeleteDialog(wrapper: Awaited<ReturnType<typeof mountFlightDetail>>['wrapper']) {
  const trigger = headerDeleteButton(wrapper)
  expect(trigger).toBeDefined()
  await trigger!.trigger('click')
  await nextTick()
  await flushPromises()
  expect(deleteDialog(wrapper).exists()).toBe(true)
  return trigger!
}

afterEach(() => {
  mounted.splice(0).forEach((wrapper) => wrapper.unmount())
  document.body.innerHTML = ''
})

beforeEach(() => {
  mocks.role = 'ADMIN'
  mocks.sessionUserId = 20
  mocks.getFlight.mockReset().mockResolvedValue(originalFlight)
  mocks.deleteFlight.mockReset().mockResolvedValue(undefined)
  mocks.correctFlight.mockReset()
  mocks.listFlights.mockReset().mockResolvedValue(emptyPage)
  mocks.listPilots.mockReset().mockResolvedValue(pageOf([managedPilot]))
  mocks.listModels.mockReset().mockResolvedValue(emptyPage)
  mocks.listAirfields.mockReset().mockResolvedValue(emptyPage)
  mocks.listBatteries.mockReset().mockResolvedValue(emptyPage)
  mocks.listComments.mockReset().mockResolvedValue(emptyPage)
  mocks.listAudit.mockReset().mockResolvedValue(emptyPage)
  mocks.weatherSuggestion.mockReset()
})

describe('flight deletion detail view', () => {
  it('shows Delete flight for ADMIN and a current manager and hides it for VIEWER and unmanaged PILOT', async () => {
    const admin = await mountFlightDetail()
    expect(headerDeleteButton(admin.wrapper)?.text().trim()).toBe('Delete flight')
    admin.wrapper.unmount()
    mounted.splice(mounted.indexOf(admin.wrapper), 1)

    mocks.role = 'PILOT'
    const manager = await mountFlightDetail()
    expect(headerDeleteButton(manager.wrapper)?.text().trim()).toBe('Delete flight')
    manager.wrapper.unmount()
    mounted.splice(mounted.indexOf(manager.wrapper), 1)

    mocks.listPilots.mockResolvedValue(pageOf([unmanagedPilot]))
    const unmanaged = await mountFlightDetail()
    expect(headerDeleteButton(unmanaged.wrapper)).toBeUndefined()
    unmanaged.wrapper.unmount()
    mounted.splice(mounted.indexOf(unmanaged.wrapper), 1)

    mocks.role = 'VIEWER'
    const viewer = await mountFlightDetail()
    expect(headerDeleteButton(viewer.wrapper)).toBeUndefined()
  })

  it('hides Delete flight while the edit dialog is open and keeps the edit dialog', async () => {
    const { wrapper } = await mountFlightDetail()
    expect(headerDeleteButton(wrapper)).toBeDefined()
    await wrapper.get('button[aria-label="Edit details"]').trigger('click')
    await flushPromises()
    expect(wrapper.find('.resource-edit-modal[role="dialog"]').exists()).toBe(true)
    expect(headerDeleteButton(wrapper)).toBeUndefined()
  })

  it('opens an alertdialog with Cancel focused and the exact confirmation content', async () => {
    const { wrapper } = await mountFlightDetail()
    await openDeleteDialog(wrapper)
    const dialog = deleteDialog(wrapper)
    expect(dialog.attributes('role')).toBe('alertdialog')
    expect(dialog.attributes('aria-modal')).toBe('true')
    const titleId = dialog.attributes('aria-labelledby')
    expect(titleId).toBeTruthy()
    expect(wrapper.get(`#${titleId}`).text()).toBe('Delete flight?')
    expect(dialog.text()).toContain('comments and audit history are kept')
    expect(dialogButton(wrapper, 'Cancel')).toBeDefined()
    expect(dialogButton(wrapper, 'Delete flight')).toBeDefined()
    expect(document.activeElement).toBe(dialogButton(wrapper, 'Cancel')!.element)
  })

  it('closes on Cancel, Escape, and backdrop click without a DELETE request and restores focus', async () => {
    const { wrapper } = await mountFlightDetail()
    const trigger = await openDeleteDialog(wrapper)
    await dialogButton(wrapper, 'Cancel')!.trigger('click')
    await flushPromises()
    expect(deleteDialog(wrapper).exists()).toBe(false)
    expect(document.activeElement).toBe(trigger.element)

    await openDeleteDialog(wrapper)
    await deleteDialog(wrapper).trigger('keydown', { key: 'Escape' })
    await flushPromises()
    expect(deleteDialog(wrapper).exists()).toBe(false)
    expect(document.activeElement).toBe(trigger.element)

    await openDeleteDialog(wrapper)
    await wrapper.get('.modal-backdrop').trigger('click')
    await flushPromises()
    expect(deleteDialog(wrapper).exists()).toBe(false)
    expect(document.activeElement).toBe(trigger.element)
    expect(mocks.deleteFlight).not.toHaveBeenCalled()
  })

  it('keeps a pending single-flight delete open across dismiss actions and completes once', async () => {
    let resolveDelete!: () => void
    mocks.deleteFlight.mockImplementationOnce(() => new Promise<void>((resolve) => {
      resolveDelete = resolve
    }))
    const { router, wrapper } = await mountFlightDetail()
    await openDeleteDialog(wrapper)
    await dialogButton(wrapper, 'Delete flight')!.trigger('click')
    await nextTick()
    expect(mocks.deleteFlight).toHaveBeenCalledTimes(1)
    expect(mocks.deleteFlight).toHaveBeenCalledWith(10)

    await dialogButton(wrapper, 'Cancel')!.trigger('click')
    await nextTick()
    await deleteDialog(wrapper).trigger('keydown', { key: 'Escape' })
    await nextTick()
    await wrapper.get('.modal-backdrop').trigger('click')
    await nextTick()
    expect(deleteDialog(wrapper).exists()).toBe(true)
    await dialogButton(wrapper, 'Delete flight')!.trigger('click')
    await nextTick()
    expect(mocks.deleteFlight).toHaveBeenCalledTimes(1)

    resolveDelete()
    await flushPromises()
    await nextTick()
    expect(router.currentRoute.value.name).toBe('flights')
  })

  it('sends one DELETE, navigates to the preserved register query, and focuses the page heading', async () => {
    const { router, wrapper } = await mountFlightDetail()
    await openDeleteDialog(wrapper)
    await dialogButton(wrapper, 'Delete flight')!.trigger('click')
    await flushPromises()
    await nextTick()
    await flushPromises()

    expect(mocks.deleteFlight).toHaveBeenCalledTimes(1)
    expect(mocks.deleteFlight).toHaveBeenCalledWith(10)
    expect(router.currentRoute.value.name).toBe('flights')
    expect(router.currentRoute.value.query).toEqual({ page: '2', pilotId: '5' })
    expect(mocks.listFlights).toHaveBeenCalledWith(expect.objectContaining({ page: 2, pilotId: 5 }))
    expect(wrapper.get('.page-heading h1').text()).toBe('Flights')
    expect(document.activeElement).toBe(wrapper.get('.page-heading h1').element)
  })

  it('keeps the dialog and flight data and shows the server message when delete fails', async () => {
    mocks.deleteFlight.mockRejectedValueOnce(new ApiError(403, 'Pilot management access is required'))
    const { router, wrapper } = await mountFlightDetail()
    await openDeleteDialog(wrapper)
    await dialogButton(wrapper, 'Delete flight')!.trigger('click')
    await flushPromises()
    await nextTick()

    expect(deleteDialog(wrapper).exists()).toBe(true)
    const alert = deleteDialog(wrapper).find('[role="alert"]')
    expect(alert.exists()).toBe(true)
    expect(alert.text()).toContain('Pilot management access is required')
    expect(wrapper.text()).toContain('Original event')
    expect(router.currentRoute.value.name).toBe('flight-detail')
    expect(mocks.deleteFlight).toHaveBeenCalledTimes(1)
  })
})
