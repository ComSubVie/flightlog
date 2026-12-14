import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { passwordExceedsUtf8ByteLimit, passwordUtf8ByteLength } from './passwordValidation'

const mocks = vi.hoisted(() => ({
  login: vi.fn(),
  register: vi.fn(),
  route: { name: 'register', query: {} as Record<string, unknown> },
  push: vi.fn(),
}))

vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-router')>()
  return {
    ...actual,
    useRoute: () => mocks.route,
    useRouter: () => ({ push: mocks.push }),
  }
})

vi.mock('../../stores/auth', () => ({
  useAuthStore: () => ({ login: mocks.login, register: mocks.register }),
}))

import AuthView from './AuthView.vue'

describe('password UTF-8 byte limit', () => {
  beforeEach(() => {
    mocks.route.name = 'register'
    mocks.route.query = {}
    mocks.login.mockResolvedValue(undefined)
    mocks.register.mockResolvedValue(undefined)
  })

  it('counts ASCII and multibyte encodings at the 72-byte boundary', () => {
    expect(passwordUtf8ByteLength('a'.repeat(72))).toBe(72)
    expect(passwordExceedsUtf8ByteLimit('a'.repeat(72))).toBe(false)
    expect(passwordExceedsUtf8ByteLimit('a'.repeat(73))).toBe(true)
    expect(passwordUtf8ByteLength('😀'.repeat(18))).toBe(72)
    expect(passwordExceedsUtf8ByteLimit('😀'.repeat(18))).toBe(false)
    expect(passwordUtf8ByteLength('😀'.repeat(17) + 'abcé')).toBe(73)
    expect(passwordExceedsUtf8ByteLimit('😀'.repeat(17) + 'abcé')).toBe(true)
  })

  it('shows an accessible field error and prevents registration above the byte limit', async () => {
    const wrapper = mount(AuthView, { global: { stubs: { RouterLink: true } } })
    await wrapper.get('#name').setValue('Boundary User')
    await wrapper.get('#email').setValue('boundary@example.org')
    await wrapper.get('#username').setValue('boundary-user')
    await wrapper.get('#password').setValue('a'.repeat(73))
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(mocks.register).not.toHaveBeenCalled()
    const input = wrapper.get('#password')
    expect(input.attributes('aria-invalid')).toBe('true')
    expect(input.attributes('aria-describedby')).toContain('password-error')
    expect(wrapper.get('#password-error').attributes('role')).toBe('alert')
    expect(wrapper.get('#password-error').text()).toContain('72 UTF-8 bytes')
    wrapper.unmount()
  })

  it('accepts 72-byte multibyte registration and prevents over-limit login', async () => {
    const registration = mount(AuthView, { global: { stubs: { RouterLink: true } } })
    const multibytePassword = '😀'.repeat(18)
    await registration.get('#name').setValue('Boundary User')
    await registration.get('#email').setValue('boundary@example.org')
    await registration.get('#username').setValue('boundary-user')
    await registration.get('#password').setValue(multibytePassword)
    await registration.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.register).toHaveBeenCalledWith({
      name: 'Boundary User', username: 'boundary-user', email: 'boundary@example.org',
      password: multibytePassword,
    })
    registration.unmount()

    mocks.route.name = 'login'
    const login = mount(AuthView, { global: { stubs: { RouterLink: true } } })
    await login.get('#username').setValue('boundary-user')
    await login.get('#password').setValue('😀'.repeat(19))
    await login.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.login).not.toHaveBeenCalled()
    expect(login.get('#password-error').text()).toContain('72 UTF-8 bytes')
    login.unmount()
  })
})

describe('registration field validation', () => {
  beforeEach(() => {
    mocks.route.name = 'register'
    mocks.route.query = {}
    mocks.register.mockReset().mockResolvedValue(undefined)
  })

  it('shows field errors and prevents registration for missing or blank name, missing email, and invalid username', async () => {
    const wrapper = mount(AuthView, { global: { stubs: { RouterLink: true } } })
    await wrapper.get('#name').setValue('   ')
    await wrapper.get('#email').setValue('')
    await wrapper.get('#username').setValue('bad name!')
    await wrapper.get('#password').setValue('PilotPassword123!')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(mocks.register).not.toHaveBeenCalled()
    expect(wrapper.get('#name').attributes('aria-invalid')).toBe('true')
    expect(wrapper.get('#email').attributes('aria-invalid')).toBe('true')
    expect(wrapper.get('#username').attributes('aria-invalid')).toBe('true')
    expect(wrapper.text()).toContain('Enter a display name.')
    expect(wrapper.text()).toContain('Enter an email address.')
    expect(wrapper.text()).toContain('Use 3 to 64 letters, digits, dots, underscores, or hyphens.')
    wrapper.unmount()
  })

  it('shows a field error and prevents registration for an invalid email', async () => {
    const wrapper = mount(AuthView, { global: { stubs: { RouterLink: true } } })
    await wrapper.get('#name').setValue('Valid Name')
    await wrapper.get('#email').setValue('not-an-email')
    await wrapper.get('#username').setValue('valid-username')
    await wrapper.get('#password').setValue('PilotPassword123!')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(mocks.register).not.toHaveBeenCalled()
    expect(wrapper.get('#email').attributes('aria-invalid')).toBe('true')
    expect(wrapper.text()).toContain('Enter a valid email address.')
    wrapper.unmount()
  })
})
