# Dev-T37. Remove the legacy browser evidence environment variable

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "frontend/tools/browser-check.mjs",
    "frontend/tools/browser-check.lifecycle.mjs",
    "frontend/tools/user-guide.node-test.mjs",
    "README.md",
    "learnings/exclusive-browser-evidence-directories.md"
  ],
  "checks": [
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "typecheck"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "test"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "build"]
    },
    {
      "cwd": ".",
      "argv": [
        "make",
        "-o",
        "install",
        "format-markdown",
        "FILES=README.md learnings/exclusive-browser-evidence-directories.md harness/plan.md harness/tickets/Dev-T37.md"
      ]
    },
    {
      "cwd": ".",
      "argv": ["git", "diff", "--check"]
    }
  ]
}
```

## Intent

FlightLog does not support the old browser-evidence environment setting as a public compatibility contract. The project should use only `FLIGHTLOG_BROWSER_EVIDENCE_DIR`, remove the fallback and warning code for `FEATURE_T7_EVIDENCE_DIR`, and update tests and current documentation.

Historical run records and the completed Dev-T10 ticket may continue to name the old setting because they describe earlier behavior. Do not rewrite them.

## Scope and contract

- Remove `FEATURE_T7_EVIDENCE_DIR` from `resolveBrowserEvidenceDirectory` and from the browser-check and user-guide environment setup.
- Use `FLIGHTLOG_BROWSER_EVIDENCE_DIR` as the only environment-variable selection method.
- Preserve the explicit `evidenceDir` argument in `runBrowserChecks`: an explicit argument, including an explicit empty value, takes precedence over environment configuration and disables evidence.
- Preserve relative-path resolution from the invoking process's working directory, selected evidence output, no-evidence behavior, evidence filenames and content, scenario behavior, cleanup, and filesystem write failures.
- Remove legacy-only fallback, ignored-legacy precedence, and legacy deprecation warning tests. Replace them with canonical-only, no-configuration, and explicit-argument regressions.
- Update the real-browser section in `README.md` and the current takeaway in `learnings/exclusive-browser-evidence-directories.md` so neither document describes the old setting as an active fallback.
- Preserve the historical record in `harness/tickets/done/Dev-T10.md` and existing historical run or lesson records. Do not alter them.
- Do not change application APIs, frontend application behavior outside browser evidence configuration, backend code, dependencies, generated contracts, or unrelated browser scenarios.
- Report other legacy candidates found during cleanup, but do not expand this ticket into a backup-format migration or a dependency upgrade.

### Other legacy and deprecation findings

- The unversioned backup seed and legacy backup import implementation are compatibility code, including `LegacyBackupImportController`, `LegacyBackupImportService`, `LegacySeedParser`, and their related `Legacy*` classes. They implement the backup behavior documented in `backend/SPEC.md` and `docs/SPEC.md`. They are not removed by this ticket. Removing them requires a separate product decision because it would change public import behavior and its public API.
- `Battery.updateLegacyFields` and `LegacyValues` support legacy merge/import data. Keep them while unversioned legacy seed Merge remains supported.
- `whatwg-encoding@3.1.1` is deprecated in the npm lock data and recommends `@exodus/bytes`. It is a transitive dependency of `jsdom`, not a legacy application API. Upgrading or replacing it requires a separate dependency change and verification.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths:

- `harness/plan.md`
- `harness/tickets/Dev-T37.md`
- `harness/tickets/done/Dev-T37.md`

Additional Orchestrator-closeout-only paths:

None.

Additional implementation paths:

- `README.md`
- `learnings/exclusive-browser-evidence-directories.md`

## Mechanical checks

Durable automated tests:

- In `frontend/tools/browser-check.lifecycle.mjs`, test canonical-only environment selection for both the standalone runner and CLI, no configuration with no evidence, and explicit runner or CLI argument precedence over environment configuration. Include an explicit empty argument that disables evidence.
- Verify configured evidence reaches the selected directory with the existing names and output shape, no evidence is emitted without a selected directory, relative paths resolve from the invoking process working directory, and write failures remain visible failures.
- In `frontend/tools/user-guide.node-test.mjs`, test canonical evidence configuration and no configuration; remove legacy-only and both-variable precedence assertions.
- Search active implementation and documentation surfaces for `FEATURE_T7_EVIDENCE_DIR`; the active runner, lifecycle tests, guide tests, `README.md`, and current learning takeaway must contain no reference. Exclude `harness/tickets/`, `harness/tickets/done/`, `harness/runs/`, `harness/archive/`, `frontend/node_modules/`, and `frontend/dist/` so historical records remain unchanged.
- Search for fallback branches, legacy environment reads, deprecation warnings, or legacy-only test names in the browser evidence implementation and tests.

Standard project checks:

- From `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- No backend changes, API annotation changes, OpenAPI generation, or generated frontend type changes apply.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact changed Markdown paths>"` from the repository root. Review the changed-file list and run `git diff --check`.

## One-time manual verification

None. Automated lifecycle and real-browser checks cover environment selection and evidence output.

## Acceptance criteria

- The browser-check runner and user-guide generator recognize only `FLIGHTLOG_BROWSER_EVIDENCE_DIR` as the evidence environment setting. `FEATURE_T7_EVIDENCE_DIR` is not read, warned about, documented as a fallback, or used by tests in active implementation surfaces.
- Explicit `evidenceDir` arguments retain precedence, including an explicit empty value that disables evidence.
- Canonical configuration, no-configuration behavior, relative-path resolution, evidence output, cleanup, and write-failure behavior remain correct.
- Current README and learning text describe only the canonical setting. Historical completed tickets and run records remain unchanged.
- The listed legacy backup classes and the deprecated transitive npm package are reported and remain out of scope unless a separate ticket is created for them.
- Frontend typecheck, tests, and production build pass. Behavior outside browser evidence configuration remains unchanged.

## Optional: Specification changes

None.
