export const MAX_PASSWORD_UTF8_BYTES = 72

export function passwordUtf8ByteLength(password: string): number {
  return new TextEncoder().encode(password).length
}

export function passwordExceedsUtf8ByteLimit(password: string): boolean {
  return passwordUtf8ByteLength(password) > MAX_PASSWORD_UTF8_BYTES
}
