# Bug-T16. Compare the browser-check backup preview file with its capture-time state

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "frontend/tools/browser-check.mjs",
    "frontend/tools/browser-check.lifecycle.mjs"
  ],
  "checks": [
    {
      "cwd": "frontend",
      "argv": ["node", "--test", "tools/browser-check.lifecycle.mjs"]
    }
  ]
}
```

## Intent

The browser check `ADMIN: preview JSON Merge and Replace` fails because of a bug in the check script. It does not show a product defect. The script saves the ADMIN JSON export early. Later, another scenario renames the synthetic ADMIN. Then the preview scenario compares the old saved export with the new ADMIN name and rejects it as "not the complete synthetic ADMIN backup".

This stops `make browser-check-container` from passing. It affects any ticket that must run the browser check, today the parent ticket [Feature-T23](../Feature-T23.md).

A second failure appeared once, in a different scenario: `Chrome did not stop`. It is a separate runtime issue with a separate cause to find. This ticket treats it separately (see "Second runtime issue").

### Source

Source: Parent run `harness/runs/Feature-T23-20261213-2229` (`run.log`, entry `2026-12-13T22:41:25+01:00`); prior run `harness/runs/Feature-T23-20261213-1137` (`evaluation-2.md`, `evaluation-3.md`, `evaluation-4.md`, `evaluation-4-supplement.md`, quoted evidence: `ADMIN: preview JSON Merge and Replace` ("The prepared JSON preview file was not the complete synthetic ADMIN backup.") fails at HEAD and at baseline `2ded967d0d3eaab395403614d7589115720ea78e`); revision `b12073f66f6f92b92a50b719c98b3d1b59a4792f`; `frontend/tools/browser-check.mjs:1903-1971` (`spawnOwned` and its `cleanup`), `:1967` (`did not stop`), `:2213` (Chrome `label`), `:2883` (`createIsolatedSession`), `:17586` (backup bytes saved), `:17674-17675` (ADMIN rename in the restore fixture), `:18371` (live `setup.admin.username` renamed), `:20384` and `:20554` (isolated Chrome in `PILOT: flight-correction-revocation`), `:21671-21699` (preview scenario and failing check), `:26668-26692` (resource cleanup aggregation); `harness/tickets/Feature-T23.md:52` (browser check requirement); `frontend/tools/browser-check.lifecycle.mjs:429` (cleanup test convention).

### Demonstrated blocker and parent requirement

- Parent requirement: [Feature-T23](../Feature-T23.md) requires "Run applicable browser checks for changed airfield displays". The prescribed command is `make browser-check-container`.
- The prior run recorded that command failing at the feature HEAD and at the baseline, with 50 PASS and 1 FAIL, always in the same scenario with the same message. The failure does not depend on the Feature-T23 changes.
- In the parent continuation `Feature-T23-20261213-2229`, the same browser command ran inside the existing `flightlog-browser-check` container with the existing dependency volume and failed with the same message. That run did not use the exact `make` target and did not run `npm ci`. It used `docker run --rm --shm-size=1gb` with the target's workspace and four named-volume mounts, working directory and image, and replaced `npm ci && npm run browser-check` with `npm run browser-check`. Do not read it as a run of `make browser-check-container`.
- Owner authorization (`harness/runs/Feature-T23-20261213-2229/continuation.md`): “In case `make browser-check-container` fails again, you are allowed to ‘fix `frontend/tools/browser-check.mjs` first under a separate Bug ticket, then rerun the check on this branch.’”

### Cause of the ADMIN preview failure (confirmed in the script)

- The scenario `ADMIN: complete JSON backup export` (`:17381-18413`) saves the download and keeps it with `setup.syntheticBackupBytes = Buffer.from(download.bytes)` after `assertBackupPayload` accepts it (`:17585-17586`). At that time the ADMIN username is the original synthetic name.
- Later in the same scenario, the versioned Merge journey (from `:17608`) changes the current ADMIN's username through a Merge import. It then signs in again and sets `setup.admin.username = restoredAdminUsername` (`:18371`). The saved export is never refreshed. So the rename and the capture are in the same scenario, and the preview scenario runs after both.
- The scenario `ADMIN: preview JSON Merge and Replace` writes the old bytes to a file, then checks that file for `setup.admin.username` (the renamed value) and `setup.modelName` (`:21688-21697`). The old bytes cannot contain the renamed username, so the check throws.
- The comparison reads live setup state instead of the state when the export was captured. That is the defect. The saved bytes are correct for their capture time.

## Scope and contract

- Fix only the browser-check script so the preview fixture is checked against the state it was captured in. Record, at the moment the saved export is accepted (next to `:17585-17586`), the identity values the preview scenario later compares: the ADMIN username and the synthetic model name. Store them together with a copy of the bytes. Check the preview file against that stored capture, not against current `setup` values. Later changes to `setup` must not change the check's result, and later changes must not alter the stored copy.
- Preserve the intended coverage. The scenario must keep every existing assertion and flow: the file must be the complete saved export (format version 1, contains the ADMIN user and the synthetic model); the file is written byte for byte from the saved export; Merge preview returns HTTP 200 and renders `Validated merge preview`; no import request is sent; Cancel closes the result; the destructive Replace warning appears; Replace preview returns HTTP 200 and renders `Validated replace preview`; commit stays disabled before separate confirmation; no import request is sent; Cancel closes the result. Do not weaken, remove, or skip a check. Do not replace the saved export with a fresh export or an edited file. Do not use a try/catch or a rename-aware shortcut that lets an incomplete file pass.
- Keep the failure message `The prepared JSON preview file was not the complete synthetic ADMIN backup.` for an incomplete or wrong file, and keep the existing message for a missing saved export. A saved export that does not contain the ADMIN or the model at capture time must fail at capture, so a bad capture cannot pass later.
- Put the capture and the capture-time check in small exported helpers in `frontend/tools/browser-check.mjs`, so a Node test can exercise exactly the code the scenario uses. The scenario must call them. The helper names are the Implementor's choice; the tests below fix the behavior. Do not move or reorder scenarios.
- Add durable regression tests to the existing `frontend/tools/browser-check.lifecycle.mjs`. Follow its `node:test` and `node:assert/strict` conventions and the way it imports exports from `./browser-check.mjs`. `npm test` already runs this file. Do not add a new test runner or dependency.
- Do not change product behavior, application source, backend, API contracts, specifications, fixtures, `Makefile`, `frontend/Dockerfile.browser-check`, package scripts, dependencies, `harness/plan.md` rows other than this ticket's own, or the parent ticket. Do not change the product requirements for backup, import, or Replace.
- If the corrected scenario passes the file check but then fails later because the Merge or Replace preview itself rejects the older saved export (for example an HTTP 4xx response), stop and report the failing request and its response. Do not work around it by refreshing the export or editing the file. That outcome needs an owner decision (see "Unresolved decisions").

### Second runtime issue: `Chrome did not stop`

Treat this as a separate, conditional issue. Do not assume it has the same cause as the ADMIN preview failure.

Observed facts:

- In the parent continuation run, `PILOT: flight-correction-revocation` failed with `Chrome did not stop`, and the script then reported `Browser checks failed to clean up one or more owned resources.` No browser-check containers remained afterwards.
- The scenario starts a second Chrome with `browser.createIsolatedSession()` (`:20384`) and always calls `adminBrowser.cleanup()` in `finally` (`:20554`). That cleanup calls `spawnOwned(...).cleanup()` with `label: "Chrome"` (`:2213`). `did not stop` is thrown at `:1967` only after SIGTERM, a wait of 2 seconds, SIGKILL, and a second wait of 2 seconds, with the process group still reported as existing. The existence test is `process.kill(-pid, 0)`.
- The earlier runs through `make browser-check-container` (evaluation-2, evaluation-3, evaluation-4) show 50 PASS and 1 FAIL, and that scenario passed in each. The continuation command also differed from the `make` target (see above). One observation does not show whether the issue repeats.

Hypotheses. They are not demonstrated. Each needs separate evidence:

1. Defunct (zombie) members stay in the group. A process that has exited but has not been reaped still answers `kill(-pgid, 0)`. If container PID 1 does not reap orphans, `groupExists()` could stay true. The continuation ran `npm run browser-check` directly as the container command, while `make` runs it under `bash -c`.
2. Chrome shutdown is slower than the two 2-second windows under load.
3. A one-off event with no code cause.

Required work, only when triggered:

- Trigger: the corrected check, run with the exact `make browser-check-container` target (see Mechanical checks), reports `did not stop` or the `failed to clean up` message in any scenario. If it does not, record that the issue was not reproduced, make no cleanup change, and stop. Do not loop reruns to force it.
- If triggered, first capture evidence that separates the hypotheses before choosing a fix: the state of each process in the leftover Chrome group at the failure (running or defunct, for example from `ps -o pid,pgid,stat,comm` inside the container, or `/proc/<pid>/stat`), and how long the group took to stop. Report the evidence. Stop collecting when it separates the hypotheses. Do not collect more.
- Then fix only the demonstrated cause, in `frontend/tools/browser-check.mjs`. The fix must keep failing with `did not stop` when a live owned process in the group really survives SIGKILL. It must never signal a process or group that the script did not start. It must not hide the failure by ignoring the error.
- If the evidence shows the cause is the container (for example no process reaping in the container) and a fix needs `Makefile` or `frontend/Dockerfile.browser-check` changes, do not make them. Report the evidence and recommendation for a separate ticket.

## Prerequisites and dependencies

- The existing `flightlog-browser-check` image and local configuration (`.env` bootstrap credentials, as for the existing check). No new dependency or fixture. Do not print or copy credentials.
- Parent link: [Feature-T23](../Feature-T23.md) needs this fix before its prescribed browser check can pass. This ticket does not change the parent ticket, its plan row, or its status, and does not merge the parent. The Orchestrator handles how the fix reaches the parent branch.
- No other open ticket touches `frontend/tools/browser-check.mjs` or its lifecycle tests. Verified in `harness/plan.md` and `harness/tickets/` at the source revision.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T16.md`
- `harness/tickets/done/Bug-T16.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `frontend/tools/browser-check.mjs`
- `frontend/tools/browser-check.lifecycle.mjs`

Both implementation paths are already in the commit-scope gate's declarable-path set (`harness/gates/commit-scope.java`). No gate change is authorized. The Implementor must not use these allowances for any other path.

## Mechanical checks

Durable automated tests (all in `frontend/tools/browser-check.lifecycle.mjs`):

- `admin JSON preview fixture is checked against its capture-time identity after the ADMIN is renamed`: build synthetic version-1 backup bytes with an ADMIN user and a synthetic model. Capture them with the new helper while `setup.admin.username` is the original name. Then set `setup.admin.username` to a renamed value (as the scenario does at `:18371`) and overwrite the original input buffer. The check against the capture must pass, and the bytes it returns must equal the original export bytes exactly. This is the observed failure case.
- `admin JSON preview fixture rejects incomplete, wrong-version and unreadable captures`: each of these must fail with the exact message `The prepared JSON preview file was not the complete synthetic ADMIN backup.` (or fail at capture for a bad capture, as the Scope section requires): `formatVersion` other than 1, no ADMIN user for the captured username, no synthetic model for the captured name, and bytes that are not valid UTF-8 JSON. A missing capture (no saved export) must fail with the existing "completed synthetic ADMIN browser backup was unavailable" message. These cases show the check still rejects an incomplete file.
- `admin JSON preview fixture check does not read live setup state`: after capture, set `setup.admin.username` and `setup.modelName` to values that appear nowhere in the bytes. The check against the capture must still pass. This is the control that fails for the old live-state comparison.
- Run the file from `frontend/` with `node --test tools/browser-check.lifecycle.mjs`; it is also run by `npm test`.

Real-browser check:

- From the repository root, run the exact `make browser-check-container`. This target runs `npm ci` inside the container's dependency volume as its own step. The Implementor runs the target as written and does not change or skip it. Require exit 0, every scenario PASS, and the scenario `ADMIN: preview JSON Merge and Replace` PASS. The earlier runs listed 51 scenarios (50 PASS and 1 FAIL); report any different count. Report any failure exactly, with the scenario name and message. Do not count a different command, a partial run, or a rerun of a single scenario as the required check.
- If a failing scenario is `Chrome did not stop` or another cleanup failure, follow "Second runtime issue" above.

Conditional automated tests (only if the `Chrome did not stop` issue is triggered and fixed; follow the existing process-group cleanup convention at `frontend/tools/browser-check.lifecycle.mjs:429`, using exact test-owned PIDs and groups, no broad process killing):

- `owned process cleanup stops an owned descendant that ignores SIGTERM and leaves an unrelated process running`: the owned group has a descendant that ignores SIGTERM. Assert cleanup completes, every owned member is gone, and an unrelated synthetic process still runs and is stopped by the test afterwards.
- A test for the specific cause the evidence confirmed, for example (hypothesis 1) a group where the only remaining members are defunct is treated as stopped, and a test that a live owned process that survives SIGKILL still produces `did not stop`. Use a test seam in the helper if a real unkillable process cannot be created safely. If the cause is not a code defect, no cleanup test is added.
- Cover ordinary shutdown and failed startup cleanup as the existing lifecycle tests do. Do not remove or weaken the existing cleanup tests.

Standard project checks:

- Frontend tool change: from `frontend/`, run `npm test`. No application typecheck, production build, backend test, or API generation is required, because no application source, type, or contract changes. State this in the handoff.
- For Markdown changes (the ticket and plan row at authoring), run `git diff --check`. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root.
- Audit the implementation diff and final changed-path list: only `frontend/tools/browser-check.mjs` and `frontend/tools/browser-check.lifecycle.mjs` may change. Confirm no other tool, product, `Makefile`, Dockerfile, specification, parent ticket, or parent plan row changed.

## One-time manual verification

None. The real-browser check above is the completion check. No human-only review is required. If a prerequisite request or UI state fails, stop and report it with the failing request rather than working around it.

## Acceptance criteria

The Evaluator judges the complete declared scope, not only passing commands.

- The preview fixture check compares the saved export with the state captured when it was saved. After the ADMIN rename, the scenario `ADMIN: preview JSON Merge and Replace` no longer fails with `The prepared JSON preview file was not the complete synthetic ADMIN backup.` Named test: `admin JSON preview fixture is checked against its capture-time identity after the ADMIN is renamed`.
- The check does not read live `setup` state. Named test: `admin JSON preview fixture check does not read live setup state`.
- An incomplete, wrong-version, unreadable, or missing saved export is still rejected, with the existing messages. Named test: `admin JSON preview fixture rejects incomplete, wrong-version and unreadable captures`.
- All other assertions in the preview scenario are unchanged (see Scope and contract). The real-browser check covers them: Merge preview 200 and `Validated merge preview`, Replace preview 200 and `Validated replace preview`, commit disabled before confirmation, no import request, and Cancel closing each result.
- The exact `make browser-check-container` run is reported as it is. It passes only if it exits 0 with every scenario PASS. The report says explicitly whether the exact `make` target ran. If the Merge or Replace preview itself rejects the saved export, the Implementor stops and reports it, and no workaround is added.
- `Chrome did not stop` is handled separately. If it did not recur in the exact `make` run, the report says "not reproduced" and the cleanup code is unchanged. A confirmed ADMIN fix with a passing exact `make` run completes this ticket even when the cause of the earlier `Chrome did not stop` stays unknown. If it recurred, the cause is shown with evidence, the fix targets only that cause, the conditional tests pass, and a surviving live owned process still fails cleanup.
- `npm test` passes from `frontend/`. Only the two declared implementation paths change. Product behavior, requirements, `Makefile`, Dockerfile, dependencies, parent ticket, and parent plan row are unchanged.

## Unresolved decisions

- Stale-export preview rejection: if the Merge or Replace preview rejects the older saved export for a product reason, the owner must decide whether the check may take a fresh export just before the preview. This ticket does not allow that. The recommended default is to stop and report with the failing request.
- Container cause: if the evidence shows `Chrome did not stop` comes from the container having no process reaping (for example `docker run` without `--init`), the owner must decide whether a separate Dev ticket may change `Makefile` or `frontend/Dockerfile.browser-check`. This ticket does not allow it.

## Optional: Specification changes

None.
