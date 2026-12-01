# Agent-T52. Remove stale commit-scope entries and reject unnormalized paths

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

The commit-scope gate's declarable set lists archive paths and Python gate tests that no longer exist, still accepts declarations for retired `FL-` ticket specifications, and accepts an undeclared path that escapes a built-in prefix with `..` segments.

Source: Compliance-03-20261202-0004, report `## Findings` entry 8, at revision `a13ee79a4eaa490dd984dd29d8e190562cf067e3`: `harness/gates/commit-scope.java:49-59` lists eleven `harness/gates/*-test.py` files, while `git ls-files harness/gates` returns only `commit-scope.java`, `handoff-complete.java`, and `preflight.java`; `harness/gates/commit-scope.java:62-65` lists `harness/runs/archive/README.md`, `harness/runs/archive/runs/README.md`, `harness/runs/archive/audits/README.md`, and `harness/lessons/archive/README.md`, and neither `harness/runs/archive` nor `harness/lessons/archive` exists while the tracked indexes are under `harness/archive/`; `harness/gates/commit-scope.java:80` and `:93` allow the `FL` prefix while `harness/plan.md:107` states retired IDs are "permanent navigation aliases only; do not allocate them to new work"; probe `java harness/gates/commit-scope.java` with changed path `backend/src/../../README.md` and no allowance file exits 0 with "OK: commit scope clean", and with declared `harness/tickets/FL-T8.md` also exits 0.

## Scope and contract

- Remove declarable entries whose paths do not exist and are not planned deliverables of an open ticket, and update self-test fixtures that depend on them.
- Reject a declared or changed `harness/tickets/FL-T<n>.md` path; keep accepting historical `FL-` lesson filename patterns only where historical lessons require them.
- Reject any changed path or allowance that is absolute or contains an empty, `.`, or `..` segment before prefix or exact matching.
- Preserve all other built-in, declarable, and pattern behavior. Affected tooling: commit-scope gate. Prerequisites: None.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T52.md`
- `harness/tickets/done/Agent-T52.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. `harness/gates/commit-scope.java` is a built-in commit-scope path.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- `java harness/gates/commit-scope.java --self-test` includes fixtures asserting: `backend/src/../../README.md` without allowance exits 1; `harness/tickets/FL-T8.md` declared exits 1 as an unsupported allowance; each removed stale path declared exits 1; every previously accepted current path still exits 0.

Standard project checks (retain only those that apply):

- Gate changes: run `java harness/gates/commit-scope.java --self-test`, `java harness/gates/handoff-complete.java --self-test`, and `java harness/gates/preflight.java --self-test`; each must exit 0.
- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Run the gate against temporary path lists in an ignored folder for the four cases above and record the exit codes.

## Acceptance criteria (the Evaluator judges)

- The listed probe cases exit with the stated codes.
- No declarable entry names a nonexistent path without an open ticket that delivers it.
- Existing self-test fixtures for current paths still pass.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
