# Agent-T54. Align the Compliance-04 exclusion with the tracked archive location

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

Compliance-04 excludes historical run and lesson records by naming `harness/runs/` and `harness/lessons/`, but tracked historical records now live under `harness/archive/`. Taken literally, the exclusion does not cover the tracked archive records. For example, `git ls-files` lists 275 tracked Markdown paths under `harness/archive/runs` (a path count only; their content was not inspected).

Source: Compliance-03-20261202-0004, report `## Findings` entry 10, at revision `72601c2f939a08c1ccee8f833e89f9cc83dd0361` (pass-2 correction; first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the same lines hold the same text): `harness/checks/Compliance-04.md:9` states "Tracked Markdown files in the repository, excluding historical run and lesson records under `harness/runs/` and `harness/lessons/`."; `harness/checks/Compliance-04.md:31` states "excluding `harness/runs/` and `harness/lessons/` from content inspection and formatting"; `.gitignore:54` ignores `/harness/archive/`, while `git ls-files harness/archive` lists tracked records under `harness/archive/runs` (647 paths of all types, 275 of them `.md`), `harness/archive/lessons` (15), and `harness/archive/audits` (9).

## Scope and contract

- Decision needed before implementation; this draft does not prescribe an answer. The Ticket Author records the owner's decision before the ticket is dispatched. Competing states: the check names historical records as excluded but identifies them by locations that no longer hold the tracked records. The owner must decide whether tracked `harness/archive/` records and indexes are in Compliance-04 scope.
- Retain Compliance-04's cadence, inspection scope otherwise, and evidence requirements. Prerequisites: owner decision.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T54.md`
- `harness/tickets/done/Agent-T54.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/checks/Compliance-04.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: harness-documentation change with no executable behavior; state that explicitly. The Evaluator verifies the acceptance criteria by reading the exact changed lines.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Read the changed Compliance-04 scope and confirm it names the archive location according to the decision.

## Acceptance criteria (the Evaluator judges)

- The recorded owner decision is implemented.
- The Compliance-04 scope names the actual location of the historical records it includes or excludes.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
