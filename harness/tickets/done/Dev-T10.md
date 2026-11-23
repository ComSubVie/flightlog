# Dev-T10. Unify browser evidence directory configuration

## Intent

Make the optional browser-evidence directory discoverable and independent of a particular feature ticket. The standalone browser-check CLI currently reads `FEATURE_T7_EVIDENCE_DIR`, while user-guide generation uses `FLIGHTLOG_BROWSER_EVIDENCE_DIR`; both write evidence for multiple scenarios.

## Scope and contract

- Keep optional evidence output for the standalone `npm run browser-check` and `make user-guide` journeys. Use the existing general-purpose `FLIGHTLOG_BROWSER_EVIDENCE_DIR` as the documented canonical environment variable for both entry points. Preserve the existing evidence filenames, content, scenario outcomes, generated-guide behavior, and cleanup.
- Preserve existing callers during the rename: accept nonempty `FEATURE_T7_EVIDENCE_DIR` as a deprecated alias when the canonical variable is unset, and emit a clear deprecation warning without printing the path. When both variables are set, the canonical variable wins and a warning states that the legacy setting is ignored. An explicit `evidenceDir` argument to `runBrowserChecks` takes precedence over environment settings, including an explicit empty value that disables evidence. With no configured directory, retain the current no-evidence behavior. Resolve relative paths against the invoking process's working directory, as before.
- Update the real-browser guidance in `README.md` with the canonical variable for both commands, concrete invocation examples, relative-path behavior, the legacy transition, and a recommendation to use a fresh, access-controlled directory per run. Explain that evidence may contain synthetic records and should be inspected before sharing; do not claim all evidence writes are exclusive or silently promise preservation on directory reuse.
- The tracked learning `learnings/orchestrator/exclusive-browser-evidence-directories.md` names the legacy variable and describes an earlier exclusive-write failure. Preserve its historical finding, but update its current takeaway at Orchestrator closeout to reflect the canonical setting and the actual current write behavior; the Implementor reports this candidate rather than editing Orchestrator-owned learnings.
- Do not rewrite historical runs or lessons, generated guides, application behavior, APIs, permissions, dependencies, or unrelated browser scenarios. `Dev-T7` also changes the browser runner and its guide journeys; coordinate its order with this ticket to avoid conflicting edits. Neither is a functional prerequisite for the other.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths:

- `harness/plan.md`
- `harness/tickets/Dev-T10.md`
- `harness/tickets/done/Dev-T10.md`

Additional Orchestrator-closeout-only paths:

- `learnings/orchestrator/exclusive-browser-evidence-directories.md`

Additional implementation paths:

- `README.md`
- `frontend/tools/browser-check.mjs`
- `frontend/tools/browser-check.lifecycle.mjs`
- `frontend/tools/user-guide.node-test.mjs`

## Mechanical checks (the Evaluator re-runs)

- `browser-evidence-configuration`: add durable tests through the public runner/CLI boundaries for canonical selection in both standalone and guide paths, legacy-only fallback and warning, both variables with canonical precedence and ignored-legacy warning, no configuration, and an explicit programmatic directory or empty value overriding environment settings. Verify the selected destination rather than only testing a string helper; warnings must not expose the supplied path.
- `browser-evidence-output`: use isolated synthetic temporary directories to verify that configured evidence lands in the selected directory with the existing names and expected output shape, that no evidence is emitted without a directory, and that filesystem write failures surface as failures rather than success. Exercise relative-path resolution from the command's working directory. Preserve the existing evidence behavior; do not overwrite or delete unrelated files in tests.
- `browser-evidence-documentation`: check the invocation examples and precedence against the actual entry points, and verify that the tracked learning's updated current takeaway retains the earlier observed failure as history without asserting that all current evidence writes are exclusive. Historical run and lesson records remain unchanged.
- From `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and a fresh `FLIGHTLOG_BROWSER_EVIDENCE_DIR=<absolute-fresh-directory> npm run browser-check` with real Chrome. From the repository root, run `FLIGHTLOG_BROWSER_EVIDENCE_DIR=<different-absolute-fresh-directory> make user-guide`; confirm both destinations contain their expected evidence and the generated guides remain ignored. Use isolated synthetic data and separate run-owned directories.
- Format the exact changed Markdown paths with the repository formatter and run `git diff --check`. No backend tests, API generation, or backend build are in scope.

## One-time manual verification

None. The configured real-browser and guide commands above are Implementor- and Evaluator-performed checks; no subjective human-only observation is required.

## Acceptance criteria (the Evaluator judges)

1. Both browser entry points use the documented canonical evidence directory, preserve explicit-argument precedence and no-evidence behavior, and provide the specified legacy fallback and warnings; `browser-evidence-configuration` passes.
2. Evidence is written to the intended location with the existing filenames and shape, write errors remain visible, and the isolated real-browser and guide checks pass without changing unrelated scenarios; `browser-evidence-output` passes.
3. Current developer guidance and the existing technical learning accurately describe the canonical setting and current write behavior while preserving historical run records; `browser-evidence-documentation` passes.
4. Applicable frontend, formatter, and whitespace checks pass; no generated output, application behavior, API, permission, or dependency changes are introduced.

## Optional: Specification changes

None.
