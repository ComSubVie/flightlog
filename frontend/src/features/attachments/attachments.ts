import type { AttachmentKind } from '../../api/types'

export const ATTACHMENT_KINDS: readonly AttachmentKind[] = ['PHOTO', 'VIDEO', 'TELEMETRY']

const KIND_LABELS: Record<AttachmentKind, string> = {
  PHOTO: 'Photo',
  VIDEO: 'Video',
  TELEMETRY: 'Telemetry',
}

export function attachmentKindLabel(kind: AttachmentKind): string {
  return KIND_LABELS[kind]
}

export function formatAttachmentSize(sizeBytes: number): string {
  const size = Number.isFinite(sizeBytes) ? Math.max(0, sizeBytes) : 0
  if (size < 1024) return `${Math.trunc(size)} B`
  const units = ['KB', 'MB', 'GB'] as const
  let value = size / 1024
  let unitIndex = 0
  while (value >= 1024 && unitIndex < units.length - 1) {
    value /= 1024
    unitIndex += 1
  }
  const rounded = value >= 10 ? value.toFixed(0) : value.toFixed(1).replace(/\.0$/, '')
  return `${rounded} ${units[unitIndex]}`
}
