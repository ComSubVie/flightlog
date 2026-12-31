import { flushPromises, mount } from '@vue/test-utils'
import { readFileSync } from 'node:fs'
import path from 'node:path'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { nextTick, reactive } from 'vue'
import { ApiError } from '../../api/client'
import type { SavedViewKind } from '../../api/types'

const mocks = vi.hoisted(() => {
  const replace = vi.fn()
  return {
    list: vi.fn(),
    create: vi.fn(),
    remove: vi.fn(),
    replace,
    router: { replace },
    route: { query: {} as Record<string, unknown> },
  }
})

vi.mock('vue-router', () => ({
  useRoute: () => route,
  useRouter: () => mocks.router,
}))

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    savedViews: {
      list: mocks.list,
      create: mocks.create,
      remove: mocks.remove,
    },
  },
}))

vi.mock('../../stores/auth', () => ({
  useAuthStore: () => identity,
}))

import SavedViewsControl from './SavedViewsControl.vue'
import { clearSavedViewsCache, getCachedSavedViews } from './savedViews'

const route = reactive(mocks.route)
const identity = reactive({
  username: 'synthetic-user',
  role: 'ADMIN',
  session: { userId: 1 },
  hasRole: (...roles: string[]) => roles.includes(identity.role),
})

function pageOf<T>(content: T[], totalPages = 1, totalElements = content.length) {
  return { content, page: 0, size: 20, totalElements, totalPages }
}

function view(overrides: Record<string, unknown> = {}) {
  return {
    id: 1,
    kind: 'PILOTS',
    name: 'Alpha view',
    filters: { search: 'Alpha' },
    ...overrides,
  }
}

function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (reason?: unknown) => void
  const promise = new Promise<T>((done, fail) => {
    resolve = done
    reject = fail
  })
  return { promise, resolve, reject }
}

const mounted: Array<{ unmount: () => void }> = []

function mountControl(kind: SavedViewKind = 'PILOTS') {
  const wrapper = mount(SavedViewsControl, {
    props: { kind },
    attachTo: document.body,
  })
  mounted.push(wrapper)
  return wrapper
}

function button(wrapper: ReturnType<typeof mountControl>, label: string) {
  const match = wrapper.findAll('button').find((candidate) => candidate.text().trim() === label)
  if (!match) throw new Error(`Missing button ${label}`)
  return match
}

beforeEach(() => {
  identity.username = 'synthetic-user'
  identity.role = 'ADMIN'
  identity.session.userId = 1
  route.query = {}
  mocks.list.mockReset().mockResolvedValue(pageOf([]))
  mocks.create.mockReset()
  mocks.remove.mockReset()
  mocks.replace.mockReset().mockResolvedValue(undefined)
  clearSavedViewsCache()
})

afterEach(() => {
  mounted.splice(0).forEach((wrapper) => wrapper.unmount())
  vi.restoreAllMocks()
})

describe('SavedViewsControl structure and loading', () => {
  it('renders the exact group, labels, select, buttons, and name input', async () => {
    mocks.list.mockResolvedValue(pageOf([view({ id: 2, name: 'Beta' }), view({ id: 1, name: 'Alpha' })]))
    const wrapper = mountControl()
    await flushPromises()

    const group = wrapper.get('section[role="group"]')
    expect(group.attributes('aria-label')).toBe('Saved views')
    const selectLabel = wrapper.get('label[for="saved-view-select"]')
    expect(selectLabel.text()).toBe('Saved views')
    const select = wrapper.get('#saved-view-select')
    expect(select.element.tagName).toBe('SELECT')
    expect(select.findAll('option').map((option) => option.text()))
      .toEqual(['Choose a saved view', 'Alpha', 'Beta'])
    expect(wrapper.findAll('button').map((item) => item.text().trim()))
      .toEqual(['Apply view', 'Delete view', 'Save view'])
    const nameLabel = wrapper.get('label[for="saved-view-name"]')
    expect(nameLabel.text()).toBe('View name')
    expect(wrapper.get('#saved-view-name').element.tagName).toBe('INPUT')
    expect(button(wrapper, 'Apply view').attributes('disabled')).toBeDefined()
    expect(button(wrapper, 'Delete view').attributes('disabled')).toBeDefined()
    expect(button(wrapper, 'Save view').attributes('disabled')).toBeUndefined()
  })

  it('loads every saved-view page for one kind and sorts options case-insensitively then by ID', async () => {
    mocks.list.mockImplementation(async (_kind: string, page: number) => page === 0
      ? pageOf([view({ id: 3, name: 'Zulu' }), view({ id: 1, name: 'alpha' })], 2, 3)
      : pageOf([view({ id: 2, name: 'Beta' })], 2, 3))
    const wrapper = mountControl('PILOTS')
    await flushPromises()

    expect(mocks.list.mock.calls).toEqual([['PILOTS', 0], ['PILOTS', 1]])
    expect(wrapper.get('#saved-view-select').findAll('option').map((option) => option.text()))
      .toEqual(['Choose a saved view', 'alpha', 'Beta', 'Zulu'])
  })

  it('shows the loading state while the list request is pending', async () => {
    const pending = deferred<ReturnType<typeof pageOf>>()
    mocks.list.mockReturnValue(pending.promise)
    const wrapper = mountControl()
    await nextTick()

    expect(wrapper.text()).toContain('Loading saved views…')
    expect(wrapper.get('.saved-views-loading').attributes('role')).toBe('status')
    expect(button(wrapper, 'Apply view').attributes('disabled')).toBeDefined()
    expect(button(wrapper, 'Delete view').attributes('disabled')).toBeDefined()
    expect(button(wrapper, 'Save view').attributes('disabled')).toBeUndefined()

    pending.resolve(pageOf([view()]))
    await flushPromises()
    expect(wrapper.find('.saved-views-loading').exists()).toBe(false)
    expect(wrapper.get('#saved-view-select').findAll('option')).toHaveLength(2)
  })

  it('caches loaded views by user and kind across a route-query remount', async () => {
    mocks.list.mockResolvedValue(pageOf([view()]))
    const first = mountControl('PILOTS')
    await flushPromises()
    expect(mocks.list).toHaveBeenCalledTimes(1)
    expect(getCachedSavedViews(1, 'PILOTS')).toHaveLength(1)

    first.unmount()
    mounted.splice(mounted.indexOf(first), 1)
    const second = mountControl('PILOTS')
    await flushPromises()
    expect(mocks.list).toHaveBeenCalledTimes(1)
    expect(second.get('#saved-view-select').findAll('option')).toHaveLength(2)

    identity.session.userId = 2
    const otherUser = mountControl('PILOTS')
    await flushPromises()
    expect(mocks.list).toHaveBeenCalledTimes(2)
    otherUser.unmount()
    mounted.splice(mounted.indexOf(otherUser), 1)

    identity.session.userId = 1
    mountControl('MODELS')
    await flushPromises()
    expect(mocks.list.mock.calls.at(-1)).toEqual(['MODELS', 0])
  })

  it('does not cache a failed load and retries with the server message and Retry button', async () => {
    mocks.list.mockRejectedValueOnce(new ApiError(500, 'Saved views unavailable'))
    const wrapper = mountControl()
    await flushPromises()
    expect(wrapper.get('.saved-views-load-error').attributes('role')).toBe('alert')
    expect(wrapper.get('.saved-views-load-error').text()).toContain('Saved views unavailable')
    expect(button(wrapper, 'Apply view').attributes('disabled')).toBeDefined()
    expect(button(wrapper, 'Delete view').attributes('disabled')).toBeDefined()
    expect(button(wrapper, 'Save view').attributes('disabled')).toBeUndefined()
    expect(getCachedSavedViews(1, 'PILOTS')).toBeUndefined()

    mocks.list.mockResolvedValue(pageOf([view()]))
    await button(wrapper, 'Retry').trigger('click')
    await flushPromises()
    expect(mocks.list).toHaveBeenCalledTimes(2)
    expect(wrapper.find('.saved-views-load-error').exists()).toBe(false)
    expect(wrapper.get('#saved-view-select').findAll('option')).toHaveLength(2)
  })

  it('keeps saving usable after a load failure', async () => {
    mocks.list.mockRejectedValueOnce(new ApiError(500, 'Saved views unavailable'))
    mocks.create.mockResolvedValue(view({ id: 5, name: 'Still saves' }))
    const wrapper = mountControl('PILOTS')
    await flushPromises()
    await wrapper.get('#saved-view-name').setValue('Still saves')
    await button(wrapper, 'Save view').trigger('click')
    await flushPromises()
    expect(mocks.create).toHaveBeenCalledTimes(1)
    expect(mocks.create).toHaveBeenCalledWith({
      kind: 'PILOTS', name: 'Still saves', filters: {},
    })
  })
})

describe('SavedViewsControl save behavior', () => {
  it('rejects a blank name without sending a request', async () => {
    const wrapper = mountControl()
    await flushPromises()
    await wrapper.get('#saved-view-name').setValue('   ')
    await button(wrapper, 'Save view').trigger('click')
    await flushPromises()
    expect(wrapper.get('.saved-views-alert').attributes('role')).toBe('alert')
    expect(wrapper.get('.saved-views-alert').text()).toBe('View name is required.')
    expect(mocks.create).not.toHaveBeenCalled()
  })

  it('sends one exact create request from the active route query, disables only Save view while pending, and focuses Save view on success', async () => {
    mocks.list.mockResolvedValue(pageOf([view({ id: 1, name: 'Old view' })]))
    const pending = deferred<ReturnType<typeof view>>()
    mocks.create.mockReturnValue(pending.promise)
    route.query = {
      search: '  Alpha  ', sort: ' flightCount ', order: ' desc ', pilotId: '9',
      page: '2', size: '50', view: 'map', create: '1', copyFrom: '7', unrelated: 'x',
    }
    const wrapper = mountControl('PILOTS')
    await flushPromises()
    await wrapper.get('#saved-view-select').setValue('1')
    await wrapper.get('#saved-view-name').setValue('  New view  ')
    await button(wrapper, 'Save view').trigger('click')
    await nextTick()

    expect(mocks.create).toHaveBeenCalledTimes(1)
    expect(mocks.create).toHaveBeenCalledWith({
      kind: 'PILOTS', name: 'New view', filters: { search: 'Alpha', sort: 'flightCount', order: 'desc' },
    })
    expect(button(wrapper, 'Save view').attributes('disabled')).toBeDefined()
    expect(button(wrapper, 'Apply view').attributes('disabled')).toBeUndefined()
    expect(button(wrapper, 'Delete view').attributes('disabled')).toBeUndefined()
    expect(wrapper.get('#saved-view-name').attributes('disabled')).toBeUndefined()
    expect(wrapper.get('#saved-view-select').attributes('disabled')).toBeUndefined()

    pending.resolve(view({ id: 2, name: 'New view', filters: { search: 'Alpha' } }))
    await flushPromises()
    expect(wrapper.get('.saved-views-status').attributes('role')).toBe('status')
    expect(wrapper.get('.saved-views-status').text()).toBe('View saved.')
    expect((wrapper.get('#saved-view-name').element as HTMLInputElement).value).toBe('')
    expect((wrapper.get('#saved-view-select').element as HTMLSelectElement).value).toBe('2')
    expect(wrapper.get('#saved-view-select').findAll('option').map((option) => option.text()))
      .toEqual(['Choose a saved view', 'New view', 'Old view'])
    expect(document.activeElement).toBe(button(wrapper, 'Save view').element)
    expect(button(wrapper, 'Save view').attributes('disabled')).toBeUndefined()
  })

  it('keeps the name and selection on save failure, shows the server message, and keeps focus on Save view', async () => {
    mocks.list.mockResolvedValue(pageOf([view({ id: 1, name: 'Existing' })]))
    mocks.create.mockRejectedValue(new ApiError(409, 'A saved view with this name already exists'))
    const wrapper = mountControl('PILOTS')
    await flushPromises()
    await wrapper.get('#saved-view-select').setValue('1')
    await wrapper.get('#saved-view-name').setValue('Keep this name')
    await button(wrapper, 'Save view').trigger('click')
    await flushPromises()

    expect(wrapper.get('.saved-views-alert').text()).toBe('A saved view with this name already exists')
    expect((wrapper.get('#saved-view-name').element as HTMLInputElement).value).toBe('Keep this name')
    expect((wrapper.get('#saved-view-select').element as HTMLSelectElement).value).toBe('1')
    expect(document.activeElement).toBe(button(wrapper, 'Save view').element)
  })
})

describe('SavedViewsControl delete and apply behavior', () => {
  it('deletes one selected view, disables only Delete view while pending, and focuses the select on success', async () => {
    mocks.list.mockResolvedValue(pageOf([
      view({ id: 1, name: 'Alpha' }), view({ id: 2, name: 'Beta' }),
    ]))
    const pending = deferred<void>()
    mocks.remove.mockReturnValue(pending.promise)
    const wrapper = mountControl('PILOTS')
    await flushPromises()
    await wrapper.get('#saved-view-select').setValue('1')
    await button(wrapper, 'Delete view').trigger('click')
    await nextTick()

    expect(mocks.remove).toHaveBeenCalledTimes(1)
    expect(mocks.remove).toHaveBeenCalledWith(1)
    expect(button(wrapper, 'Delete view').attributes('disabled')).toBeDefined()
    expect(button(wrapper, 'Apply view').attributes('disabled')).toBeUndefined()
    expect(button(wrapper, 'Save view').attributes('disabled')).toBeUndefined()

    pending.resolve()
    await flushPromises()
    expect(wrapper.get('#saved-view-select').findAll('option').map((option) => option.text()))
      .toEqual(['Choose a saved view', 'Beta'])
    expect((wrapper.get('#saved-view-select').element as HTMLSelectElement).value).toBe('')
    expect(wrapper.get('.saved-views-status').text()).toBe('View deleted.')
    expect(document.activeElement).toBe(wrapper.get('#saved-view-select').element)
    expect(getCachedSavedViews(1, 'PILOTS')?.map((item) => item.id)).toEqual([2])
  })

  it('keeps the list and selection on delete failure, shows the server message, and focuses Delete view', async () => {
    mocks.list.mockResolvedValue(pageOf([view({ id: 1, name: 'Alpha' })]))
    mocks.remove.mockRejectedValue(new ApiError(404, 'Saved view not found'))
    const wrapper = mountControl('PILOTS')
    await flushPromises()
    await wrapper.get('#saved-view-select').setValue('1')
    await button(wrapper, 'Delete view').trigger('click')
    await flushPromises()

    expect(wrapper.get('.saved-views-alert').text()).toBe('Saved view not found')
    expect(wrapper.get('#saved-view-select').findAll('option')).toHaveLength(2)
    expect((wrapper.get('#saved-view-select').element as HTMLSelectElement).value).toBe('1')
    expect(document.activeElement).toBe(button(wrapper, 'Delete view').element)
  })

  it('applies only saved filters, clears other route keys, keeps the selection, and sends no saved-view request', async () => {
    mocks.list.mockResolvedValue(pageOf([view({
      id: 1, name: 'Alpha', filters: { search: 'Alpha', sort: 'flightCount', order: 'desc' },
    })]))
    route.query = { page: '3', search: 'old', pilotId: '9', view: 'map' }
    const wrapper = mountControl('PILOTS')
    await flushPromises()
    await wrapper.get('#saved-view-select').setValue('1')
    const callsBefore = [mocks.list.mock.calls.length, mocks.create.mock.calls.length,
      mocks.remove.mock.calls.length]
    await button(wrapper, 'Apply view').trigger('click')
    await flushPromises()

    expect(mocks.replace).toHaveBeenCalledTimes(1)
    expect(mocks.replace).toHaveBeenCalledWith({
      query: { search: 'Alpha', sort: 'flightCount', order: 'desc' },
    })
    expect([mocks.list.mock.calls.length, mocks.create.mock.calls.length, mocks.remove.mock.calls.length])
      .toEqual(callsBefore)
    expect((wrapper.get('#saved-view-select').element as HTMLSelectElement).value).toBe('1')
  })

  it.each(['ADMIN', 'PILOT', 'VIEWER'] as const)('applies saved views for %s', async (role) => {
    identity.role = role
    mocks.list.mockResolvedValue(pageOf([view({ id: 1, filters: { search: 'Alpha' } })]))
    const wrapper = mountControl('PILOTS')
    await flushPromises()
    await wrapper.get('#saved-view-select').setValue('1')
    await button(wrapper, 'Apply view').trigger('click')
    await flushPromises()
    expect(mocks.replace).toHaveBeenCalledWith({ query: { search: 'Alpha' } })
  })

  it('keeps every saved-view control keyboard reachable with visible native focus', async () => {
    mocks.list.mockResolvedValue(pageOf([view({ id: 1 })]))
    const wrapper = mountControl('PILOTS')
    await flushPromises()
    await wrapper.get('#saved-view-select').setValue('1')
    const controls = [
      wrapper.get('#saved-view-select').element as HTMLElement,
      button(wrapper, 'Apply view').element as HTMLElement,
      button(wrapper, 'Delete view').element as HTMLElement,
      wrapper.get('#saved-view-name').element as HTMLElement,
      button(wrapper, 'Save view').element as HTMLElement,
    ]
    for (const control of controls) {
      expect((control as HTMLButtonElement).disabled).not.toBe(true)
      expect(control.tabIndex).toBeGreaterThanOrEqual(0)
      control.focus()
      expect(document.activeElement).toBe(control)
    }
  })
})

describe('SavedViewsControl responsive layout', () => {
  it('uses overflow-safe layout rules and reports no page-level overflow at 1280x900 and 390x844', async () => {
    const styles = readFileSync(path.resolve(process.cwd(), 'src/style.css'), 'utf8')
    expect(styles).toContain('.saved-views { display: flex; min-width: 0; flex: 1 1 100%; flex-direction: column; gap: 8px; }')
    expect(styles).toContain('.saved-views-row { display: flex; min-width: 0; flex-wrap: wrap; align-items: flex-end; gap: 8px; }')
    expect(styles).toContain('.saved-views-field { display: flex; min-width: 0; flex: 1 1 170px; flex-direction: column; gap: 5px; }')
    expect(styles).toContain('.saved-views-select, .saved-views-input { box-sizing: border-box; width: 100%; min-width: 0; }')
    expect(styles).toContain('.saved-views-action { flex: 0 0 auto; }')
    const source = readFileSync(path.resolve(process.cwd(), 'src/features/savedViews/SavedViewsControl.vue'), 'utf8')
    expect(source).toContain('<section class="saved-views" role="group" aria-label="Saved views">')
    expect(source).toContain('class="filter-select saved-views-select"')
    expect(source).toContain('class="filter-input saved-views-input"')

    mocks.list.mockResolvedValue(pageOf([view({
      id: 1,
      name: 'A long synthetic saved view name that must wrap instead of overflowing the page',
    })]))
    const originalWidth = window.innerWidth
    const originalHeight = window.innerHeight
    try {
      for (const geometry of [{ width: 1280, height: 900 }, { width: 390, height: 844 }]) {
        Object.defineProperty(window, 'innerWidth', { configurable: true, value: geometry.width })
        Object.defineProperty(window, 'innerHeight', { configurable: true, value: geometry.height })
        const wrapper = mountControl()
        await flushPromises()
        expect(wrapper.find('section[role="group"][aria-label="Saved views"]').exists()).toBe(true)
        expect(document.documentElement.scrollWidth).toBeLessThanOrEqual(geometry.width + 1)
        expect(document.body.scrollWidth).toBeLessThanOrEqual(geometry.width + 1)
        wrapper.unmount()
        mounted.splice(mounted.indexOf(wrapper), 1)
      }
    } finally {
      Object.defineProperty(window, 'innerWidth', { configurable: true, value: originalWidth })
      Object.defineProperty(window, 'innerHeight', { configurable: true, value: originalHeight })
    }
  })
})
