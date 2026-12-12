# Dev-T37. Remove legacy compatibility code

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "frontend/tools/browser-check.mjs",
    "frontend/tools/browser-check.lifecycle.mjs",
    "frontend/tools/user-guide.node-test.mjs",
    "frontend/src/features/dataTransfer/DataTransferView.vue",
    "frontend/src/features/dataTransfer/DataTransferView.test.ts",
    "frontend/src/services/flightlogApi.ts",
    "frontend/src/services/flightlogApi.test.ts",
    "frontend/src/api/schema.d.ts",
    "docs/user-guide-content/admin.md",
    "docs/user-guide-content/pilot.md",
    "backend/src/main/java/com/flightlog/backend/battery/Battery.java",
    "backend/src/main/java/com/flightlog/backend/user/UserAccount.java",
    "backend/src/main/java/com/flightlog/backend/flight/FlightImportTokenBinding.java",
    "backend/src/main/java/com/flightlog/backend/model/AircraftModel.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupBatteryApplier.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportApplicationApplier.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportCoreValidator.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportCounts.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportDispatcher.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportDocumentService.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportDocumentWorkflow.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportFlightApplier.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportPeopleApplier.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportPreviewBinding.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportResourceApplier.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupMergePlan.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupFlightRepositories.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportController.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupMergeCounts.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupMergeImportResponse.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupMergePreviewResponse.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupMergeRepositories.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupPeopleRepositories.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupResourceRepositories.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/TransferPreviewTokens.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupMergeApplyState.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupMergeState.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupMergeStateFingerprint.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupReplaceCounts.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupDocument.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupDocumentAssembler.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportDocumentApplier.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportDocumentParser.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportDocumentProcessor.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportDocumentValidator.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportPersistence.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportStateReader.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportHistoryApplier.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportHistoryValidator.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportIdentityValidator.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportTargetValidator.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportTransferValidator.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportRelatedApplier.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportLocalAuditWriter.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportActivityApplier.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupActivityRecordMapper.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupActivitySnapshotReader.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupBatteryMetadataValidator.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupDirectoryRecordMapper.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupDirectorySnapshotReader.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupJsonSerializer.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupReferenceIndex.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupRelatedRecordMapper.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupRelatedSnapshotReader.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupRetainedTargetSnapshot.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupSnapshot.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/BackupSnapshotReader.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyBackupImportController.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyBackupImportService.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyBackupDocumentAdapter.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyBackupReplacementService.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyFlightApplier.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyFlightRepositories.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeApplier.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeComparison.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeCounts.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeCountsCalculator.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeFingerprint.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeImportResponse.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergePlan.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergePlanner.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergePreviewResponse.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeRepositories.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeRows.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeState.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeValidator.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyPeopleApplier.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyPeopleRepositories.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyPreviewTokens.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyResourceApplier.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyResourceRepositories.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacyResultingStateValidator.java",
    "backend/src/main/java/com/flightlog/backend/datatransfer/LegacySeedParser.java",
    "backend/src/test/java/com/flightlog/backend/LegacyBackupImportApiTest.java",
    "backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java",
    "README.md",
    "backend/SPEC.md",
    "backend/DEV-GUIDELINES.md",
    "docs/SPEC.md",
    "frontend/SPEC.md"
  ],
  "checks": [
    {
      "cwd": "backend",
      "argv": ["./gradlew", "test"]
    },
    {
      "cwd": "backend",
      "argv": ["./gradlew", "checkstyleMain"]
    },
    {
      "cwd": "backend",
      "argv": ["./gradlew", "generateOpenApi"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "api:types"]
    },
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

FlightLog is not in production. It should use only supported current interfaces and should not retain compatibility code for old browser-evidence configuration or old unversioned backup seed imports.

The project should use only `FLIGHTLOG_BROWSER_EVIDENCE_DIR`, remove the fallback and warning code for `FEATURE_T7_EVIDENCE_DIR`, and remove all active support for unversioned legacy seed merge or replacement.

Historical run records and the completed Dev-T10 ticket may continue to name the old setting because they describe earlier behavior. Do not rewrite them.

## Scope and contract

- Remove `FEATURE_T7_EVIDENCE_DIR` from `resolveBrowserEvidenceDirectory` and from the browser-check and user-guide environment setup.
- Use `FLIGHTLOG_BROWSER_EVIDENCE_DIR` as the only environment-variable selection method.
- Preserve the explicit `evidenceDir` argument in `runBrowserChecks`: an explicit argument, including an explicit empty value, takes precedence over environment configuration and disables evidence.
- Preserve relative-path resolution from the invoking process's working directory, selected evidence output, no-evidence behavior, evidence filenames and content, scenario behavior, cleanup, and filesystem write failures.
- Remove legacy-only fallback, ignored-legacy precedence, and legacy deprecation warning tests. Replace them with canonical-only, no-configuration, and explicit-argument regressions.
- Update the real-browser section in `README.md` and the current takeaway in `learnings/exclusive-browser-evidence-directories.md` so neither document describes the old setting as an active fallback.
- Preserve the historical record in `harness/tickets/done/Dev-T10.md` and existing historical run or lesson records. Do not alter them.
- Remove public import of unversioned JSON seed or legacy six-array backup files. `POST /api/data-transfers/backup/preview` and `/import` accept complete version-1 backups only. Unversioned, missing-`formatVersion`, unknown-version, legacy-shaped, or mixed legacy/versioned inputs return sanitized `400`.
- Remove the legacy backup import controller/service, legacy seed parser, legacy merge/replace implementation, legacy backup document adapter, and their dedicated tests. Delete the `Legacy*` classes that exist only for unversioned seed import or legacy merge and replacement.
- Remove legacy response/type names and legacy-only fields from active backup API code and frontend data-transfer code. Preserve the versioned backup payload shape, merge and replacement behavior, preview tokens, authorization, atomic validation, session invalidation, audit behavior, and every supported collection.
- Rename internal versioned-backup repository, token, preview, plan, response, and applier types when their names still claim legacy behavior. The cleanup must leave no implementation class or method that is named or documented as legacy when it serves versioned backups.
- Remove `Battery.updateLegacyFields`, `Battery.LegacyValues`, and `AircraftModel.updateLegacyFields` if they are used only by deleted legacy seed import code. Use only current supported update methods.
- Keep startup dev seed loading separate from public import. If the startup seed format or validator needs a versioned update, update the seed data and tests explicitly. It must remain a fresh-database development path and must not become an accepted public backup import format.
- Update `README.md`, `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `backend/DEV-GUIDELINES.md`, and the data-transfer UI and tests to describe only version-1 backup export and import. Remove legacy seed instructions and legacy merge UI labels.
- Do not remove versioned backup export, versioned Merge or Replace, flight CSV/XLSX transfer, startup seed loading, or unrelated browser scenarios.
- Do not add dependencies or change version-1 backup formats, API authorization, or supported application behavior outside legacy compatibility removal.

### Other deprecation findings

- `whatwg-encoding@3.1.1` is deprecated in the npm lock data and recommends `@exodus/bytes`. It is a transitive dependency of `jsdom`, not application source code. Upgrading or replacing it requires separate dependency and validation work.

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

- `backend/src/main/java/com/flightlog/backend/battery/Battery.java`
- `backend/src/main/java/com/flightlog/backend/user/UserAccount.java`
- `backend/src/main/java/com/flightlog/backend/model/AircraftModel.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/BackupBatteryApplier.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportApplicationApplier.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportDispatcher.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportDocumentService.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportFlightApplier.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportPeopleApplier.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportPreviewBinding.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/BackupImportResourceApplier.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/BackupMergePlan.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyBackupDocumentAdapter.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyBackupImportController.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyBackupImportService.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyBackupReplacementService.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyFlightApplier.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyFlightRepositories.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeApplier.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeComparison.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeCounts.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeCountsCalculator.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeFingerprint.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeImportResponse.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergePlan.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergePlanner.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergePreviewResponse.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeRepositories.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeRows.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeState.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeValidator.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyPeopleApplier.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyPeopleRepositories.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyPreviewTokens.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyResourceApplier.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyResourceRepositories.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacyResultingStateValidator.java`
- `backend/src/main/java/com/flightlog/backend/datatransfer/LegacySeedParser.java`
- `backend/src/test/java/com/flightlog/backend/LegacyBackupImportApiTest.java`
- `backend/src/test/java/com/flightlog/backend/BackupMergeApiTest.java`
- `frontend/src/features/dataTransfer/DataTransferView.vue`
- `frontend/src/features/dataTransfer/DataTransferView.test.ts`
- `frontend/src/services/flightlogApi.ts`
- `frontend/src/services/flightlogApi.test.ts`
- `backend/SPEC.md`
- `backend/DEV-GUIDELINES.md`
- `docs/SPEC.md`
- `frontend/SPEC.md`
- `README.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`

## Mechanical checks

Durable automated tests:

- In `frontend/tools/browser-check.lifecycle.mjs`, test canonical-only environment selection for both the standalone runner and CLI, no configuration with no evidence, and explicit runner or CLI argument precedence over environment configuration. Include an explicit empty argument that disables evidence.
- Verify configured evidence reaches the selected directory with the existing names and output shape, no evidence is emitted without a selected directory, relative paths resolve from the invoking process working directory, and write failures remain visible failures.
- In `frontend/tools/user-guide.node-test.mjs`, test canonical evidence configuration and no configuration; remove legacy-only and both-variable precedence assertions.
- Search active implementation and documentation surfaces for `FEATURE_T7_EVIDENCE_DIR`; the active runner, lifecycle tests, guide tests, `README.md`, and current learning takeaway must contain no reference. Exclude `harness/tickets/`, `harness/tickets/done/`, `harness/runs/`, `harness/archive/`, `frontend/node_modules/`, and `frontend/dist/` so historical records remain unchanged.
- Search for fallback branches, legacy environment reads, deprecation warnings, or legacy-only test names in the browser evidence implementation and tests.
- Add or update backend public-surface regressions proving unversioned seed files, legacy six-array files, missing `formatVersion`, unknown versions, and mixed legacy/versioned input are rejected with sanitized `400` and no writes. Keep positive version-1 preview and merge/replace coverage.
- Remove `LegacyBackupImportApiTest` and all dedicated legacy merge/replace fixtures. Add no fixture or test that invokes an unversioned public backup route.
- Search active backend source and tests for `Legacy*`, `legacy seed`, `unversioned`, `six-array`, `LegacyValues`, `updateLegacyFields`, and legacy merge or replacement names. Only development seed implementation and historical documentation may retain the word where it describes a separate startup seed; active public backup code must contain none of these compatibility terms.
- Verify startup dev seed loading still creates its synthetic accounts and data on a fresh database. Update the seed only if a current data shape or validator requires it; do not add it to public backup import acceptance.
- Update data-transfer component and service tests to accept only complete version-1 backup files. Verify copy, labels, generated request types, merge/replace preview, cancel, and error states no longer mention or select legacy seed files.

Standard project checks:

- From `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- From `backend/`, run `./gradlew generateOpenApi`, review `contracts/openapi.yaml`, and confirm unversioned seed acceptance is absent and version-1 behavior remains documented.
- From `frontend/`, run `npm run api:types`, review `src/api/schema.d.ts`, then run `npm run typecheck`, `npm test`, and `npm run build`.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="README.md learnings/exclusive-browser-evidence-directories.md backend/SPEC.md backend/DEV-GUIDELINES.md docs/SPEC.md frontend/SPEC.md"` from the repository root. Ticket and plan lifecycle Markdown are handled only by the Orchestrator closeout. Review the changed-file list and run `git diff --check`.

## One-time manual verification

None. Automated lifecycle and real-browser checks cover environment selection and evidence output.

## Acceptance criteria

- The browser-check runner and user-guide generator recognize only `FLIGHTLOG_BROWSER_EVIDENCE_DIR` as the evidence environment setting. `FEATURE_T7_EVIDENCE_DIR` is not read, warned about, documented as a fallback, or used by tests in active implementation surfaces.
- Explicit `evidenceDir` arguments retain precedence, including an explicit empty value that disables evidence.
- Canonical configuration, no-configuration behavior, relative-path resolution, evidence output, cleanup, and write-failure behavior remain correct.
- Current README and learning text describe only the canonical setting. Historical completed tickets and run records remain unchanged.
- Public backup preview/import accepts only complete version-1 backups. Unversioned, legacy-shaped, missing-version, unknown-version, and mixed inputs are rejected with `400` and no data or audit changes.
- Active source, tests, UI, and specifications contain no legacy seed import or legacy merge/replace implementation. Dedicated legacy backup classes and tests are deleted. Reused versioned-backup internals use current names.
- Startup dev seed loading remains valid and unchanged unless the ticket names an explicit seed update. It remains outside public backup import.
- Version-1 export, Merge, Replace, authorization, preview, atomic state validation, and session behavior remain working.
- The deprecated transitive npm package is reported and remains out of scope unless a separate ticket is created for it.
- Backend tests and Checkstyle, OpenAPI generation and frontend type review, frontend typecheck, tests, and production build pass. Behavior outside legacy compatibility removal remains unchanged.

## Optional: Specification changes

None.
