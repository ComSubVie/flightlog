# Agent-T52. Harden commit-scope path validation and remove stale declarations

Draft from Compliance-03-20261202-0004; owner decisions incorporated.

## Intent

The commit-scope gate has stale declarable entries, accepts unsupported retired ticket paths, and classifies built-in paths lexically:

- Its declarable set lists eleven nonexistent Python gate tests and four nonexistent archive index paths under `harness/runs/archive/` and `harness/lessons/archive/`. The owner decided to remove these declarations: gate tests remain Java, and the archive indexes have moved under `harness/archive/`.
- Its ticket-path pattern accepts the `FL` prefix for any number. The owner decided that ticket-specification paths must not use `FL`, while historical lesson filenames may use only the retired IDs `FL-T1` through `FL-T7`.
- It matches built-in prefixes lexically, so the synthetic input `backend/src/../../README.md` was accepted without a declaration. The owner decided that the gate must reject invalid path forms rather than normalize them; the Orchestrator's independent comparison with a pinned `git diff` remains a separate control. No exploit through a real commit was demonstrated.

Source: Compliance-03-20261202-0004, report `## Findings` entry 8, at revision `eb061fd01036f5c9c7d1d2c2a3f772f768b13bb7` (pass-3 correction; pass-2 correction at `72601c2f939a08c1ccee8f833e89f9cc83dd0361`, where the plan sentence was `harness/plan.md:120` and the mapping `harness/plan.md:124-130`; first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the plan sentence was `harness/plan.md:107`): `harness/gates/commit-scope.java:49-59` lists eleven `harness/gates/*-test.py` files, while `git ls-files harness/gates` returns only `commit-scope.java`, `handoff-complete.java`, and `preflight.java`; `harness/gates/commit-scope.java:62-65` lists `harness/runs/archive/README.md`, `harness/runs/archive/runs/README.md`, `harness/runs/archive/audits/README.md`, and `harness/lessons/archive/README.md`, and neither `harness/runs/archive` nor `harness/lessons/archive` exists while the tracked indexes are under `harness/archive/`; `harness/gates/commit-scope.java:80`, `:89`, and `:93` allow the `FL` prefix; `harness/plan.md:121` states retired IDs are "permanent navigation aliases only; do not allocate them to new work", and the mapping at `harness/plan.md:125-131` lists only `FL-T1` to `FL-T7`; `harness/gates/commit-scope.java:152` and `:159-163` accept a changed path by `startsWith` prefix matching; `harness/roles/orchestrator.md:73` requires an independent comparison with `git diff --name-only` between pinned SHAs; `harness/checks/Compliance-03.md:21` expects that the gate "rejects undeclared paths and accepts only exact, supported ticket-declared paths"; the audit's synthetic probe `java harness/gates/commit-scope.java` with changed path `backend/src/../../README.md` and no allowance file exited 0 with "OK: commit scope clean", and with declared `harness/tickets/FL-T8.md` also exited 0.

## Scope and contract

- Remove the eleven nonexistent `harness/gates/*-test.py` entries from the declarable set and their positive self-test fixtures; do not add or reserve Python gate tests. Keep the existing Java gate declarations, including `harness/gates/handoff-complete.java` and `harness/gates/preflight.java`. Remove the four obsolete exact declarations `harness/runs/archive/README.md`, `harness/runs/archive/runs/README.md`, `harness/runs/archive/audits/README.md`, and `harness/lessons/archive/README.md`; their indexes have moved under `harness/archive/`, and they must not be relocated back. Reject each removed path when undeclared and when supplied as an allowance. Preserve Agent-T50's exact one-time archive-migration exception and its normal post-migration rejection of `harness/archive/` paths; do not broaden or rework that exception.
- Remove `FL` from ticket-specification path patterns: `harness/tickets/FL-T1.md` and `harness/tickets/FL-T8.md` are unsupported. Historical lesson patterns may accept `FL-T1` through `FL-T7` only, in both active and archived lesson locations; reject `FL-T0`, `FL-T01`, and `FL-T8`. Keep the existing supported ticket and lesson prefixes and their path shapes otherwise unchanged. Do not rename or modify historical run or lesson files.
- Validate changed paths and ticket-declared allowance entries as paths before classifying them. Reject absolute paths, any path containing a `.` or `..` component, and backslash-separated paths; do not normalize them. In particular, reject `backend/src/../../README.md` even though it begins with an allowed prefix. A valid path such as `backend/src/Valid.java` remains accepted.
- Preserve the exact declarable-path decisions from Agent-T53 and the flat `learnings/<topic>.md` behavior from Agent-T50. Prerequisites: Agent-T47 and Agent-T50 must complete before Agent-T52 starts. Agent-T47 must finish first because this ticket removes its legacy mapping during closeout; Agent-T50 must finish first because it changes the same gate and establishes the archive policy. Agent-T50's prerequisite Agent-T53 must therefore also be complete.
- After implementation and independent evaluation, during Orchestrator closeout and only after Agent-T47 is complete, remove the entire `### Legacy ticket ID resolution` subsection from `harness/plan.md`, including its explanatory text and table. Preserve all content outside that subsection, including every plan row and its normal lifecycle; update only the Agent-T52 row title to match this ticket's heading as part of its normal closeout. Do not remove historical lesson or run files.
- Affected tooling: `harness/gates/commit-scope.java` and its self-tests. The Orchestrator continues to compare the changed-path list independently with `git diff` output pinned to the run's SHAs.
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

- `java harness/gates/commit-scope.java --self-test` has separate fixtures for each of the eleven removed Python gate-test paths and four obsolete archive-index paths: the path as an undeclared change exits 1, and declaring the path also exits 1. It continues to accept the declared Java gate paths. The self-test also rejects the four `harness/archive/` index paths and an arbitrary path below `harness/archive/` in normal checks, while preserving Agent-T50's one-time index-only migration fixtures.
- The self-test rejects `harness/tickets/FL-T1.md` and `harness/tickets/FL-T8.md`, accepts ordinary supported ticket paths such as `harness/tickets/Agent-T1.md`, and accepts each `FL-T1` through `FL-T7` historical lesson filename in both active and archived lesson locations. It rejects `FL-T0`, `FL-T01`, and `FL-T8` lesson filenames in both locations, while preserving representative non-FL lesson paths.
- For each malformed form, separate self-test fixtures reject it as a changed path and as an allowance entry: dot-segment paths (`backend/src/../../README.md`, `backend/src/./Valid.java`, and `harness/tickets/../README.md`), absolute paths (`/backend/src/Valid.java` and `C:/backend/src/Valid.java`), and backslash-separated paths (`backend\src\Valid.java`). The self-test continues to accept representative valid paths under `backend/src/`, `frontend/src/`, and `frontend/scripts/`.
- Manual Orchestrator closeout check, because `harness/plan.md` is reserved for closeout and the edit must follow Agent-T47: confirm the legacy-ID subsection is absent, the Agent-T52 row title matches this ticket heading, and all other plan content and row values are unchanged apart from normal lifecycle updates.

Standard project checks (retain only those that apply):

- Gate changes: run `java harness/gates/commit-scope.java --self-test`, `java harness/gates/handoff-complete.java --self-test`, and `java harness/gates/preflight.java --self-test`; each must exit 0.
- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- After Agent-T47 is complete and the Evaluator passes this ticket, the Orchestrator removes the entire legacy-ID subsection during closeout. Confirm that only this subsection and the Agent-T52 title cell changed in `harness/plan.md`, aside from Agent-T52's normal status and completion-date lifecycle updates; verify that no other row or historical file changed.
- Run the gate with temporary path lists for the original `backend/src/../../README.md` and `harness/tickets/FL-T8.md` inputs and confirm both exit nonzero. Confirm valid representative built-in paths still exit zero.

## Acceptance criteria (the Evaluator judges)

- No nonexistent Python gate-test or obsolete archive-index path remains declarable, and valid Java gate paths remain supported. Normal scope checks reject all `harness/archive/` paths while Agent-T50's one-time migration behavior remains intact.
- Ticket specifications do not accept the retired `FL` prefix. Historical lesson patterns accept exactly `FL-T1` through `FL-T7`, reject unsupported IDs, and preserve the existing non-FL ticket and lesson patterns.
- The gate rejects absolute paths, backslash-separated paths, and dot-segment paths in both changed-path and allowance inputs without normalization; valid paths in each built-in prefix remain accepted. The Orchestrator's pinned Git comparison remains in place as an independent control.
- After Agent-T47 completes, Orchestrator closeout removes the full legacy-ID subsection from `harness/plan.md` and updates only the Agent-T52 title cell plus its normal lifecycle fields; historical run and lesson files are unchanged.
- Self-test fixtures cover every behavioral boundary above, and all applicable harness checks pass. No application build or test checks are required.
- Behavior outside the declared scope remains unchanged.

## Optional: Specification changes

None.
