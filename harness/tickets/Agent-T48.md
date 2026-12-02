# Agent-T48. Merge token-column decision into deferred Agent-T1 work

Owner decision incorporated; this ticket's requirements are merged into [Agent-T1](Agent-T1.md) and must not be dispatched separately.

## Intent

The plan has no Token cost column, and the harness has not demonstrated reliable actual-token collection. The owner directed that Agent-T48 be merged into Agent-T1, that the work be deferred, and that no column be added until token collection is reliably implemented.

Source: Compliance-03-20261202-0004, report `## Findings` entry 4, at revision `72601c2f939a08c1ccee8f833e89f9cc83dd0361` (pass-2 correction; first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the same lines hold the same text): `harness/tickets/Agent-T1.md:5` states "Finished tickets can retain `not recorded` in the plan's Token cost column"; `harness/tickets/Agent-T1.md:39` states "the explicit finalization command may update only that exact ticket's Token cost cell in `harness/plan.md`"; `harness/tickets/Agent-T1.md:88` repeats the cell requirement; `harness/plan.md:23` and `harness/plan.md:100` define the columns as `| Ticket | Status | Specification | Done on |`; `git log -S'Token cost' -- harness/plan.md` shows the column last changed in commit `1618ee7` (2026-11-15).

## Scope and contract

- Owner instruction on 2026-12-02: “Merge Agent-T48 and Agent-T1. It will probably not be implemented since token cost seems to be not available to the harness. Only add the column after token collection is reliably implemented.” The owner clarified: “It should be deffered.”
- This ticket is a merged pointer, not a separate implementation task. The canonical requirements are in [Agent-T1](Agent-T1.md), which defers implementation until a bounded readiness check demonstrates reliable access to complete, attributable token-usage records from the supported host.
- Do not add a Token cost/usage column or write token totals to `harness/plan.md` in this merged ticket. Consider a column only through a separate owner-approved follow-up after the token-collection workflow is implemented and independently verified as reliable.
- Agent-T47 will update this ticket's current title and pointer to Agent-T63 during its Orchestrator closeout. Preserve this ticket's Compliance-03 source citation above as historical evidence; do not treat it as a current implementation requirement.
- Do not edit plan status, `Done on`, or ticket location here. The Orchestrator owns those lifecycle changes.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T48.md`
- `harness/tickets/done/Agent-T48.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. This ticket is a merged pointer and is not independently dispatched.

## Mechanical checks

Durable automated tests:

- None: the merged-pointer change introduces no executable behavior. The deferred token-collection requirements and their tests are specified in Agent-T1.

Standard project checks (retain only those that apply):

- No project build or test checks are required; this is a documentation-only merged pointer.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown` from the repository root with `FILES` set to exactly the repo-relative Markdown paths in that commit, review the changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts.

## One-time manual verification

- Confirm Agent-T1 contains the merged deferral, readiness gate, and explicit prohibition on a plan-column or ledger update in this ticket, even after collection becomes reliable.
- During Agent-T47 closeout, confirm the current pointer and title refer to Agent-T63 and the T48 plan row retains its ID, `to-do` status, specification path, and empty `Done on` value.

## Acceptance criteria

- Agent-T48 is explicitly merged into Agent-T1 and is not independently dispatched.
- Agent-T1 contains the complete deferred token-collection requirements and does not require a nonexistent plan column or any plan write; this merged ticket adds no column even after collection becomes reliable.
- Agent-T47's Orchestrator closeout updates the pointer and plan-row title without changing Agent-T48's lifecycle fields.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
