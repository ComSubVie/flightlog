import { mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  route: { name: 'dashboard' },
  push: vi.fn(),
  buildMetadata: { kind: 'version' as 'version' | 'timestamp', value: 'v1.4.0' },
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
    username: 'synthetic-pilot',
    role: 'PILOT',
    expired: false,
    hasRole: (...roles: string[]) => roles.includes('PILOT'),
    clearSession: () => {},
  }),
}))

vi.mock('../buildMetadata', () => ({
  get buildMetadata() {
    return mocks.buildMetadata
  },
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
