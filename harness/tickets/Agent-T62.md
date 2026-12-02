# Agent-T62. Add navigation headings to Evaluator and Ticket Author roles

Draft from Compliance-05-20261202-0255: needs Ticket Author refinement before implementation

## Intent

The Evaluator and Ticket Author role contracts contain many separate procedures but have no Markdown headings, leaving readers without outline landmarks for locating important requirements.

## Scope and contract

- Add a meaningful Markdown heading hierarchy to `harness/roles/evaluator.md` and `harness/roles/ticket-author.md` that makes their existing procedures easy to locate.
- Preserve every existing non-heading line verbatim and in its current order. Only add headings; do not rewrite, move, remove, or otherwise alter requirement text or change role permissions, lifecycle rules, or policy.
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

- None.

Additional implementation paths:

- None. Both role contracts are in the built-in commit-scope allowlist.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None; this is a documentation-structure-only change.

Standard project checks:

- Harness/documentation-only change: no project build or test checks are required.
- Run `git diff --check` and inspect the changed text for malformed heading structure.
- Before a Markdown commit, confirm Prettier is available and run `make -o install format-markdown FILES="harness/roles/evaluator.md harness/roles/ticket-author.md"` from the repository root; review the exact changed-file list and rerun `git diff --check`.

## One-time manual verification

- Inspect the rendered Markdown outlines for both role contracts and confirm that each existing procedure can be located under an accurate heading. Review the diff to confirm that all original non-heading lines remain verbatim and in order.

## Acceptance criteria (the Evaluator judges)

- Both role contracts have meaningful headings that make their distinct procedures navigable.
- Every existing non-heading line remains verbatim and in its original order; no requirement, role permission, lifecycle rule, or policy wording changes.
- Applicable Markdown checks pass.

## Optional: Specification changes

None.
