export const MODEL_IMAGE_MAX_BYTES = 5 * 1024 * 1024
const MODEL_IMAGE_TYPES = ['image/jpeg', 'image/png']

export function validateModelImage(file: File): string {
  if (!MODEL_IMAGE_TYPES.includes(file.type)) return 'Choose a JPEG or PNG image.'
  if (file.size > MODEL_IMAGE_MAX_BYTES) return 'The image must be 5 MiB or smaller.'
  return ''
}
