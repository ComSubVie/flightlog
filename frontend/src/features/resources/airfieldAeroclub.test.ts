import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { reactive } from 'vue'

const mocks = vi.hoisted(() => ({
  route: { meta: { resource: 'airfields' }, params: { id: '1' }, query: {} },
  get: vi.fn(), shares: vi.fn(), pilots: vi.fn(), models: vi.fn(), fields: vi.fn(),
  flights: vi.fn(), comments: vi.fn(), audit: vi.fn(), airfieldConditions: vi.fn(),
}))
vi.mock('vue-router', () => ({ useRoute: () => route, useRouter: () => ({ push: vi.fn() }) }))
vi.mock('../../stores/auth', () => ({
  useAuthStore: () => ({ hasRole: (...roles: string[]) => roles.includes('PILOT'), session: { userId: 20 } }),
}))
vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    airfields: { get: mocks.get, list: mocks.fields, shares: mocks.shares },
    pilots: { list: mocks.pilots }, models: { list: mocks.models }, flights: { list: mocks.flights },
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
const page = <T,>(content: T[]) => ({ content, totalElements: content.length, totalPages: 1, page: 0, size: 20 })
const base = {
  id: 1, name: 'Field', latitude: 1, longitude: 2, types: [], elevationMeters: null, websiteUrl: null,
  madbId: null, ownerPilotId: 4, visibility: 'PUBLIC', canEdit: false,
}
const mounted: Array<{ unmount: () => void }> = []
afterEach(() => {
  mounted.splice(0).forEach((wrapper) => wrapper.unmount())
  document.body.innerHTML = ''
})
beforeEach(() => {
  for (const mock of [mocks.pilots, mocks.models, mocks.fields, mocks.flights, mocks.comments, mocks.audit, mocks.shares]) {
    mock.mockReset().mockResolvedValue(page([]))
  }
  mocks.airfieldConditions.mockReset().mockResolvedValue(emptyConditions)
})
async function render(aeroclub: unknown, overrides: Record<string, unknown> = {}) {
  mocks.get.mockReset().mockResolvedValue({ ...base, aeroclub, ...overrides })
  const wrapper = mount(ResourceDetailView, {
    attachTo: document.body,
    global: { stubs: { RouterLink: { template: '<a><slot /></a>' }, AirfieldMap: true } },
  })
  mounted.push(wrapper)
  await flushPromises()
  return wrapper
}

describe('airfield Aeroclub provenance', () => {
  it('opens read-only Aeroclub data from the header info control on hover, focus, and keyboard activation', async () => {
    const wrapper = await render({
      clubId: '0042', vereinsnummer: 'V-1', zvr: null, odaLink: 'https://oda.example/club',
      homepage: 'javascript:alert(1)',
      baseline: { name: 'Source name', latitude: 47.5, longitude: 13.25, websiteUrl: null },
    })
    const trigger = wrapper.get('button[aria-label="Aeroclub source details"]')
    expect(wrapper.find('[aria-label="Aeroclub source"]').exists()).toBe(false)
    expect(trigger.attributes('aria-expanded')).toBe('false')
    expect(trigger.attributes('aria-controls')).toBe('airfield-aeroclub-popover')
    const apiMocks = [
      mocks.get, mocks.shares, mocks.pilots, mocks.models,
      mocks.fields, mocks.flights, mocks.comments, mocks.audit,
    ]
    const apiCallCounts = () => apiMocks.map((mock) => mock.mock.calls.length)
    const apiCallsBefore = apiCallCounts()

    await trigger.trigger('mouseenter')
    expect(trigger.attributes('aria-expanded')).toBe('true')
    const panel = wrapper.get('#airfield-aeroclub-popover')
    expect(panel.attributes('aria-label')).toBe('Aeroclub source')
    expect(panel.text()).toContain('0042')
    expect(panel.text()).toContain('V-1')
    expect(panel.text()).toContain('Source name')
    expect(panel.text()).toContain('47.5, 13.25')
    expect(panel.text()).toContain('Always public')
    const oda = panel.get('a[href="https://oda.example/club"]')
    expect(oda.attributes()).toMatchObject({ target: '_blank', rel: 'noopener noreferrer' })
    expect(panel.find('a[href^="javascript"]').exists()).toBe(false)
    expect(panel.findAll('button,input,select,textarea')).toHaveLength(0)
    expect(apiCallCounts()).toEqual(apiCallsBefore)

    await trigger.trigger('mouseleave')
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(false)

    await trigger.trigger('focus')
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(true)
    await trigger.trigger('blur')
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(false)

    await trigger.trigger('keydown', { key: 'Enter' })
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(true)
    await trigger.trigger('keydown', { key: 'Enter' })
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(false)
    await trigger.trigger('keydown', { key: ' ' })
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(true)
    await trigger.trigger('click')
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(false)
    expect(apiCallCounts()).toEqual(apiCallsBefore)
    wrapper.unmount()
  })

  it('stays open inside trigger and popover and closes on leaving both, Escape, or a second toggle', async () => {
    const wrapper = await render({
      clubId: '0042', vereinsnummer: null, zvr: 'Z-9', odaLink: 'https://oda.example/club', homepage: null,
      baseline: { name: 'Source name', latitude: 47.5, longitude: 13.25, websiteUrl: null },
    })
    const trigger = wrapper.get('button[aria-label="Aeroclub source details"]')
    await trigger.trigger('mouseenter')
    const panel = wrapper.get('#airfield-aeroclub-popover')
    await trigger.trigger('mouseleave', { relatedTarget: panel.element })
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(true)
    await panel.trigger('mouseleave')
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(false)

    await trigger.trigger('mouseenter')
    await wrapper.get('.aeroclub-control').trigger('focusout', { relatedTarget: document.body })
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(true)
    await trigger.trigger('mouseleave', { relatedTarget: document.body })
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(false)

    await trigger.trigger('click')
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(true)
    await trigger.trigger('click')
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(false)

    ;(trigger.element as HTMLElement).focus()
    await flushPromises()
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(true)
    await wrapper.get('#airfield-aeroclub-popover').trigger('keydown', { key: 'Escape' })
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(false)
    expect(document.activeElement).toBe(trigger.element)
    wrapper.unmount()
  })

  it('keeps combined hover, focus, pinned, and hover-only Escape dismissal states', async () => {
    const wrapper = await render({
      clubId: '0042', vereinsnummer: null, zvr: null, odaLink: 'https://oda.example/club', homepage: null,
      baseline: { name: 'Source name', latitude: 47.5, longitude: 13.25, websiteUrl: null },
    })
    const control = wrapper.get('.aeroclub-control')
    const trigger = wrapper.get('button[aria-label="Aeroclub source details"]')
    await trigger.trigger('focus')
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(true)
    await trigger.trigger('mouseenter')
    await trigger.trigger('mouseleave', { relatedTarget: document.body })
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(true)

    const panel = wrapper.get('#airfield-aeroclub-popover')
    await panel.trigger('mouseenter')
    await control.trigger('focusout', { relatedTarget: document.body })
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(true)
    const link = panel.get('a').element as HTMLElement
    link.focus()
    await flushPromises()
    await panel.trigger('mouseleave', { relatedTarget: document.body })
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(true)
    await control.trigger('focusout', { relatedTarget: document.body })
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(false)

    await trigger.trigger('focus')
    await trigger.trigger('click')
    await trigger.trigger('mouseenter')
    await trigger.trigger('mouseleave', { relatedTarget: document.body })
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(true)
    await trigger.trigger('click')
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(false)

    await control.trigger('focusout', { relatedTarget: document.body })
    await trigger.trigger('mouseenter')
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(true)
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }))
    await flushPromises()
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(false)
    expect(document.activeElement).toBe(trigger.element)

    await trigger.trigger('keydown', { key: ' ' })
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(true)
    await trigger.trigger('keydown', { key: ' ' })
    expect(wrapper.find('#airfield-aeroclub-popover').exists()).toBe(false)
    wrapper.unmount()
  })

  it('shows nothing for unlinked airfields', async () => {
    const wrapper = await render(null)
    expect(wrapper.find('[aria-label="Aeroclub source"]').exists()).toBe(false)
    expect(wrapper.find('button[aria-label="Aeroclub source details"]').exists()).toBe(false)
  })

  it('airfield-edit-modal-linked-visibility-and-aeroclub: shows the public rule inside the edit modal without new sync or external behavior', async () => {
    const link = {
      clubId: '0042', vereinsnummer: null, zvr: null, odaLink: null, homepage: null,
      baseline: { name: 'Source name', latitude: 47.5, longitude: 13.25, websiteUrl: null },
    }
    const fetchSpy = vi.spyOn(globalThis, 'fetch')
    try {
      mocks.get.mockReset().mockResolvedValue({ ...base, canEdit: true, aeroclub: link })
      const linked = mount(ResourceDetailView, {
        attachTo: document.body,
        global: { stubs: { RouterLink: { template: '<a><slot /></a>' }, AirfieldMap: true, Teleport: true } },
      })
      mounted.push(linked)
      await flushPromises()
      const apiMocks = [
        mocks.get, mocks.shares, mocks.pilots, mocks.models,
        mocks.fields, mocks.flights, mocks.comments, mocks.audit,
      ]
      const apiCallsBefore = apiMocks.map((mock) => mock.mock.calls.length)
      const trigger = linked.get('button[aria-label="Aeroclub source details"]')
      await trigger.trigger('mouseenter')
      const popover = linked.get('#airfield-aeroclub-popover')
      expect(popover.text()).toContain('Always public')
      expect(popover.findAll('button,input,select,textarea')).toHaveLength(0)
      await trigger.trigger('mouseleave')

      await linked.get('button[aria-label="Edit details"]').trigger('click')
      await flushPromises()
      const dialog = linked.get('[role="dialog"][aria-labelledby="edit-airfield-title"]')
      expect(dialog.find('[data-testid="aeroclub-public-note"]').text()).toContain('always public')
      expect(dialog.get('#edit-airfield-visibility option[value="PRIVATE"]').attributes('disabled')).toBeDefined()
      expect(dialog.get('#edit-airfield-visibility option[value="PUBLIC"]').attributes('disabled')).toBeUndefined()
      expect(dialog.findAll('button').map((button) => button.text().trim()).join(' ')).not.toMatch(/sync/i)
      expect(dialog.find('a').exists()).toBe(false)
      expect(apiMocks.map((mock) => mock.mock.calls.length)).toEqual(apiCallsBefore)
      expect(fetchSpy).not.toHaveBeenCalled()

      mocks.get.mockReset().mockResolvedValue({ ...base, canEdit: true, visibility: 'PRIVATE', aeroclub: null })
      const plain = mount(ResourceDetailView, {
        attachTo: document.body,
        global: { stubs: { RouterLink: { template: '<a><slot /></a>' }, AirfieldMap: true, Teleport: true } },
      })
      mounted.push(plain)
      await flushPromises()
      await plain.get('button[aria-label="Edit details"]').trigger('click')
      await flushPromises()
      const plainDialog = plain.get('[role="dialog"][aria-labelledby="edit-airfield-title"]')
      expect(plainDialog.find('[data-testid="aeroclub-public-note"]').exists()).toBe(false)
      expect(plainDialog.get('#edit-airfield-visibility option[value="PRIVATE"]').attributes('disabled')).toBeUndefined()
      expect(fetchSpy).not.toHaveBeenCalled()
    } finally {
      fetchSpy.mockRestore()
    }
  })
})
