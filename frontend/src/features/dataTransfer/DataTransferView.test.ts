import { flushPromises, mount } from '@vue/test-utils'
import { nextTick, reactive } from 'vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  backup: vi.fn(),
  previewMerge: vi.fn(),
  importMerge: vi.fn(),
  exportFlights: vi.fn(),
  batteryExport: vi.fn(),
  listFlightReferences: vi.fn(),
  listPilots: vi.fn(),
  previewFlightImport: vi.fn(),
  importFlightHistory: vi.fn(),
  previewBatteryImport: vi.fn(),
  importBatteryImport: vi.fn(),
  replace: vi.fn(),
  clearSession: vi.fn(),
  anchorClick: vi.fn(),
  route: { fullPath: '/data-transfer' },
  auth: { username: 'admin@example.test', role: 'ADMIN', session: { userId: 1 } as { userId: number } },
}))
const reactiveAuth = reactive(mocks.auth)
const route = reactive(mocks.route)

vi.mock('../../services/flightlogApi', () => ({
  BACKUP_FORMAT_VERSION: 1,
  flightlogApi: {
    dataTransfer: {
      backup: mocks.backup,
      previewMerge: mocks.previewMerge,
      importMerge: mocks.importMerge,
    },
    flightTransfers: {
      export: mocks.exportFlights,
      references: mocks.listFlightReferences,
      previewImport: mocks.previewFlightImport,
      import: mocks.importFlightHistory,
    },
    batteryTransfers: {
      export: mocks.batteryExport,
      previewImport: mocks.previewBatteryImport,
      import: mocks.importBatteryImport,
    },
    pilots: {
      list: mocks.listPilots,
    },
  },
}))

vi.mock('../../stores/auth', () => ({
  useAuthStore: () => Object.assign(reactiveAuth, {
    clearSession: mocks.clearSession,
    hasRole: (...roles: string[]) => roles.includes(reactiveAuth.role),
  }),
}))

vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-router')>()
  return { ...actual, useRouter: () => ({ replace: mocks.replace }), useRoute: () => route }
})

import DataTransferView from './DataTransferView.vue'
import { ApiError } from '../../api/client'

const wrappers: Array<{ unmount: () => void }> = []
const blob = new Blob(['{"formatVersion":1}'], { type: 'application/json' })
const emptyBackupJson = JSON.stringify({
  formatVersion: 1,
  users: [],
  pilots: [],
  models: [],
  batteries: [],
  airfields: [],
  flights: [],
  charges: [],
  maintenanceEntries: [],
  modelImages: [],
  pilotImages: [],
  comments: [],
  auditEntries: [],
  historicalTargets: [],
})

function backupFile(name = 'backup.json'): File {
  return new File([emptyBackupJson], name, { type: 'application/json' })
}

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

function scopedButton(wrapper: ReturnType<typeof mount>, selector: string, text: string) {
  const button = wrapper.findAll(`${selector} button`).find((candidate) => candidate.text().includes(text))
  if (!button) throw new Error(`Missing button ${text} in ${selector}`)
  return button
}

const COLLECTION_NAMES = [
  'users', 'pilots', 'models', 'batteries', 'airfields', 'flights', 'charges',
  'maintenanceEntries', 'modelImages', 'pilotImages', 'comments', 'auditEntries', 'historicalTargets',
]

const ACTION_BUTTON_VARIANTS: Record<string, 'button-primary' | 'button-secondary'> = {
  'Export flights': 'button-secondary',
  'Export batteries': 'button-secondary',
  'Import flights': 'button-secondary',
  'Import batteries': 'button-secondary',
  'Download JSON backup': 'button-primary',
  'Retry download': 'button-secondary',
  'Preview merge': 'button-primary',
  'Preview replace': 'button-primary',
  'Preview replacement': 'button-primary',
  'Import merge': 'button-primary',
  'Confirm replacement': 'button-primary',
  Cancel: 'button-secondary',
}

function assertSharedActionButtons(wrapper: ReturnType<typeof mount>) {
  const buttons = wrapper.findAll('button')
  expect(buttons.length).toBeGreaterThan(0)
  for (const button of buttons) {
    const text = button.text().trim()
    const variant = ACTION_BUTTON_VARIANTS[text]
    if (!variant) throw new Error(`Unexpected action button label: ${text}`)
    expect(button.classes(), text).toContain('button')
    expect(button.classes(), text).toContain(variant)
    expect(button.classes(), text).not.toContain(
      variant === 'button-primary' ? 'button-secondary' : 'button-primary',
    )
  }
}

function tableRows(container: ReturnType<ReturnType<typeof mount>['get']>) {
  return container.findAll('tbody tr').map((row) => {
    const rowHeaders = row.findAll('th[scope="row"]')
    expect(rowHeaders, 'collection row header').toHaveLength(1)
    expect(row.findAll('th'), 'row header cells').toHaveLength(1)
    const cells = row.findAll('th, td')
    expect(cells[0].element).toBe(rowHeaders[0].element)
    return cells.map((cell) => cell.text())
  })
}

const emptyPage = {
  content: [], totalElements: 0, totalPages: 0, number: 0, size: 20,
  first: true, last: true, empty: true, numberOfElements: 0,
}

function selectFlightFile(wrapper: ReturnType<typeof mount>, file: File) {
  const input = wrapper.get('#flight-import-file').element as HTMLInputElement
  Object.defineProperty(input, 'files', { configurable: true, value: [file] })
  return wrapper.get('#flight-import-file').trigger('change')
}

function selectBatteryImportFile(wrapper: ReturnType<typeof mount>, file: File) {
  const input = wrapper.get('#battery-import-file').element as HTMLInputElement
  Object.defineProperty(input, 'files', { configurable: true, value: [file] })
  return wrapper.get('#battery-import-file').trigger('change')
}

function pilotResponse(id: number, name: string, registration: string | null, managerIds: number[]) {
  return {
    id,
    name,
    description: null,
    registration,
    managerIds,
    imageUrl: `/api/pilots/${id}/image`,
  }
}

async function openFlightImport(wrapper: ReturnType<typeof mount>): Promise<void> {
  await actionButton(wrapper, 'Import flights').trigger('click')
}

afterEach(() => {
  wrappers.splice(0).forEach((wrapper) => wrapper.unmount())
  vi.restoreAllMocks()
})

beforeEach(() => {
  reactiveAuth.username = 'admin@example.test'
  reactiveAuth.role = 'ADMIN'
  reactiveAuth.session = { userId: 1 }
  route.fullPath = '/data-transfer'
  mocks.backup.mockReset().mockResolvedValue({ blob, filename: 'flightlog-backup-20261117T132200Z.json' })
  mocks.previewMerge.mockReset()
  mocks.importMerge.mockReset()
  mocks.exportFlights.mockReset().mockResolvedValue({
    blob: new Blob(['synthetic'], { type: 'text/csv' }),
    filename: 'flight-history.csv',
  })
  mocks.batteryExport.mockReset().mockResolvedValue({
    blob: new Blob(['synthetic battery'], { type: 'application/vnd.sqlite3' }),
    filename: 'battery-data.sqlite',
  })
  mocks.listFlightReferences.mockReset().mockResolvedValue(emptyPage)
  mocks.listPilots.mockReset().mockResolvedValue(emptyPage)
  mocks.previewFlightImport.mockReset().mockResolvedValue({
    previewToken: 'synthetic-preview-token',
    mode: 'merge',
    scope: null,
    flights: { create: 2, update: 1, noOp: 3, remove: 0 },
  })
  mocks.importFlightHistory.mockReset().mockResolvedValue({
    flights: { create: 2, update: 1, noOp: 3, remove: 0 },
  })
  mocks.previewBatteryImport.mockReset()
  mocks.importBatteryImport.mockReset()
  mocks.replace.mockReset()
  mocks.clearSession.mockReset()
  mocks.anchorClick.mockReset()
  URL.createObjectURL = vi.fn(() => 'blob:synthetic-backup')
  URL.revokeObjectURL = vi.fn()
  vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(mocks.anchorClick)
})

describe('administrator data-transfer view', () => {
  it('explains sensitive contents and starts a JSON attachment download', async () => {
    let resolveBackup!: (value: { blob: Blob; filename: string }) => void
    mocks.backup.mockImplementationOnce(() => new Promise((resolve) => { resolveBackup = resolve }))
    const wrapper = trackedMount()
    expect(wrapper.text()).toContain('stored password hashes and private history')
    expect(wrapper.text()).toContain('Only complete version-1 backups are accepted for import.')
    expect(wrapper.get('#backup-file').attributes('id')).toBe('backup-file')
    expect((wrapper.get('#backup-mode').element as HTMLSelectElement).value).toBe('merge')
    expect(wrapper.text()).toContain('Merge is the default')
    expect(wrapper.text()).not.toContain('Destructive Replace:')
    expect(wrapper.find('#backup-file').exists()).toBe(true)
    await wrapper.get('.backup-warning button').trigger('click')
    expect(wrapper.text()).toContain('Preparing a complete backup')
    expect(wrapper.get('.backup-warning button').attributes('disabled')).toBeDefined()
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
    await wrapper.get('.backup-warning button').trigger('click')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('Please retry.')
    expect(wrapper.text()).toContain('Retry download')
    expect(actionButton(wrapper, 'Retry download').classes()).toContain('button')
    expect(actionButton(wrapper, 'Retry download').classes()).toContain('button-secondary')
  })

  it('presents distinct section headings, shared action button bases, and structured preview tables', async () => {
    mocks.listFlightReferences.mockResolvedValueOnce({
      ...emptyPage,
      content: [{ key: 'pilot-a', name: 'Managed A', context: 'REG A', writeEligible: true }],
      totalElements: 1,
      totalPages: 1,
    })
    const wrapper = trackedMount()
    await flushPromises()

    expect(wrapper.get('.flight-transfers-part #flight-transfers-title').text()).toBe('Flight transfers')
    expect(wrapper.get('.global-backup-part #global-backup-title').text()).toBe('Global backup')
    expect(wrapper.get('.battery-transfers-part #battery-transfers-title').text()).toBe('Battery transfers')
    expect(wrapper.find('.battery-export-controls #battery-export-format').exists()).toBe(true)
    expect(wrapper.find('.flight-transfers-part .flight-export-controls').exists()).toBe(true)
    expect(wrapper.get('.flight-transfers-part').text()).toContain('Import flights')
    expect(wrapper.find('.global-backup-part .backup-warning').exists()).toBe(true)
    expect(wrapper.find('.global-backup-part .backup-import').exists()).toBe(true)
    expect(wrapper.find('#flight-export-format').exists()).toBe(true)
    expect(wrapper.find('#backup-file').exists()).toBe(true)
    expect(wrapper.find('#backup-mode').exists()).toBe(true)
    assertSharedActionButtons(wrapper)

    await openFlightImport(wrapper)
    await selectFlightFile(wrapper, new File(['header'], 'flights.csv', { type: 'text/csv' }))
    await flushPromises()
    assertSharedActionButtons(wrapper)
    await scopedButton(wrapper, '.flight-import', 'Preview merge').trigger('click')
    await flushPromises()
    assertSharedActionButtons(wrapper)
    await scopedButton(wrapper, '.flight-import', 'Cancel').trigger('click')
    await flushPromises()

    await openFlightImport(wrapper)
    await wrapper.get('#flight-import-mode').setValue('replace')
    await flushPromises()
    await wrapper.get('.pilot-scope-option input').setValue(true)
    await selectFlightFile(wrapper, new File(['header'], 'replacement.csv', { type: 'text/csv' }))
    mocks.previewFlightImport.mockResolvedValueOnce({
      previewToken: 'replace-flight',
      mode: 'replace',
      scope: { pilotKeys: ['pilot-a'], fromDate: null, toDate: null },
      flights: { create: 1, update: 0, noOp: 0, remove: 2 },
    })
    await scopedButton(wrapper, '.flight-import', 'Preview replacement').trigger('click')
    await flushPromises()
    expect(scopedButton(wrapper, '.flight-import', 'Confirm replacement').classes())
      .toEqual(expect.arrayContaining(['button', 'button-primary']))
    assertSharedActionButtons(wrapper)
    await scopedButton(wrapper, '.flight-import', 'Cancel').trigger('click')
    await flushPromises()

    const file = backupFile()
    const input = wrapper.get('#backup-file')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    const mergeCounts = Object.fromEntries(COLLECTION_NAMES.map((name, index) => [
      name, { create: index, update: index + 10, noOp: index + 20 },
    ]))
    mocks.previewMerge.mockResolvedValueOnce({
      previewToken: 'structured-merge-preview',
      collections: mergeCounts,
    })
    await scopedButton(wrapper, '.backup-import', 'Preview merge').trigger('click')
    await flushPromises()
    const mergeResult = wrapper.get('.backup-import .preview-result')
    expect(mergeResult.find('.table-shell .table-scroll table.data-table').exists()).toBe(true)
    expect(mergeResult.get('caption').text()).toBe('Exact records to create, update, or leave unchanged')
    expect(mergeResult.findAll('thead th').map((header) => header.text()))
      .toEqual(['Collection', 'Create', 'Update', 'No change'])
    expect(mergeResult.findAll('tbody tr')).toHaveLength(COLLECTION_NAMES.length)
    expect(mergeResult.findAll('tbody th[scope="row"]').map((header) => header.text()))
      .toEqual(COLLECTION_NAMES)
    expect(tableRows(mergeResult)).toEqual(COLLECTION_NAMES.map((name, index) => [
      name, String(index), String(index + 10), String(index + 20),
    ]))
    assertSharedActionButtons(wrapper)

    await wrapper.get('#backup-mode').setValue('replace')
    const replacementCounts = Object.fromEntries(COLLECTION_NAMES.map((name, index) => [
      name, { existing: index * 2, incoming: index * 2 + 1 },
    ]))
    mocks.previewMerge.mockResolvedValueOnce({
      previewToken: 'structured-replace-preview',
      collections: {},
      replacement: replacementCounts,
    })
    await scopedButton(wrapper, '.backup-import', 'Preview replace').trigger('click')
    await flushPromises()
    const replaceResult = wrapper.get('.backup-import .preview-result')
    expect(replaceResult.find('.table-shell .table-scroll table.data-table').exists()).toBe(true)
    expect(replaceResult.get('caption').text()).toBe('Exact records currently stored and incoming from this file')
    expect(replaceResult.findAll('thead th').map((header) => header.text()))
      .toEqual(['Collection', 'Existing records removed', 'Incoming records restored'])
    expect(replaceResult.findAll('tbody tr')).toHaveLength(COLLECTION_NAMES.length)
    expect(replaceResult.findAll('tbody th[scope="row"]').map((header) => header.text()))
      .toEqual(COLLECTION_NAMES)
    expect(tableRows(replaceResult)).toEqual(COLLECTION_NAMES.map((name, index) => [
      name, String(index * 2), String(index * 2 + 1),
    ]))
    expect(scopedButton(wrapper, '.backup-import', 'Confirm replacement').classes())
      .toEqual(expect.arrayContaining(['button', 'button-primary']))
    assertSharedActionButtons(wrapper)
  })

  it('does not expose success or activate a download after leaving during a pending request', async () => {
    let resolveBackup!: (value: { blob: Blob; filename: string }) => void
    mocks.backup.mockImplementationOnce(() => new Promise((resolve) => { resolveBackup = resolve }))
    const wrapper = trackedMount()
    await wrapper.get('.backup-warning button').trigger('click')
    expect(wrapper.text()).toContain('Preparing a complete backup')
    wrapper.unmount()
    resolveBackup({ blob, filename: 'flightlog-backup-20261117T132200Z.json' })
    await flushPromises()
    expect(URL.createObjectURL).not.toHaveBeenCalled()
    expect(document.querySelector('a[download]')).toBeNull()
  })

  it('previews the selected version-1 backup, shows counts, and Cancel restores focus without another request', async () => {
    const wrapper = trackedMount({ attachTo: document.body })
    expect(wrapper.text()).toContain(
      'In Merge mode, matching records update by stable key, incoming relationships are replaced, and records missing from the file remain unchanged.',
    )
    const file = backupFile()
    const input = wrapper.get('#backup-file')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    const preview = {
      previewToken: 'opaque-preview',
      collections: { users: { create: 1, update: 2, noOp: 3 } },
    }
    mocks.previewMerge.mockResolvedValueOnce(preview)
    await scopedButton(wrapper, '.backup-import', 'Preview merge').trigger('click')
    await flushPromises()
    expect(mocks.previewMerge).toHaveBeenCalledWith(file, 'merge')
    expect(wrapper.text()).toContain('Validated merge preview')
    expect(wrapper.text()).toContain('No data has been changed')
    expect(wrapper.text()).toContain('3')
    const callsBeforeCancel = [mocks.previewMerge.mock.calls.length, mocks.importMerge.mock.calls.length]
    await scopedButton(wrapper, '.backup-import', 'Cancel').trigger('click')
    await flushPromises()
    expect(wrapper.find('.backup-import .preview-result').exists()).toBe(false)
    expect(document.activeElement).toBe(scopedButton(wrapper, '.backup-import', 'Preview merge').element)
    expect([mocks.previewMerge.mock.calls.length, mocks.importMerge.mock.calls.length]).toEqual(callsBeforeCancel)
  })

  it('identifies Merge while previewing a deferred versioned backup', async () => {
    const wrapper = trackedMount()
    expect(wrapper.text()).toContain(
      'In Merge mode, matching records update by stable key, incoming relationships are replaced, and records missing from the file remain unchanged.',
    )
    const collections = [
      'users', 'pilots', 'models', 'batteries', 'airfields', 'flights', 'charges',
      'maintenanceEntries', 'modelImages', 'pilotImages', 'comments', 'auditEntries', 'historicalTargets',
    ]
    const file = new File([
      JSON.stringify({ formatVersion: 1, ...Object.fromEntries(collections.map((name) => [name, []])) }),
    ], 'backup.json', { type: 'application/json' })
    const input = wrapper.get('#backup-file')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    let resolvePreview!: (value: { previewToken: string; collections: Record<string, never> }) => void
    mocks.previewMerge.mockImplementationOnce(() => new Promise((resolve) => { resolvePreview = resolve }))

    await scopedButton(wrapper, '.backup-import', 'Preview merge').trigger('click')

    expect(wrapper.get('.backup-import [role="status"]').text()).toBe(
      'Validating the selected file for merge without changing data…',
    )
    resolvePreview({ previewToken: 'versioned-preview', collections: {} })
    await flushPromises()
    expect(wrapper.find('.preview-result').exists()).toBe(true)
  })

  it('ignores a preview response after the selected file changes and retains the new choice on error', async () => {
    const wrapper = trackedMount()
    const oldFile = backupFile('old.json')
    const nextFile = backupFile('new.json')
    const input = wrapper.get('#backup-file')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [oldFile] })
    await input.trigger('change')
    let resolvePreview!: (value: { previewToken: string; collections: Record<string, never> }) => void
    mocks.previewMerge.mockImplementationOnce(() => new Promise((resolve) => { resolvePreview = resolve }))
    await scopedButton(wrapper, '.backup-import', 'Preview merge').trigger('click')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [nextFile] })
    await input.trigger('change')
    resolvePreview({ previewToken: 'stale', collections: {} })
    await flushPromises()
    expect(wrapper.find('.backup-import .preview-result').exists()).toBe(false)
    expect((wrapper.get('#backup-file').element as HTMLInputElement).files?.[0]).toBe(nextFile)
    expect(scopedButton(wrapper, '.backup-import', 'Preview merge').attributes('disabled')).toBeUndefined()

    mocks.previewMerge.mockRejectedValueOnce(new Error('synthetic validation failure'))
    await scopedButton(wrapper, '.backup-import', 'Preview merge').trigger('click')
    await flushPromises()
    expect(wrapper.get('.backup-import [role="alert"]').text()).toContain('Please retry.')
    expect((wrapper.get('#backup-file').element as HTMLInputElement).files?.[0]).toBe(nextFile)
  })

  it('invalidates a pending preview when reactive authenticated identity changes', async () => {
    const wrapper = trackedMount()
    const file = backupFile()
    const input = wrapper.get('#backup-file')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    let resolvePreview!: (value: { previewToken: string; collections: Record<string, never> }) => void
    mocks.previewMerge.mockImplementationOnce(() => new Promise((resolve) => { resolvePreview = resolve }))

    await scopedButton(wrapper, '.backup-import', 'Preview merge').trigger('click')
    expect(mocks.previewMerge).toHaveBeenCalledOnce()
    reactiveAuth.username = 'different-admin@example.test'
    await flushPromises()
    resolvePreview({ previewToken: 'stale-identity', collections: {} })
    await flushPromises()

    expect(wrapper.find('.backup-import .preview-result').exists()).toBe(false)
    expect(wrapper.find('.backup-import [role="alert"]').exists()).toBe(false)
    expect((wrapper.get('#backup-file').element as HTMLInputElement).files?.[0]).toBe(file)
    expect(scopedButton(wrapper, '.backup-import', 'Preview merge').attributes('disabled')).toBeUndefined()
  })

  it('suppresses duplicate import submissions while the first request is deferred', async () => {
    const wrapper = trackedMount()
    const file = backupFile()
    const input = wrapper.get('#backup-file')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    mocks.previewMerge.mockResolvedValueOnce({
      previewToken: 'deferred-import-token',
      collections:       Object.fromEntries(['users', 'pilots', 'models', 'batteries', 'airfields', 'flights',
        'charges', 'maintenanceEntries', 'modelImages', 'pilotImages', 'comments', 'auditEntries', 'historicalTargets']
        .map((name) => [name, { create: 0, update: 0, noOp: 0 }])),
    })
    await scopedButton(wrapper, '.backup-import', 'Preview merge').trigger('click')
    await flushPromises()
    let resolveImport!: (value: { collections: Record<string, { create: number; update: number; noOp: number }>;
      currentUserMustReauthenticate: boolean }) => void
    mocks.importMerge.mockImplementationOnce(() => new Promise((resolve) => { resolveImport = resolve }))

    const importButton = scopedButton(wrapper, '.backup-import', 'Import merge')
    await importButton.trigger('click')
    await importButton.trigger('click')
    expect(mocks.importMerge).toHaveBeenCalledOnce()
    expect(wrapper.get('.backup-import').text()).toContain('Applying the validated merge')
    expect(importButton.attributes('disabled')).toBeDefined()
    resolveImport({
      collections: Object.fromEntries(['users', 'pilots', 'models', 'batteries', 'airfields', 'flights',
        'charges', 'maintenanceEntries', 'modelImages', 'pilotImages', 'comments', 'auditEntries', 'historicalTargets']
        .map((name) => [name, { create: 0, update: 0, noOp: 0 }])),
      currentUserMustReauthenticate: false,
    })
    await flushPromises()
    expect(wrapper.get('.backup-import').text()).toContain('Merge completed')
  })

  it('retains the selected file and valid preview after non-stale import rejection but clears stale previews', async () => {
    const wrapper = trackedMount()
    const file = backupFile()
    const input = wrapper.get('#backup-file')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    mocks.previewMerge.mockResolvedValueOnce({
      previewToken: 'valid-choice',
      collections: { users: { create: 0, update: 0, noOp: 0 } },
    })
    await scopedButton(wrapper, '.backup-import', 'Preview merge').trigger('click')
    await flushPromises()
    mocks.importMerge.mockRejectedValueOnce(new ApiError(400, 'Versioned backup data failed validation'))

    await scopedButton(wrapper, '.backup-import', 'Import merge').trigger('click')
    await flushPromises()
    expect(wrapper.get('.backup-import [role="alert"]').text()).toBe('Versioned backup data failed validation')
    expect(wrapper.find('.backup-import .preview-result').exists()).toBe(true)
    expect((wrapper.get('#backup-file').element as HTMLInputElement).files?.[0]).toBe(file)

    mocks.importMerge.mockRejectedValueOnce(new ApiError(409, 'The preview is no longer current'))
    await scopedButton(wrapper, '.backup-import', 'Import merge').trigger('click')
    await flushPromises()
    expect(wrapper.get('.backup-import [role="alert"]').text()).toBe('The preview is no longer current')
    expect(wrapper.find('.backup-import .preview-result').exists()).toBe(false)
    expect((wrapper.get('#backup-file').element as HTMLInputElement).files?.[0]).toBe(file)
  })

  it('imports only the validated file and routes to sign-in when the current identity must reauthenticate', async () => {
    const wrapper = trackedMount()
    const file = backupFile()
    const input = wrapper.get('#backup-file')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    mocks.previewMerge.mockResolvedValueOnce({
      previewToken: 'preview-1',
      collections: { users: { create: 0, update: 1, noOp: 0 } },
    })
    await scopedButton(wrapper, '.backup-import', 'Preview merge').trigger('click')
    await flushPromises()
    mocks.importMerge.mockResolvedValueOnce({
      collections: Object.fromEntries(['users', 'pilots', 'models', 'batteries', 'airfields', 'flights',
        'charges', 'maintenanceEntries', 'modelImages', 'pilotImages', 'comments', 'auditEntries', 'historicalTargets']
        .map((name) => [name, { create: 0, update: name === 'users' ? 1 : 0, noOp: 0 }])),
      currentUserMustReauthenticate: true,
    })
    await scopedButton(wrapper, '.backup-import', 'Import merge').trigger('click')
    await flushPromises()
    expect(mocks.importMerge).toHaveBeenCalledWith(file, 'merge', 'preview-1')
    expect(mocks.clearSession).toHaveBeenCalledWith(true)
    expect(mocks.replace).toHaveBeenCalledWith({ name: 'login', query: { redirect: '/data-transfer' } })
    expect((wrapper.get('#backup-mode').element as HTMLSelectElement).value).toBe('merge')
  })

  it('moves focus to the authoritative structured summary after a successful merge', async () => {
    const wrapper = trackedMount({ attachTo: document.body })
    const file = backupFile()
    const input = wrapper.get('#backup-file')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    mocks.previewMerge.mockResolvedValueOnce({
      previewToken: 'preview-2',
      collections: Object.fromEntries(COLLECTION_NAMES
        .map((name) => [name, { create: 0, update: 0, noOp: 0 }])),
    })
    await scopedButton(wrapper, '.backup-import', 'Preview merge').trigger('click')
    await flushPromises()
    mocks.importMerge.mockResolvedValueOnce({
      collections: Object.fromEntries(COLLECTION_NAMES.map((name, index) => [
        name, { create: index, update: index + 10, noOp: index + 20 },
      ])),
      currentUserMustReauthenticate: false,
    })
    await scopedButton(wrapper, '.backup-import', 'Import merge').trigger('click')
    await flushPromises()
    expect(wrapper.get('.backup-import').text()).toContain('Merge completed')
    const summary = wrapper.get('.backup-import [role="status"][tabindex="-1"]')
    expect(summary.get('h3').text()).toBe('Merge completed')
    expect(summary.text()).not.toContain('charges: 0 created')
    expect(summary.findAll('thead th').map((header) => header.text()))
      .toEqual(['Collection', 'Create', 'Update', 'Unchanged'])
    expect(summary.findAll('tbody tr')).toHaveLength(COLLECTION_NAMES.length)
    expect(tableRows(summary)).toEqual(COLLECTION_NAMES.map((name, index) => [
      name, String(index), String(index + 10), String(index + 20),
    ]))
    expect(document.activeElement).toBe(summary.element)
    expect(mocks.clearSession).not.toHaveBeenCalled()
    expect(mocks.replace).not.toHaveBeenCalled()
  })

  it('renders a structured Replacement completed summary when a replace import does not require reauthentication', async () => {
    const wrapper = trackedMount({ attachTo: document.body })
    const file = backupFile()
    const input = wrapper.get('#backup-file')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    await wrapper.get('#backup-mode').setValue('replace')
    mocks.previewMerge.mockResolvedValueOnce({
      previewToken: 'replace-preview-2',
      collections: {},
      replacement: { users: { existing: 1, incoming: 1 } },
    })
    await scopedButton(wrapper, '.backup-import', 'Preview replace').trigger('click')
    await flushPromises()
    await wrapper.get('.backup-import .destructive-confirmation input').setValue(true)
    mocks.importMerge.mockResolvedValueOnce({
      collections: Object.fromEntries(COLLECTION_NAMES.map((name, index) => [
        name, { create: index + 30, update: index + 40, noOp: index + 50 },
      ])),
      replacement: { users: { existing: 1, incoming: 1 } },
      currentUserMustReauthenticate: false,
    })
    await scopedButton(wrapper, '.backup-import', 'Confirm replacement').trigger('click')
    await flushPromises()
    expect(mocks.importMerge).toHaveBeenCalledWith(file, 'replace', 'replace-preview-2', true)
    const summary = wrapper.get('.backup-import [role="status"][tabindex="-1"]')
    expect(summary.get('h3').text()).toBe('Replacement completed')
    expect(summary.findAll('tbody tr')).toHaveLength(COLLECTION_NAMES.length)
    expect(tableRows(summary)).toEqual(COLLECTION_NAMES.map((name, index) => [
      name, String(index + 30), String(index + 40), String(index + 50),
    ]))
    expect(document.activeElement).toBe(summary.element)
    expect(mocks.clearSession).not.toHaveBeenCalled()
    expect(mocks.replace).not.toHaveBeenCalled()
  })

  it('previews Replace counts and warnings, requires separate confirmation, preserves choices on failure, and reauthenticates', async () => {
    const wrapper = trackedMount()
    expect(wrapper.get('.backup-import').text()).toContain(
      'In Merge mode, matching records update by stable key, incoming relationships are replaced, and records missing from the file remain unchanged.',
    )
    const file = backupFile('complete.json')
    const input = wrapper.get('#backup-file')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    await wrapper.get('#backup-mode').setValue('replace')
    expect(wrapper.get('.backup-import').text()).toContain('replaces all accounts, credentials, records, associations, images, comments, audits, and histories')
    expect(wrapper.get('.backup-import').text()).toContain('All current sessions, including yours, will be invalidated')
    expect(wrapper.find('.backup-import .preview-result').exists()).toBe(false)
    mocks.previewMerge.mockResolvedValueOnce({
      previewToken: 'replace-token',
      collections: {},
      replacement: { users: { existing: 3, incoming: 2 }, auditEntries: { existing: 8, incoming: 4 } },
    })
    await scopedButton(wrapper, '.backup-import', 'Preview replace').trigger('click')
    await flushPromises()
    expect(mocks.previewMerge).toHaveBeenCalledWith(file, 'replace')
    expect(wrapper.get('.backup-import').text()).toContain('Validated replace preview')
    expect(wrapper.get('.backup-import').text()).toContain('Existing records removed')
    expect(wrapper.get('.backup-import').text()).toContain('Incoming records restored')
    expect(wrapper.get('.backup-import').text()).toContain('3')
    expect(wrapper.get('.backup-import').text()).toContain('2')
    const submit = scopedButton(wrapper, '.backup-import', 'Confirm replacement')
    expect(submit.attributes('disabled')).toBeDefined()
    expect(mocks.importMerge).not.toHaveBeenCalled()

    await wrapper.get('.backup-import .destructive-confirmation input').setValue(true)
    expect(submit.attributes('disabled')).toBeUndefined()
    mocks.importMerge.mockRejectedValueOnce(new ApiError(403, 'Administrator role required'))
    await submit.trigger('click')
    await flushPromises()
    expect(wrapper.get('.backup-import [role="alert"]').text()).toBe('Administrator role required')
    expect((wrapper.get('#backup-mode').element as HTMLSelectElement).value).toBe('replace')
    expect((input.element as HTMLInputElement).files?.[0]).toBe(file)
    expect((wrapper.get('.backup-import .destructive-confirmation input').element as HTMLInputElement).checked).toBe(true)
    expect(wrapper.find('.backup-import .preview-result').exists()).toBe(true)

    mocks.importMerge.mockRejectedValueOnce(new Error('synthetic transport failure'))
    await submit.trigger('click')
    await flushPromises()
    expect(wrapper.get('.backup-import [role="alert"]').text()).toContain('JSON replace failed. Please retry.')

    let resolveReplace!: (value: { collections: Record<string, never>;
      replacement: { users: { existing: number; incoming: number } };
      currentUserMustReauthenticate: boolean }) => void
    mocks.importMerge.mockImplementationOnce(() => new Promise((resolve) => { resolveReplace = resolve }))
    await submit.trigger('click')
    expect(wrapper.get('.backup-import [role="status"]').text()).toBe('Applying the validated replace…')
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
    const file = backupFile()
    const input = wrapper.get('#backup-file')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    await wrapper.get('#backup-mode').setValue('replace')
    let resolvePreview!: (value: { previewToken: string; collections: Record<string, never>;
      replacement?: Record<string, { existing: number; incoming: number }> }) => void
    mocks.previewMerge.mockImplementationOnce(() => new Promise((resolve) => { resolvePreview = resolve }))
    await scopedButton(wrapper, '.backup-import', 'Preview replace').trigger('click')
    await wrapper.get('#backup-mode').setValue('merge')
    resolvePreview({ previewToken: 'stale-replace', collections: {},
      replacement: { users: { existing: 1, incoming: 1 } } })
    await flushPromises()
    expect(wrapper.find('.backup-import .preview-result').exists()).toBe(false)
    expect(wrapper.get('.backup-import').text()).not.toContain('Validated replace preview')
    expect((wrapper.get('#backup-mode').element as HTMLSelectElement).value).toBe('merge')
    expect((input.element as HTMLInputElement).files?.[0]).toBe(file)
    expect(scopedButton(wrapper, '.backup-import', 'Preview merge').attributes('disabled')).toBeUndefined()
  })

  it('ignores a pending import response after navigating away', async () => {
    const wrapper = trackedMount()
    const file = backupFile()
    const input = wrapper.get('#backup-file')
    Object.defineProperty(input.element, 'files', { configurable: true, value: [file] })
    await input.trigger('change')
    mocks.previewMerge.mockResolvedValueOnce({ previewToken: 'navigation-token', collections: {} })
    await scopedButton(wrapper, '.backup-import', 'Preview merge').trigger('click')
    await flushPromises()
    let resolveImport!: (value: { collections: Record<string, never>; currentUserMustReauthenticate: boolean }) => void
    mocks.importMerge.mockImplementationOnce(() => new Promise((resolve) => { resolveImport = resolve }))
    await scopedButton(wrapper, '.backup-import', 'Import merge').trigger('click')
    wrapper.unmount()
    resolveImport({ collections: {}, currentUserMustReauthenticate: true })
    await flushPromises()
    expect(mocks.clearSession).not.toHaveBeenCalled()
    expect(mocks.replace).not.toHaveBeenCalled()
    expect(document.querySelector('.data-transfer-view [role="status"]')).toBeNull()
  })
})

describe('data-transfer role visibility', () => {
  it.each(['ADMIN', 'PILOT', 'VIEWER'] as const)('%s sees role-appropriate flight transfer and backup sections', async (role) => {
    reactiveAuth.role = role
    const wrapper = trackedMount()
    await flushPromises()

    expect(wrapper.get('h1').text()).toBe('Data transfer')
    expect(wrapper.get('.flight-transfers-part #flight-transfers-title').text()).toBe('Flight transfers')
    expect(wrapper.find('.flight-export-controls').exists()).toBe(true)
    expect(wrapper.find('#flight-export-format').exists()).toBe(true)
    expect(wrapper.get('.battery-transfers-part #battery-transfers-title').text()).toBe('Battery transfers')
    expect(wrapper.find('#battery-export-format').exists()).toBe(true)
    expect(wrapper.findAll('.battery-export-controls button').some((button) => button.text().trim() === 'Export batteries')).toBe(true)
    const hasImport = role === 'ADMIN' || role === 'PILOT'
    const isAdmin = role === 'ADMIN'
    expect(wrapper.find('.global-backup-part').exists()).toBe(isAdmin)
    expect(wrapper.find('#global-backup-title').exists()).toBe(isAdmin)
    if (isAdmin) expect(wrapper.get('#global-backup-title').text()).toBe('Global backup')
    expect(wrapper.findAll('button').some((button) => button.text().trim() === 'Import flights')).toBe(hasImport)
    expect(wrapper.find('.backup-warning').exists()).toBe(isAdmin)
    expect(wrapper.find('.backup-import').exists()).toBe(isAdmin)
    expect(wrapper.find('#backup-file').exists()).toBe(isAdmin)
    expect(wrapper.find('#backup-mode').exists()).toBe(isAdmin)
    expect(wrapper.text().includes('stored password hashes and private history')).toBe(isAdmin)
    if (hasImport) {
      await openFlightImport(wrapper)
      expect(wrapper.find('.flight-import').exists()).toBe(true)
    } else {
      expect(wrapper.find('.flight-import').exists()).toBe(false)
      expect(mocks.listFlightReferences).not.toHaveBeenCalled()
    }
  })
})

describe('flight export on data transfer', () => {
  it.each(['ADMIN', 'PILOT', 'VIEWER'] as const)('%s exports selections without flight filters and shows BOM only for CSV', async (role) => {
    reactiveAuth.role = role
    const wrapper = trackedMount()
    await flushPromises()

    const format = wrapper.get('#flight-export-format').element as HTMLSelectElement
    expect(format.value).toBe('csv')
    expect([...format.options].map((option) => option.value)).toEqual(['csv', 'xlsx'])
    expect((wrapper.get('.export-bom input').element as HTMLInputElement).checked).toBe(false)

    await scopedButton(wrapper, '.flight-export-controls', 'Export flights').trigger('click')
    await flushPromises()
    expect(mocks.exportFlights).toHaveBeenLastCalledWith({ format: 'csv', bom: false })
    expect(URL.createObjectURL).toHaveBeenCalledWith(expect.any(Blob))
    expect(mocks.anchorClick).toHaveBeenCalled()
    expect(wrapper.get('.flight-export-controls').text()).toContain('Saved flight-history.csv')

    await wrapper.get('.export-bom input').setValue(true)
    await scopedButton(wrapper, '.flight-export-controls', 'Export flights').trigger('click')
    await flushPromises()
    expect(mocks.exportFlights).toHaveBeenLastCalledWith({ format: 'csv', bom: true })

    await wrapper.get('#flight-export-format').setValue('xlsx')
    expect(wrapper.find('.export-bom').exists()).toBe(false)
    await scopedButton(wrapper, '.flight-export-controls', 'Export flights').trigger('click')
    await flushPromises()
    expect(mocks.exportFlights).toHaveBeenLastCalledWith({ format: 'xlsx', bom: false })
  })

  it('shows accessible errors without downloading', async () => {
    reactiveAuth.role = 'VIEWER'
    mocks.exportFlights.mockRejectedValueOnce(new ApiError(503, 'Synthetic export failure.'))
    const wrapper = trackedMount()
    await flushPromises()

    await scopedButton(wrapper, '.flight-export-controls', 'Export flights').trigger('click')
    await flushPromises()

    expect(wrapper.get('.flight-export-controls [role="alert"]').text()).toBe('Synthetic export failure.')
    expect(URL.createObjectURL).not.toHaveBeenCalled()
    expect(mocks.anchorClick).not.toHaveBeenCalled()
    expect(wrapper.text()).not.toContain('Saved flight-history.csv')
  })

  it('ignores late export completion after route navigation or unmount', async () => {
    reactiveAuth.role = 'PILOT'
    let resolveDownload!: (value: { blob: Blob; filename: string }) => void
    mocks.exportFlights.mockReturnValueOnce(new Promise((resolve) => { resolveDownload = resolve }))
    const wrapper = trackedMount()
    await flushPromises()

    await scopedButton(wrapper, '.flight-export-controls', 'Export flights').trigger('click')
    await nextTick()
    expect(wrapper.get('.flight-export-controls button').text()).toContain('Preparing export…')
    expect(wrapper.get('.flight-export-controls [role="status"]').text()).toBe('Preparing flight export')
    route.fullPath = '/models'
    await nextTick()
    resolveDownload({ blob: new Blob(['stale']), filename: 'flight-history.csv' })
    await flushPromises()
    expect(URL.createObjectURL).not.toHaveBeenCalled()
    expect(mocks.anchorClick).not.toHaveBeenCalled()
    expect(wrapper.text()).not.toContain('Saved flight-history.csv')

    route.fullPath = '/data-transfer'
    let resolveUnmount!: (value: { blob: Blob; filename: string }) => void
    mocks.exportFlights.mockReturnValueOnce(new Promise((resolve) => { resolveUnmount = resolve }))
    const second = trackedMount()
    await flushPromises()
    await scopedButton(second, '.flight-export-controls', 'Export flights').trigger('click')
    await nextTick()
    expect(second.text()).toContain('Preparing export…')
    second.unmount()
    resolveUnmount({ blob: new Blob(['stale']), filename: 'flight-history.csv' })
    await flushPromises()
    expect(URL.createObjectURL).not.toHaveBeenCalled()
    expect(mocks.anchorClick).not.toHaveBeenCalled()
  })
})

describe('battery export on data transfer', () => {
  it.each(['ADMIN', 'PILOT', 'VIEWER'] as const)('%s sees SQLite default and exports each selected format without filters', async (role) => {
    reactiveAuth.role = role
    mocks.batteryExport.mockImplementation((query: { format: string }) => Promise.resolve({
      blob: new Blob([query.format]),
      filename: `battery-data.${query.format}`,
    }))
    const wrapper = trackedMount()
    await flushPromises()

    expect(wrapper.get('.battery-transfers-part #battery-transfers-title').text()).toBe('Battery transfers')
    const format = wrapper.get('#battery-export-format').element as HTMLSelectElement
    expect(format.value).toBe('sqlite')
    expect([...format.options].map((option) => option.value)).toEqual(['sqlite', 'json', 'csv', 'xlsx'])
    expect([...format.options].map((option) => option.text)).toEqual(['SQLite', 'JSON', 'CSV', 'XLSX'])
    expect(wrapper.find('.battery-export-bom').exists()).toBe(false)
    expect(wrapper.findAll('.battery-export-controls button').some((button) => button.text().trim() === 'Export batteries'))
      .toBe(true)

    await scopedButton(wrapper, '.battery-export-controls', 'Export batteries').trigger('click')
    await flushPromises()
    expect(mocks.batteryExport).toHaveBeenLastCalledWith({ format: 'sqlite', bom: false })
    expect(Object.keys(mocks.batteryExport.mock.calls.at(-1)?.[0] ?? {}).sort()).toEqual(['bom', 'format'])
    expect(URL.createObjectURL).toHaveBeenCalledWith(expect.any(Blob))
    expect(mocks.anchorClick).toHaveBeenCalled()
    expect(wrapper.get('.battery-export-controls').text()).toContain('Saved battery-data.sqlite')

    await wrapper.get('#battery-export-format').setValue('json')
    expect(wrapper.find('.battery-export-bom').exists()).toBe(false)
    await scopedButton(wrapper, '.battery-export-controls', 'Export batteries').trigger('click')
    await flushPromises()
    expect(mocks.batteryExport).toHaveBeenLastCalledWith({ format: 'json', bom: false })
    expect(wrapper.get('.battery-export-controls').text()).toContain('Saved battery-data.json')

    await wrapper.get('#battery-export-format').setValue('csv')
    expect(wrapper.find('.battery-export-bom input').exists()).toBe(true)
    const bom = wrapper.get('.battery-export-bom input')
    expect((bom.element as HTMLInputElement).checked).toBe(false)
    expect(wrapper.get('.battery-export-bom').text().trim()).toBe('Include UTF-8 BOM')
    await bom.setValue(true)
    await scopedButton(wrapper, '.battery-export-controls', 'Export batteries').trigger('click')
    await flushPromises()
    expect(mocks.batteryExport).toHaveBeenLastCalledWith({ format: 'csv', bom: true })
    expect(wrapper.get('.battery-export-controls').text()).toContain('Saved battery-data.csv')

    await wrapper.get('#battery-export-format').setValue('xlsx')
    expect(wrapper.find('.battery-export-bom').exists()).toBe(false)
    await scopedButton(wrapper, '.battery-export-controls', 'Export batteries').trigger('click')
    await flushPromises()
    expect(mocks.batteryExport).toHaveBeenLastCalledWith({ format: 'xlsx', bom: false })
    expect(wrapper.get('.battery-export-controls').text()).toContain('Saved battery-data.xlsx')
  })

  it('shows accessible battery export errors without downloading', async () => {
    reactiveAuth.role = 'VIEWER'
    mocks.batteryExport.mockRejectedValueOnce(new ApiError(503, 'Synthetic battery export failure.'))
    const wrapper = trackedMount()
    await flushPromises()

    await scopedButton(wrapper, '.battery-export-controls', 'Export batteries').trigger('click')
    await flushPromises()

    expect(wrapper.get('.battery-export-controls [role="alert"]').text()).toBe('Synthetic battery export failure.')
    expect(URL.createObjectURL).not.toHaveBeenCalled()
    expect(mocks.anchorClick).not.toHaveBeenCalled()
    expect(wrapper.text()).not.toContain('Saved battery-data.sqlite')
  })

  it('prevents duplicate battery export requests while pending', async () => {
    reactiveAuth.role = 'ADMIN'
    let resolveExport!: (value: { blob: Blob; filename: string }) => void
    mocks.batteryExport.mockReturnValueOnce(new Promise((resolve) => { resolveExport = resolve }))
    const wrapper = trackedMount()
    await flushPromises()

    const button = scopedButton(wrapper, '.battery-export-controls', 'Export batteries')
    await button.trigger('click')
    await nextTick()
    expect(button.attributes('disabled')).toBeDefined()
    expect(wrapper.get('.battery-export-controls button').text()).toContain('Preparing export…')
    expect(wrapper.get('.battery-export-controls [role="status"]').text()).toBe('Preparing battery export')
    await button.trigger('click')
    expect(mocks.batteryExport).toHaveBeenCalledTimes(1)
    resolveExport({ blob: new Blob(['done']), filename: 'battery-data.sqlite' })
    await flushPromises()
    expect(wrapper.get('.battery-export-controls').text()).toContain('Saved battery-data.sqlite')
    expect(wrapper.get('.battery-export-controls button').attributes('disabled')).toBeUndefined()
  })

  it('ignores late battery export completion after route navigation or unmount', async () => {
    reactiveAuth.role = 'PILOT'
    let resolveDownload!: (value: { blob: Blob; filename: string }) => void
    mocks.batteryExport.mockReturnValueOnce(new Promise((resolve) => { resolveDownload = resolve }))
    const wrapper = trackedMount()
    await flushPromises()

    await scopedButton(wrapper, '.battery-export-controls', 'Export batteries').trigger('click')
    await nextTick()
    expect(wrapper.get('.battery-export-controls [role="status"]').text()).toBe('Preparing battery export')
    route.fullPath = '/models'
    await nextTick()
    resolveDownload({ blob: new Blob(['stale']), filename: 'battery-data.sqlite' })
    await flushPromises()
    expect(URL.createObjectURL).not.toHaveBeenCalled()
    expect(mocks.anchorClick).not.toHaveBeenCalled()
    expect(wrapper.text()).not.toContain('Saved battery-data.sqlite')

    route.fullPath = '/data-transfer'
    let resolveUnmount!: (value: { blob: Blob; filename: string }) => void
    mocks.batteryExport.mockReturnValueOnce(new Promise((resolve) => { resolveUnmount = resolve }))
    const second = trackedMount()
    await flushPromises()
    await scopedButton(second, '.battery-export-controls', 'Export batteries').trigger('click')
    await nextTick()
    expect(second.text()).toContain('Preparing export…')
    second.unmount()
    resolveUnmount({ blob: new Blob(['stale']), filename: 'battery-data.sqlite' })
    await flushPromises()
    expect(URL.createObjectURL).not.toHaveBeenCalled()
    expect(mocks.anchorClick).not.toHaveBeenCalled()
    expect(second.text()).not.toContain('Saved battery-data.sqlite')
  })
})

describe('flight import on data transfer', () => {
  it('hides import from VIEWER and shows a read-only exact-count preview to PILOT', async () => {
    reactiveAuth.role = 'VIEWER'
    const viewer = trackedMount()
    await flushPromises()
    expect(viewer.findAll('button').some((button) => button.text().includes('Import flights'))).toBe(false)
    expect(viewer.find('.flight-import').exists()).toBe(false)
    viewer.unmount()

    reactiveAuth.role = 'PILOT'
    const wrapper = trackedMount()
    await flushPromises()
    await openFlightImport(wrapper)
    const file = new File(['synthetic CSV'], 'flight-history.csv', { type: 'text/csv' })
    await selectFlightFile(wrapper, file)
    await scopedButton(wrapper, '.flight-import', 'Preview merge').trigger('click')
    await flushPromises()

    expect(mocks.previewFlightImport).toHaveBeenCalledWith(file, 'csv', { mode: 'merge' })
    expect(wrapper.get('.flight-import').text()).toContain('create 2, update 1, remove 0, and leave 3 matching flights unchanged')
    expect((wrapper.get('#flight-import-mode').element as HTMLSelectElement).value).toBe('merge')
    expect(wrapper.get('.flight-import').text()).toContain('Merge is the default')
    expect(mocks.importFlightHistory).not.toHaveBeenCalled()
  })

  it.each(['ADMIN', 'PILOT'] as const)('%s invalidates preview on format changes and preserves choices on a failed commit', async (role) => {
    reactiveAuth.role = role
    mocks.importFlightHistory.mockRejectedValueOnce(new ApiError(400, 'Synthetic import failure.'))
    const wrapper = trackedMount()
    await flushPromises()
    await openFlightImport(wrapper)
    const file = new File(['synthetic CSV'], 'flight-history.csv', { type: 'text/csv' })
    await selectFlightFile(wrapper, file)
    await scopedButton(wrapper, '.flight-import', 'Preview merge').trigger('click')
    await flushPromises()
    expect(wrapper.get('.flight-import').text()).toContain('flights unchanged')

    await wrapper.get('#flight-import-format').setValue('xlsx')
    expect(wrapper.get('.flight-import').text()).not.toContain('flights unchanged')
    await selectFlightFile(wrapper,
      new File(['synthetic XLSX'], 'flight-history.xlsx', { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' }))
    await scopedButton(wrapper, '.flight-import', 'Preview merge').trigger('click')
    await flushPromises()
    await scopedButton(wrapper, '.flight-import', 'Import merge').trigger('click')
    await flushPromises()

    expect(mocks.previewFlightImport).toHaveBeenLastCalledWith(expect.any(File), 'xlsx', { mode: 'merge' })
    expect(mocks.importFlightHistory).toHaveBeenCalledWith(
      expect.any(File), 'xlsx', 'synthetic-preview-token', {
        mode: 'merge', confirmReplace: false,
      })
    expect(wrapper.get('.flight-import [role="alert"]').text()).toBe('Synthetic import failure.')
    expect((wrapper.get('#flight-import-format').element as HTMLSelectElement).value).toBe('xlsx')
    expect((wrapper.get('#flight-import-file').element as HTMLInputElement).files?.[0]?.name)
      .toBe('flight-history.xlsx')
    expect(wrapper.get('.flight-import').text()).toContain('Import merge')
  })

  it('loads all writable pilot pages and separately gates an exact replacement preview', async () => {
    reactiveAuth.role = 'PILOT'
    mocks.listFlightReferences.mockImplementation(async ({ page }: { page: number }) => page === 0
      ? {
          ...emptyPage,
          content: [{ key: 'pilot-a', name: 'Managed A', context: 'REG A', writeEligible: true }],
          totalElements: 4, totalPages: 2,
        }
      : {
          ...emptyPage,
          content: [
            { key: 'pilot-b', name: 'Managed B', context: 'REG B', writeEligible: true },
            { key: 'pilot-c', name: 'Managed C', context: 'REG C', writeEligible: true },
            { key: 'pilot-d', name: 'Managed C', context: 'REG C', writeEligible: true },
          ],
          totalElements: 4, totalPages: 2,
        })
    mocks.previewFlightImport.mockResolvedValueOnce({
      previewToken: 'replace-token',
      mode: 'replace',
      scope: { pilotKeys: ['pilot-a', 'pilot-b'], fromDate: '2026-03-01', toDate: '2026-03-31' },
      flights: { create: 1, update: 2, noOp: 3, remove: 4 },
    })
    mocks.importFlightHistory.mockRejectedValueOnce(new ApiError(403, 'Management was revoked.'))
    const wrapper = trackedMount()
    await flushPromises()
    await openFlightImport(wrapper)
    await wrapper.get('#flight-import-mode').setValue('replace')
    expect(mocks.listFlightReferences).toHaveBeenCalledTimes(2)
    expect(wrapper.get('.flight-import').text()).toContain('Managed B · REG B')
    expect(wrapper.get('.flight-import').text()).toContain('Ambiguous choice')
    const labels = wrapper.findAll('.pilot-scope-option')
    await labels[0].get('input').setValue(true)
    await labels[1].get('input').setValue(true)
    await wrapper.get('#flight-replace-from').setValue('2026-03-01')
    await wrapper.get('#flight-replace-to').setValue('2026-03-31')
    const file = new File(['header'], 'replacement.csv', { type: 'text/csv' })
    await selectFlightFile(wrapper, file)
    await scopedButton(wrapper, '.flight-import', 'Preview replacement').trigger('click')
    await flushPromises()
    expect(mocks.previewFlightImport).toHaveBeenCalledWith(file, 'csv', {
      mode: 'replace', pilotKeys: ['pilot-a', 'pilot-b'], fromDate: '2026-03-01', toDate: '2026-03-31',
    })
    expect(wrapper.get('.flight-import').text()).toContain('create 1, update 2, remove 4')
    expect(wrapper.get('.flight-import').text()).toContain('2026-03-01 through 2026-03-31 UTC (inclusive)')
    expect(wrapper.get('.flight-import').text()).toContain('Replace removes existing flights')
    const confirmButton = scopedButton(wrapper, '.flight-import', 'Confirm replacement')
    expect((confirmButton.element as HTMLButtonElement).disabled).toBe(true)
    await wrapper.get('.replace-confirm input').setValue(true)
    await confirmButton.trigger('click')
    await flushPromises()
    expect(mocks.importFlightHistory).toHaveBeenCalledWith(file, 'csv', 'replace-token', {
      mode: 'replace', pilotKeys: ['pilot-a', 'pilot-b'],
      fromDate: '2026-03-01', toDate: '2026-03-31', confirmReplace: true,
    })
    expect(wrapper.get('.flight-import [role="alert"]').text()).toBe('Management was revoked.')
    expect((wrapper.get('#flight-import-mode').element as HTMLSelectElement).value).toBe('replace')
    expect((wrapper.get('#flight-replace-from').element as HTMLInputElement).value).toBe('2026-03-01')
    expect((wrapper.get('#flight-import-file').element as HTMLInputElement).files?.[0]?.name)
      .toBe('replacement.csv')
  })

  it('communicates pilot-reference loading and keeps replacement preview disabled until resolved', async () => {
    reactiveAuth.role = 'PILOT'
    let finishReferences!: (value: typeof emptyPage) => void
    mocks.listFlightReferences.mockImplementationOnce(() => new Promise((resolve) => {
      finishReferences = resolve
    }))
    const wrapper = trackedMount()
    await flushPromises()
    await openFlightImport(wrapper)
    await wrapper.get('#flight-import-mode').setValue('replace')
    await selectFlightFile(wrapper, new File(['header'], 'replacement.csv', { type: 'text/csv' }))

    expect(wrapper.get('.pilot-scope [role="status"]').text()).toBe('Loading writable pilots…')
    expect((scopedButton(wrapper, '.flight-import', 'Preview replacement').element as HTMLButtonElement).disabled).toBe(true)

    finishReferences(emptyPage)
    await flushPromises()
  })

  it('shows no writable pilots and keeps replacement preview disabled after an empty result', async () => {
    reactiveAuth.role = 'PILOT'
    let finishReferences!: (value: typeof emptyPage) => void
    mocks.listFlightReferences.mockImplementationOnce(() => new Promise((resolve) => {
      finishReferences = resolve
    }))
    const wrapper = trackedMount()
    await flushPromises()
    await openFlightImport(wrapper)
    await wrapper.get('#flight-import-mode').setValue('replace')
    await selectFlightFile(wrapper, new File(['header'], 'replacement.csv', { type: 'text/csv' }))
    finishReferences(emptyPage)
    await flushPromises()

    expect(wrapper.get('.pilot-scope').text()).toContain('No writable pilots are available.')
    expect((scopedButton(wrapper, '.flight-import', 'Preview replacement').element as HTMLButtonElement).disabled).toBe(true)
    expect(wrapper.findAll('.pilot-scope-option')).toHaveLength(0)
  })

  it('disables ambiguous and read-only pilot options without exposing internal keys', async () => {
    reactiveAuth.role = 'PILOT'
    const ambiguousPage = {
      ...emptyPage,
      content: [
        { key: 'internal-pilot-key-a', name: 'Duplicate Pilot', context: 'REG 42', writeEligible: true },
        { key: 'internal-pilot-key-b', name: 'Duplicate Pilot', context: 'REG 42', writeEligible: true },
        { key: 'internal-pilot-key-ro', name: 'Read Only Pilot', context: 'REG 43', writeEligible: false },
      ],
      totalElements: 3,
      totalPages: 1,
    }
    let finishReferences!: (value: typeof ambiguousPage) => void
    mocks.listFlightReferences.mockImplementationOnce(() => new Promise((resolve) => {
      finishReferences = resolve
    }))
    const wrapper = trackedMount()
    await flushPromises()
    await openFlightImport(wrapper)
    await wrapper.get('#flight-import-mode').setValue('replace')
    finishReferences(ambiguousPage)
    await flushPromises()

    const options = wrapper.findAll('.pilot-scope-option')
    expect(options.map((option) => option.text())).toEqual([
      'Duplicate Pilot · REG 42Ambiguous choice',
      'Duplicate Pilot · REG 42Ambiguous choice',
      'Read Only Pilot · REG 43Read only',
    ])
    expect(wrapper.text()).not.toContain('internal-pilot-key')
    expect(options.map((option) => (option.get('input').element as HTMLInputElement).disabled))
      .toEqual([true, true, true])
    expect((scopedButton(wrapper, '.flight-import', 'Preview replacement').element as HTMLButtonElement).disabled).toBe(true)
  })

  it.each(['ADMIN', 'PILOT'] as const)('%s cancel never commits and restores focus; success reports counts on /data-transfer and restores focus', async (role) => {
    reactiveAuth.role = role
    const wrapper = trackedMount({ attachTo: document.body })
    await flushPromises()
    await openFlightImport(wrapper)
    const file = new File(['synthetic CSV'], 'flight-history.csv', { type: 'text/csv' })
    await selectFlightFile(wrapper, file)
    await scopedButton(wrapper, '.flight-import', 'Preview merge').trigger('click')
    await flushPromises()
    await scopedButton(wrapper, '.flight-import', 'Cancel').trigger('click')
    await nextTick()
    expect(mocks.importFlightHistory).not.toHaveBeenCalled()
    expect(wrapper.find('.flight-import').exists()).toBe(false)
    expect(document.activeElement).toBe(actionButton(wrapper, 'Import flights').element)

    await openFlightImport(wrapper)
    expect((scopedButton(wrapper, '.flight-import', 'Preview merge').element as HTMLButtonElement).disabled).toBe(true)
    await selectFlightFile(wrapper, file)
    await scopedButton(wrapper, '.flight-import', 'Preview merge').trigger('click')
    await flushPromises()
    await scopedButton(wrapper, '.flight-import', 'Import merge').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('2 created, 1 updated, 0 removed, 3 unchanged')
    expect(wrapper.find('.flight-import').exists()).toBe(false)
    expect(route.fullPath).toBe('/data-transfer')
    expect(mocks.replace).not.toHaveBeenCalled()
    expect(document.activeElement).toBe(actionButton(wrapper, 'Import flights').element)
  })

  it.each(['ADMIN', 'PILOT'] as const)('%s blocks duplicate preview and commit while pending', async (role) => {
    reactiveAuth.role = role
    let finishPreview!: (value: {
      previewToken: string; mode: 'merge'; flights: { create: number; update: number; noOp: number; remove: number }
    }) => void
    mocks.previewFlightImport.mockImplementationOnce(() => new Promise((resolve) => { finishPreview = resolve }))
    let finishImport!: (value: { flights: { create: number; update: number; noOp: number; remove: number } }) => void
    mocks.importFlightHistory.mockImplementationOnce(() => new Promise((resolve) => { finishImport = resolve }))
    const wrapper = trackedMount()
    await flushPromises()
    await openFlightImport(wrapper)
    await selectFlightFile(wrapper, new File(['csv'], 'synthetic.csv'))
    const previewButton = scopedButton(wrapper, '.flight-import', 'Preview merge')
    await previewButton.trigger('click')
    await previewButton.trigger('click')
    expect(mocks.previewFlightImport).toHaveBeenCalledTimes(1)
    expect((wrapper.get('#flight-import-format').element as HTMLSelectElement).disabled).toBe(true)
    expect((wrapper.get('#flight-import-file').element as HTMLInputElement).disabled).toBe(true)
    finishPreview({ previewToken: 'one', mode: 'merge', flights: { create: 1, update: 0, noOp: 0, remove: 0 } })
    await flushPromises()
    const submit = scopedButton(wrapper, '.flight-import', 'Import merge')
    await submit.trigger('click')
    await submit.trigger('click')
    expect(mocks.importFlightHistory).toHaveBeenCalledTimes(1)
    finishImport({ flights: { create: 1, update: 0, noOp: 0, remove: 0 } })
    await flushPromises()
    expect(wrapper.text()).toContain('1 created, 0 updated, 0 removed, 0 unchanged')
  })

  it.each(['preview-success', 'preview-error', 'import-success', 'import-error'])(
    'ignores stale %s after navigation away and back to /data-transfer', async (scenario) => {
      reactiveAuth.role = 'ADMIN'
      let finish!: (value: unknown) => void
      let fail!: (error: Error) => void
      const deferred = new Promise((resolve, reject) => { finish = resolve; fail = reject })
      if (scenario.startsWith('preview')) mocks.previewFlightImport.mockReturnValueOnce(deferred)
      else mocks.importFlightHistory.mockReturnValueOnce(deferred)
      const wrapper = trackedMount()
      await flushPromises()
      await openFlightImport(wrapper)
      await selectFlightFile(wrapper, new File(['csv'], 'synthetic.csv'))
      await scopedButton(wrapper, '.flight-import', 'Preview merge').trigger('click')
      await flushPromises()
      if (scenario.startsWith('import')) {
        await scopedButton(wrapper, '.flight-import', 'Import merge').trigger('click')
      }
      route.fullPath = '/models'
      await nextTick()
      route.fullPath = '/data-transfer'
      await nextTick()
      if (scenario.endsWith('error')) fail(new ApiError(400, 'obsolete failure'))
      else finish({ previewToken: 'obsolete', mode: 'merge',
        flights: { create: 99, update: 0, noOp: 0, remove: 0 } })
      await flushPromises()
      expect(wrapper.text()).not.toContain('obsolete failure')
      expect(wrapper.text()).not.toContain('99')
      expect(wrapper.find('.flight-import .preview-result').exists()).toBe(false)
      expect(wrapper.find('.inline-state.state-success').exists()).toBe(false)
    })

  it('invalidates previews on file, format, mode, identity, and route changes', async () => {
    reactiveAuth.role = 'ADMIN'
    const wrapper = trackedMount()
    await flushPromises()
    await openFlightImport(wrapper)
    await selectFlightFile(wrapper, new File(['one'], 'one.csv'))
    await scopedButton(wrapper, '.flight-import', 'Preview merge').trigger('click')
    await flushPromises()
    expect(wrapper.find('.flight-import .preview-result').exists()).toBe(true)

    await selectFlightFile(wrapper, new File(['two'], 'two.csv'))
    expect(wrapper.find('.flight-import .preview-result').exists()).toBe(false)

    await scopedButton(wrapper, '.flight-import', 'Preview merge').trigger('click')
    await flushPromises()
    await wrapper.get('#flight-import-format').setValue('xlsx')
    expect(wrapper.find('.flight-import .preview-result').exists()).toBe(false)
    await wrapper.get('#flight-import-format').setValue('csv')

    await scopedButton(wrapper, '.flight-import', 'Preview merge').trigger('click')
    await flushPromises()
    await wrapper.get('#flight-import-mode').setValue('replace')
    expect(wrapper.find('.flight-import .preview-result').exists()).toBe(false)
    await wrapper.get('#flight-import-mode').setValue('merge')

    await scopedButton(wrapper, '.flight-import', 'Preview merge').trigger('click')
    await flushPromises()
    reactiveAuth.session.userId = 2
    await flushPromises()
    expect(wrapper.find('.flight-import .preview-result').exists()).toBe(false)

    await scopedButton(wrapper, '.flight-import', 'Preview merge').trigger('click')
    await flushPromises()
    route.fullPath = '/models'
    await nextTick()
    expect(wrapper.find('.flight-import .preview-result').exists()).toBe(false)
    expect(wrapper.find('.flight-import').exists()).toBe(false)
  })

  it('invalidates previews when the replacement pilot or date scope changes', async () => {
    reactiveAuth.role = 'ADMIN'
    mocks.listFlightReferences.mockResolvedValue({
      ...emptyPage,
      content: [{ key: 'pilot-a', name: 'Managed A', context: 'REG A', writeEligible: true }],
      totalElements: 1,
      totalPages: 1,
    })
    mocks.previewFlightImport.mockResolvedValue({
      previewToken: 'replace-token',
      mode: 'replace',
      scope: { pilotKeys: ['pilot-a'], fromDate: '2026-03-01' },
      flights: { create: 0, update: 1, noOp: 0, remove: 0 },
    })
    const wrapper = trackedMount()
    await flushPromises()
    await openFlightImport(wrapper)
    await wrapper.get('#flight-import-mode').setValue('replace')
    await wrapper.get('.pilot-scope-option input').setValue(true)
    await wrapper.get('#flight-replace-from').setValue('2026-03-01')
    await selectFlightFile(wrapper, new File(['replacement'], 'replacement.csv'))
    await scopedButton(wrapper, '.flight-import', 'Preview replacement').trigger('click')
    await flushPromises()
    expect(wrapper.find('.flight-import .preview-result').exists()).toBe(true)

    await wrapper.get('#flight-replace-from').setValue('2026-03-02')
    expect(wrapper.find('.flight-import .preview-result').exists()).toBe(false)

    await scopedButton(wrapper, '.flight-import', 'Preview replacement').trigger('click')
    await flushPromises()
    expect(wrapper.find('.flight-import .preview-result').exists()).toBe(true)
    await wrapper.get('.pilot-scope-option input').setValue(false)
    expect(wrapper.find('.flight-import .preview-result').exists()).toBe(false)
  })

  it('ignores a late import response after unmount', async () => {
    reactiveAuth.role = 'PILOT'
    const wrapper = trackedMount({ attachTo: document.body })
    await flushPromises()
    await openFlightImport(wrapper)
    await selectFlightFile(wrapper, new File(['csv'], 'synthetic.csv'))
    await scopedButton(wrapper, '.flight-import', 'Preview merge').trigger('click')
    await flushPromises()
    let finishImport!: (value: { flights: { create: number; update: number; noOp: number; remove: number } }) => void
    mocks.importFlightHistory.mockImplementationOnce(() => new Promise((resolve) => { finishImport = resolve }))
    await scopedButton(wrapper, '.flight-import', 'Import merge').trigger('click')
    wrapper.unmount()
    finishImport({ flights: { create: 9, update: 0, noOp: 0, remove: 0 } })
    await flushPromises()
    expect(wrapper.find('.inline-state.state-success').exists()).toBe(false)
  })
})

describe('battery import on data transfer', () => {
  const pilotA = pilotResponse(11, 'Managed Pilot', 'REG A', [1])
  const pilotB = pilotResponse(12, 'Second Pilot', 'REG B', [1])
  const previewResponse = {
    previewToken: 'battery-preview-token',
    counts: {
      batteries: { create: 1, update: 1, noOp: 2 },
      charges: { create: 4, update: 2, noOp: 3 },
    },
    batteries: [
      { key: 'battery-new', name: 'New pack', action: 'create' as const, existingPilots: [] },
      {
        key: 'battery-existing',
        name: 'Existing pack',
        action: 'update' as const,
        existingPilots: [{ id: 11, name: 'Managed Pilot' }],
      },
    ],
  }

  it('hides battery import from VIEWER and offers only writable unambiguous pilot choices from every page', async () => {
    reactiveAuth.role = 'VIEWER'
    const viewer = trackedMount()
    await flushPromises()
    expect(viewer.findAll('button').some((button) => button.text().includes('Import batteries'))).toBe(false)
    expect(mocks.listPilots).not.toHaveBeenCalled()
    viewer.unmount()

    reactiveAuth.role = 'PILOT'
    mocks.listPilots.mockImplementation((page: number) => Promise.resolve(page === 0
      ? {
          ...emptyPage,
          content: [
            pilotA,
            pilotResponse(21, 'Duplicate', 'DUP', [1]),
            pilotResponse(22, 'Duplicate', 'DUP', [1]),
          ],
          page: 0, totalElements: 4, totalPages: 2,
        }
      : {
          ...emptyPage,
          content: [pilotResponse(23, 'Other Pilot', 'REG C', [99])],
          page: 1, totalElements: 4, totalPages: 2,
        }))
    const wrapper = trackedMount()
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenCalledWith(0)
    expect(mocks.listPilots).toHaveBeenCalledWith(1)
    await actionButton(wrapper, 'Import batteries').trigger('click')
    const options = wrapper.findAll('.battery-import-pilots .pilot-scope-option')
    expect(options).toHaveLength(4)
    expect(options.map((option) => option.text())).toEqual([
      'Managed Pilot · REG A',
      'Duplicate · DUPAmbiguous choice',
      'Duplicate · DUPAmbiguous choice',
      'Other Pilot · REG CRead only',
    ])
    expect(options.map((option) => (option.get('input').element as HTMLInputElement).disabled))
      .toEqual([false, true, true, true])
  })

  async function prepareBatteryPreview(
    wrapper: ReturnType<typeof mount>,
    file = new File(['{"formatVersion":1}'], 'batteries.json', { type: 'application/json' }),
  ) {
    await actionButton(wrapper, 'Import batteries').trigger('click')
    await selectBatteryImportFile(wrapper, file)
    await wrapper.findAll('.battery-import-pilots input[type="checkbox"]')[0].setValue(true)
    await scopedButton(wrapper, '.battery-import', 'Preview merge').trigger('click')
    await flushPromises()
    return file
  }

  it('renders array-bound override selectors inside each preview row Current pilots cell', async () => {
    reactiveAuth.role = 'ADMIN'
    mocks.listPilots.mockResolvedValue({
      ...emptyPage,
      content: [pilotA, pilotB],
      totalElements: 2,
      totalPages: 1,
    })
    mocks.previewBatteryImport.mockResolvedValue(previewResponse)
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => {})
    const wrapper = trackedMount()
    await flushPromises()
    await prepareBatteryPreview(wrapper)
    expect(wrapper.find('.battery-import-overrides').exists()).toBe(false)
    const rows = wrapper.findAll('.battery-import .preview-table tbody tr')
    expect(rows).toHaveLength(2)
    expect(rows[0].get('th[scope="row"]').text()).toBe('New pack')
    expect(rows[1].get('th[scope="row"]').text()).toBe('Existing pack')
    const newCell = rows[0].findAll('th, td')[2]
    const existingCell = rows[1].findAll('th, td')[2]
    expect(newCell.find('.battery-current-pilots-names').text()).toBe('None')
    expect(existingCell.find('.battery-current-pilots-names').text()).toBe('Managed Pilot')
    const newSelect = newCell.get('#battery-override-battery-new')
    const existingSelect = existingCell.get('#battery-override-battery-existing')
    expect(newSelect.attributes('multiple')).toBeDefined()
    expect(existingSelect.attributes('multiple')).toBeDefined()
    expect(newSelect.attributes('aria-label')).toBe('Override pilots for New pack')
    expect(existingSelect.attributes('aria-label')).toBe('Override pilots for Existing pack')
    expect(newCell.text()).toContain('Override pilots')
    expect(existingCell.text()).toContain('Override pilots')
    expect(wrapper.findAll('.battery-import .preview-table tbody tr select')).toHaveLength(2)
    expect(warn.mock.calls.flat().join('\n')).not.toContain('<select multiple v-model>')
  })

  it('keeps the preview table visible and marks the preview stale when an override changes', async () => {
    reactiveAuth.role = 'ADMIN'
    mocks.listPilots.mockResolvedValue({
      ...emptyPage,
      content: [pilotA, pilotB],
      totalElements: 2,
      totalPages: 1,
    })
    mocks.previewBatteryImport.mockResolvedValue(previewResponse)
    const wrapper = trackedMount()
    await flushPromises()
    const file = await prepareBatteryPreview(wrapper)
    const override = wrapper.get('#battery-override-battery-existing')
    await override.setValue([String(pilotB.id)])
    await flushPromises()
    expect(wrapper.find('.battery-import .preview-result').exists()).toBe(true)
    expect(wrapper.findAll('.battery-import .preview-table tbody tr')).toHaveLength(2)
    const selector = wrapper.get('#battery-override-battery-existing')
      .element as HTMLSelectElement
    expect(selector.selectedOptions).toHaveLength(1)
    expect(selector.selectedOptions[0].value).toBe(String(pilotB.id))
    const stale = wrapper.get('.battery-import .preview-result [role="status"]')
    expect(stale.text()).toContain('Battery overrides changed')
    expect(stale.text()).toContain('refresh the preview before importing')
    expect(scopedButton(wrapper, '.battery-import', 'Import merge').attributes('disabled')).toBeDefined()
    expect(scopedButton(wrapper, '.battery-import', 'Preview merge').attributes('disabled')).toBeUndefined()
    expect(mocks.importBatteryImport).not.toHaveBeenCalled()
    await wrapper.get('#battery-override-battery-new').setValue([String(pilotB.id)])
    await flushPromises()
    expect(wrapper.find('.battery-import .preview-result').exists()).toBe(true)
    expect(wrapper.findAll('.battery-import .preview-table tbody tr')).toHaveLength(2)
    expect(wrapper.get('.battery-import .preview-result [role="status"]').text())
      .toContain('Battery overrides changed')
    expect(scopedButton(wrapper, '.battery-import', 'Import merge').attributes('disabled')).toBeDefined()
    await scopedButton(wrapper, '.battery-import', 'Preview merge').trigger('click')
    await flushPromises()
    expect(mocks.previewBatteryImport).toHaveBeenLastCalledWith(
      file, 'json', [11], { 'battery-existing': [12], 'battery-new': [12] })
    expect(wrapper.find('.battery-import .preview-result [role="status"]').exists()).toBe(false)
    expect(scopedButton(wrapper, '.battery-import', 'Import merge').attributes('disabled')).toBeUndefined()
  })

  it('prevents a stale preview from starting an import request', async () => {
    reactiveAuth.role = 'ADMIN'
    mocks.listPilots.mockResolvedValue({
      ...emptyPage,
      content: [pilotA, pilotB],
      totalElements: 2,
      totalPages: 1,
    })
    mocks.previewBatteryImport.mockResolvedValue(previewResponse)
    mocks.importBatteryImport.mockResolvedValue({
      counts: {
        batteries: { create: 1, update: 1, noOp: 2 },
        charges: { create: 4, update: 2, noOp: 3 },
      },
    })
    const wrapper = trackedMount()
    await flushPromises()
    await prepareBatteryPreview(wrapper)
    await wrapper.get('#battery-override-battery-existing').setValue([String(pilotB.id)])
    await flushPromises()
    const importButton = scopedButton(wrapper, '.battery-import', 'Import merge')
    expect(importButton.attributes('disabled')).toBeDefined()
    ;(importButton.element as HTMLButtonElement).click()
    await importButton.trigger('click')
    await flushPromises()
    expect(mocks.importBatteryImport).not.toHaveBeenCalled()
  })

  it('keeps the stale table visible while a refresh is pending and restores Preview merge focus on success', async () => {
    reactiveAuth.role = 'ADMIN'
    mocks.listPilots.mockResolvedValue({
      ...emptyPage,
      content: [pilotA, pilotB],
      totalElements: 2,
      totalPages: 1,
    })
    mocks.previewBatteryImport.mockResolvedValue(previewResponse)
    const wrapper = trackedMount({ attachTo: document.body })
    await flushPromises()
    const file = await prepareBatteryPreview(wrapper)
    await wrapper.get('#battery-override-battery-existing').setValue([String(pilotB.id)])
    await flushPromises()
    let finishRefresh!: (value: typeof previewResponse) => void
    mocks.previewBatteryImport.mockImplementationOnce(
      () => new Promise((resolve) => { finishRefresh = resolve }),
    )
    await scopedButton(wrapper, '.battery-import', 'Preview merge').trigger('click')
    await nextTick()
    expect(wrapper.find('.battery-import .preview-result').exists()).toBe(true)
    expect(wrapper.findAll('.battery-import .preview-table tbody tr')).toHaveLength(2)
    expect(wrapper.get('.battery-import .preview-result [role="status"]').text())
      .toContain('Battery overrides changed')
    expect(scopedButton(wrapper, '.battery-import', 'Previewing…').attributes('disabled')).toBeDefined()
    finishRefresh({
      ...previewResponse,
      previewToken: 'battery-refreshed-token',
      counts: {
        batteries: { create: 2, update: 0, noOp: 2 },
        charges: { create: 5, update: 1, noOp: 3 },
      },
    })
    await flushPromises()
    expect(mocks.previewBatteryImport).toHaveBeenLastCalledWith(
      file, 'json', [11], { 'battery-existing': [12] })
    const preview = wrapper.get('.battery-import .preview-result')
    expect(preview.text()).toContain('create 2, update 0, and leave 2 batteries unchanged')
    expect(preview.text()).toContain('create 5, update 1, and leave 3 charges unchanged')
    expect(preview.find('[role="status"]').exists()).toBe(false)
    expect(scopedButton(wrapper, '.battery-import', 'Import merge').attributes('disabled')).toBeUndefined()
    const selector = wrapper.get('#battery-override-battery-existing')
      .element as HTMLSelectElement
    expect(selector.selectedOptions).toHaveLength(1)
    expect(selector.selectedOptions[0].value).toBe(String(pilotB.id))
    expect(document.activeElement).toBe(
      scopedButton(wrapper, '.battery-import', 'Preview merge').element)
  })

  it('keeps the table, overrides, and stale state when a preview refresh fails', async () => {
    reactiveAuth.role = 'ADMIN'
    mocks.listPilots.mockResolvedValue({
      ...emptyPage,
      content: [pilotA, pilotB],
      totalElements: 2,
      totalPages: 1,
    })
    mocks.previewBatteryImport.mockResolvedValue(previewResponse)
    const wrapper = trackedMount()
    await flushPromises()
    await prepareBatteryPreview(wrapper)
    await wrapper.get('#battery-override-battery-existing').setValue([String(pilotB.id)])
    await flushPromises()
    mocks.previewBatteryImport.mockRejectedValueOnce(new ApiError(400, 'Synthetic battery refresh failure.'))
    await scopedButton(wrapper, '.battery-import', 'Preview merge').trigger('click')
    await flushPromises()
    expect(wrapper.find('.battery-import .preview-result').exists()).toBe(true)
    expect(wrapper.findAll('.battery-import .preview-table tbody tr')).toHaveLength(2)
    const selector = wrapper.get('#battery-override-battery-existing')
      .element as HTMLSelectElement
    expect(selector.selectedOptions).toHaveLength(1)
    expect(selector.selectedOptions[0].value).toBe(String(pilotB.id))
    expect(wrapper.get('.battery-import .preview-result [role="status"]').text())
      .toContain('Battery overrides changed')
    expect(wrapper.get('.battery-import [role="alert"]').text())
      .toBe('Synthetic battery refresh failure.')
    expect(scopedButton(wrapper, '.battery-import', 'Import merge').attributes('disabled')).toBeDefined()
    expect(scopedButton(wrapper, '.battery-import', 'Preview merge').attributes('disabled')).toBeUndefined()
  })

  it('previews exact counts, overrides one battery, commits authoritative counts, and restores focus', async () => {
    reactiveAuth.role = 'ADMIN'
    mocks.listPilots.mockResolvedValue({
      ...emptyPage,
      content: [pilotA, pilotB],
      totalElements: 2,
      totalPages: 1,
    })
    mocks.previewBatteryImport.mockResolvedValue(previewResponse)
    mocks.importBatteryImport.mockResolvedValue({
      counts: {
        batteries: { create: 1, update: 1, noOp: 2 },
        charges: { create: 4, update: 2, noOp: 3 },
      },
    })
    const wrapper = trackedMount({ attachTo: document.body })
    await flushPromises()
    const file = await prepareBatteryPreview(wrapper)
    expect(mocks.previewBatteryImport).toHaveBeenCalledWith(file, 'json', [11], {})
    const preview = wrapper.get('.battery-import .preview-result')
    expect(preview.text()).toContain('create 1, update 1, and leave 2 batteries unchanged')
    expect(preview.text()).toContain('create 4, update 2, and leave 3 charges unchanged')
    expect(preview.text()).toContain('New pack')
    expect(preview.text()).toContain('create')
    expect(preview.text()).toContain('Existing pack')
    expect(preview.text()).toContain('Managed Pilot')
    const previewRows = wrapper.findAll('.battery-import .preview-table tbody tr')
    expect(previewRows).toHaveLength(2)
    expect(previewRows[0].get('th[scope="row"]').text()).toBe('New pack')
    expect(previewRows[0].findAll('td')[0].text().trim()).toBe('create')
    expect(previewRows[0].get('.battery-current-pilots-names').text()).toBe('None')
    expect(previewRows[0].find('#battery-override-battery-new').exists()).toBe(true)
    expect(previewRows[1].get('th[scope="row"]').text()).toBe('Existing pack')
    expect(previewRows[1].findAll('td')[0].text().trim()).toBe('update')
    expect(previewRows[1].get('.battery-current-pilots-names').text()).toBe('Managed Pilot')
    expect(previewRows[1].find('#battery-override-battery-existing').exists()).toBe(true)

    const override = wrapper.get('#battery-override-battery-existing')
    await override.setValue([String(pilotB.id)])
    await flushPromises()
    expect(wrapper.find('.battery-import .preview-result').exists()).toBe(true)
    expect(wrapper.find('#battery-override-battery-existing').exists()).toBe(true)
    expect(scopedButton(wrapper, '.battery-import', 'Import merge').attributes('disabled')).toBeDefined()
    await scopedButton(wrapper, '.battery-import', 'Preview merge').trigger('click')
    await flushPromises()
    expect(mocks.previewBatteryImport).toHaveBeenLastCalledWith(
      file, 'json', [11], { 'battery-existing': [12] })
    expect(wrapper.find('.battery-import .preview-result [role="status"]').exists()).toBe(false)
    expect(scopedButton(wrapper, '.battery-import', 'Import merge').attributes('disabled')).toBeUndefined()
    await scopedButton(wrapper, '.battery-import', 'Import merge').trigger('click')
    await flushPromises()
    expect(mocks.importBatteryImport).toHaveBeenCalledWith(
      file, 'json', 'battery-preview-token', [11], { 'battery-existing': [12] })
    expect(wrapper.text()).toContain(
      'Battery merge complete: 1 batteries created, 1 updated, 2 unchanged; 4 charges created, 2 updated, 3 unchanged.')
    expect(wrapper.find('.battery-import').exists()).toBe(false)
    expect(document.activeElement).toBe(actionButton(wrapper, 'Import batteries').element)
  })

  it('still clears previews on file, format, default-pilot, identity, and route changes', async () => {
    reactiveAuth.role = 'ADMIN'
    mocks.listPilots.mockResolvedValue({
      ...emptyPage,
      content: [pilotA, pilotB],
      totalElements: 2,
      totalPages: 1,
    })
    mocks.previewBatteryImport.mockResolvedValue(previewResponse)
    const wrapper = trackedMount()
    await flushPromises()
    await actionButton(wrapper, 'Import batteries').trigger('click')
    const firstFile = new File(['one'], 'one.json')
    await selectBatteryImportFile(wrapper, firstFile)
    await wrapper.findAll('.battery-import-pilots input[type="checkbox"]')[0].setValue(true)
    await scopedButton(wrapper, '.battery-import', 'Preview merge').trigger('click')
    await flushPromises()
    expect(wrapper.find('.battery-import .preview-result').exists()).toBe(true)
    expect((wrapper.get('.battery-import-pilots input').element as HTMLInputElement).checked).toBe(true)

    await wrapper.get('#battery-import-format').setValue('sqlite')
    expect(wrapper.find('.battery-import .preview-result').exists()).toBe(false)
    expect((wrapper.get('.battery-import-pilots input').element as HTMLInputElement).checked).toBe(true)
    await wrapper.get('#battery-import-format').setValue('json')

    await scopedButton(wrapper, '.battery-import', 'Preview merge').trigger('click')
    await flushPromises()
    await wrapper.findAll('.battery-import-pilots input[type="checkbox"]')[1].setValue(true)
    expect(wrapper.find('.battery-import .preview-result').exists()).toBe(false)
    expect((wrapper.get('.battery-import-pilots input').element as HTMLInputElement).checked).toBe(true)

    await scopedButton(wrapper, '.battery-import', 'Preview merge').trigger('click')
    await flushPromises()
    await wrapper.get('#battery-override-battery-existing').setValue([String(pilotB.id)])
    await flushPromises()
    expect(wrapper.find('.battery-import .preview-result').exists()).toBe(true)
    expect(mocks.previewBatteryImport).toHaveBeenLastCalledWith(
      firstFile, 'json', [11, 12], {})
    await scopedButton(wrapper, '.battery-import', 'Preview merge').trigger('click')
    await flushPromises()
    expect(mocks.previewBatteryImport).toHaveBeenLastCalledWith(
      firstFile, 'json', [11, 12], { 'battery-existing': [12] })

    const secondFile = new File(['two'], 'two.json')
    await selectBatteryImportFile(wrapper, secondFile)
    expect(wrapper.find('.battery-import .preview-result').exists()).toBe(false)
    const defaultChoices = wrapper.findAll('.battery-import-pilots input[type="checkbox"]')
    expect((defaultChoices[0].element as HTMLInputElement).checked).toBe(true)
    expect((defaultChoices[1].element as HTMLInputElement).checked).toBe(true)
    await scopedButton(wrapper, '.battery-import', 'Preview merge').trigger('click')
    await flushPromises()
    expect(mocks.previewBatteryImport).toHaveBeenLastCalledWith(
      secondFile, 'json', [11, 12], {})
    const overrideSelect = wrapper.get('#battery-override-battery-existing')
      .element as HTMLSelectElement
    expect(overrideSelect.selectedOptions).toHaveLength(0)

    reactiveAuth.session.userId = 2
    await flushPromises()
    expect(wrapper.find('.battery-import .preview-result').exists()).toBe(false)

    let finishPendingPreview!: (value: typeof previewResponse) => void
    mocks.previewBatteryImport.mockImplementationOnce(
      () => new Promise((resolve) => { finishPendingPreview = resolve }),
    )
    await scopedButton(wrapper, '.battery-import', 'Preview merge').trigger('click')
    const formatSelect = wrapper.get('#battery-import-format').element as HTMLSelectElement
    formatSelect.value = 'sqlite'
    formatSelect.dispatchEvent(new Event('change'))
    await nextTick()
    formatSelect.value = 'json'
    formatSelect.dispatchEvent(new Event('change'))
    await nextTick()
    finishPendingPreview(previewResponse)
    await flushPromises()
    expect(wrapper.find('.battery-import .preview-result').exists()).toBe(false)
    expect(wrapper.find('.battery-import').exists()).toBe(true)

    await scopedButton(wrapper, '.battery-import', 'Preview merge').trigger('click')
    await flushPromises()
    expect(wrapper.find('.battery-import .preview-result').exists()).toBe(true)
    route.fullPath = '/models'
    await nextTick()
    expect(wrapper.find('.battery-import .preview-result').exists()).toBe(false)
    expect(wrapper.find('.battery-import').exists()).toBe(false)
  })

  it('retains choices after errors, prevents duplicate requests, and ignores stale responses', async () => {
    reactiveAuth.role = 'ADMIN'
    mocks.listPilots.mockResolvedValue({
      ...emptyPage,
      content: [pilotA],
      totalElements: 1,
      totalPages: 1,
    })
    mocks.previewBatteryImport.mockRejectedValueOnce(new ApiError(400, 'Synthetic battery preview failure.'))
    const wrapper = trackedMount()
    await flushPromises()
    await actionButton(wrapper, 'Import batteries').trigger('click')
    const file = new File(['one'], 'one.json')
    await selectBatteryImportFile(wrapper, file)
    await wrapper.get('.battery-import-pilots input[type="checkbox"]').setValue(true)
    await scopedButton(wrapper, '.battery-import', 'Preview merge').trigger('click')
    await flushPromises()
    expect(wrapper.get('.battery-import [role="alert"]').text()).toBe('Synthetic battery preview failure.')
    expect((wrapper.get('.battery-import-pilots input').element as HTMLInputElement).checked).toBe(true)
    expect((wrapper.get('#battery-import-format').element as HTMLSelectElement).value).toBe('json')
    expect((wrapper.get('#battery-import-file').element as HTMLInputElement).files?.[0]).toBe(file)

    let finishPreview!: (value: typeof previewResponse) => void
    mocks.previewBatteryImport.mockImplementationOnce(() => new Promise((resolve) => { finishPreview = resolve }))
    const previewButton = scopedButton(wrapper, '.battery-import', 'Preview merge')
    await previewButton.trigger('click')
    await previewButton.trigger('click')
    expect(mocks.previewBatteryImport).toHaveBeenCalledTimes(2)
    route.fullPath = '/models'
    await nextTick()
    route.fullPath = '/data-transfer'
    await nextTick()
    finishPreview(previewResponse)
    await flushPromises()
    expect(wrapper.find('.battery-import .preview-result').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('4 charges created')
  })

  it('cancels without starting requests and restores focus after pilot reads settle', async () => {
    reactiveAuth.role = 'PILOT'
    let finishPilots!: (value: Record<string, unknown>) => void
    mocks.listPilots.mockImplementationOnce(() => new Promise((resolve) => { finishPilots = resolve }))
    const wrapper = trackedMount({ attachTo: document.body })
    await actionButton(wrapper, 'Import batteries').trigger('click')
    expect(wrapper.get('.battery-import-pilots [role="status"]').text()).toBe('Loading writable pilots…')
    const cancel = scopedButton(wrapper, '.battery-import', 'Cancel')
    expect(cancel.attributes('type')).toBe('button')
    ;(cancel.element as HTMLButtonElement).focus()
    expect(document.activeElement).toBe(cancel.element)
    await cancel.trigger('click')
    await nextTick()
    expect(wrapper.find('.battery-import').exists()).toBe(false)
    expect(document.activeElement).toBe(actionButton(wrapper, 'Import batteries').element)
    expect(mocks.previewBatteryImport).not.toHaveBeenCalled()
    expect(mocks.importBatteryImport).not.toHaveBeenCalled()
    finishPilots({ ...emptyPage, content: [pilotA], totalElements: 1, totalPages: 1 })
    await flushPromises()
    expect(mocks.listPilots).toHaveBeenCalledTimes(1)
    expect(mocks.previewBatteryImport).not.toHaveBeenCalled()
    expect(mocks.importBatteryImport).not.toHaveBeenCalled()
  })
})
