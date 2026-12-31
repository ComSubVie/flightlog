import type { ThemePreference } from './api/types'

export type ResolvedTheme = 'light' | 'dark'

const THEME_ATTRIBUTE = 'data-theme'
const DARK_MEDIA_QUERY = '(prefers-color-scheme: dark)'

function darkMediaQuery(): MediaQueryList | null {
  if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') return null
  return window.matchMedia(DARK_MEDIA_QUERY)
}

export function resolveTheme(preference: ThemePreference): ResolvedTheme {
  if (preference === 'LIGHT') return 'light'
  if (preference === 'DARK') return 'dark'
  return darkMediaQuery()?.matches ? 'dark' : 'light'
}

export function applyTheme(
  preference: ThemePreference,
  root: HTMLElement = document.documentElement,
): () => void {
  const query = darkMediaQuery()
  const apply = () => {
    root.setAttribute(THEME_ATTRIBUTE, resolveTheme(preference))
  }
  apply()
  if (preference !== 'SYSTEM' || !query) return () => {}

  const listener = () => apply()
  if (typeof query.addEventListener === 'function') {
    query.addEventListener('change', listener)
    return () => query.removeEventListener('change', listener)
  }
  query.addListener(listener)
  return () => query.removeListener(listener)
}
