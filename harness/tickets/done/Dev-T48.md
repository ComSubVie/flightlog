# Dev-T48. Reconcile the frontend feature-layout guidance with the statistics feature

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

`frontend/DEV-GUIDELINES.md` prescribes the user-facing feature directories under `frontend/src/features`. The listed directories are `auth`, `batteries`, `dashboard`, `dataTransfer`, `flights`, `maintenance`, `resources`, and `users`. The repository also contains `frontend/src/features/statistics`, which holds the `/statistics` page and its components. The developer guide and the source tree disagree about the prescribed feature layout. On 2026-12-28 the owner chose Option A: update the developer-guide feature list to include `statistics` rather than moving the source files.

### Source

Source: Run `Compliance-01-20261227-2111`, report `## Findings` entry 2, at revision `e00ea74e4151224f67978049a99c022cb7df90ba`: `frontend/DEV-GUIDELINES.md:7` says "Organize code by user-facing feature below `frontend/src/features`: `auth`, `batteries`, `dashboard`, `dataTransfer`, `flights`, `maintenance`, `resources`, and `users`." Repository fact: `frontend/src/features` contains `auth`, `batteries`, `dashboard`, `dataTransfer`, `flights`, `maintenance`, `resources`, `statistics`, and `users`; `frontend/src/features/statistics/StatisticsView.vue`, `frontend/src/features/statistics/FlightTimeline.vue`, `frontend/src/features/statistics/StatisticsBarChart.vue`, and `frontend/src/features/statistics/flightStatistics.ts` exist. `docs/SPEC.md` and `frontend/SPEC.md` define the user-facing `/statistics` page.

## Scope and contract

- Current disagreement: `frontend/DEV-GUIDELINES.md:7` prescribes eight feature directories (`auth`, `batteries`, `dashboard`, `dataTransfer`, `flights`, `maintenance`, `resources`, and `users`), while `frontend/src/features` also contains `statistics`, which holds the `/statistics` page and shared chart and statistics helpers. `frontend/src/router/index.ts`, `frontend/src/features/dashboard/DashboardView.vue`, `frontend/src/features/resources/ResourceListView.vue`, `frontend/src/features/resources/ResourceDetailView.vue`, and `frontend/src/features/resources/ResourceStatisticsSection.vue` import files from `features/statistics`, and `docs/architecture.md:72` links directly to those files.
- Owner decision recorded on 2026-12-28: Option A. Update the developer-guide feature list to include `statistics` and do not move, rename, or restructure any source file.
- Change only the feature list on `frontend/DEV-GUIDELINES.md:7` to `auth`, `batteries`, `dashboard`, `dataTransfer`, `flights`, `maintenance`, `resources`, `statistics`, and `users`, keeping the surrounding sentence and every other line of the file unchanged.
- Keep all application behavior, source files, tests, API contracts, generated types, and other documentation unchanged. Do not edit `frontend/src/features/statistics` or any import, test, router path, or `docs/architecture.md` link.
- Prerequisites: None; the owner decision is recorded above.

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

- `frontend/DEV-GUIDELINES.md`

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None; this ticket changes a developer guide only and has no application behavior change. Do not add tests.

Standard project checks:

- Documentation-only change: no backend or frontend application builds or tests apply, and no harness gate self-test applies unless the change touches a harness gate, role, template, or `harness/plan.md`.
- `feature-layout-review`: list `frontend/src/features` and compare the returned directory set with the feature list in `frontend/DEV-GUIDELINES.md:7`. Confirm the guide lists the nine actual feature directories including `statistics`.
- `changed-path-scope`: confirm the implementation diff changes only `frontend/DEV-GUIDELINES.md` and changes only the feature list on line 7.
- `markdown-format-and-diff-check`: before committing Markdown, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="frontend/DEV-GUIDELINES.md"` from the repository root; review the changed-file list and run `git diff --check` and `git diff --cached --check`.

## One-time manual verification

None. The owner decision is recorded in this ticket, and the feature directory comparison is agent-performed.

## Acceptance criteria

- The owner decision Option A is recorded in this ticket, and the feature list in `frontend/DEV-GUIDELINES.md:7` includes `statistics` and matches the nine actual directories under `frontend/src/features`; the only implementation diff is that list change in `frontend/DEV-GUIDELINES.md`.
- No application behavior, source file, test, API contract, generated type, or other documentation changes beyond the single feature-list edit. `changed-path-scope` verifies this.
- Markdown is formatted and `git diff --check` and `git diff --cached --check` pass. `markdown-format-and-diff-check` verifies this.

## Optional: Specification changes

None.
