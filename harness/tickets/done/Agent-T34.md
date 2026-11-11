# Agent-T34. Keep Orchestrator lifecycle changes out of maintenance commits

## Intent

An Orchestrator-owned ticket status transition can coexist with authorized non-status edits to `harness/plan.md`, especially during archive maintenance. The existing separation rule did not prevent such a lifecycle delta from being included in the maintenance commit and triggering an Evaluator revision.

## Scope and contract

- Update only `harness/roles/orchestrator.md` and `harness/gates/orchestrator-contract-test.py`, in addition to this ticket, its plan row, and its exact lesson-provenance status entry.
- Require the Orchestrator to keep the current ticket's lifecycle `Status` delta out of implementation and archive-maintenance commits and unstaged while the Evaluator reviews those changes. When an authorized non-Status cell in `harness/plan.md` must be committed in the same operation, stage and verify only that authorized content; independently inspect the staged and unstaged diffs before committing. If the status delta cannot be kept separate, stop rather than commit it with the maintenance change.
- Preserve existing status meanings, lifecycle ownership, ticket authorization boundaries, and accepted closeout behavior. Do not change Evaluator criteria or archive contents.
- Add a disposable-Git regression that starts with a plan row, changes an authorized non-Status link cell and the Orchestrator-owned `Status` cell, stages the authorized link change, and asserts the staged diff excludes the status transition while the unstaged diff retains it. Add a contract assertion requiring the Orchestrator procedure above. The test must also reject a fixture where the staged maintenance commit contains the status delta.
- Prerequisites or dependencies: None.

### Lesson provenance

- Source: `harness/lessons/lesson-Agent-T14-20261110-1805.md`, Proposal 1.

The source lesson remains `tracked, not applied` until an independent Evaluator pass and verification of the change in the current owning document.

### Scope-gate allowances

- `harness/gates/orchestrator-contract-test.py`
- `harness/lessons/lesson-Agent-T14-20261110-1805.md`
- `harness/plan.md`
- `harness/roles/orchestrator.md`
- `harness/tickets/Agent-T34.md`
- `harness/tickets/done/Agent-T34.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Run `python3 harness/gates/orchestrator-contract-test.py`; verify the disposable-Git fixture keeps the lifecycle status change out of the staged maintenance diff and present in the unstaged diff, and rejects a staged status delta.
- Run `java harness/gates/commit-scope.java --self-test` and the exact changed-path scope gate; verify the declared paths pass and unrelated paths remain rejected.

Standard project checks:

- Harness-only Orchestrator changes: no application builds, tests, Checkstyle, or API generation are required.
- For Markdown changes, inspect changed structure and run `git diff --check`.
- Before the implementation commit, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="harness/roles/orchestrator.md"` from the repository root. Before closeout, format `harness/plan.md`, `harness/tickets/Agent-T34.md`, and `harness/lessons/lesson-Agent-T14-20261110-1805.md` with their exact paths; after moving the ticket, verify `harness/tickets/done/Agent-T34.md` is byte-identical. Run `git diff --check` before both commits.

## One-time manual verification

- None; the disposable-Git regression covers the commit-boundary behavior.

## Acceptance criteria (the Evaluator judges)

- The Orchestrator contract explicitly keeps a ticket lifecycle status delta out of implementation and archive-maintenance commits and unstaged during evaluation, including when authorized non-Status edits to the same plan file are committed.
- The durable regression proves the staged maintenance diff excludes the status delta, the unstaged diff retains it, and an improperly staged status delta is rejected.
- Existing lifecycle meanings, authorized plan-cell edits, archive behavior, and application behavior remain unchanged.

## Optional: Specification changes

None.
