import { flushPromises, mount } from '@vue/test-utils'
import { reactive } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  backup: vi.fn(),
  previewMerge: vi.fn(),
  importMerge: vi.fn(),
  replace: vi.fn(),
  clearSession: vi.fn(),
  auth: { username: 'admin@example.test', role: 'ADMIN' },
}))
const reactiveAuth = reactive(mocks.auth)

vi.mock('../../services/flightlogApi', () => ({
  BACKUP_FORMAT_VERSION: 1,
  flightlogApi: { dataTransfer: {
    backup: mocks.backup,
    previewMerge: mocks.previewMerge,
    importMerge: mocks.importMerge,
  } },
}))

vi.mock('../../stores/auth', () => ({
  useAuthStore: () => Object.assign(reactiveAuth, { clearSession: mocks.clearSession }),
}))

vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-router')>()
  return { ...actual, useRouter: () => ({ replace: mocks.replace }) }
})

import DataTransferView from './DataTransferView.vue'
import { ApiError } from '../../api/client'

const wrappers: Array<{ unmount: () => void }> = []
const blob = new Blob(['{"formatVersion":1}'], { type: 'application/json' })

function trackedMount(options: Parameters<typeof mount>[1] = {}) {
  const wrapper = mount(DataTransferView, options)
  wrappers.push(wrapper)
  return wrapper
}

function actionButton(wrapper: ReturnType<typeof mount>, text: string) {
  const button = wrapper.findAll('button').find((candidate) => candidate.text().includes(text))
  if (!button) throw new Error(`Missing button: ${text}`)
  return button
}

afterEach(() => {
  wrappers.splice(0).forEach((wrapper) => wrapper.unmount())
  vi.restoreAllMocks()
})

beforeEach(() => {
  reactiveAuth.username = 'admin@example.test'
  reactiveAuth.role = 'ADMIN'
  mocks.backup.mockReset().mockResolvedValue({ blob, filename: 'flightlog-backup-20261117T132200Z.json' })
  mocks.previewMerge.mockReset()
  mocks.importMerge.mockReset()
  mocks.replace.mockReset()
  mocks.clearSession.mockReset()
  URL.createObjectURL = vi.fn(() => 'blob:synthetic-backup')
  URL.revokeObjectURL = vi.fn()
  vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})
})

describe('administrator data-transfer view', () => {
  it('explains sensitive contents and starts a JSON attachment download', async () => {
    let resolveBackup!: (value: { blob: Blob; filename: string }) => void
    mocks.backup.mockImplementationOnce(() => new Promise((resolve) => { resolveBackup = resolve }))
    const wrapper = trackedMount()
    expect(wrapper.text()).toContain('stored password hashes and private history')
    expect((wrapper.get('#legacy-seed-mode').element as HTMLSelectElement).value).toBe('merge')
    expect(wrapper.text()).toContain('Merge is the default')
    expect(wrapper.text()).not.toContain('Destructive Replace:')
    expect(wrapper.find('input[type="file"]').exists()).toBe(true)
    await wrapper.get('button.button-primary').trigger('click')
    expect(wrapper.text()).toContain('Preparing a complete backup')
    expect(wrapper.get('button.button-primary').attributes('disabled')).toBeDefined()
    resolveBackup({ blob, filename: 'flightlog-backup-20261117T132200Z.json' })
    await flushPromises()
    expect(mocks.backup).toHaveBeenCalledOnce()
    expect(URL.createObjectURL).toHaveBeenCalledWith(blob)
    expect(wrapper.text()).toContain('Backup download started')
    expect(wrapper.text()).toContain('flightlog-backup-20261117T132200Z.json')
  })

  it('shows a retryable request error', async () => {
    mocks.backup.mockRejectedValueOnce(new Error('synthetic unavailable'))
    const wrapper = trackedMount()
    await wrapper.get('button.button-primary').trigger('click')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('Please retry.')
    expect(wrapper.text()).toContain('Retry download')
  })

  it('does not expose success or activate a download after leaving during a pending request', async () => {
    let resolveBackup!: (value: { blob: Blob; filename: string }) => void
    mocks.backup.mockImplementationOnce(() => new Promise((resolve) => { resolveBackup = resolve }))
    const wrapper = trackedMount()
    await wrapper.get('button.button-primary').trigger('click')
    expect(wrapper.text()).toContain('Preparing a complete backup')
    wrapper.unmount()
    resolveBackup({ blob, filename: 'flightlog-backup-20261117T132200Z.json' })
    await flushPromises()
    expect(URL.createObjectURL).not.toHaveBeenCalled()
    expect(document.querySelector('a[download]')).toBeNull()
  })

  it('previews the selected legacy file, shows counts, and Cancel restores focus without another request', async () => {
    const wrapper = trackedMount({ attachTo: document.body })
    expect(wrapper.text()).toContain(
      'In Merge mode, matching records update by stable key, incoming relationships are replaced, and records missing from the file remain unchanged.',
    )
    const file = new File(['{"users":[]}'], 'legacy.json', { type: 'application/json' })
    const input = wrapper.get('input[type="file"]')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    const preview = {
      previewToken: 'opaque-preview',
      collections: { users: { create: 1, update: 2, noOp: 3 } },
    }
    mocks.previewMerge.mockResolvedValueOnce(preview)
    await actionButton(wrapper, 'Preview merge').trigger('click')
    await flushPromises()
    expect(mocks.previewMerge).toHaveBeenCalledWith(file, 'merge')
    expect(wrapper.text()).toContain('Validated merge preview')
    expect(wrapper.text()).toContain('No data has been changed')
    expect(wrapper.text()).toContain('3')
    const callsBeforeCancel = [mocks.previewMerge.mock.calls.length, mocks.importMerge.mock.calls.length]
    await wrapper.get('button.button-secondary').trigger('click')
    await flushPromises()
    expect(wrapper.find('.preview-result').exists()).toBe(false)
    expect(document.activeElement).toBe(actionButton(wrapper, 'Preview merge').element)
    expect([mocks.previewMerge.mock.calls.length, mocks.importMerge.mock.calls.length]).toEqual(callsBeforeCancel)
  })

  it('identifies Merge while previewing a deferred versioned backup', async () => {
    const wrapper = trackedMount()
    expect(wrapper.text()).toContain(
      'In Merge mode, matching records update by stable key, incoming relationships are replaced, and records missing from the file remain unchanged.',
    )
    const collections = [
      'users', 'pilots', 'models', 'batteries', 'airfields', 'flights', 'charges',
      'maintenanceEntries', 'modelImages', 'comments', 'auditEntries', 'historicalTargets',
    ]
    const file = new File([
      JSON.stringify({ formatVersion: 1, ...Object.fromEntries(collections.map((name) => [name, []])) }),
    ], 'backup.json', { type: 'application/json' })
    const input = wrapper.get('input[type="file"]')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    let resolvePreview!: (value: { previewToken: string; collections: Record<string, never> }) => void
    mocks.previewMerge.mockImplementationOnce(() => new Promise((resolve) => { resolvePreview = resolve }))

    await actionButton(wrapper, 'Preview merge').trigger('click')

    expect(wrapper.get('[role="status"]').text()).toBe(
      'Validating the selected file for merge without changing data…',
    )
    resolvePreview({ previewToken: 'versioned-preview', collections: {} })
    await flushPromises()
    expect(wrapper.find('.preview-result').exists()).toBe(true)
  })

  it('ignores a preview response after the selected file changes and retains the new choice on error', async () => {
    const wrapper = trackedMount()
    const oldFile = new File(['old'], 'old.json', { type: 'application/json' })
    const nextFile = new File(['new'], 'new.json', { type: 'application/json' })
    const input = wrapper.get('input[type="file"]')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [oldFile] })
    await input.trigger('change')
    let resolvePreview!: (value: { previewToken: string; collections: Record<string, never> }) => void
    mocks.previewMerge.mockImplementationOnce(() => new Promise((resolve) => { resolvePreview = resolve }))
    await actionButton(wrapper, 'Preview merge').trigger('click')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [nextFile] })
    await input.trigger('change')
    resolvePreview({ previewToken: 'stale', collections: {} })
    await flushPromises()
    expect(wrapper.find('.preview-result').exists()).toBe(false)
    expect((wrapper.get('input[type="file"]').element as HTMLInputElement).files?.[0]).toBe(nextFile)
    expect(actionButton(wrapper, 'Preview merge').attributes('disabled')).toBeUndefined()

    mocks.previewMerge.mockRejectedValueOnce(new Error('synthetic validation failure'))
    await actionButton(wrapper, 'Preview merge').trigger('click')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('Please retry.')
    expect((wrapper.get('input[type="file"]').element as HTMLInputElement).files?.[0]).toBe(nextFile)
  })

  it('invalidates a pending preview when reactive authenticated identity changes', async () => {
    const wrapper = trackedMount()
    const file = new File(['legacy'], 'legacy.json', { type: 'application/json' })
    const input = wrapper.get('input[type="file"]')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    let resolvePreview!: (value: { previewToken: string; collections: Record<string, never> }) => void
    mocks.previewMerge.mockImplementationOnce(() => new Promise((resolve) => { resolvePreview = resolve }))

    await actionButton(wrapper, 'Preview merge').trigger('click')
    expect(mocks.previewMerge).toHaveBeenCalledOnce()
    reactiveAuth.username = 'different-admin@example.test'
    await flushPromises()
    resolvePreview({ previewToken: 'stale-identity', collections: {} })
    await flushPromises()

    expect(wrapper.find('.preview-result').exists()).toBe(false)
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    expect((wrapper.get('input[type="file"]').element as HTMLInputElement).files?.[0]).toBe(file)
    expect(actionButton(wrapper, 'Preview merge').attributes('disabled')).toBeUndefined()
  })

  it('suppresses duplicate import submissions while the first request is deferred', async () => {
    const wrapper = trackedMount()
    const file = new File(['legacy'], 'legacy.json', { type: 'application/json' })
    const input = wrapper.get('input[type="file"]')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    mocks.previewMerge.mockResolvedValueOnce({
      previewToken: 'deferred-import-token',
      collections:       Object.fromEntries(['users', 'pilots', 'models', 'batteries', 'airfields', 'flights',
        'charges', 'maintenanceEntries', 'modelImages', 'comments', 'auditEntries', 'historicalTargets']
        .map((name) => [name, { create: 0, update: 0, noOp: 0 }])),
    })
    await actionButton(wrapper, 'Preview merge').trigger('click')
    await flushPromises()
    let resolveImport!: (value: { collections: Record<string, { create: number; update: number; noOp: number }>;
      currentUserMustReauthenticate: boolean }) => void
    mocks.importMerge.mockImplementationOnce(() => new Promise((resolve) => { resolveImport = resolve }))

    const importButton = actionButton(wrapper, 'Import merge')
    await importButton.trigger('click')
    await importButton.trigger('click')
    expect(mocks.importMerge).toHaveBeenCalledOnce()
    expect(wrapper.text()).toContain('Applying the validated merge')
    expect(importButton.attributes('disabled')).toBeDefined()
    resolveImport({
      collections: Object.fromEntries(['users', 'pilots', 'models', 'batteries', 'airfields', 'flights',
        'charges', 'maintenanceEntries', 'modelImages', 'comments', 'auditEntries', 'historicalTargets']
        .map((name) => [name, { create: 0, update: 0, noOp: 0 }])),
      currentUserMustReauthenticate: false,
    })
    await flushPromises()
    expect(wrapper.text()).toContain('Merge completed')
  })

  it('retains the selected file and valid preview after non-stale import rejection but clears stale previews', async () => {
    const wrapper = trackedMount()
    const file = new File(['legacy'], 'legacy.json', { type: 'application/json' })
    const input = wrapper.get('input[type="file"]')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    mocks.previewMerge.mockResolvedValueOnce({
      previewToken: 'valid-choice',
      collections: { users: { create: 0, update: 0, noOp: 0 } },
    })
    await actionButton(wrapper, 'Preview merge').trigger('click')
    await flushPromises()
    mocks.importMerge.mockRejectedValueOnce(new ApiError(400, 'Versioned backup data failed validation'))

    await actionButton(wrapper, 'Import merge').trigger('click')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toBe('Versioned backup data failed validation')
    expect(wrapper.find('.preview-result').exists()).toBe(true)
    expect((wrapper.get('input[type="file"]').element as HTMLInputElement).files?.[0]).toBe(file)

    mocks.importMerge.mockRejectedValueOnce(new ApiError(409, 'The preview is no longer current'))
    await actionButton(wrapper, 'Import merge').trigger('click')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toBe('The preview is no longer current')
    expect(wrapper.find('.preview-result').exists()).toBe(false)
    expect((wrapper.get('input[type="file"]').element as HTMLInputElement).files?.[0]).toBe(file)
  })

  it('imports only the validated file and routes to sign-in when the current identity must reauthenticate', async () => {
    const wrapper = trackedMount()
    const file = new File(['{}'], 'legacy.json', { type: 'application/json' })
    const input = wrapper.get('input[type="file"]')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    mocks.previewMerge.mockResolvedValueOnce({
      previewToken: 'preview-1',
      collections: { users: { create: 0, update: 1, noOp: 0 } },
    })
    await actionButton(wrapper, 'Preview merge').trigger('click')
    await flushPromises()
    mocks.importMerge.mockResolvedValueOnce({
      collections: Object.fromEntries(['users', 'pilots', 'models', 'batteries', 'airfields', 'flights',
        'charges', 'maintenanceEntries', 'modelImages', 'comments', 'auditEntries', 'historicalTargets']
        .map((name) => [name, { create: 0, update: name === 'users' ? 1 : 0, noOp: 0 }])),
      currentUserMustReauthenticate: true,
    })
    await actionButton(wrapper, 'Import merge').trigger('click')
    await flushPromises()
    expect(mocks.importMerge).toHaveBeenCalledWith(file, 'merge', 'preview-1')
    expect(mocks.clearSession).toHaveBeenCalledWith(true)
    expect(mocks.replace).toHaveBeenCalledWith({ name: 'login', query: { redirect: '/data-transfer' } })
    expect((wrapper.get('#legacy-seed-mode').element as HTMLSelectElement).value).toBe('merge')
  })

  it('moves focus to the authoritative summary after a successful merge', async () => {
    const wrapper = trackedMount({ attachTo: document.body })
    const file = new File(['{}'], 'legacy.json', { type: 'application/json' })
    const input = wrapper.get('input[type="file"]')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    mocks.previewMerge.mockResolvedValueOnce({
      previewToken: 'preview-2',
      collections: Object.fromEntries(['users', 'pilots', 'models', 'batteries', 'airfields', 'flights',
        'charges', 'maintenanceEntries', 'modelImages', 'comments', 'auditEntries', 'historicalTargets']
        .map((name) => [name, { create: 0, update: 0, noOp: 0 }])),
    })
    await actionButton(wrapper, 'Preview merge').trigger('click')
    await flushPromises()
    mocks.importMerge.mockResolvedValueOnce({
      collections: Object.fromEntries(['users', 'pilots', 'models', 'batteries', 'airfields', 'flights']
        .map((name) => [name, { create: 0, update: 0, noOp: 0 }])),
      currentUserMustReauthenticate: false,
    })
    await actionButton(wrapper, 'Import merge').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('Merge completed')
    expect(wrapper.get('[role="status"][tabindex="-1"]').text())
      .toContain('charges: 0 created, 0 updated, 0 unchanged')
    expect(document.activeElement).toBe(wrapper.get('[role="status"][tabindex="-1"]').element)
    expect(mocks.clearSession).not.toHaveBeenCalled()
    expect(mocks.replace).not.toHaveBeenCalled()
  })

  it('previews Replace counts and warnings, requires separate confirmation, preserves choices on failure, and reauthenticates', async () => {
    const wrapper = trackedMount()
    expect(wrapper.text()).toContain(
      'In Merge mode, matching records update by stable key, incoming relationships are replaced, and records missing from the file remain unchanged.',
    )
    const file = new File(['{"formatVersion":1}'], 'complete.json', { type: 'application/json' })
    const input = wrapper.get('input[type="file"]')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    await wrapper.get('#legacy-seed-mode').setValue('replace')
    expect(wrapper.text()).toContain('replaces all accounts, credentials, records, associations, images, comments, audits, and histories')
    expect(wrapper.text()).toContain('All current sessions, including yours, will be invalidated')
    expect(wrapper.find('.preview-result').exists()).toBe(false)
    mocks.previewMerge.mockResolvedValueOnce({
      previewToken: 'replace-token',
      collections: {},
      replacement: { users: { existing: 3, incoming: 2 }, auditEntries: { existing: 8, incoming: 4 } },
    })
    await actionButton(wrapper, 'Preview replace').trigger('click')
    await flushPromises()
    expect(mocks.previewMerge).toHaveBeenCalledWith(file, 'replace')
    expect(wrapper.text()).toContain('Validated replace preview')
    expect(wrapper.text()).toContain('Existing records removed')
    expect(wrapper.text()).toContain('Incoming records restored')
    expect(wrapper.text()).toContain('3')
    expect(wrapper.text()).toContain('2')
    const submit = actionButton(wrapper, 'Confirm replacement')
    expect(submit.attributes('disabled')).toBeDefined()
    expect(mocks.importMerge).not.toHaveBeenCalled()

    await wrapper.get('.destructive-confirmation input').setValue(true)
    expect(submit.attributes('disabled')).toBeUndefined()
    mocks.importMerge.mockRejectedValueOnce(new ApiError(403, 'Administrator role required'))
    await submit.trigger('click')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toBe('Administrator role required')
    expect((wrapper.get('#legacy-seed-mode').element as HTMLSelectElement).value).toBe('replace')
    expect((input.element as HTMLInputElement).files?.[0]).toBe(file)
    expect((wrapper.get('.destructive-confirmation input').element as HTMLInputElement).checked).toBe(true)
    expect(wrapper.find('.preview-result').exists()).toBe(true)

    mocks.importMerge.mockRejectedValueOnce(new Error('synthetic transport failure'))
    await submit.trigger('click')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('JSON replace failed. Please retry.')

    let resolveReplace!: (value: { collections: Record<string, never>;
      replacement: { users: { existing: number; incoming: number } };
      currentUserMustReauthenticate: boolean }) => void
    mocks.importMerge.mockImplementationOnce(() => new Promise((resolve) => { resolveReplace = resolve }))
    await submit.trigger('click')
    expect(wrapper.get('[role="status"]').text()).toBe('Applying the validated replace…')
    expect(submit.attributes('disabled')).toBeDefined()
    resolveReplace({
      collections: {},
      replacement: { users: { existing: 3, incoming: 2 } },
      currentUserMustReauthenticate: true,
    })
    await flushPromises()
    expect(mocks.importMerge).toHaveBeenLastCalledWith(file, 'replace', 'replace-token', true)
    expect(mocks.clearSession).toHaveBeenCalledWith(true)
    expect(mocks.replace).toHaveBeenCalledWith({ name: 'login', query: { redirect: '/data-transfer' } })
  })

  it('invalidates a pending Replace preview when the mode changes and ignores its stale response', async () => {
    const wrapper = trackedMount()
    const file = new File(['synthetic'], 'backup.json', { type: 'application/json' })
    const input = wrapper.get('input[type="file"]')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    await wrapper.get('#legacy-seed-mode').setValue('replace')
    let resolvePreview!: (value: { previewToken: string; collections: Record<string, never>;
      replacement?: Record<string, { existing: number; incoming: number }> }) => void
    mocks.previewMerge.mockImplementationOnce(() => new Promise((resolve) => { resolvePreview = resolve }))
    await actionButton(wrapper, 'Preview replace').trigger('click')
    await wrapper.get('#legacy-seed-mode').setValue('merge')
    resolvePreview({ previewToken: 'stale-replace', collections: {},
      replacement: { users: { existing: 1, incoming: 1 } } })
    await flushPromises()
    expect(wrapper.find('.preview-result').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('Validated replace preview')
    expect((wrapper.get('#legacy-seed-mode').element as HTMLSelectElement).value).toBe('merge')
    expect((input.element as HTMLInputElement).files?.[0]).toBe(file)
    expect(actionButton(wrapper, 'Preview merge').attributes('disabled')).toBeUndefined()
  })

  it('ignores a pending import response after navigating away', async () => {
    const wrapper = trackedMount()
    const file = new File(['legacy'], 'legacy.json', { type: 'application/json' })
    const input = wrapper.get('input[type="file"]')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    mocks.previewMerge.mockResolvedValueOnce({ previewToken: 'navigation-token', collections: {} })
    await actionButton(wrapper, 'Preview merge').trigger('click')
    await flushPromises()
    let resolveImport!: (value: { collections: Record<string, never>; currentUserMustReauthenticate: boolean }) => void
    mocks.importMerge.mockImplementationOnce(() => new Promise((resolve) => { resolveImport = resolve }))
    await actionButton(wrapper, 'Import merge').trigger('click')
    wrapper.unmount()
    resolveImport({ collections: {}, currentUserMustReauthenticate: true })
    await flushPromises()
    expect(mocks.clearSession).not.toHaveBeenCalled()
    expect(mocks.replace).not.toHaveBeenCalled()
    expect(document.querySelector('.data-transfer-view [role="status"]')).toBeNull()
  })
})
