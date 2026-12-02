# Dev-T20. Repair Agent-T47's relative specification link

Draft from Compliance-05-20261202-0255: needs Ticket Author refinement before implementation

## Intent

The source note in `Agent-T47` contains a relative link that resolves to a nonexistent nested ticket path, so readers cannot follow it to the cited `Agent-T1` specification.

## Scope and contract

- In `harness/tickets/Agent-T47.md`, correct only the link destination `[Agent-T1](tickets/Agent-T1.md)` so it resolves to the existing `harness/tickets/Agent-T1.md` from the source file's directory. Preserve the visible link text and all other ticket content.
- Do not change any requirement, scope, lifecycle wording, or other link.
- Prerequisites: None.

Source: Compliance-05-20261202-0255, report `## Findings` entry 3: `harness/tickets/Agent-T47.md` contains `[Agent-T1](tickets/Agent-T1.md)`, which resolves to nonexistent `harness/tickets/tickets/Agent-T1.md`, while `harness/tickets/Agent-T1.md` exists.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T20.md`
- `harness/tickets/done/Dev-T20.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/tickets/Agent-T47.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None; this is a single relative-link correction in a Markdown document.

Standard project checks:

- Documentation-only change: no project build or test checks are required.
- Run `git diff --check` and inspect the changed text for malformed Markdown.
- Before a Markdown commit, confirm Prettier is available and run `make -o install format-markdown FILES="harness/tickets/Agent-T47.md"` from the repository root; review the exact changed-file list and rerun `git diff --check`.

## One-time manual verification

- Resolve the link in `harness/tickets/Agent-T47.md` relative to `harness/tickets/`; confirm the destination is `harness/tickets/Agent-T1.md`, that the tracked target exists, and that the visible label remains `Agent-T1`.

## Acceptance criteria (the Evaluator judges)

- The link opens the existing `Agent-T1` specification from `Agent-T47`.
- The link label and all non-destination content in `Agent-T47` remain unchanged; no other path is changed.
- Applicable Markdown checks pass.

## Optional: Specification changes

None.
