# Agent-T62. Add navigation headings to Evaluator and Ticket Author roles

## Intent

The Evaluator and Ticket Author role contracts contain many separate procedures but have no Markdown headings, leaving readers without outline landmarks for locating important requirements.

## Scope and contract

- Add a meaningful Markdown heading hierarchy to `harness/roles/evaluator.md` and `harness/roles/ticket-author.md`, using `##` section headings and `###` subsections as needed, consistent with the existing role-contract style. Keep each opening role statement as the unheaded introduction; do not add a document title or change either statement.
- Use `##` for primary procedure groups and `###` only to subdivide related procedures where useful; do not add a heading for every paragraph.
- Place headings so these existing procedure anchors are navigable under accurate section names; wording may vary while preserving the named subject:
  - In `evaluator.md`: `Verify that ticket evaluation runs...` (setup and scope); `Re-run every completion check...` (verification and evidence); `For an audit run...` (audit evaluation); `For each ticket mechanical check...` (ticket-specific review); `Return one verdict...` (verdicts and continuation); `If supported file writing is unavailable...` (reporting and manual-only items).
  - In `ticket-author.md`: `Apply the shared CLAUDE.md rule...` (intake and boundaries); `When authoring a blocking child...` (dependencies and decomposition); `When creating a new ticket...` (source evidence and ticket design); `When a preview or confirmation token...` (specialized requirement patterns); `Map every behavioral acceptance criterion...` (acceptance and verification); `When asked to refine a destination ticket...` (refinement and delivery); `Distinguish built-in paths...` (scope-gate and final validation).
- Insert headings only at paragraph boundaries. Headings must accurately summarize the existing procedures and must not introduce, broaden, weaken, or reorder requirements.
- Preserve every existing line verbatim and in its current order. Only add heading lines and blank separator lines needed to format those headings; do not rewrite, move, remove, or otherwise alter existing text, or change role permissions, lifecycle rules, or policy.
- Do not modify other role contracts or documents.
- Prerequisites: None.

Source: Compliance-05-20261202-0255, report `## Findings` entry 4: `harness/roles/evaluator.md` is 121 lines and `harness/roles/ticket-author.md` is 71 lines; each has zero Markdown headings and begins with an unheaded paragraph.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T62.md`
- `harness/tickets/done/Agent-T62.md`

Additional Orchestrator-closeout-only paths:

- `harness/tickets/done/Agent-T64.md` — repair only its `[Agent-T62](../Agent-T62.md)` relative link so it resolves to the moved parent ticket after Agent-T62 moves to `harness/tickets/done/Agent-T62.md`.

Additional implementation paths:

- `harness/roles/evaluator.md`
- `harness/roles/ticket-author.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: this is a documentation-structure-only change with no executable behavior or existing test harness.

Standard project checks:

- Harness/documentation-only change: no project build or test checks are required.
- Run `git diff --check` and inspect the changed text for malformed heading structure.
- Before a Markdown commit, confirm Prettier is available and run `make -o install format-markdown FILES="harness/roles/evaluator.md harness/roles/ticket-author.md"` from the repository root; review the exact changed-file list and rerun `git diff --check`.

## One-time manual verification

- Inspect the rendered Markdown outlines for both role contracts and confirm each required procedure group is reachable under an accurate heading.
- Compare both final files with the implementation-entry baseline supplied by the Orchestrator. Confirm that all baseline lines remain byte-for-byte and in order, and that the only additions are Markdown heading lines and their required blank separators. Confirm no other file changed.

## Acceptance criteria (the Evaluator judges)

- Both role contracts have the required meaningful heading groups and a valid Markdown outline.
- Every existing line remains verbatim and in its original order; only headings and necessary blank separators are added. No requirement, role permission, lifecycle rule, or policy wording changes.
- Applicable Markdown checks pass.

## Optional: Specification changes

None.
