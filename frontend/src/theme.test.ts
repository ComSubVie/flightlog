import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { applyTheme, resolveTheme } from './theme'

const originalMatchMedia = window.matchMedia

function readThemeStyles() {
  const stylesheet = readFileSync(resolve(process.cwd(), 'src/style.css'), 'utf8')
  const readBlock = (selector: string) => {
    const start = stylesheet.indexOf(`${selector} {`)
    if (start < 0) throw new Error(`Missing ${selector} block`)
    const bodyStart = stylesheet.indexOf('{', start) + 1
    const bodyEnd = stylesheet.indexOf('}', bodyStart)
    return new Map(
      stylesheet
        .slice(bodyStart, bodyEnd)
        .split(';')
        .map((entry) => entry.trim())
        .filter(Boolean)
        .map((entry) => {
          const separator = entry.indexOf(':')
          return [entry.slice(0, separator).trim(), entry.slice(separator + 1).trim()]
        }),
    )
  }
  return {
    stylesheet,
    light: readBlock(':root'),
    dark: readBlock(":root[data-theme='dark']"),
  }
}

function installMatchMedia(initialDark: boolean) {
  let dark = initialDark
  const listeners = new Set<(event: MediaQueryListEvent) => void>()
  const addEventListener = vi.fn((_type: string, listener: (event: MediaQueryListEvent) => void) => {
    listeners.add(listener)
  })
  const removeEventListener = vi.fn((_type: string, listener: (event: MediaQueryListEvent) => void) => {
    listeners.delete(listener)
  })
  const query = {
    get matches() { return dark },
    media: '(prefers-color-scheme: dark)',
    addEventListener,
    removeEventListener,
  } as unknown as MediaQueryList
  Object.defineProperty(window, 'matchMedia', {
    configurable: true,
    writable: true,
    value: vi.fn(() => query),
  })
  return {
    setDark(next: boolean) {
      dark = next
      listeners.forEach((listener) => listener({ matches: dark } as MediaQueryListEvent))
    },
    listenerCount: () => listeners.size,
    addEventListener,
    removeEventListener,
  }
}

afterEach(() => {
  document.documentElement.removeAttribute('data-theme')
  vi.restoreAllMocks()
  Object.defineProperty(window, 'matchMedia', {
    configurable: true,
    writable: true,
    value: originalMatchMedia,
  })
})

describe('theme resolution and application', () => {
  it('resolves and applies LIGHT and DARK without listening to media changes', () => {
    const media = installMatchMedia(true)
    expect(resolveTheme('LIGHT')).toBe('light')
    expect(resolveTheme('DARK')).toBe('dark')
    const cleanupLight = applyTheme('LIGHT')
    expect(document.documentElement.getAttribute('data-theme')).toBe('light')
    const cleanupDark = applyTheme('DARK')
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark')
    expect(media.addEventListener).not.toHaveBeenCalled()
    cleanupLight()
    cleanupDark()
  })

  it('resolves SYSTEM from prefers-color-scheme and updates live while subscribed', () => {
    const media = installMatchMedia(true)
    expect(resolveTheme('SYSTEM')).toBe('dark')
    const cleanup = applyTheme('SYSTEM')
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark')
    expect(media.listenerCount()).toBe(1)
    media.setDark(false)
    expect(document.documentElement.getAttribute('data-theme')).toBe('light')
    media.setDark(true)
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark')
    cleanup()
    expect(media.listenerCount()).toBe(0)
    expect(media.removeEventListener).toHaveBeenCalledTimes(1)
    media.setDark(false)
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark')
  })

  it('treats a missing media query as light for SYSTEM', () => {
    Object.defineProperty(window, 'matchMedia', {
      configurable: true,
      writable: true,
      value: undefined,
    })
    expect(resolveTheme('SYSTEM')).toBe('light')
    const cleanup = applyTheme('SYSTEM')
    expect(document.documentElement.getAttribute('data-theme')).toBe('light')
    cleanup()
    expect(resolveTheme('DARK')).toBe('dark')
    applyTheme('DARK')
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark')
  })
})

describe('theme neutral status-chip token', () => {
  it('uses the exact required dark neutral values while preserving the light background', () => {
    const { stylesheet, light, dark } = readThemeStyles()
    expect(stylesheet).toContain(
      '.status-chip.status-neutral { color: var(--c-65726a); background: var(--status-neutral-background); border-color: var(--c-dfe4dc); }',
    )
    expect(light.get('--status-neutral-background')).toBe('#edf0ec')
    expect(dark.get('--status-neutral-background')).toBe('#27332c')
    expect(light.get('--c-65726a')).toBe('#65726a')
    expect(dark.get('--c-65726a')).toBe('#c2ccc4')
    expect(light.get('--c-edf0ec')).toBe('#edf0ec')
    expect(dark.get('--c-edf0ec')).toBe('#35473c')
    expect(stylesheet).toContain('border-bottom: 1px solid var(--c-edf0ec);')
  })
})
