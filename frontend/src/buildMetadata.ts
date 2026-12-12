// Build-time metadata injected by `vite.config.ts`. These globals are replaced with
// literal strings at build time; they are never read from a runtime clock or request.
declare const __FLIGHTLOG_BUILD_VERSION__: string
declare const __FLIGHTLOG_BUILD_TIMESTAMP__: string

const STABLE_VERSION_TAG = /^v(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)$/
const PRERELEASE_IDENTIFIER = '(?:0|[1-9]\\d*|\\d*[A-Za-z-][0-9A-Za-z-]*)'
const PRERELEASE_VERSION_TAG = new RegExp(
  `^v(?:0|[1-9]\\d*)\\.(?:0|[1-9]\\d*)\\.(?:0|[1-9]\\d*)-(?:${PRERELEASE_IDENTIFIER})(?:\\.${PRERELEASE_IDENTIFIER})*$`,
)

export interface BuildMetadata {
  /** 'version' for a stable or prerelease release tag, 'timestamp' otherwise. */
  readonly kind: 'version' | 'timestamp'
  /** The exact release tag, or the UTC build timestamp in ISO-8601 format. */
  readonly value: string
}

/**
 * True only for an exact stable (`vMAJOR.MINOR.PATCH`) or prerelease
 * (`vMAJOR.MINOR.PATCH-<identifiers>`) release tag, matching the release workflow's
 * classifier. Unversioned builds such as `edge`, `sha-<short-commit>`, or an empty
 * string are not release version tags.
 */
export function isReleaseVersionTag(value: string | undefined | null): value is string {
  return typeof value === 'string' && (STABLE_VERSION_TAG.test(value) || PRERELEASE_VERSION_TAG.test(value))
}

/**
 * Selects the release version tag when present and valid, otherwise the supplied
 * build timestamp. The timestamp is build-time metadata, never the visitor's clock.
 */
export function selectBuildMetadata(
  version: string | undefined | null,
  timestamp: string,
): BuildMetadata {
  if (isReleaseVersionTag(version)) {
    return { kind: 'version', value: version }
  }
  return { kind: 'timestamp', value: timestamp }
}

export const buildMetadata: BuildMetadata = selectBuildMetadata(
  __FLIGHTLOG_BUILD_VERSION__,
  __FLIGHTLOG_BUILD_TIMESTAMP__,
)
