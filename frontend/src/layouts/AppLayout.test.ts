import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  route: { name: 'dashboard' },
  push: vi.fn(),
  role: 'PILOT' as 'ADMIN' | 'PILOT' | 'VIEWER',
  buildMetadata: { kind: 'version' as 'version' | 'timestamp', value: 'v1.4.0' },
  loadPreferences: vi.fn(),
  applyPreferencesTheme: vi.fn(),
  resetPreferences: vi.fn(),
}))

vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-router')>()
  return {
    ...actual,
    useRoute: () => mocks.route,
    useRouter: () => ({ push: mocks.push }),
  }
})

vi.mock('../stores/auth', () => ({
  useAuthStore: () => ({
    username: 'synthetic-user',
    role: mocks.role,
    expired: false,
    hasRole: (...roles: string[]) => roles.includes(mocks.role),
    clearSession: () => {},
  }),
}))

vi.mock('../buildMetadata', () => ({
  get buildMetadata() {
    return mocks.buildMetadata
  },
}))

vi.mock('../stores/preferences', () => ({
  usePreferencesStore: () => ({
    load: mocks.loadPreferences,
    applyTheme: mocks.applyPreferencesTheme,
    reset: mocks.resetPreferences,
  }),
}))

import AppLayout from './AppLayout.vue'

const mounted: Array<{ unmount: () => void }> = []

function trackedMount() {
  const wrapper = mount(AppLayout, {
    global: {
      stubs: {
        RouterLink: { template: '<a><slot /></a>' },
        RouterView: true,
      },
    },
  })
  mounted.push(wrapper)
  return wrapper
}

afterEach(() => {
  mounted.splice(0).forEach((wrapper) => wrapper.unmount())
})

beforeEach(() => {
  mocks.role = 'PILOT'
  mocks.route = { name: 'dashboard' }
  mocks.push.mockReset()
  mocks.loadPreferences.mockReset().mockResolvedValue(undefined)
  mocks.applyPreferencesTheme.mockReset()
  mocks.resetPreferences.mockReset()
})

describe('AppLayout role navigation', () => {
  it.each(['ADMIN', 'PILOT', 'VIEWER'] as const)('%s sees Administration and Data transfer with the shared footer', (role) => {
    mocks.role = role
    const wrapper = trackedMount()
    const nav = wrapper.get('nav[aria-label="Main navigation"]')

    expect(nav.findAll('.nav-group-label').map((label) => label.text())).toContain('ADMINISTRATION')
    expect(nav.text()).toContain('Data transfer')
    expect(nav.findAll('a').length).toBeGreaterThanOrEqual(7)
    expect(wrapper.find('[data-testid="build-metadata"]').exists()).toBe(true)
  })

  it('shows Users & access only to ADMIN', () => {
    const roles = ['ADMIN', 'PILOT', 'VIEWER'] as const
    for (const role of roles) {
      mocks.role = role
      const wrapper = trackedMount()
      const text = wrapper.get('nav[aria-label="Main navigation"]').text()
      expect(text.includes('Users & access'), `${role} Users & access visibility`).toBe(role === 'ADMIN')
      wrapper.unmount()
      mounted.pop()
    }
  })
})

describe('AppLayout search navigation and topbar search', () => {
  it.each(['ADMIN', 'PILOT', 'VIEWER'] as const)(
    '%s sees Search after Overview and before FLIGHT LOG with the Search page label', (role) => {
      mocks.role = role
      const wrapper = trackedMount()
      const nav = wrapper.get('nav[aria-label="Main navigation"]')
      const items = [...nav.element.children].map((child) => (child.textContent ?? '').trim())
      const overviewIndex = items.indexOf('Overview')
      const searchIndex = items.indexOf('Search')
      const flightLogIndex = items.indexOf('FLIGHT LOG')
      expect(overviewIndex).toBeGreaterThan(-1)
      expect(searchIndex).toBe(overviewIndex + 1)
      expect(flightLogIndex).toBe(searchIndex + 1)
      expect(nav.findAll('a').map((link) => link.text().trim())).toContain('Search')

      mocks.route = { name: 'search' }
      const searchWrapper = trackedMount()
      expect(searchWrapper.get('.breadcrumbs strong').text()).toBe('Search')
    },
  )

  it('renders the desktop Global search form with accessible label and input', () => {
    const wrapper = trackedMount()
    const form = wrapper.get('form[role="search"][aria-label="Global search"]')
    expect(form.find('label[for="global-search-input"]').text()).toBe('Search FlightLog')
    const input = form.get('#global-search-input')
    expect(input.attributes('placeholder')).toBe('Search FlightLog')
    expect(form.get('button[type="submit"]').text()).toBe('Search')
  })

  it('submits trimmed nonblank terms and blank terms without an API request', async () => {
    const wrapper = trackedMount()
    const form = wrapper.get('form[role="search"][aria-label="Global search"]')
    await form.get('#global-search-input').setValue('  Dawn Patrol  ')
    await form.trigger('submit')
    expect(mocks.push).toHaveBeenCalledTimes(1)
    expect(mocks.push).toHaveBeenCalledWith({ path: '/search', query: { q: 'Dawn Patrol' } })
    expect((form.get('#global-search-input').element as HTMLInputElement).value).toBe('Dawn Patrol')

    mocks.push.mockReset()
    await form.get('#global-search-input').setValue('   ')
    await form.trigger('submit')
    expect(mocks.push).toHaveBeenCalledTimes(1)
    expect(mocks.push).toHaveBeenCalledWith({ path: '/search' })
  })
})

describe('AppLayout statistics navigation', () => {
  it.each(['ADMIN', 'PILOT', 'VIEWER'] as const)('%s sees Statistics after Batteries and before ADMINISTRATION', (role) => {
    mocks.role = role
    const wrapper = trackedMount()
    const nav = wrapper.get('nav[aria-label="Main navigation"]')
    const items = [...nav.element.children].map((child) => (child.textContent ?? '').trim())
    const statisticsIndex = items.indexOf('Statistics')
    const batteriesIndex = items.indexOf('Batteries')
    const administrationIndex = items.indexOf('ADMINISTRATION')
    expect(batteriesIndex).toBeGreaterThan(-1)
    expect(statisticsIndex).toBe(batteriesIndex + 1)
    expect(administrationIndex).toBe(statisticsIndex + 1)
    expect(nav.findAll('a').map((link) => link.text().trim())).toContain('Statistics')
  })

  it('uses the Statistics page label for the statistics route', () => {
    mocks.route = { name: 'statistics' }
    const wrapper = trackedMount()
    expect(wrapper.get('.breadcrumbs strong').text()).toBe('Statistics')
  })
})

describe('AppLayout calendar navigation', () => {
  it.each(['ADMIN', 'PILOT', 'VIEWER'] as const)(
    '%s sees Calendar after Flights and before Batteries while Statistics stays after Batteries', (role) => {
      mocks.role = role
      const wrapper = trackedMount()
      const nav = wrapper.get('nav[aria-label="Main navigation"]')
      const items = [...nav.element.children].map((child) => (child.textContent ?? '').trim())
      const flightsIndex = items.indexOf('Flights')
      const calendarIndex = items.indexOf('Calendar')
      const batteriesIndex = items.indexOf('Batteries')
      const statisticsIndex = items.indexOf('Statistics')
      expect(flightsIndex).toBeGreaterThan(-1)
      expect(calendarIndex).toBe(flightsIndex + 1)
      expect(batteriesIndex).toBe(calendarIndex + 1)
      expect(statisticsIndex).toBe(batteriesIndex + 1)
      expect(nav.findAll('a').map((link) => link.text().trim())).toContain('Calendar')
    },
  )

  it('uses the Calendar page label for the calendar route', () => {
    mocks.route = { name: 'calendar' }
    const wrapper = trackedMount()
    expect(wrapper.get('.breadcrumbs strong').text()).toBe('Calendar')
  })
})

describe('AppLayout preferences navigation and loading', () => {
  it.each(['ADMIN', 'PILOT', 'VIEWER'] as const)('%s sees Preferences after Data transfer', (role) => {
    mocks.role = role
    const wrapper = trackedMount()
    const nav = wrapper.get('nav[aria-label="Main navigation"]')
    const items = [...nav.element.children].map((child) => (child.textContent ?? '').trim())
    const dataTransferIndex = items.indexOf('Data transfer')
    const preferencesIndex = items.indexOf('Preferences')
    expect(dataTransferIndex).toBeGreaterThan(-1)
    expect(preferencesIndex).toBe(dataTransferIndex + 1)
    expect(nav.findAll('a').map((link) => link.text().trim())).toContain('Preferences')
  })

  it('uses the Preferences page label for the preferences route', () => {
    mocks.route = { name: 'preferences' }
    const wrapper = trackedMount()
    expect(wrapper.get('.breadcrumbs strong').text()).toBe('Preferences')
  })

  it('loads preferences and applies the stored theme on mount, then resets on unmount', async () => {
    const wrapper = trackedMount()
    await flushPromises()
    expect(mocks.loadPreferences).toHaveBeenCalledTimes(1)
    expect(mocks.applyPreferencesTheme).toHaveBeenCalledTimes(1)
    expect(mocks.resetPreferences).not.toHaveBeenCalled()
    wrapper.unmount()
    mounted.pop()
    expect(mocks.resetPreferences).toHaveBeenCalledTimes(1)
  })
})

describe('AppLayout shared sidebar footer build metadata', () => {
  it('shows the exact release version tag with an accessible label', () => {
    mocks.buildMetadata = { kind: 'version', value: 'v1.4.0' }
    const wrapper = trackedMount()

    const metadata = wrapper.get('[data-testid="build-metadata"]')
    expect(metadata.text()).toContain('Version: v1.4.0')
    expect(metadata.attributes('aria-label')).toBe('Version: v1.4.0')
  })

  it('shows the UTC build timestamp when no release version is present', () => {
    mocks.buildMetadata = { kind: 'timestamp', value: '2026-01-01T00:00:00Z' }
    const wrapper = trackedMount()

    const metadata = wrapper.get('[data-testid="build-metadata"]')
    expect(metadata.text()).toContain('Build: 2026-01-01T00:00:00Z')
    expect(metadata.attributes('aria-label')).toBe('Build: 2026-01-01T00:00:00Z')
  })

  it('renders the label and value in the same WCAG AA-contrast color on the sidebar background', () => {
    mocks.buildMetadata = { kind: 'version', value: 'v1.4.0' }
    const wrapper = trackedMount()

    const metadata = wrapper.get('[data-testid="build-metadata"]')
    // #9aab9e on the sidebar's #24352d background is 5.36:1, above the WCAG AA
    // 4.5:1 threshold for this 10px (non-large) text; #7c8d80 (3.69:1) must not
    // reappear as a separate, lower-contrast label color.
    expect(metadata.classes()).toContain('text-[#9aab9e]')
    expect(metadata.classes()).not.toContain('text-[#7c8d80]')
    const value = metadata.get('span')
    expect(value.classes()).not.toContain('text-[#7c8d80]')
    expect(value.classes()).not.toContain('text-[#9aab9e]')
  })

  it('remains present in the shared sidebar footer across authenticated routes', () => {
    mocks.buildMetadata = { kind: 'version', value: 'v2.0.0' }
    mocks.route = { name: 'flights' }
    const wrapper = trackedMount()

    const footer = wrapper.get('.sidebar-footer')
    const metadata = wrapper.get('[data-testid="build-metadata"]')
    expect(footer.element.parentElement).toBe(metadata.element.parentElement)
    expect(metadata.text()).toContain('Version: v2.0.0')
  })

  it('stays visible in the sidebar when a mobile user opens the navigation', async () => {
    mocks.buildMetadata = { kind: 'version', value: 'v3.1.0' }
    const wrapper = trackedMount()

    await wrapper.get('.mobile-menu-button').trigger('click')

    const sidebar = wrapper.get('.sidebar')
    expect(sidebar.classes()).toContain('sidebar-open')
    const metadata = sidebar.get('[data-testid="build-metadata"]')
    expect(metadata.text()).toContain('Version: v3.1.0')
  })
})
