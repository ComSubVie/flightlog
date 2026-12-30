import { config, flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { nextTick } from 'vue'
import { ApiError } from '../../api/client'
import type { AttachmentResponse } from '../../api/types'

config.global.stubs.Teleport = true

const mocks = vi.hoisted(() => ({
  list: vi.fn(),
  upload: vi.fn(),
  remove: vi.fn(),
  content: vi.fn(),
}))

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    attachments: {
      list: mocks.list,
      upload: mocks.upload,
      remove: mocks.remove,
      content: mocks.content,
    },
  },
}))

import AttachmentSection from './AttachmentSection.vue'

const emptyPage = { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }
const pageOf = <T,>(content: T[], page = 0, totalPages = 1, totalElements = content.length) => ({
  content, page, size: 20, totalElements, totalPages,
})
const attachment = (overrides: Partial<AttachmentResponse> = {}): AttachmentResponse => ({
  id: 1,
  kind: 'TELEMETRY',
  filename: 'log.txt',
  contentType: 'text/plain',
  sizeBytes: 1536,
  contentUrl: '/api/flights/10/attachments/1',
  ...overrides,
})

const mounted: VueWrapper[] = []

function mountSection(overrides: Partial<{
  targetType: 'flights' | 'maintenance'
  targetId: number
  canManage: boolean
}> = {}) {
  const wrapper = mount(AttachmentSection, {
    props: {
      targetType: 'flights',
      targetId: 10,
      canManage: true,
      ...overrides,
    },
    attachTo: document.body,
  })
  mounted.push(wrapper)
  return wrapper
}

function deleteButton(wrapper: VueWrapper, filename = 'log.txt') {
  return wrapper.find(`button[aria-label="Delete attachment ${filename}"]`)
}

function dialog(wrapper: VueWrapper) {
  return wrapper.find('[role="alertdialog"]')
}

function dialogButton(wrapper: VueWrapper, text: string) {
  return dialog(wrapper).findAll('button').find((candidate) => candidate.text().trim() === text)
}

async function chooseFile(wrapper: VueWrapper, file: File) {
  const input = wrapper.get('input[type="file"]')
  Object.defineProperty(input.element, 'files', { value: [file], configurable: true })
  await input.trigger('change')
  return input
}

function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (reason: unknown) => void
  const promise = new Promise<T>((done, fail) => {
    resolve = done
    reject = fail
  })
  return { promise, resolve, reject }
}

beforeEach(() => {
  for (const mock of [mocks.list, mocks.upload, mocks.remove, mocks.content]) {
    mock.mockReset()
  }
  mocks.list.mockResolvedValue(emptyPage)
  URL.createObjectURL = vi.fn(() => 'blob:attachment-preview')
  URL.revokeObjectURL = vi.fn()
})

afterEach(() => {
  mounted.splice(0).forEach((wrapper) => wrapper.unmount())
  document.body.innerHTML = ''
  vi.restoreAllMocks()
})

describe('AttachmentSection listing', () => {
  it('loads every attachment page above the default page size and renders metadata', async () => {
    const firstPage = Array.from({ length: 20 }, (_, index) => attachment({
      id: index + 1,
      kind: 'TELEMETRY',
      filename: `page-${index}.txt`,
      contentUrl: `/api/flights/10/attachments/${index + 1}`,
    }))
    const secondPage = Array.from({ length: 5 }, (_, index) => attachment({
      id: index + 21,
      kind: 'TELEMETRY',
      filename: `later-${index}.txt`,
      contentUrl: `/api/flights/10/attachments/${index + 21}`,
    }))
    mocks.list.mockImplementation(async (_type: string, _id: number, page: number) =>
      page === 0 ? pageOf(firstPage, 0, 2, 25) : pageOf(secondPage, 1, 2, 25))
    const wrapper = mountSection()
    await flushPromises()

    expect(mocks.list.mock.calls.map((call) => call.slice(0, 3))).toEqual([
      ['flights', 10, 0],
      ['flights', 10, 1],
    ])
    expect(wrapper.findAll('.attachments-row')).toHaveLength(25)
    expect(wrapper.text()).toContain('page-0.txt')
    expect(wrapper.text()).toContain('later-4.txt')
    expect(wrapper.text()).toContain('Telemetry')
    expect(wrapper.text()).toContain('1.5 KB')
  })

  it('shows the loading and empty states', async () => {
    const pending = deferred<typeof emptyPage>()
    mocks.list.mockReturnValue(pending.promise)
    const wrapper = mountSection()
    await nextTick()
    expect(wrapper.text()).toContain('Loading attachments…')
    pending.resolve(emptyPage)
    await flushPromises()
    expect(wrapper.text()).toContain('No attachments.')
  })

  it('shows a retryable error state and recovers on retry', async () => {
    mocks.list.mockRejectedValueOnce(new ApiError(500, 'Attachment storage is unavailable.'))
      .mockResolvedValue(pageOf([attachment()]))
    const wrapper = mountSection()
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('Attachment storage is unavailable.')
    await wrapper.findAll('button').find((button) => button.text().trim() === 'Retry')!.trigger('click')
    await flushPromises()
    expect(mocks.list).toHaveBeenCalledTimes(2)
    expect(wrapper.text()).toContain('log.txt')
  })

  it('shows photo thumbnails from authenticated object URLs', async () => {
    const photo = attachment({
      id: 4,
      kind: 'PHOTO',
      filename: 'sunset.png',
      contentType: 'image/png',
      sizeBytes: 2048,
      contentUrl: '/api/flights/10/attachments/4',
    })
    mocks.list.mockResolvedValue(pageOf([photo]))
    mocks.content.mockResolvedValue(new Blob(['image'], { type: 'image/png' }))
    const wrapper = mountSection()
    await flushPromises()

    expect(mocks.content).toHaveBeenCalledWith('/api/flights/10/attachments/4')
    expect(URL.createObjectURL).toHaveBeenCalledWith(expect.any(Blob))
    const image = wrapper.get('img')
    expect(image.attributes('src')).toBe('blob:attachment-preview')
    expect(image.attributes('alt')).toBe('sunset.png photo')
    expect(wrapper.text()).toContain('Photo')
  })

  it('revokes preview object URLs on unmount and when the target changes', async () => {
    const photo = attachment({ kind: 'PHOTO', filename: 'photo.png', contentUrl: '/api/flights/10/attachments/1' })
    mocks.list.mockImplementation(async (_type: string, id: number) =>
      id === 10 ? pageOf([photo]) : emptyPage)
    mocks.content.mockResolvedValue(new Blob(['image'], { type: 'image/png' }))
    const wrapper = mountSection()
    await flushPromises()
    expect(URL.createObjectURL).toHaveBeenCalledTimes(1)
    expect(URL.revokeObjectURL).not.toHaveBeenCalled()

    await wrapper.setProps({ targetId: 11 })
    await flushPromises()
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:attachment-preview')

    mocks.list.mockResolvedValue(pageOf([photo]))
    await wrapper.setProps({ targetId: 12 })
    await flushPromises()
    expect(URL.createObjectURL).toHaveBeenCalledTimes(2)
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)
    expect(URL.revokeObjectURL).toHaveBeenCalledTimes(2)
  })

  it('ignores stale results after the target changes', async () => {
    const oldResult = deferred<ReturnType<typeof pageOf>>()
    const oldAttachment = attachment({ id: 1, filename: 'old-flight.txt' })
    const newAttachment = attachment({ id: 2, filename: 'new-flight.txt', contentUrl: '/api/flights/11/attachments/2' })
    mocks.list.mockImplementation((_type: string, id: number) =>
      id === 10 ? oldResult.promise : Promise.resolve(pageOf([newAttachment])))
    const wrapper = mountSection()
    await nextTick()
    await wrapper.setProps({ targetId: 11 })
    await flushPromises()
    expect(wrapper.text()).toContain('new-flight.txt')

    oldResult.resolve(pageOf([oldAttachment]))
    await flushPromises()
    expect(wrapper.text()).toContain('new-flight.txt')
    expect(wrapper.text()).not.toContain('old-flight.txt')
  })

  it('hides upload and delete controls when canManage is false', async () => {
    const photo = attachment({ kind: 'PHOTO', filename: 'photo.png' })
    mocks.list.mockResolvedValue(pageOf([photo]))
    mocks.content.mockResolvedValue(new Blob(['image'], { type: 'image/png' }))
    const wrapper = mountSection({ canManage: false })
    await flushPromises()
    expect(wrapper.find('button[aria-label="Download photo.png"]').exists()).toBe(true)
    expect(wrapper.find('img[alt="photo.png photo"]').exists()).toBe(true)
    expect(wrapper.find('input[type="file"]').exists()).toBe(false)
    expect(wrapper.find('select').exists()).toBe(false)
    expect(wrapper.findAll('button').some((button) => button.text().trim() === 'Upload attachment')).toBe(false)
    expect(wrapper.find('button[aria-label="Delete attachment photo.png"]').exists()).toBe(false)
  })
})

describe('AttachmentSection downloads', () => {
  it('downloads authenticated bytes under the stored filename', async () => {
    const telemetry = attachment({ filename: 'telemetry log.txt', contentUrl: '/api/flights/10/attachments/7' })
    mocks.list.mockResolvedValue(pageOf([telemetry]))
    mocks.content.mockResolvedValue(new Blob(['raw bytes'], { type: 'text/plain' }))
    const clicks: HTMLAnchorElement[] = []
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      clicks.push(this)
    })
    const wrapper = mountSection()
    await flushPromises()
    await wrapper.get('button[aria-label="Download telemetry log.txt"]').trigger('click')
    await flushPromises()

    expect(mocks.content).toHaveBeenCalledWith('/api/flights/10/attachments/7')
    expect(clicks).toHaveLength(1)
    expect(clicks[0].download).toBe('telemetry log.txt')
    expect(clicks[0].getAttribute('href')).toBe('blob:attachment-preview')
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:attachment-preview')
  })
})

describe('AttachmentSection uploads', () => {
  it('sends one uploaded kind and file only on action, refreshes, clears, and keeps file focus', async () => {
    const uploaded = attachment({ id: 9, kind: 'VIDEO', filename: 'clip.mp4', contentType: 'video/mp4' })
    mocks.list.mockResolvedValueOnce(emptyPage).mockResolvedValue(pageOf([uploaded]))
    mocks.upload.mockResolvedValue(uploaded)
    const wrapper = mountSection()
    await flushPromises()
    const file = new File(['video'], 'clip.mp4', { type: 'video/mp4' })
    await wrapper.get('select').setValue('VIDEO')
    const input = await chooseFile(wrapper, file)
    expect(mocks.upload).not.toHaveBeenCalled()

    await wrapper.findAll('button').find((button) => button.text().trim() === 'Upload attachment')!.trigger('click')
    await flushPromises()

    expect(mocks.upload).toHaveBeenCalledTimes(1)
    expect(mocks.upload).toHaveBeenCalledWith('flights', 10, 'VIDEO', file)
    expect(mocks.list).toHaveBeenCalledTimes(2)
    expect(wrapper.text()).toContain('Attachment uploaded.')
    expect(document.activeElement).toBe(input.element)
    await wrapper.findAll('button').find((button) => button.text().trim() === 'Upload attachment')!.trigger('click')
    await flushPromises()
    expect(mocks.upload).toHaveBeenCalledTimes(1)
    expect(wrapper.get('[role="alert"]').text()).toBe('Choose a file first.')
  })

  it('shows Choose a file first without a request when no file is selected', async () => {
    const wrapper = mountSection()
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text().trim() === 'Upload attachment')!.trigger('click')
    await flushPromises()
    expect(mocks.upload).not.toHaveBeenCalled()
    expect(wrapper.get('[role="alert"]').text()).toBe('Choose a file first.')
  })

  it('disables the upload button and stays single-flight while pending', async () => {
    const pending = deferred<AttachmentResponse>()
    mocks.upload.mockReturnValue(pending.promise)
    const wrapper = mountSection()
    await flushPromises()
    await chooseFile(wrapper, new File(['data'], 'pending.txt', { type: 'text/plain' }))
    const uploadButton = wrapper.findAll('button')
      .find((button) => button.text().trim() === 'Upload attachment')!
    await uploadButton.trigger('click')
    await nextTick()
    expect((uploadButton.element as HTMLButtonElement).disabled).toBe(true)
    expect(mocks.upload).toHaveBeenCalledTimes(1)
    await uploadButton.trigger('click')
    await flushPromises()
    expect(mocks.upload).toHaveBeenCalledTimes(1)
    pending.resolve(attachment())
    await flushPromises()
    expect((uploadButton.element as HTMLButtonElement).disabled).toBe(false)
  })

  it('keeps the selected file and shows the server error when upload fails', async () => {
    mocks.upload.mockRejectedValueOnce(new ApiError(400, 'Attachment filename contains unsupported characters'))
      .mockResolvedValueOnce(attachment())
    const wrapper = mountSection()
    await flushPromises()
    const input = await chooseFile(wrapper, new File(['data'], 'bad.txt', { type: 'text/plain' }))
    const uploadButton = wrapper.findAll('button')
      .find((button) => button.text().trim() === 'Upload attachment')!
    await uploadButton.trigger('click')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('Attachment filename contains unsupported characters')
    expect((input.element as HTMLInputElement).files?.length).toBe(1)
    await uploadButton.trigger('click')
    await flushPromises()
    expect(mocks.upload).toHaveBeenCalledTimes(2)
  })
})

describe('AttachmentSection deletion', () => {
  it('confirms with Cancel, Escape, and backdrop without a request and restores focus', async () => {
    mocks.list.mockResolvedValue(pageOf([attachment()]))
    const wrapper = mountSection()
    await flushPromises()
    const trigger = deleteButton(wrapper)

    await trigger.trigger('click')
    await flushPromises()
    expect(dialog(wrapper).exists()).toBe(true)
    expect(dialog(wrapper).text()).toContain('Delete attachment?')
    expect(document.activeElement?.textContent?.trim()).toBe('Cancel')

    await dialogButton(wrapper, 'Cancel')!.trigger('click')
    await flushPromises()
    expect(dialog(wrapper).exists()).toBe(false)
    expect(mocks.remove).not.toHaveBeenCalled()
    expect(document.activeElement).toBe(trigger.element)

    await trigger.trigger('click')
    await flushPromises()
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }))
    await flushPromises()
    expect(dialog(wrapper).exists()).toBe(false)
    expect(mocks.remove).not.toHaveBeenCalled()
    expect(document.activeElement).toBe(trigger.element)

    await trigger.trigger('click')
    await flushPromises()
    await wrapper.get('.modal-backdrop').trigger('click')
    await flushPromises()
    expect(dialog(wrapper).exists()).toBe(false)
    expect(mocks.remove).not.toHaveBeenCalled()
    expect(document.activeElement).toBe(trigger.element)
  })

  it('deletes once, refreshes the list, shows status, and focuses the file input', async () => {
    const row = attachment({ id: 5, filename: 'remove-me.txt', contentUrl: '/api/flights/10/attachments/5' })
    mocks.list.mockResolvedValueOnce(pageOf([row])).mockResolvedValue(emptyPage)
    mocks.remove.mockResolvedValue(undefined)
    const wrapper = mountSection()
    await flushPromises()
    await deleteButton(wrapper, 'remove-me.txt').trigger('click')
    await flushPromises()
    await dialogButton(wrapper, 'Delete attachment')!.trigger('click')
    await flushPromises()

    expect(mocks.remove).toHaveBeenCalledTimes(1)
    expect(mocks.remove).toHaveBeenCalledWith('flights', 10, 5)
    expect(mocks.list).toHaveBeenCalledTimes(2)
    expect(dialog(wrapper).exists()).toBe(false)
    expect(wrapper.text()).not.toContain('remove-me.txt')
    expect(wrapper.text()).toContain('Attachment deleted.')
    expect(document.activeElement).toBe(wrapper.get('input[type="file"]').element)
  })

  it('ignores dismiss actions and stays single-flight while deleting', async () => {
    const pending = deferred<void>()
    mocks.list.mockResolvedValue(pageOf([attachment()]))
    mocks.remove.mockReturnValue(pending.promise)
    const wrapper = mountSection()
    await flushPromises()
    await deleteButton(wrapper).trigger('click')
    await flushPromises()
    const confirm = dialogButton(wrapper, 'Delete attachment')!
    await confirm.trigger('click')
    await nextTick()
    expect((confirm.element as HTMLButtonElement).disabled).toBe(true)
    expect(mocks.remove).toHaveBeenCalledTimes(1)

    await confirm.trigger('click')
    await dialogButton(wrapper, 'Cancel')!.trigger('click')
    await wrapper.get('.modal-backdrop').trigger('click')
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }))
    await flushPromises()
    expect(mocks.remove).toHaveBeenCalledTimes(1)
    expect(dialog(wrapper).exists()).toBe(true)

    pending.resolve(undefined)
    await flushPromises()
    expect(dialog(wrapper).exists()).toBe(false)
  })

  it('keeps the dialog and attachment and shows the server error when deletion fails', async () => {
    mocks.list.mockResolvedValue(pageOf([attachment()]))
    mocks.remove.mockRejectedValue(new ApiError(404, 'Attachment not found'))
    const wrapper = mountSection()
    await flushPromises()
    await deleteButton(wrapper).trigger('click')
    await flushPromises()
    await dialogButton(wrapper, 'Delete attachment')!.trigger('click')
    await flushPromises()

    expect(dialog(wrapper).exists()).toBe(true)
    expect(dialog(wrapper).get('[role="alert"]').text()).toContain('Attachment not found')
    expect(wrapper.text()).toContain('log.txt')
    expect((dialogButton(wrapper, 'Delete attachment')!.element as HTMLButtonElement).disabled).toBe(false)
  })
})
