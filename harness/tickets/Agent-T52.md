# Agent-T52. Decide commit-scope handling of stale entries, unsupported FL paths, and dot-segment paths

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

The commit-scope gate has three behaviors that may conflict with the check's expectation that it rejects undeclared paths and accepts only exact, supported ticket-declared paths:

- Its declarable set lists Python gate tests and archive index paths that do not exist at those locations. Their absence alone does not establish that they should be removed.
- Its ticket-path pattern accepts the `FL` prefix for any number. A declared `harness/tickets/FL-T8.md` was accepted, although `FL-T8` is not one of the seven mapped retired IDs and is not a current ticket type. The mapped IDs `FL-T1` to `FL-T7` were not probed, and `FL` also appears in the lesson filename patterns.
- It matches built-in prefixes lexically, so the synthetic input `backend/src/../../README.md` was accepted without a declaration. That input was supplied directly in a temporary path list and is not a path Git reported for a real change. The Orchestrator separately compares the changed-path list with a pinned `git diff`. No exploit through a real commit was demonstrated.

Whether and how to change each behavior is an owner decision.

Source: Compliance-03-20261202-0004, report `## Findings` entry 8, at revision `eb061fd01036f5c9c7d1d2c2a3f772f768b13bb7` (pass-3 correction; pass-2 correction at `72601c2f939a08c1ccee8f833e89f9cc83dd0361`, where the plan sentence was `harness/plan.md:120` and the mapping `harness/plan.md:124-130`; first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the plan sentence was `harness/plan.md:107`): `harness/gates/commit-scope.java:49-59` lists eleven `harness/gates/*-test.py` files, while `git ls-files harness/gates` returns only `commit-scope.java`, `handoff-complete.java`, and `preflight.java`; `harness/gates/commit-scope.java:62-65` lists `harness/runs/archive/README.md`, `harness/runs/archive/runs/README.md`, `harness/runs/archive/audits/README.md`, and `harness/lessons/archive/README.md`, and neither `harness/runs/archive` nor `harness/lessons/archive` exists while the tracked indexes are under `harness/archive/`; `harness/gates/commit-scope.java:80`, `:89`, and `:93` allow the `FL` prefix; `harness/plan.md:121` states retired IDs are "permanent navigation aliases only; do not allocate them to new work", and the mapping at `harness/plan.md:125-131` lists only `FL-T1` to `FL-T7`; `harness/gates/commit-scope.java:152` and `:159-163` accept a changed path by `startsWith` prefix matching; `harness/roles/orchestrator.md:73` requires an independent comparison with `git diff --name-only` between pinned SHAs; `harness/checks/Compliance-03.md:21` expects that the gate "rejects undeclared paths and accepts only exact, supported ticket-declared paths"; the audit's synthetic probe `java harness/gates/commit-scope.java` with changed path `backend/src/../../README.md` and no allowance file exited 0 with "OK: commit scope clean", and with declared `harness/tickets/FL-T8.md` also exited 0.

## Scope and contract

- Decision needed before implementation; this draft does not prescribe an answer. The Ticket Author records the owner's decision before the ticket is dispatched. Competing states and decisions required: (a) whether each nonexistent declarable entry is removed, relocated to the current path, or kept for a stated reason; (b) which `FL-` ticket and lesson paths, if any, the gate should accept, given the seven-entry mapping and the non-allocation rule; (c) whether the gate itself should reject or normalize unnormalized paths such as dot segments, or whether the Orchestrator's separate `git diff` comparison is the accepted control.
- After the decision, the gate's behavior for each decided case matches the recorded decision, and self-test fixtures cover the decided cases.
- Preserve all built-in, declarable, and pattern behavior that the decision does not change. Affected tooling: commit-scope gate. Prerequisites: owner decision; coordinate with Agent-T53, which also concerns declarable paths.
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

- `java harness/gates/commit-scope.java --self-test` includes fixtures asserting, for each decided case, the exit status that the recorded owner decision specifies, including the synthetic `backend/src/../../README.md` input without an allowance and a declared `harness/tickets/FL-T8.md`; this draft does not preselect either result. Each stale entry that the decision removes or relocates exits as the decision specifies when declared at its old path. Every previously accepted path whose handling the decision does not change still exits 0.

Standard project checks (retain only those that apply):

- Gate changes: run `java harness/gates/commit-scope.java --self-test`, `java harness/gates/handoff-complete.java --self-test`, and `java harness/gates/preflight.java --self-test`; each must exit 0.
- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Run the gate against temporary path lists in an ignored folder for each decided case, including the original `backend/src/../../README.md` and `harness/tickets/FL-T8.md` inputs, and record the exit codes against the recorded decision.

## Acceptance criteria (the Evaluator judges)

- The recorded owner decision is implemented, and each decided probe case exits as the decision specifies.
- Self-test fixtures cover the decided cases, and existing fixtures for unchanged behavior still pass.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
