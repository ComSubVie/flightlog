# Agent-T2. Archive accepted tickets during Orchestrator closeout

## Intent

Agent-T1 was accepted and marked `done`, but its specification remained under `harness/tickets/` rather than `harness/tickets/done/`. The plan and Ticket Author contract require archiving during accepted closeout, while the authoritative Orchestrator contract describes updating status without explicitly requiring the move or updated link. Make accepted closeout instructions complete and verifiable.

## Scope and contract

- Update only `harness/roles/orchestrator.md` to require moving an accepted ticket specification from `harness/tickets/<ticket-id>.md` to `harness/tickets/done/<ticket-id>.md`, preserving its contents, and updating both the plan link and status to `done`.
- Require the move, updated plan row, and run artifacts to be included in the same closeout commit, separate from the Implementor deliverable. Before returning success, verify the committed destination exists, the old path is absent, and the committed plan row links to the destination with status `done`.
- If the destination already exists or the source is missing unexpectedly, do not overwrite or silently skip the move; record the error and follow the existing failed-closeout procedure rather than claiming success.
- Do not move specifications for failed, stopped, or awaiting-human runs. Keep preflight-stop behavior, evidence preservation, gate sequencing, revision limits, and the machine-readable return block unchanged.
- Extend `harness/gates/commit-scope.java` only to support the exact role-contract path below when declared. Do not broaden any prefix or modify other gate behavior.
- Keep the Orchestrator wrapper as a pointer to its role contract; do not duplicate the closeout workflow there. Do not modify other roles, product specifications, or historical run/lesson records. Agent-T1's missed move has already been corrected separately; do not rewrite its history.
- Prerequisites: None.

### Scope-gate allowances

- `harness/roles/orchestrator.md`

The same implementation commit must add this exact path to the gate's declarable-path set.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None; this ticket clarifies an agent workflow contract and adds one exact scope allowance. Use the reproducible gate checks below without adding a test runner or new tooling.

Standard project checks:

- Documentation-only and harness-only changes: no application build/test checks are required.
- Confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="harness/roles/orchestrator.md"` from the repository root and then `git diff --check`.
- Run `java harness/gates/commit-scope.java` against temporary path/allowance lists outside the worktree: the exact role path passes when declared; the same path without a declaration fails; an unsupported role allowance, an unrelated changed path, and a child path under the declared role path fail. Verify a pre-existing supported allowance and a built-in source path still pass.
- Review the implementation diff to confirm that only the named role contract and the exact declarable gate entry changed.

## One-time manual verification

- The Implementor and Evaluator can perform this check without a human: walk through the revised instructions using a disposable ticket and plan fixture outside the repository. For an accepted closeout, verify the source contents survive unchanged at the destination, the source is absent, and the plan row points to the destination with status `done`; verify the instructions require committing these together with the run artifacts and checking the committed state before success.
- Review failed, stopped, and awaiting-human cases to confirm they do not archive the specification. Review missing-source and existing-destination cases to confirm they record an explicit failure rather than overwrite or report success. Record the cases and observations in the handoff/verdict.

## Acceptance criteria (the Evaluator judges)

- The authoritative Orchestrator contract explicitly requires and verifies the accepted ticket move, updated plan link/status, and inclusion in the same separate closeout commit.
- Nonaccepted runs retain their ticket locations, and unexpected source/destination conditions cannot be silently treated as successful closeout.
- The scope gate accepts only the exact role path when declared and preserves all other supported/undeclared path behavior.
- Existing orchestration workflow outside accepted-ticket archiving remains unchanged; applicable Markdown and gate checks pass.

## Optional: Specification changes

None.
