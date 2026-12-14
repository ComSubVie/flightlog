# Agent-T66. Run compliance audits on a shared branch

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Intent

Compliance audits currently use the caller's branch and have no branch lifecycle of their own. Run each requested audit batch on one named compliance branch so consecutive checks share an isolated history and merge back to the branch where the batch started.

## Scope and contract

- Define an audit batch as the one or more check IDs the caller requests together. Run those checks in the supplied order on one branch. A direct, standalone Auditor run is a one-check batch. A separate request starts a new batch unless the caller explicitly continues a stopped batch. If a compliance branch is unresolved, stop and request disposition rather than starting a new batch from it.
- Name each new branch `compliance-<yyyymmdd-hhmm>`, using the batch start time. Capture the exact time, starting branch, and starting HEAD after clean preflight. Create the compliance branch from that HEAD, then verify the expected branch before creating a run folder or dispatching an Auditor. If the branch name already exists, stop; do not reuse it for a new batch.
- Keep each check's existing run ID, run folder, per-check start timestamp, baseline, report, and ledger `Last run`. The branch timestamp identifies the batch; it does not replace a check's own timestamp. Each check starts from the compliance branch HEAD left by the preceding check.
- For an orchestrated batch, the Orchestrator creates, tracks, and merges the branch. The Auditor commits the audit changes and the check's ledger and follow-up records on that branch. The Auditor must not create or merge a branch during an orchestrated run. Each check's report and run log identify the shared branch, its starting branch and SHA, and that check's own baseline. Link later check logs to the first run log in the batch.
- For a direct standalone run, the Auditor creates and merges its one-check branch as part of its existing workflow. It records the starting branch, starting HEAD, compliance branch, and merge result in the audit report.
- Because Compliance audits recur, do not require or dispatch an independent Evaluator for them. An audit is complete when the Auditor returns its normal `clean` or `findings` outcome and all required audit artifacts, commits, and mechanical boundary checks are complete. Keep the independent Evaluator requirement for full-lane ticket implementations unchanged.
- Merge an orchestrated batch once, after every requested check is complete. Merge into the recorded starting branch and verify the resulting merge commit and clean tree. Findings do not block a completed batch from merging.
- If initial preflight fails, do not create a branch or run folder. If branch creation or validation fails, an audit stops, a required artifact or mechanical check remains incomplete, or the starting branch has advanced before merge, do not merge. Preserve any branch and run artifacts that exist, report the actual state, and request the required disposition. Do not reset, rebase, or overwrite a branch to force completion.
- When a mechanical check finds a correctable artifact gap, request a targeted Auditor correction and rerun the affected check. If the gap remains unresolved under the existing retry limits, stop and leave the branch unmerged.
- An explicitly authorized continuation of a stopped batch uses the same compliance branch and a new linked audit run with a fresh per-check timestamp and baseline. Do not reuse the stopped run ID or its artifacts. Do not treat an unrelated later request as a continuation.
- Keep the Auditor's ownership of audit fixes, each check's ledger row, follow-up tickets, and their plan rows. The Orchestrator must not edit the Compliance ledger or set ticket status for an audit.
- Record the batch branch, starting branch and SHA, merge target, and merge SHA or `none` in each run log and the Orchestrator return block. Link every check log to the first run log in the batch and include the final merge result in the last log. Keep per-check run folders and reports distinct. Do not create evaluation artifacts or report an Evaluator dispatch, verdict, or pass for a routine audit.
- Follow the existing [commit message contract](../../commit-messages.md) for audit merges.
- Update the [Auditor contract](../../roles/auditor.md), the [Orchestrator contract](../../roles/orchestrator.md) core and its loaded [audit procedure](../../roles/procedures/orchestrator/audit.md), the [Evaluator contract](../../roles/evaluator.md), the [Orchestrator wrapper](../../../.github/agents/orchestrator.agent.md), [harness README](../../README.md), and [Compliance-03](../../checks/Compliance-03.md) so the branch lifecycle, no-Evaluator rule, ownership, and closeout evidence agree. The wrapper hint must allow one or more check IDs and the starting branch. Preserve the existing ticket branch and evaluation workflow.
- Do not change application code, product behavior, API contracts, dependencies, gate behavior, ticket status rules, or the Auditor's recurring check scope.

### Scope-gate allowances

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `.github/agents/orchestrator.agent.md`
- `harness/README.md`
- `harness/checks/Compliance-03.md`
- `harness/roles/auditor.md`
- `harness/roles/evaluator.md`
- `harness/roles/orchestrator.md`
- `harness/roles/procedures/orchestrator/audit.md`

## Mechanical checks

- No application builds or API generation apply. This is a harness-only workflow change.
- No automated test currently executes agent role instructions or the audit branch lifecycle. Do not add a test runner or new dependency for this ticket. Use the manual scenarios below and the existing Compliance-03 consistency check.
- Before a Markdown commit, confirm `frontend/node_modules/.bin/prettier` is available. Run `make -o install format-markdown FILES="<exact changed Markdown paths>"` from the repository root, review the changed paths, and run `git diff --check`.
- Keep any ticket lifecycle update to `harness/plan.md` in the Orchestrator's normal closeout; do not include it in the implementation commit.

## One-time manual verification

- In a disposable Git repository, follow the new Orchestrator instructions for a batch of two checks. Verify both check runs use the same `compliance-<yyyymmdd-hhmm>` branch, have distinct run IDs and per-check baselines, link their run logs, create no ticket branch or evaluation artifact, dispatch no Evaluator, and merge once to the recorded starting branch after both audits complete.
- Follow the direct standalone Auditor workflow for one check. Verify it creates one compliance branch, completes without an Evaluator, records its merge target and merge SHA, and leaves the original branch unchanged if the audit stops.
- In the disposable repository, stop a batch after one check, then explicitly continue it. Verify the continuation uses the same compliance branch, creates a new linked run with a fresh baseline, and preserves the stopped run. Verify a separate, unlinked request does not resume that branch.
- Exercise a failed initial preflight, an existing branch-name collision, an incomplete audit artifact, and a starting branch that advances before merge. Verify preflight failure creates no branch or run folder; the other cases do not merge or reuse, reset, or overwrite a branch.
- After the implementation is merged, run [Compliance-03](../../checks/Compliance-03.md) under its updated cadence. Confirm the role contracts, wrapper hint, README, and check definition agree on batch boundaries, branch ownership, merge conditions, and the absence of a required audit evaluation.

## Acceptance criteria

- Every new audit batch uses one `compliance-<yyyymmdd-hhmm>` branch created from the cleanly preflighted starting branch and exact starting HEAD. All checks in the batch run in order on that same branch.
- Existing per-check run IDs, timestamps, baselines, report paths, and Auditor-owned ledger updates remain intact. Each report and the batch run log distinguish the batch branch baseline from each check's baseline.
- Standalone audits are one-check batches and use the same branch naming and provenance rules.
- Normal audit completion does not dispatch or require an independent Evaluator or create evaluation artifacts. A completed `clean` or `findings` result can merge after the Auditor's required deliverables and mechanical checks are complete. Ticket evaluations continue to use the existing independent Evaluator workflow.
- An orchestrated batch merges exactly once into its recorded starting branch only after every requested check completes. The run log and return block report the branch, merge target, merge SHA, and final tree state.
- A stopped or incomplete audit, failed mechanical check, branch collision, or advanced merge target leaves the compliance branch unmerged and preserves the run records. An authorized continuation uses that branch with a new linked run; it does not reuse an earlier run ID.
- Audit work never creates a ticket branch, changes a ticket status, or lets the Orchestrator change the Compliance ledger.
- The Auditor, Orchestrator, Evaluator, wrapper hint, README, and Compliance-03 agree on the new workflow. The wrapper hint accepts one or more check IDs and a starting branch. No application behavior, API contract, dependency, gate behavior, or unrelated ticket workflow changes.

## Optional: Specification changes

None.
