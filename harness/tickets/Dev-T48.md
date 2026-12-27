# Dev-T48. Reconcile the frontend feature-layout guidance with the statistics feature

Draft from Compliance-01-20261227-2111: needs Ticket Author refinement before implementation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": ["frontend/DEV-GUIDELINES.md"],
  "checks": []
}
```

## Intent

`frontend/DEV-GUIDELINES.md` prescribes the user-facing feature directories under `frontend/src/features`. The listed directories are `auth`, `batteries`, `dashboard`, `dataTransfer`, `flights`, `maintenance`, `resources`, and `users`. The repository also contains `frontend/src/features/statistics`, which holds the `/statistics` page and its components. The developer guide and the source tree disagree about the prescribed feature layout. This ticket records the discrepancy and the required owner decision. It does not decide whether the guide list or the source layout is correct.

### Source

Source: Run `Compliance-01-20261227-2111`, report `## Findings` entry 2, at revision `e00ea74e4151224f67978049a99c022cb7df90ba`: `frontend/DEV-GUIDELINES.md:7` says "Organize code by user-facing feature below `frontend/src/features`: `auth`, `batteries`, `dashboard`, `dataTransfer`, `flights`, `maintenance`, `resources`, and `users`." Repository fact: `frontend/src/features` contains `auth`, `batteries`, `dashboard`, `dataTransfer`, `flights`, `maintenance`, `resources`, `statistics`, and `users`; `frontend/src/features/statistics/StatisticsView.vue`, `frontend/src/features/statistics/FlightTimeline.vue`, `frontend/src/features/statistics/StatisticsBarChart.vue`, and `frontend/src/features/statistics/flightStatistics.ts` exist. `docs/SPEC.md` and `frontend/SPEC.md` define the user-facing `/statistics` page.

## Scope and contract

- Competing statements: the developer guide prescribes eight feature directories, and the source tree contains a ninth feature directory `statistics` used by the documented `/statistics` page.
- Required owner decision: either the owner chooses to update the feature list in `frontend/DEV-GUIDELINES.md` to include `statistics`, or the owner chooses to change the `frontend/src/features/statistics` layout so the source tree matches the guide. Do not implement either option until the owner records the choice in this ticket.
- After the owner decides, implement only the chosen repair. If the guide changes, update only the feature list in `frontend/DEV-GUIDELINES.md` and keep every other statement and file unchanged. If the source layout changes, the Ticket Author must refine the execution profile and scope to name the exact moved paths.
- Keep all application behavior, API contracts, generated types, and other documentation unchanged.
- Prerequisites: The owner decision between the guide update and the source-layout change.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T48.md`
- `harness/tickets/done/Dev-T48.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `frontend/DEV-GUIDELINES.md` (only if the owner chooses to update the guide; refine this list if the owner chooses the source-layout change)

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None; this ticket changes a developer guide only when the owner chooses the guide update, with no application behavior change. Do not add tests.

Standard project checks:

- Documentation-only change when the owner chooses the guide update: no backend or frontend application builds or tests apply, and no harness gate self-test applies unless the change touches a harness gate, role, template, or `harness/plan.md`.
- `feature-layout-review`: list `frontend/src/features` and compare the returned directory set with the feature list in `frontend/DEV-GUIDELINES.md`. Confirm the chosen option removes the disagreement between the guide and the tree.
- `changed-path-scope`: confirm the implementation commit changes only the paths named by the owner decision.
- `markdown-format-and-diff-check`: before committing Markdown, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths>"` from the repository root; review the exact changed-file list and run `git diff --check` and `git diff --cached --check`.

## One-time manual verification

None. The owner decision is recorded in this ticket, and the feature directory comparison is agent-performed.

## Acceptance criteria

- The owner decision between updating the guide feature list and changing the source feature layout is recorded in this ticket before implementation starts.
- The chosen repair makes the feature list in `frontend/DEV-GUIDELINES.md` and the actual `frontend/src/features` directories agree. `feature-layout-review` verifies this.
- No application behavior, API contract, generated type, or other documentation changes beyond the paths named by the owner decision. `changed-path-scope` verifies this.
- Markdown is formatted and `git diff --check` and `git diff --cached --check` pass. `markdown-format-and-diff-check` verifies this.

## Optional: Specification changes

None.
