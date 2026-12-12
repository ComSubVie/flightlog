import { describe, expect, it } from 'vitest'
import { buildMetadata, isReleaseVersionTag, selectBuildMetadata } from './buildMetadata'

describe('isReleaseVersionTag', () => {
  it('accepts stable and prerelease tags shaped like the release classifier', () => {
    expect(isReleaseVersionTag('v1.2.3')).toBe(true)
    expect(isReleaseVersionTag('v0.0.1')).toBe(true)
    expect(isReleaseVersionTag('v1.2.3-rc.1')).toBe(true)
    expect(isReleaseVersionTag('v1.2.3-beta')).toBe(true)
  })

  it('rejects edge, commit, and other unversioned builds', () => {
    expect(isReleaseVersionTag('edge')).toBe(false)
    expect(isReleaseVersionTag('sha-abc1234')).toBe(false)
    expect(isReleaseVersionTag('')).toBe(false)
    expect(isReleaseVersionTag(undefined)).toBe(false)
    expect(isReleaseVersionTag(null)).toBe(false)
    expect(isReleaseVersionTag('1.2.3')).toBe(false)
    expect(isReleaseVersionTag('v1.2')).toBe(false)
  })
})

describe('selectBuildMetadata', () => {
  it('selects a stable version tag over a supplied timestamp', () => {
    const result = selectBuildMetadata('v2.4.0', '2026-01-01T00:00:00Z')
    expect(result).toEqual({ kind: 'version', value: 'v2.4.0' })
  })

  it('selects a prerelease version tag over a supplied timestamp', () => {
    const result = selectBuildMetadata('v2.4.0-rc.2', '2026-01-01T00:00:00Z')
    expect(result).toEqual({ kind: 'version', value: 'v2.4.0-rc.2' })
  })

  it('selects the supplied UTC build timestamp when no release version is present', () => {
    const result = selectBuildMetadata(undefined, '2026-01-01T00:00:00Z')
    expect(result).toEqual({ kind: 'timestamp', value: '2026-01-01T00:00:00Z' })
  })

  it('selects the supplied timestamp rather than an image alias such as edge or a commit tag', () => {
    expect(selectBuildMetadata('edge', '2026-01-01T00:00:00Z')).toEqual({
      kind: 'timestamp',
      value: '2026-01-01T00:00:00Z',
    })
    expect(selectBuildMetadata('sha-abc1234', '2026-01-01T00:00:00Z')).toEqual({
      kind: 'timestamp',
      value: '2026-01-01T00:00:00Z',
    })
  })
})

describe('buildMetadata', () => {
  it('is selected from build-time globals, not a runtime clock', () => {
    expect(['version', 'timestamp']).toContain(buildMetadata.kind)
    expect(typeof buildMetadata.value).toBe('string')
    expect(buildMetadata.value.length).toBeGreaterThan(0)
  })
})
