# Agent-T64. Distinguish active ticket identities from ledger mentions in preflight

## Intent

Unblock [Agent-T62](../Agent-T62.md) by correcting active preflight's identification of ticket rows. The Orchestrator reported that `java harness/gates/preflight.java --active-ticket Agent-T62 --expected-branch Agent-T62` exited 1 with `active ledger identity is missing, duplicated, or ambiguous` after only its authorized Agents-row `to-do` → `in-progress` edit. The Compliance-05 findings row also mentions `Agent-T62`; `rowsForTicket` currently collects both rows because it searches every table cell for the ticket ID.

The affected parent requirement is dispatching implementation/evaluation of the two role-heading changes through the required preflight, not the heading specification itself. This owner-authorized blocking child was created on the clean parent branch after its parent-work checkpoint at `fc175e208ee42c46f4035324b34958effbf6b1bb`; the parent's creation-time status was `in-progress`.

Source: revision `fc175e208ee42c46f4035324b34958effbf6b1bb`; `harness/plan.md:129` contains the Agents identity row and `harness/plan.md:159` contains the Compliance-05 mention; `harness/gates/preflight.java:237-263` shows broad row collection and subsequent identity validation, `harness/gates/preflight.java:110-170` shows the three active lifecycle paths and exact-ledger comparisons, and `harness/gates/preflight.java:514-537` shows the existing public-command self-test surface. The failed invocation and attribution of its single-row diff are Orchestrator-supplied evidence, not an authoring-time rerun.

## Scope and contract

- Use the existing manual full workflow with separate Implementor and independent Evaluator; no automated execution profile or lightweight eligibility is declared.
- The only implementation and reusable regression-test deliverable is `harness/gates/preflight.java`. Correct active ticket identity selection and extend the existing `--self-test` fixtures/assertions inside that file; do not add another test file or dependency.
- Identify the exact active ticket through its ticket-identity cell, rather than an arbitrary mention in another table cell. A Compliance findings/reference row, another ticket's title mentioning the active ID, or a different ticket identity whose numeric suffix extends the active ID must not become an active identity. Do not special-case `Agent-T62` or Compliance-05.
- Preserve validation of actual active-ticket identities: matching group, authoritative specification title, canonical specification link, four cells, uniqueness, lifecycle status, and empty `Done on`. Continue rejecting genuinely duplicate identities, including one in another group, and a sole misgrouped identity. Do not filter away malformed active identities or wrong-group candidates simply because they fail final validation and then treat them as absent or unique.
- Preserve all three existing active-mode operations: a clean unique `in-progress` checkpoint; only an exact unstaged `to-do`, `failed`, or `awaiting-human` → `in-progress` status edit; and the documented exact missing-row insertion in the matching group and ID order. A pre-existing non-identity mention must not prevent any otherwise-valid operation. Every other ledger byte must remain unchanged, including Compliance findings text; ignoring that text for identity selection does not authorize editing it.
- Preserve strict-mode cleanliness, invocation/branch validation, Java 23 and toolchain checks, and rejection of staged, partially staged, unrelated tracked, and non-ignored untracked changes. Both passing and failing preflight remain read-only, including ledger and index.
- Do not change gate invocations, documented capabilities, scope policy, role contracts, parent deliverables, other tickets, or any lifecycle records as implementation work. The owning [Orchestrator guidance](../../roles/orchestrator.md) already requires the behavior above; no usage-guidance update is needed.
- Dependency: the Orchestrator must integrate this blocking child before resuming the parent's blocked preflight/dispatch. Child implementation does not perform parent heading work or change the parent's status. Agent-T63 remains reserved for Agent-T47 and is unrelated to this child.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T64.md`
- `harness/tickets/done/Agent-T64.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/gates/preflight.java`

This exact implementation path is declarable, not built-in. The Orchestrator supplies the immutable ignored run-local allowance input; no gate-source allowance extension, broad path, wildcard, or routine allowance installation is authorized. The shared scope gate permits some unrelated built-in paths, so the exact implementation changed-path audit below is also required.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

Extend `java harness/gates/preflight.java --self-test` with the following named public-command scenarios. Keep reusable fixtures and assertions in `harness/gates/preflight.java`, with synthetic repositories outside the real worktree and no persistent per-run artifacts. Use the existing harness's exit/output and ledger/index byte-snapshot assertions on successes and failures.

- **compliance-05-mention-transition**: reproduce an Agents identity for active `Agent-T62` plus the six-column Compliance-05 row with findings `findings: 2 ticketed (Dev-T20, Agent-T62), 2 duplicate (Dev-T18, Dev-T19)`. Commit both rows in the fixture baseline, then change only the active row's status from `to-do` to `in-progress`. Assert exit 0 and the exact-lifecycle-transition success classification. Include the no-mention positive control, holding branch, authoritative title/link, toolchain, and lifecycle operation constant and varying only the pre-existing non-identity findings mention in both HEAD and worktree. The mention-bearing case must demonstrate failure against the pre-change gate and pass with the correction.
- **mention-clean-checkpoint**: with the same Compliance-05 mention already committed, a unique valid `in-progress` identity with empty date passes as a clean checkpoint; a clean ledger with only the mention and no active identity fails.
- **mention-missing-row**: with a committed Compliance-05 mention but no active identity, the exact authorized ordered insertion passes. Wrong group, wrong order, wrong title/link, nonempty date, or an extra inserted row fails. Keep the existing no-mention exact-insertion positive control.
- **nonidentity-mention-controls**: a different ticket row whose title mentions the active ID, another reference/findings table mention, and an otherwise-valid distinct identity such as `Agent-T620` alongside active `Agent-T62` do not create duplicates. Exercise these as pre-existing fixture content with a single exact active status transition and assert exit 0.
- **identity-duplicate-and-group-denials**: reject two actual active identities in the matching group, a correct identity plus a second active identity in another group, and a sole active identity in the wrong group. Cover duplicates/misgrouping already committed at a clean checkpoint as well as an exact attempted active transition. Include a unique correctly grouped positive control with the same non-identity mention.
- **malformed-identity-denials**: reject active identity candidates with a wrong link, wrong title, or wrong cell count, including a malformed candidate alongside a valid identity. A committed malformed active candidate must not be bypassed by inserting an additional valid row under the missing-row path. Include a canonical unique-identity positive control.
- **mention-lifecycle-exactness-denials**: with the mention-bearing baseline, all three allowed prior statuses pass only when the status cell is the sole change and the date is empty. Reject an unsupported prior status, wrong target status, nonempty date, changed active title/link, another ticket's edit, unrelated whitespace, and a Compliance findings edit alongside the valid status change. Assert rejection even when the changed findings still do not identify a ticket row; keep the exact status-only positive control.
- **existing-preflight-policy-controls**: retain and run the existing `strict-initial`, `active-ledger-transition`, `active-missing-row`, `active-ledger-denials`, `active-tree-denials`, `active-context-and-toolchain`, and `dispatch-guidance` groups. These supply the strict clean/dirty, staged/partially staged, unrelated/untracked versus ignored-path, invalid-context/wrong-branch, unavailable-toolchain, and supported-invocation positive/negative controls. Do not weaken existing assertions to accommodate the correction.

Standard and scope checks:

- Run `java harness/gates/preflight.java --self-test` on Java 23; every existing and added scenario must pass. Report the new regression's pre-change failure and corrected success without modifying or resetting the real parent worktree to obtain baseline evidence.
- Harness-only change: no backend/frontend project builds or application tests are required.
- Run the existing commit-scope gate with the Orchestrator-provided exact implementation allowance. Confirm the preflight path passes with its declaration and fails without it; a neighboring undeclared gate path, directory allowance, and wildcard allowance must fail. These are bounded synthetic path-list probes, not edits to the probed paths.
- Audit the complete implementation diff against the Orchestrator-recorded child implementation-entry baseline: the changed-path set must be exactly `harness/gates/preflight.java`. This separate audit enforces the ticket boundary even for unrelated paths the shared scope gate permits by default. Parent ticket, status/plan content, role files, other gates, and all other tracked files must have no implementation diff.
- Run `git diff --check` and inspect the changed source/test declarations. No Markdown implementation deliverable is authorized.

## One-time manual verification

None. Synthetic public-command regressions cover the demonstrated failure and policy boundaries without editing the live parent ledger or requiring a UI.

## Acceptance criteria (the Evaluator judges)

- Active preflight accepts the exact Agent-T62 transition with its pre-existing Compliance-05 mention, and non-identity mentions do not interfere with valid transitions, clean checkpoints, or ordered missing-row reconciliation. Verified by **compliance-05-mention-transition**, **mention-clean-checkpoint**, **mention-missing-row**, and **nonidentity-mention-controls**.
- Genuine duplicate, misgrouped, missing, and malformed active identities still fail rather than being hidden by the identity-selection correction. Verified by **identity-duplicate-and-group-denials**, **malformed-identity-denials**, and the missing-identity negative control in **mention-clean-checkpoint**.
- Exact lifecycle, ledger-byte, branch/context, toolchain, cleanliness, and read-only invariants hold against the captured pre-change gate baseline; the only intended behavior difference is exclusion of non-identity mentions from active identity selection under otherwise identical fixture conditions. Verified by **mention-lifecycle-exactness-denials**, the public-command ledger/index snapshots, and **existing-preflight-policy-controls**.
- The durable regression lives in the existing self-test surface, passes with all existing controls, and demonstrates the mention defect against the pre-change gate. Implementation is confined to `harness/gates/preflight.java`; applicable self-test, scope probes, exact changed-path audit, and whitespace checks pass.

## Optional: Specification changes

None.
