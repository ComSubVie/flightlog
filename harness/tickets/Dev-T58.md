# Dev-T58. Document the flight context properties in the backup field lists

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": ["README.md", "backend/DEV-GUIDELINES.md"],
  "checks": []
}
```

## Intent

Feature-T51 added nine optional flight context fields to the API, the user interface, and the administrator JSON backup. The specification files describe the new backup fields, but the overview backup field lists in `README.md` and `backend/DEV-GUIDELINES.md` still describe the older version-1 flight backup record. Update only those two flight backup field statements so they match the accepted backup contract. This is a documentation-only correction: no product behavior, API, or test changes.

### Source

Source: Run `Feature-T51-20261229-1930`, `harness/runs/Feature-T51-20261229-1930/handoff-1.md:45` follow-up note and `harness/runs/Feature-T51-20261229-1930/evaluation-1.md:118` out-of-scope finding: "`README.md` (`README.md:138`) and `backend/DEV-GUIDELINES.md` (`backend/DEV-GUIDELINES.md:84`) still describe the older flight backup field lists without the nine context properties." At revision `c0f95c4cab19100e650048e2379aba0b8865c32f`: `README.md:138` is the paragraph beginning "An authenticated `ADMIN` can download a coherent version-1 JSON snapshot from **Data transfer** or `GET /api/data-transfers/backup`." and its flight sentence is "Flights include pilot, airfield, model, and battery keys, takeoff time, duration, required `takeoffLandingCount`, nullable event, and nullable connection mode."; `backend/DEV-GUIDELINES.md:84` is the bullet "Flight rows preserve pilot/airfield/model/battery references, time, duration, event, and connection mode, including history with retired batteries or associations later removed from a model."; the accepted backup flight contract is at `docs/SPEC.md:273`, `backend/SPEC.md:115`, `backend/SPEC.md:194`, and `frontend/SPEC.md:71`. If the active run folder is absent because of archival, read the same run-folder basename under `harness/archive/runs/Feature-T51-20261229-1930/`.

## Scope and contract

- Update only the version-1 JSON backup flight field statements in `README.md` and `backend/DEV-GUIDELINES.md`. The authoritative contract is the accepted Feature-T51 backup rule in read-only `docs/SPEC.md` (`docs/SPEC.md:273`), `backend/SPEC.md` (`backend/SPEC.md:115` and `backend/SPEC.md:194`), and `frontend/SPEC.md` (`frontend/SPEC.md:71`), plus the accepted ticket `harness/tickets/done/Feature-T51.md`. Do not edit those files.
- Both updated statements must name the exact nine required nullable context properties `purpose`, `weather`, `temperatureCelsius`, `windSpeedKmh`, `windGustKmh`, `windDirectionDegrees`, `energyUsedWh`, `fuelUsedMl`, and `motorRunTimeSeconds`, and state that new exports always include them with explicit nulls.
- Both updated statements must state the older-version-1 rule: a version-1 flight record that omits the context properties is accepted and treated as null, an explicit null clears a stored value on Merge, Merge and Replace validate and store context values with the same rules and exact decimal preservation as the API, and invalid values fail preview or import with `400` before any writes.
- In `README.md`, make the change in the paragraph beginning "An authenticated `ADMIN` can download a coherent version-1 JSON snapshot from **Data transfer** or `GET /api/data-transfers/backup`." (line 138 at the recorded revision). You may place the older-version context rules in that paragraph or in the paragraph beginning "The export preserves private airfields, their stable owner pilot keys, visibility, complete flight associations, retired batteries, historical relationships that no longer appear in a model's current pilot set, and every explicit flight `takeoffLandingCount`." Keep every other statement in both paragraphs unchanged.
- In `backend/DEV-GUIDELINES.md`, make the change in the bullet beginning "Flight rows preserve pilot/airfield/model/battery references, time, duration, event, and connection mode, including history with retired batteries or associations later removed from a model." (line 84 at the recorded revision). You may place the older-version context rules in that bullet, in a nested sub-bullet of that bullet, or in the paragraph beginning "Read all pages and nested history within one serializable snapshot." Keep every other statement in that paragraph unchanged.
- Keep every other statement in both files unchanged, including other collection field lists, other older-version rules, counts, limits, permissions, the unchanged 15-column flight-history CSV/XLSX field lists (the transfer schema excludes the context fields), and the development seed statements.
- Do not make blanket documentation edits, reflow long paragraphs, or change wording unrelated to the flight backup context properties. Out of scope: application code, tests, API contracts, generated files, dependencies, specifications, user-guide content, harness policy, lesson files, and any other documentation file.
- The lightweight lane rejects `DEV-GUIDELINES.md` paths in `harness/scripts/run-ticket.mjs`, so this ticket uses the full lane with no additional profile checks.
- Prerequisites: None.

### Lesson provenance

None. This ticket is a follow-up to the Feature-T51 evaluation finding, not an unapplied lesson proposal. Do not edit lesson files.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T58.md`
- `harness/tickets/done/Dev-T58.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `README.md`
- `backend/DEV-GUIDELINES.md`

Both additional implementation paths are supported exact declarations in the current `harness/gates/commit-scope.java`; no gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None. This is a documentation-only correction with no behavior change. Do not add or change tests.

Standard project checks:

- Documentation-only change: no backend or frontend application builds or tests are required, and no build or test checks apply.
- `documentation-review`: compare both updated flight backup statements against read-only `docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md`. Confirm the nine property names, the required nullable shape with explicit nulls in new exports, and the older-version omission, explicit-null clear, shared validation and exact decimal rules, and atomic `400` rejection agree with the accepted contract. Confirm no other statement in the two files changed. Record the comparison in the handoff.
- `stale-statement-search`: search `README.md` and `backend/DEV-GUIDELINES.md` for the removed old flight field lists: the old README text ending `nullable event, and nullable connection mode.` and the old developer-guide text containing `time, duration, event, and connection mode, including history`. Literal matches are expected when the new wording starts with the old words, so also run a boundary-aware check (for example `nullable event, and nullable connection mode[^ ]` or the next-word boundary after `connection mode`) and require confirming that no standalone old flight field list remains. Confirm all nine context property names appear in both files. Exclude `harness/tickets/` and `harness/tickets/done/` from the search, including this ticket specification and its future `harness/tickets/done/Dev-T58.md`, so the quoted stale text in this specification does not match. Record both the exact full-text match and the boundary-aware results in the handoff.
- `changed-path-scope`: confirm `git diff --name-only <baseline>..<implementation-commit>` lists only `README.md` and `backend/DEV-GUIDELINES.md`.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before the commit containing Markdown files, the Implementor confirms `frontend/node_modules/.bin/prettier` is available, runs `make -o install format-markdown FILES="README.md backend/DEV-GUIDELINES.md"` from the repository root as the pre-commit step, and reviews the changed text and the exact changed-file list. The Evaluator reruns Prettier check mode with `frontend/node_modules/.bin/prettier --check README.md backend/DEV-GUIDELINES.md` from the repository root. In this tool-managed run, the runner's automatic Markdown formatting log from each check attempt (`format-markdown` in write mode for an uncommitted change before the implementation commit, or `format-markdown-check` in read-only mode on a committed tree) must exit 0.
- Profile checks: the execution profile paths are exactly `README.md` and `backend/DEV-GUIDELINES.md`, and the profile lists no additional commands. The runner adds the automatic Markdown formatting and `git diff --check` commands and no backend or frontend module checks. Confirm every changed path stays inside the execution profile paths.

## One-time manual verification

None. The document review is agent-performed and Evaluator-checked; no live behavior or user interface is involved.

## Acceptance criteria

1. `README.md` lists the nine required nullable context properties `purpose`, `weather`, `temperatureCelsius`, `windSpeedKmh`, `windGustKmh`, `windDirectionDegrees`, `energyUsedWh`, `fuelUsedMl`, and `motorRunTimeSeconds` in its version-1 flight backup statement, states explicit nulls in new exports, and states the older-version omission, explicit-null clear, shared validation, and atomic `400` rejection rules consistent with the accepted backup contract. `documentation-review` and `stale-statement-search` verify this.
2. `backend/DEV-GUIDELINES.md` names the same nine context properties and rules in its version-1 flight backup statement, consistent with the accepted backup contract. `documentation-review` and `stale-statement-search` verify both updated files.
3. The edits stay inside the named backup paragraphs in `README.md` and the named bullet or backup paragraph in `backend/DEV-GUIDELINES.md`; every other statement in both files is unchanged, including other collection field lists, the 15-column flight-history CSV/XLSX field lists, and the development seed statements. `changed-path-scope` and `documentation-review` verify this.
4. The implementation commit changes only `README.md` and `backend/DEV-GUIDELINES.md`, contains no code, specification, test, generated file, dependency, lesson, or other documentation change, and the Markdown checks pass.

## Optional: Specification changes

None. Do not edit `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, or user-guide content; they already describe the accepted backup contract.
