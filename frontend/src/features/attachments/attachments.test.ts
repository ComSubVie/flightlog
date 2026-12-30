import { describe, expect, it } from 'vitest'
import { ATTACHMENT_KINDS, attachmentKindLabel, formatAttachmentSize } from './attachments'

describe('attachment display helpers', () => {
  it('exposes the three upload kinds with their display labels', () => {
    expect(ATTACHMENT_KINDS).toEqual(['PHOTO', 'VIDEO', 'TELEMETRY'])
    expect(ATTACHMENT_KINDS.map(attachmentKindLabel)).toEqual(['Photo', 'Video', 'Telemetry'])
  })

  it('formats byte sizes across binary units', () => {
    expect(formatAttachmentSize(0)).toBe('0 B')
    expect(formatAttachmentSize(512)).toBe('512 B')
    expect(formatAttachmentSize(1024)).toBe('1 KB')
    expect(formatAttachmentSize(1536)).toBe('1.5 KB')
    expect(formatAttachmentSize(10 * 1024)).toBe('10 KB')
    expect(formatAttachmentSize(64 * 1024 * 1024)).toBe('64 MB')
    expect(formatAttachmentSize(1024 * 1024 * 1024)).toBe('1 GB')
    expect(formatAttachmentSize(-5)).toBe('0 B')
  })
})
