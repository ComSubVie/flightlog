import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { reactive } from 'vue'

const mocks = vi.hoisted(() => ({
  route: { meta: { resource: 'airfields' }, params: { id: '1' }, query: {} },
  get: vi.fn(), shares: vi.fn(), pilots: vi.fn(), models: vi.fn(), fields: vi.fn(),
  flights: vi.fn(), comments: vi.fn(), audit: vi.fn(),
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
  },
}))
import ResourceDetailView from './ResourceDetailView.vue'

const route = reactive(mocks.route)
const page = <T,>(content: T[]) => ({ content, totalElements: content.length, totalPages: 1, page: 0, size: 20 })
const base = {
  id: 1, name: 'Field', latitude: 1, longitude: 2, types: [], elevationMeters: null, websiteUrl: null,
  madbId: null, ownerPilotId: 4, visibility: 'PUBLIC', canEdit: false,
}
const mounted: Array<{ unmount: () => void }> = []
afterEach(() => mounted.splice(0).forEach((wrapper) => wrapper.unmount()))
beforeEach(() => {
  for (const mock of [mocks.pilots, mocks.models, mocks.fields, mocks.flights, mocks.comments, mocks.audit, mocks.shares]) {
    mock.mockReset().mockResolvedValue(page([]))
  }
})
async function render(aeroclub: unknown) {
  mocks.get.mockReset().mockResolvedValue({ ...base, aeroclub })
  const wrapper = mount(ResourceDetailView, {
    global: { stubs: { RouterLink: { template: '<a><slot /></a>' }, AirfieldMap: true } },
  })
  mounted.push(wrapper)
  await flushPromises()
  return wrapper
}

describe('airfield Aeroclub provenance', () => {
  it('shows linked source values and only safe external links', async () => {
    const wrapper = await render({
      clubId: '0042', vereinsnummer: 'V-1', zvr: null, odaLink: 'https://oda.example/club',
      homepage: 'javascript:alert(1)',
      baseline: { name: 'Source name', latitude: 47.5, longitude: 13.25, websiteUrl: null },
    })
    const panel = wrapper.get('[aria-label="Aeroclub source"]')
    expect(panel.text()).toContain('0042')
    expect(panel.text()).toContain('Source name')
    expect(panel.text()).toContain('Always public')
    expect(panel.find('a[href="https://oda.example/club"]').exists()).toBe(true)
    expect(panel.find('a[href^="javascript"]').exists()).toBe(false)
  })

  it('shows nothing for unlinked airfields', async () => {
    const wrapper = await render(null)
    expect(wrapper.find('[aria-label="Aeroclub source"]').exists()).toBe(false)
  })

  it('explains the public rule and offers no private choice for a linked airfield when editing', async () => {
    const link = {
      clubId: '0042', vereinsnummer: null, zvr: null, odaLink: null, homepage: null,
      baseline: { name: 'Source name', latitude: 47.5, longitude: 13.25, websiteUrl: null },
    }
    mocks.get.mockReset().mockResolvedValue({ ...base, canEdit: true, aeroclub: link })
    const linked = mount(ResourceDetailView, {
      global: { stubs: { RouterLink: { template: '<a><slot /></a>' }, AirfieldMap: true } },
    })
    mounted.push(linked)
    await flushPromises()
    await linked.get('button.button-secondary').trigger('click')
    expect(linked.get('[data-testid="aeroclub-public-note"]').text()).toContain('always public')
    expect(linked.get('#edit-airfield-visibility option[value="PRIVATE"]').attributes('disabled')).toBeDefined()
    expect(linked.get('#edit-airfield-visibility option[value="PUBLIC"]').attributes('disabled')).toBeUndefined()

    mocks.get.mockReset().mockResolvedValue({ ...base, canEdit: true, visibility: 'PRIVATE', aeroclub: null })
    const plain = mount(ResourceDetailView, {
      global: { stubs: { RouterLink: { template: '<a><slot /></a>' }, AirfieldMap: true } },
    })
    mounted.push(plain)
    await flushPromises()
    await plain.get('button.button-secondary').trigger('click')
    expect(plain.find('[data-testid="aeroclub-public-note"]').exists()).toBe(false)
    expect(plain.get('#edit-airfield-visibility option[value="PRIVATE"]').attributes('disabled')).toBeUndefined()
  })
})
