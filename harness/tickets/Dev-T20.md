# Dev-T20. Repair Agent-T47's relative specification link

Draft from Compliance-05-20261202-0255: refined to account for the Agent-T1 rename

## Intent

The approved Agent-T47 rename changes the source-note destination from the retired `Agent-T1` specification to `Agent-T63`. The active Agent-T47 file can link to `Agent-T63.md` while both files are in `harness/tickets/`, but its relative link must be recalculated after Agent-T47 moves to `harness/tickets/done/`; otherwise the archived source note will no longer reach the active Agent-T63 specification.

## Scope and contract

- After Agent-T47's approved rename and normal closeout move, update only the source-note link destination in `harness/tickets/done/Agent-T47.md`. Preserve the historical visible label `Agent-T1` and make the link resolve to `harness/tickets/Agent-T63.md`, the renamed specification.
- From `harness/tickets/done/Agent-T47.md`, the expected relative destination is `../Agent-T63.md` while Agent-T63 remains in `harness/tickets/`. If either file has moved before this ticket is implemented, calculate the relative destination from the actual source and target locations so the link still resolves to the renamed Agent-T63 specification.
- Do not change any requirement, scope, lifecycle wording, source citation, or other link in Agent-T47. The active-file link `[Agent-T1](Agent-T63.md)` established by Agent-T47 is unchanged; this ticket repairs the relative path after the source moves.
- Prerequisite: Agent-T47 has completed its rename and normal closeout move, and the renamed Agent-T63 specification exists at its current target path.

Source: Compliance-05-20261202-0255, report `## Findings` entry 3: `harness/tickets/Agent-T47.md` contains `[Agent-T1](tickets/Agent-T1.md)`, which resolves to nonexistent `harness/tickets/tickets/Agent-T1.md`, while `harness/tickets/Agent-T1.md` exists. This is historical evidence for the link finding; the approved Agent-T47 rename changes the intended target to Agent-T63, and this follow-up handles the archived source path.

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

- `harness/tickets/done/Agent-T47.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None; this is a single relative-link correction in a Markdown document.

Standard project checks:

- Documentation-only change: no project build or test checks are required.
- Run `git diff --check` and inspect the changed text for malformed Markdown.
- Before a Markdown commit, confirm Prettier is available and run `make -o install format-markdown FILES="harness/tickets/done/Agent-T47.md"` from the repository root; review the exact changed-file list and rerun `git diff --check`.

## One-time manual verification

- Resolve the link in `harness/tickets/done/Agent-T47.md` relative to its containing directory; confirm it opens the current Agent-T63 specification, that the target exists, and that the visible label remains `Agent-T1`.

## Acceptance criteria (the Evaluator judges)

- The archived Agent-T47 source-note link opens the renamed Agent-T63 specification from its actual location.
- The visible link label and all non-destination content in Agent-T47 remain unchanged; no other link or path is changed.
- Applicable Markdown checks pass.

## Optional: Specification changes

None.
