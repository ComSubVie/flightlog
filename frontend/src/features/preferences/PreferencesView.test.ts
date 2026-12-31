import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../api/client'
import type { UserPreferencesResponse } from '../../api/types'

const mocks = vi.hoisted(() => ({
  get: vi.fn(),
  update: vi.fn(),
  applyTheme: vi.fn(),
}))

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    preferences: {
      get: mocks.get,
      update: mocks.update,
    },
  },
}))

vi.mock('../../theme', () => ({
  applyTheme: mocks.applyTheme,
}))

import PreferencesView from './PreferencesView.vue'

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

async function mountView() {
  const pinia = createPinia()
  setActivePinia(pinia)
  const wrapper = mount(PreferencesView, {
    attachTo: document.body,
    global: { plugins: [pinia] },
  })
  mounted.push(wrapper)
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  mocks.get.mockReset().mockResolvedValue({ theme: 'SYSTEM', timezone: 'UTC' })
  mocks.update.mockReset()
  mocks.applyTheme.mockReset().mockReturnValue(vi.fn())
})

afterEach(() => {
  mounted.splice(0).forEach((wrapper) => wrapper.unmount())
  document.body.innerHTML = ''
  vi.restoreAllMocks()
})

describe('PreferencesView', () => {
  it('shows the heading, loading state, and the loaded form with exact labels, options, datalist, and hint', async () => {
    const pending = deferred<UserPreferencesResponse>()
    mocks.get.mockReturnValue(pending.promise)
    const wrapper = await mountView()
    expect(wrapper.get('h1').text()).toBe('Preferences')
    expect(wrapper.text()).toContain('Loading preferences…')
    expect(wrapper.find('form').exists()).toBe(false)
    expect(mocks.update).not.toHaveBeenCalled()
    pending.resolve({ theme: 'DARK', timezone: 'Europe/Vienna' })
    await flushPromises()

    expect(wrapper.find('form').exists()).toBe(true)
    const themeLabel = wrapper.get('label[for="preferences-theme"]')
    expect(themeLabel.text()).toContain('Theme')
    const select = wrapper.get('select#preferences-theme')
    expect(select.findAll('option').map((option) => [option.text(), option.attributes('value')]))
      .toEqual([['Light', 'LIGHT'], ['Dark', 'DARK'], ['System', 'SYSTEM']])
    expect((select.element as HTMLSelectElement).value).toBe('DARK')

    const timezoneLabel = wrapper.get('label[for="preferences-timezone"]')
    expect(timezoneLabel.text()).toContain('Timezone')
    const input = wrapper.get('input#preferences-timezone')
    expect(input.attributes('list')).toBe('preferences-timezone-options')
    expect(input.attributes('placeholder')).toBe('Europe/Vienna')
    expect((input.element as HTMLInputElement).value).toBe('Europe/Vienna')
    expect(wrapper.text()).toContain('Use an IANA timezone name such as Europe/Vienna.')
    const options = wrapper.get('#preferences-timezone-options').findAll('option')
      .map((option) => option.attributes('value'))
    expect(options).toContain('UTC')
    expect(new Set(options).size).toBe(options.length)
    expect(options).toEqual([...options].sort((left, right) => (left ?? '').localeCompare(right ?? '')))
    expect(wrapper.get('button[type="submit"]').text()).toBe('Save preferences')
    expect(wrapper.find('button[type="button"]').exists()).toBe(false)
    expect(mocks.update).not.toHaveBeenCalled()
  })

  it('shows a load-error state with the server message and retries', async () => {
    mocks.get.mockRejectedValueOnce(new ApiError(503, 'Preferences are temporarily unavailable'))
    const wrapper = await mountView()
    expect(wrapper.text()).toContain('Preferences are temporarily unavailable')
    expect(wrapper.find('form').exists()).toBe(false)
    const retry = wrapper.get('button')
    expect(retry.text()).toBe('Retry')
    mocks.get.mockResolvedValueOnce({ theme: 'LIGHT', timezone: 'UTC' })
    await retry.trigger('click')
    await flushPromises()
    expect(mocks.get).toHaveBeenCalledTimes(2)
    expect(wrapper.find('form').exists()).toBe(true)
    expect((wrapper.get('select#preferences-theme').element as HTMLSelectElement).value).toBe('LIGHT')
  })

  it('trims the timezone, disables only Save while saving, shows status, applies the theme, and keeps focus', async () => {
    const wrapper = await mountView()
    mocks.applyTheme.mockClear()
    await wrapper.get('select#preferences-theme').setValue('DARK')
    expect(mocks.applyTheme).not.toHaveBeenCalledWith('DARK')
    await wrapper.get('input#preferences-timezone').setValue('  Europe/Vienna  ')
    const pending = deferred<UserPreferencesResponse>()
    mocks.update.mockReturnValue(pending.promise)
    await wrapper.get('form').trigger('submit')
    expect(mocks.update).toHaveBeenCalledTimes(1)
    expect(mocks.update).toHaveBeenCalledWith({ theme: 'DARK', timezone: 'Europe/Vienna' })
    const button = wrapper.get('button[type="submit"]')
    expect((button.element as HTMLButtonElement).disabled).toBe(true)
    expect((wrapper.get('select#preferences-theme').element as HTMLSelectElement).disabled).toBe(false)
    expect((wrapper.get('input#preferences-timezone').element as HTMLInputElement).disabled).toBe(false)
    expect(wrapper.get('[role="status"]').text()).toBe('Saving preferences…')
    pending.resolve({ theme: 'DARK', timezone: 'Europe/Vienna' })
    await flushPromises()
    expect((button.element as HTMLButtonElement).disabled).toBe(false)
    expect(wrapper.get('[role="status"]').text()).toBe('Preferences saved.')
    expect((wrapper.get('select#preferences-theme').element as HTMLSelectElement).value).toBe('DARK')
    expect((wrapper.get('input#preferences-timezone').element as HTMLInputElement).value).toBe('Europe/Vienna')
    expect(mocks.applyTheme).toHaveBeenCalledWith('DARK')
    expect(document.activeElement).toBe(button.element)
  })

  it('retains entered values, shows the alert and field errors, removes saving status, and keeps focus on failure', async () => {
    const wrapper = await mountView()
    await wrapper.get('select#preferences-theme').setValue('LIGHT')
    await wrapper.get('input#preferences-timezone').setValue('Invalid/Zone')
    mocks.update.mockRejectedValueOnce(new ApiError(400, 'Timezone must be a valid IANA timezone', {
      timezone: 'Timezone must be a valid IANA timezone',
      theme: 'Theme is not allowed',
    }))
    const button = wrapper.get('button[type="submit"]')
    ;(button.element as HTMLButtonElement).focus()
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect((wrapper.get('select#preferences-theme').element as HTMLSelectElement).value).toBe('LIGHT')
    expect((wrapper.get('input#preferences-timezone').element as HTMLInputElement).value).toBe('Invalid/Zone')
    expect(wrapper.find('[role="status"]').exists()).toBe(false)
    expect(wrapper.get('[role="alert"]').text()).toContain('Timezone must be a valid IANA timezone')
    expect(wrapper.findAll('.field-error').map((error) => error.text()))
      .toEqual(['Theme is not allowed', 'Timezone must be a valid IANA timezone'])
    expect(document.activeElement).toBe(button.element)
  })

  it('accepts server-valid timezone text that is not in the datalist', async () => {
    const wrapper = await mountView()
    await wrapper.get('input#preferences-timezone').setValue('  Antarctica/Troll  ')
    mocks.update.mockResolvedValueOnce({ theme: 'SYSTEM', timezone: 'Antarctica/Troll' })
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.update).toHaveBeenCalledWith({ theme: 'SYSTEM', timezone: 'Antarctica/Troll' })
    expect((wrapper.get('input#preferences-timezone').element as HTMLInputElement).value)
      .toBe('Antarctica/Troll')
  })
})
