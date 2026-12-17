import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { nextTick } from 'vue'
import { ApiError } from '../../api/client'

const mocks = vi.hoisted(() => ({
  listUsers: vi.fn(),
  changeRole: vi.fn(),
  updateUser: vi.fn(),
  deleteUser: vi.fn(),
  listPilots: vi.fn(),
  addManager: vi.fn(),
  removeManager: vi.fn(),
  pilotImage: vi.fn(),
  clearSession: vi.fn(),
  push: vi.fn(),
  sessionUserId: 1,
}))

vi.mock('vue-router', () => ({
  useRouter: () => ({ push: mocks.push }),
}))

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    users: {
      list: mocks.listUsers,
      changeRole: mocks.changeRole,
      update: mocks.updateUser,
      delete: mocks.deleteUser,
    },
    pilots: {
      list: mocks.listPilots,
      addManager: mocks.addManager,
      removeManager: mocks.removeManager,
      image: mocks.pilotImage,
    },
  },
}))

vi.mock('../../stores/auth', () => ({
  useAuthStore: () => ({
    session: { userId: mocks.sessionUserId, username: 'synthetic-admin', role: 'ADMIN' },
    clearSession: mocks.clearSession,
  }),
}))

import UserManagementView from './UserManagementView.vue'

const emptyPage = {
  content: [], totalElements: 0, totalPages: 0, page: 0, size: 20,
}

const users = [
  { id: 1, username: 'admin', name: 'Admin One', email: 'admin@example.org', role: 'ADMIN' },
  { id: 2, username: 'pilot-two', name: 'Pilot Two', email: null, role: 'PILOT' },
  { id: 3, username: 'pilot-three', name: 'Pilot Three', email: 'three@example.org', role: 'PILOT' },
]
const pilots = [{ id: 7, name: 'Managed Pilot', description: null, registration: null, managerIds: [2],
  imageUrl: '/api/pilots/7/image' }]

const mounted: Array<{ unmount: () => void }> = []

function page(content: unknown[] = [], totalElements = content.length) {
  return { ...emptyPage, content, totalElements, totalPages: 1 }
}

function trackedMount() {
  const wrapper = mount(UserManagementView, {
    attachTo: document.body,
    global: {
      stubs: {
        PaginationBar: {
          template: '<div class="pager"><button class="next" type="button" @click="$emit(\'change\', 1)">Next</button></div>',
          emits: ['change'],
        },
      },
    },
  })
  mounted.push(wrapper)
  return wrapper
}

beforeEach(() => {
  mocks.listUsers.mockReset().mockResolvedValue(page(users))
  mocks.listPilots.mockReset().mockResolvedValue(page(pilots))
  mocks.changeRole.mockReset().mockResolvedValue({})
  mocks.updateUser.mockReset().mockResolvedValue({})
  mocks.deleteUser.mockReset().mockResolvedValue(undefined)
  mocks.addManager.mockReset().mockResolvedValue({})
  mocks.removeManager.mockReset().mockResolvedValue({})
  mocks.pilotImage.mockReset().mockResolvedValue(new Blob(['pilot'], { type: 'image/svg+xml' }))
  URL.createObjectURL = vi.fn(() => 'blob:pilot-avatar')
  URL.revokeObjectURL = vi.fn()
  mocks.clearSession.mockReset()
  mocks.push.mockReset().mockResolvedValue(undefined)
  mocks.sessionUserId = 1
})

afterEach(() => {
  mounted.splice(0).forEach((wrapper) => wrapper.unmount())
  vi.restoreAllMocks()
  document.body.innerHTML = ''
})

describe('account names and login identifiers', () => {
  it('shows name, username, and nullable email for administrators', async () => {
    const wrapper = trackedMount()
    await flushPromises()

    expect(wrapper.text()).toContain('Admin One')
    expect(wrapper.text()).toContain('admin@example.org')
    expect(wrapper.text()).toContain('Pilot Two')
    expect(wrapper.text()).toContain('No email')
  })

  it('loads accounts beyond the first page through pagination', async () => {
    mocks.listUsers.mockReset()
      .mockResolvedValueOnce(page(users))
      .mockResolvedValueOnce(page([{ id: 3, username: 'pilot-three', name: 'Pilot Three', email: 'three@example.org', role: 'PILOT' }]))
    const wrapper = trackedMount()
    await flushPromises()

    await wrapper.get('.pager .next').trigger('click')
    await flushPromises()
    expect(mocks.listUsers).toHaveBeenLastCalledWith(1)
    expect(wrapper.text()).toContain('Pilot Three')
  })
})

describe('account edit', () => {
  it('saves an edit and refreshes the visible list', async () => {
    mocks.updateUser.mockResolvedValue({ id: 2, username: 'pilot-two', name: 'Pilot Two Renamed', email: 'two@example.org', role: 'PILOT' })
    const wrapper = trackedMount()
    await flushPromises()

    await wrapper.get('button[aria-label="Edit account pilot-two"]').trigger('click')
    await wrapper.get('#edit-name').setValue('Pilot Two Renamed')
    await wrapper.get('#edit-email').setValue('two@example.org')
    await wrapper.get('form.account-form').trigger('submit')
    await flushPromises()

    expect(mocks.updateUser).toHaveBeenCalledWith(2, expect.objectContaining({
      name: 'Pilot Two Renamed', email: 'two@example.org', username: 'pilot-two', role: 'PILOT', password: '',
    }))
    expect(mocks.listUsers).toHaveBeenCalledTimes(2)
    expect(wrapper.find('.modal-backdrop').exists()).toBe(false)
  })

  it('retains the edit draft and shows field errors on failure', async () => {
    mocks.updateUser.mockRejectedValue(new ApiError(409, 'Email is already in use', { email: 'Email is already in use' }))
    const wrapper = trackedMount()
    await flushPromises()

    await wrapper.get('button[aria-label="Edit account pilot-two"]').trigger('click')
    await wrapper.get('#edit-name').setValue('Pilot Two Renamed')
    await wrapper.get('form.account-form').trigger('submit')
    await flushPromises()

    expect((wrapper.get('#edit-name').element as HTMLInputElement).value).toBe('Pilot Two Renamed')
    expect(wrapper.text()).toContain('Email is already in use')
    expect(mocks.updateUser).toHaveBeenCalledTimes(1)
  })

  it('sends a supplied edit password and leaves a blank password unchanged', async () => {
    mocks.updateUser.mockResolvedValue({ id: 2, username: 'pilot-two', name: 'Pilot Two', email: null, role: 'PILOT' })
    const wrapper = trackedMount()
    await flushPromises()

    await wrapper.get('button[aria-label="Edit account pilot-two"]').trigger('click')
    await wrapper.get('form.account-form').trigger('submit')
    await flushPromises()
    expect(mocks.updateUser).toHaveBeenLastCalledWith(2, expect.objectContaining({ password: '' }))

    await wrapper.get('button[aria-label="Edit account pilot-two"]').trigger('click')
    await wrapper.get('#edit-password').setValue('ChangedPassword123!')
    await wrapper.get('form.account-form').trigger('submit')
    await flushPromises()
    expect(mocks.updateUser).toHaveBeenLastCalledWith(2, expect.objectContaining({ password: 'ChangedPassword123!' }))
  })

  it('clears the local session when an administrator changes their own login identifiers', async () => {
    mocks.sessionUserId = 2
    mocks.updateUser.mockResolvedValue({ id: 2, username: 'pilot-two', name: 'Pilot Two', email: 'two@example.org', role: 'PILOT' })
    const wrapper = trackedMount()
    await flushPromises()

    await wrapper.get('button[aria-label="Edit account pilot-two"]').trigger('click')
    await wrapper.get('#edit-email').setValue('two@example.org')
    await wrapper.get('form.account-form').trigger('submit')
    await flushPromises()

    expect(mocks.clearSession).toHaveBeenCalled()
    expect(mocks.push).toHaveBeenCalledWith({ name: 'login' })
  })

  it('keeps the session for a name-only self edit', async () => {
    mocks.sessionUserId = 2
    mocks.updateUser.mockResolvedValue({ id: 2, username: 'pilot-two', name: 'Pilot Two New Name', email: null, role: 'PILOT' })
    const wrapper = trackedMount()
    await flushPromises()

    await wrapper.get('button[aria-label="Edit account pilot-two"]').trigger('click')
    await wrapper.get('#edit-name').setValue('Pilot Two New Name')
    await wrapper.get('form.account-form').trigger('submit')
    await flushPromises()

    expect(mocks.clearSession).not.toHaveBeenCalled()
    expect(mocks.push).not.toHaveBeenCalled()
  })
})

describe('account deletion', () => {
  it('confirms before deleting and cancel sends no request', async () => {
    const wrapper = trackedMount()
    await flushPromises()

    await wrapper.get('button[aria-label="Delete account pilot-two"]').trigger('click')
    expect(wrapper.text()).toContain('Delete account?')
    await wrapper.get('.account-confirm button.button-secondary').trigger('click')
    await flushPromises()
    expect(mocks.deleteUser).not.toHaveBeenCalled()
    expect(wrapper.find('.account-confirm').exists()).toBe(false)
  })

  it('deletes a confirmed account and refreshes the list', async () => {
    const wrapper = trackedMount()
    await flushPromises()

    await wrapper.get('button[aria-label="Delete account pilot-two"]').trigger('click')
    await wrapper.get('.account-confirm button.button-danger').trigger('click')
    await flushPromises()

    expect(mocks.deleteUser).toHaveBeenCalledWith(2)
    expect(mocks.listUsers).toHaveBeenCalledTimes(2)
    expect(mocks.listPilots).toHaveBeenCalledTimes(2)
  })

  it('returns to sign-in after self-deletion', async () => {
    mocks.sessionUserId = 2
    const wrapper = trackedMount()
    await flushPromises()

    await wrapper.get('button[aria-label="Delete account pilot-two"]').trigger('click')
    await wrapper.get('.account-confirm button.button-danger').trigger('click')
    await flushPromises()

    expect(mocks.clearSession).toHaveBeenCalled()
    expect(mocks.push).toHaveBeenCalledWith({ name: 'login' })
  })
})

describe('role and manager changes', () => {
  it('changes a role and refreshes the list', async () => {
    const wrapper = trackedMount()
    await flushPromises()

    const select = wrapper.get('select[aria-label="Change role for pilot-two"]')
    await select.setValue('VIEWER')
    await nextTick()
    await flushPromises()

    expect(mocks.changeRole).toHaveBeenCalledWith(2, { role: 'VIEWER' })
    expect(mocks.listUsers).toHaveBeenCalledTimes(2)
  })

  it('assigns a manager and refreshes manager assignments', async () => {
    mocks.listPilots.mockReset()
      .mockResolvedValueOnce(page(pilots))
      .mockResolvedValueOnce(page([{ ...pilots[0], managerIds: [2, 1] }]))
    const wrapper = trackedMount()
    await flushPromises()

    expect(mocks.pilotImage).toHaveBeenCalledWith('/api/pilots/7/image')
    const imageCallsBeforeAssignment = mocks.pilotImage.mock.calls.length

    const select = wrapper.get('select[aria-label="Select manager for Managed Pilot"]')
    await select.setValue(3)
    await wrapper.get('button[aria-label="Assign manager to Managed Pilot"]').trigger('click')
    await flushPromises()

    expect(mocks.addManager).toHaveBeenCalledWith(7, { userId: 3 })
    expect(mocks.listPilots).toHaveBeenCalledTimes(2)
    expect(mocks.pilotImage.mock.calls.length).toBeGreaterThan(imageCallsBeforeAssignment)
  })

  it('shows each pilot image or placeholder in the 32 by 32 circular avatar position', async () => {
    const wrapper = trackedMount()
    await flushPromises()

    expect(mocks.pilotImage).toHaveBeenCalledWith('/api/pilots/7/image')
    const avatar = wrapper.get('.assignment-row .assignment-pilot .model-image')
    expect(avatar.classes()).toEqual(expect.arrayContaining(['model-image', 'model-image-avatar']))
    const image = avatar.get('img')
    expect(image.attributes('alt')).toBe('Managed Pilot image')
    expect(image.attributes('src')).toBe('blob:pilot-avatar')
    expect(wrapper.find('.pilot-monogram').exists()).toBe(false)
    expect(wrapper.get('.assignment-pilot').text()).toContain('Managed Pilot')
    expect(wrapper.findAll('.assignment-pilot > span').every((span) => span.classes().includes('model-image')))
      .toBe(true)

    mocks.pilotImage.mockRejectedValueOnce(new Error('offline'))
    const fallbackWrapper = trackedMount()
    await flushPromises()
    expect(fallbackWrapper.find('[role="img"][aria-label="Managed Pilot image"]').exists()).toBe(true)
    expect(fallbackWrapper.find('.pilot-monogram').exists()).toBe(false)
  })
})
