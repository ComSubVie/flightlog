# Agent-T77. Update allocation guidance for the allocated Feature-T24 ID

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Intent

The plan's ticket-allocation guidance still says `Feature-T24` is available for future allocation and that no current ticket or specification uses it. A completed `Feature-T24` specification and plan row now exist, so the guidance is stale and contradicts the plan index.

### Source

Source: Compliance-03-20261215-1334, report `## Findings` entry 3, at revision `dd79278b81456b126935774db4f47a78587ad360`: `harness/plan.md:19` states "never reuse an ID or overwrite a destination, except that Feature-T24 is available for future allocation. Its earlier draft was renamed to Dev-T13, and no current ticket or specification uses Feature-T24. Do not treat Feature-T24 as retired or aliased to Dev-T13."; `harness/plan.md:117` lists `[Feature-T24](tickets/done/Feature-T24.md)` with status `done` and title `Show the release version or build timestamp in the UI`; `harness/tickets/done/Feature-T24.md:1` is `# Feature-T24. Show the release version or build timestamp in the UI`.

## Scope and contract

- Update the existing ticket-classification and allocation paragraph under `## Tickets` in `harness/plan.md` so it no longer states that `Feature-T24` is available for future allocation, is unused, or is an exception to the no-reuse rule. Keep the historical statement that its earlier draft was renamed to `Dev-T13`, keep the rule that `Feature-T24` is not retired or aliased to `Dev-T13`, and keep the no-reuse rule for other IDs. The updated guidance must stay consistent with the completed `Feature-T24` row and specification in the plan index.
- Do not change any ticket row, status, title, or completion date except this ticket's normal lifecycle, and do not change any other plan paragraph.
- Plan-content authorization: this ticket authorizes only the Orchestrator, during Agent-T77 closeout, to make the bounded allocation-guidance change above in the `## Tickets` paragraph of `harness/plan.md`. The Implementor must not edit `harness/plan.md`.
- Prerequisites or dependencies: None.
- Out of scope: the `docs/user-guide/` subtree; do not inspect or derive work from it.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T77.md`
- `harness/tickets/done/Agent-T77.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. The allocation-guidance update is Orchestrator-closeout-only under the reserved `harness/plan.md` path; no ticket row is renamed or reclassified.

## Mechanical checks

Durable automated tests:

- Manual-only: this is plan-index wording with no executable behavior, and adding an automated check for a single policy paragraph would duplicate the plan text without testing behavior. The Evaluator and Orchestrator closeout verify the exact plan diff and preserved rows using the manual checks below.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no application build or test checks are required; state that explicitly.
- Because the closeout change touches `harness/plan.md`, run from the repository root `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test`; both must exit 0.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Confirm `harness/plan.md:19` no longer says `Feature-T24` is available, unused, or an exception to the no-reuse rule, while it still says the earlier draft was renamed to `Dev-T13` and that `Feature-T24` is not retired or aliased to `Dev-T13`.
- Compare the complete `harness/plan.md` diff: outside the authorized allocation paragraph and Agent-T77's normal lifecycle cells, no ticket row, status, title, date, or unrelated paragraph changes.
- Confirm `Feature-T24` remains in the Features table linked to `tickets/done/Feature-T24.md` with its existing title, `done` status, and `2026-12-12` completion date.

## Acceptance criteria

- The plan's allocation guidance no longer states that `Feature-T24` is available for future allocation or unused, or treats `Feature-T24` as an exception to the no-reuse rule.
- The historical relation to `Dev-T13` and the statement that `Feature-T24` is not retired or aliased to `Dev-T13` remain, and the no-reuse rule for other historical IDs is preserved.
- No ticket row, status, title, completion date, or unrelated plan text changes beyond the authorized paragraph and Agent-T77's normal lifecycle.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
