# Agent-T44. Allow verified active-run ledger edits at revision preflight

## Intent

The Orchestrator must preflight before dispatch, but the normal ticket workflow leaves its `in-progress` ledger edit unstaged until closeout. In [Feature-T20](../Feature-T20.md), revision preflight rejected that sole expected edit after the first Evaluator verdict, preventing dispatch of the required revision. The stopped [original run](../../runs/Feature-T20-20261123-2020/run.log), [prior continuation](../../runs/Feature-T20-20261123-2145/run.log), and [authorized continuation](../../runs/Feature-T20-20261123-2154/run.log) record the blocker and the owner's authorization. Repair the harness independently so a legitimate active-run revision can proceed without relaxing initial clean-tree preflight or admitting unrelated changes.

## Scope and contract

- Add an explicit, fail-closed active-ticket dispatch preflight to `harness/gates/preflight.java` and document its invocation and exact eligibility in `harness/roles/orchestrator.md`. The existing invocation remains the strict clean-tree check for initial preflights, branch creation/switches, new runs and continuations. Do not select the active mode automatically just because the tree is dirty. Keep the existing branch, Java 23, repository and toolchain checks in both modes.
- The Orchestrator may use active mode only within an already established ticket run, on the expected ticket branch named exactly for the active ticket, before a dispatch, after it has attributed the sole pending ledger change to its own lifecycle action. Specify the explicit inputs needed to identify the active ticket and branch and make malformed, missing, mismatched or ambiguous inputs fail. A passing gate is not proof of authorship: the Orchestrator must establish ownership from the active run and stop on unattributed state. Do not change agent dispatch permissions, acceptance, revision budgets, checkpoint rules or run-start requirements.
- In active mode, accept a clean tree when the unique active ticket row is already `in-progress` with an empty `Done on`, as after a parent checkpoint. Otherwise accept only an unstaged `harness/plan.md` edit that is exactly the Orchestrator's expected active ticket lifecycle operation relative to `HEAD`: the unique existing row changes only its `Status` from `to-do`, `failed`, or `awaiting-human` to `in-progress`, with its other cells and all other bytes unchanged and `Done on` empty; or, where the documented missing-row reconciliation applies, exactly one correctly ordered row for the active ticket is inserted in its matching group, using the authoritative ticket title and specification link, `in-progress`, and an empty `Done on`, with all other bytes unchanged. Reject duplicate or ambiguous rows, wrong groups or IDs, unexpected prior states, edits to `Done on`, other cells or rows, extra formatting, and any additional ledger changes. Fail closed if the exact expected change cannot be established. Do not stage, revert, commit or modify the ledger during preflight.
- Reject any staged change, untracked non-ignored path, or other tracked dirty path in active mode, even alongside an otherwise valid row edit. Preserve Git's existing ignored-file treatment. Existing separately owner-authorized protected-file handling is not expanded or removed; the new active mode itself must not accept a protected dirty path. Stop for disposition rather than bypassing a failed check.
- Assign the owner-authorized scope-gate extension to `harness/gates/commit-scope.java`: add **only** the exact declarable entry `harness/gates/preflight.java`. It remains forbidden as an undeclared changed path. Do not add a prefix, wildcard, neighboring path or unrelated gate permission; preserve existing fixtures and policy. `harness/gates/commit-scope.java` is already built-in and the Orchestrator role is already exactly declarable.
- Use the Orchestrator's [ticket-assigned staged readiness procedure](../../roles/orchestrator.md): before dispatch verify the gate-source path is independently permitted, prepare and read back immutable implementation and closeout allowance inputs, and record the pending unsupported exact preflight entry. Defer probes that include that declaration until after the authorized extension; then inspect the gate delta, verify unchanged inputs and support, run positive/negative controls and the deferred closeout probe before normal handoff and pass-scope gates. Never install routine allowances in gate source or infer additional paths.
- Blocking relationship: Feature-T20 cannot dispatch the revision needed to address the four unresolved Evaluator findings until this repair is independently accepted and merged. The child does not change the parent specification, parent status, original evaluation baseline `242acc92dd9464bf77b7bb598b65ee014e0cb2e2`, retained allowances, artifacts or revision tally (zero of three dispatched at the stop). The parent implementation remains unaccepted; its Evaluator must rejudge it after the child merge. The clean parent checkpoint at authoring was `09971fc19f5dca61fde75482174807b26d7cb47e`.
- Prerequisites: normal child-branch preflights and independent child implementation/evaluation under the blocking-child protocol. No product, API, or application changes are authorized.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T44.md`
- `harness/tickets/done/Agent-T44.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/gates/preflight.java` — currently unsupported as a declaration; the exact extension above is an implementation requirement.
- `harness/roles/orchestrator.md`

`harness/gates/commit-scope.java` is a built-in changed path and needs no additional allowance. Put durable preflight regression code in `harness/gates/preflight.java`, and scope-gate regression fixtures in `harness/gates/commit-scope.java`; do not add another tracked test tool. Per-run evidence and allowance inputs remain ignored run-local artifacts.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Add and run `java harness/gates/preflight.java --self-test` to exercise the public command in isolated temporary Git repositories with synthetic ledger rows and required toolchain fixtures, without modifying the live ledger. Name and assert these scenarios:
  - `strict-initial`: the existing initial invocation accepts a clean tree and rejects a valid active ledger edit, another tracked edit, a staged edit, and an untracked file. It still rejects a wrong branch and unavailable required toolchain.
  - `active-ledger-transition`: on the same branch and otherwise identical inputs, explicit active mode accepts each exact `to-do`, `failed`, and `awaiting-human` to `in-progress` transition, and accepts a clean checkpoint with the active row already `in-progress`. The former is a comparison to strict initial mode with only the invocation mode varied.
  - `active-missing-row`: accept the documented exact missing-row insertion in the correct group and ID order with title, link, status and empty date from the authoritative ticket; reject a wrong title, link, group, order, date, or multiple inserted rows.
  - `active-ledger-denials`: reject edits to another ticket, another cell or `Done on`, a nonempty `Done on`, multiple rows, unrelated whitespace, duplicate or missing/ambiguous active identity, an unsupported prior status, and a wrong target status; a single exact active transition remains accepted as the positive control. Verify the ledger and index are unchanged after both success and failure.
  - `active-tree-denials`: reject staged ledger changes, partially staged ledger changes, any other staged change, another tracked dirty path, and an untracked non-ignored path, separately and alongside a valid active edit; accept the valid edit alone and retain ignored-file behavior. Include a protected-path-shaped dirty file as an unrelated-path negative control.
  - `active-context-and-toolchain`: reject missing, malformed, mismatched and ambiguous active inputs, a wrong branch and unavailable required toolchain; accept correctly supplied active context with the same otherwise-valid fixture. Do not silently fall back to strict or permissive mode for invalid inputs.
- Extend and run `java harness/gates/commit-scope.java --self-test` with `preflight-exact-scope`: the preflight path passes when exactly declared and fails when undeclared; the built-in gate source passes without declaration; a neighboring preflight path, directory declaration, wildcard declaration and unrelated undeclared path fail. Preserve all prior fixtures and compare the declaration/prefix/pattern changes against the authoring baseline: exactly the one named declaration is added and no other permission changes.
- `dispatch-guidance`: exercise the documented active invocation in the isolated fixtures and check the Orchestrator guidance names its required inputs, ownership attribution, failure behavior, strict initial/branch-switch usage and staged readiness, consistent with the implemented interface. Check that the normal initial invocation and blocking-child/continuation rules remain intact.
- `implementation-boundary`: inspect the child implementation diff and parent row/specification; only the two gate files and the Orchestrator role may change as deliverables. The child row has its normal lifecycle transitions; the parent row, ticket, baseline, revision count, retained run inputs and original run artifacts remain unchanged.

Standard checks:

- Harness-only change: no application build, application test suite, API generation or product specification checks are required.
- Run both gate self-tests, the documented staged scope probes, and `git diff --check`. Before any Markdown commit, confirm `frontend/node_modules/.bin/prettier` exists and run `make -o install format-markdown` with `FILES` set to exactly the Markdown paths in that commit; inspect the changed-file list and Markdown structure.

## One-time manual verification

None. The isolated public-command regressions cover the dispatch preflight; actual parent continuation belongs to the Orchestrator after the child is independently accepted and merged.

## Acceptance criteria (the Evaluator judges)

1. Initial preflight still requires a clean tree, and both modes retain branch and toolchain checks; the documented explicit active mode permits the exact owned active-ticket lifecycle edit or clean checkpoint, without modifying it. `strict-initial`, `active-ledger-transition`, `active-context-and-toolchain`, and `dispatch-guidance` pass.
2. The documented missing-row workflow works only for the exact authorized insertion; unrelated or ambiguous ledger changes, staged or other dirty paths, malformed context, and unavailable prerequisites fail closed. `active-missing-row`, `active-ledger-denials`, `active-tree-denials`, and `active-context-and-toolchain` pass.
3. Only the exact `harness/gates/preflight.java` declaration is newly supported; undeclared, neighboring, broad and unrelated paths remain denied, existing gate policy and fixtures are preserved, and staged readiness and normal gate checks succeed. `preflight-exact-scope` and the staged probes pass.
4. The child is an independent harness repair, not parent acceptance or a product change; parent state and evidence are preserved and guidance matches the implemented interface. `implementation-boundary` and `dispatch-guidance` pass.

## Optional: Specification changes

None.
