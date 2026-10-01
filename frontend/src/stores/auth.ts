import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { flightlogApi } from '../services/flightlogApi'
import type { AuthResponse, LoginRequest, RegisterRequest, UserRole } from '../api/types'

const SESSION_KEY = 'flightlog.session'

interface Session extends AuthResponse {
  expiresAt: number
}

function readSession(): Session | null {
  try {
    const value = localStorage.getItem(SESSION_KEY)
    if (!value) return null
    const session = JSON.parse(value) as Session
    return session.expiresAt > Date.now() ? session : null
  } catch {
    return null
  }
}

export const useAuthStore = defineStore('auth', () => {
  const session = ref<Session | null>(readSession())
  const expired = ref(false)
  const isAuthenticated = computed(() => Boolean(session.value?.token && session.value.expiresAt > Date.now()))
  const role = computed(() => session.value?.role ?? null)
  const username = computed(() => session.value?.username ?? '')

  function saveSession(response: AuthResponse): void {
    session.value = { ...response, expiresIn: response.expiresIn ?? 3600,
      expiresAt: Date.now() + (response.expiresIn ?? 3600) * 1000 }
    localStorage.setItem(SESSION_KEY, JSON.stringify(session.value))
    expired.value = false
  }

  function clearSession(sessionExpired = false): void {
    session.value = null
    localStorage.removeItem(SESSION_KEY)
    expired.value = sessionExpired
  }

  async function login(credentials: LoginRequest): Promise<void> {
    saveSession(await flightlogApi.login(credentials))
  }

  async function register(details: RegisterRequest): Promise<void> {
    saveSession(await flightlogApi.register(details))
  }

  function hasRole(...roles: UserRole[]): boolean {
    return role.value !== null && roles.includes(role.value)
  }

  function restore(): void {
    session.value = readSession()
  }

  return { session, expired, isAuthenticated, role, username, login, register, clearSession, hasRole, restore }
})