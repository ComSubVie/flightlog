import type { components } from './schema'

const SESSION_KEY = 'flightlog.session'
const API_ROOT = import.meta.env.VITE_API_BASE_URL ?? ''

export class ApiError extends Error {
  readonly status: number
  readonly fieldErrors: Record<string, string>

  constructor(status: number, message: string, fieldErrors: Record<string, string> = {}) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.fieldErrors = fieldErrors
  }
}

type ErrorPayload = components['schemas']['ApiErrorResponse']

function sessionToken(): string | null {
  try {
    const value = localStorage.getItem(SESSION_KEY)
    return value ? (JSON.parse(value) as { token?: string }).token ?? null : null
  } catch {
    return null
  }
}

async function send(path: string, init: RequestInit, accept: string): Promise<Response> {
  const headers = new Headers(init.headers)
  headers.set('Accept', accept)
  if (init.body && !(init.body instanceof FormData)) headers.set('Content-Type', 'application/json')
  const token = sessionToken()
  if (token) headers.set('Authorization', `Bearer ${token}`)

  let response: Response
  try {
    response = await fetch(`${API_ROOT}${path}`, { ...init, headers })
  } catch {
    throw new ApiError(0, 'FlightLog could not reach the server. Check your connection and retry.')
  }

  if (response.status === 401 && path !== '/api/auth/login' && path !== '/api/auth/register') {
    localStorage.removeItem(SESSION_KEY)
    window.dispatchEvent(new Event('flightlog:session-expired'))
  }
  if (!response.ok) {
    const payload = (await response.json().catch(() => ({}))) as ErrorPayload
    throw new ApiError(response.status, payload.message ?? 'The request could not be completed.',
      payload.fieldErrors ?? {})
  }
  return response
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const response = await send(path, init, 'application/json')
  if (response.status === 204) return undefined as T
  return (await response.json()) as T
}

function queryString(values: Record<string, string | number | boolean | undefined>): string {
  const query = new URLSearchParams()
  Object.entries(values).forEach(([key, value]) => {
    if (value !== undefined && value !== '') query.set(key, String(value))
  })
  const encoded = query.toString()
  return encoded ? `?${encoded}` : ''
}

export const http = {
  get<T>(path: string): Promise<T> {
    return request<T>(path)
  },
  post<T>(path: string, body?: unknown): Promise<T> {
    return request<T>(path, { method: 'POST', body: body === undefined ? undefined : JSON.stringify(body) })
  },
  put<T>(path: string, body: unknown): Promise<T> {
    return request<T>(path, { method: 'PUT', body: JSON.stringify(body) })
  },
  patch<T>(path: string, body: unknown): Promise<T> {
    return request<T>(path, { method: 'PATCH', body: JSON.stringify(body) })
  },
  delete<T>(path: string): Promise<T> {
    return request<T>(path, { method: 'DELETE' })
  },
  upload<T>(path: string, body: FormData): Promise<T> {
    return request<T>(path, { method: 'PUT', body })
  },
  postMultipart<T>(path: string, body: FormData): Promise<T> {
    return request<T>(path, { method: 'POST', body })
  },
  async blob(path: string): Promise<Blob> {
    return (await send(path, {}, 'image/*')).blob()
  },
  async download(path: string, accept = 'application/json'): Promise<{ blob: Blob; filename: string }> {
    const response = await send(path, {}, accept)
    const disposition = response.headers.get('Content-Disposition') ?? ''
    const filename = /(?:^|;)\s*filename="([^"]+)"/iu.exec(disposition)?.[1]
    if (!filename || !/^[A-Za-z0-9][A-Za-z0-9._-]{0,127}$/u.test(filename)
      || filename === '.' || filename === '..') {
      throw new ApiError(response.status, 'The server did not provide a safe attachment filename.')
    }
    return { blob: await response.blob(), filename }
  },
  queryString,
}