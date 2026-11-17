import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const backup = vi.hoisted(() => vi.fn())

vi.mock('../../services/flightlogApi', () => ({
  BACKUP_FORMAT_VERSION: 1,
  flightlogApi: { dataTransfer: { backup } },
}))

import DataTransferView from './DataTransferView.vue'

const wrappers: Array<{ unmount: () => void }> = []
const blob = new Blob(['{"formatVersion":1}'], { type: 'application/json' })

function trackedMount() {
  const wrapper = mount(DataTransferView)
  wrappers.push(wrapper)
  return wrapper
}

afterEach(() => {
  wrappers.splice(0).forEach((wrapper) => wrapper.unmount())
  vi.restoreAllMocks()
})

beforeEach(() => {
  backup.mockReset().mockResolvedValue({ blob, filename: 'flightlog-backup-20261117T132200Z.json' })
  URL.createObjectURL = vi.fn(() => 'blob:synthetic-backup')
  URL.revokeObjectURL = vi.fn()
  vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})
})

describe('administrator data-transfer view', () => {
  it('explains sensitive contents and starts a JSON attachment download', async () => {
    let resolveBackup!: (value: { blob: Blob; filename: string }) => void
    backup.mockImplementationOnce(() => new Promise((resolve) => { resolveBackup = resolve }))
    const wrapper = trackedMount()
    expect(wrapper.text()).toContain('stored password hashes and private history')
    expect(wrapper.text()).not.toMatch(/import|restore/iu)
    expect(wrapper.find('input[type="file"]').exists()).toBe(false)
    await wrapper.get('button.button-primary').trigger('click')
    expect(wrapper.text()).toContain('Preparing a complete backup')
    expect(wrapper.get('button.button-primary').attributes('disabled')).toBeDefined()
    resolveBackup({ blob, filename: 'flightlog-backup-20261117T132200Z.json' })
    await flushPromises()
    expect(backup).toHaveBeenCalledOnce()
    expect(URL.createObjectURL).toHaveBeenCalledWith(blob)
    expect(wrapper.text()).toContain('Backup download started')
    expect(wrapper.text()).toContain('flightlog-backup-20261117T132200Z.json')
  })

  it('shows a retryable request error', async () => {
    backup.mockRejectedValueOnce(new Error('synthetic unavailable'))
    const wrapper = trackedMount()
    await wrapper.get('button.button-primary').trigger('click')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('Please retry.')
    expect(wrapper.text()).toContain('Retry download')
  })

  it('does not expose success or activate a download after leaving during a pending request', async () => {
    let resolveBackup!: (value: { blob: Blob; filename: string }) => void
    backup.mockImplementationOnce(() => new Promise((resolve) => { resolveBackup = resolve }))
    const wrapper = trackedMount()
    await wrapper.get('button.button-primary').trigger('click')
    expect(wrapper.text()).toContain('Preparing a complete backup')
    wrapper.unmount()
    resolveBackup({ blob, filename: 'flightlog-backup-20261117T132200Z.json' })
    await flushPromises()
    expect(URL.createObjectURL).not.toHaveBeenCalled()
    expect(document.querySelector('a[download]')).toBeNull()
  })
})
