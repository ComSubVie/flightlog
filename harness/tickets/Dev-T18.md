# Dev-T18. Reconcile developer-guide code-structure rules with the repository layout

Draft from Compliance-01-20261201-2244: owner decision recorded; refined for implementation

## Intent

The code-structure rules in both developer guides name feature folders and packages that do not match the current repository tree. Developers and agents who follow the guides are told to place code in locations that do not exist, while the actual code uses other locations the guides do not mention. The owner has decided to update both guides to describe the current layout; application code must not be reorganized.

Source: Compliance-01-20261201-2244, report `## Findings` entry 1, at revision `e3f3762ca98f5abfdc6523da00a5c831e6d46325`: `frontend/DEV-GUIDELINES.md:7` states "Organize code by user-facing feature below `frontend/src/features`: `auth`, `dashboard`, `pilots`, `models`, `airfields`, `flights`, `batteries`, `maintenance`, `comments`, and `audit`."; `frontend/DEV-GUIDELINES.md:9` states "Keep reusable primitives in `components`, layouts in `layouts`, routes in `router`, application state in `stores`, reusable behavior in `composables`, and HTTP access in `services`."; `backend/DEV-GUIDELINES.md:9` states "Organize packages by feature: `user`, `pilot`, `model`, `airfield`, `flight`, `battery`, `maintenance`, `comment`, and `audit`. Cross-cutting packages are `auth`, `security`, `web`, and `config`."; the repository tree at that revision has `frontend/src/features/` subdirectories `auth`, `batteries`, `dashboard`, `dataTransfer`, `flights`, `maintenance`, `resources`, and `users` (no `pilots`, `models`, `airfields`, `comments`, or `audit`), no `frontend/src/composables/` directory, and backend packages under `backend/src/main/java/com/flightlog/backend/` named `airfield`, `audit`, `auth`, `battery`, `comment`, `common` (containing `web`, `engagement`, and `persistence`), `config`, `datatransfer`, `dev`, `flight`, `maintenance`, `model`, `pilot`, `security`, and `user` (no top-level `web`).

## Scope and contract

- Owner decision: update both developer guides to describe the current repository layout. Do not reorganize frontend or backend code.
- In `frontend/DEV-GUIDELINES.md`, update the feature list to `auth`, `batteries`, `dashboard`, `dataTransfer`, `flights`, `maintenance`, `resources`, and `users`. Describe the existing shared directories `api`, `components`, `layouts`, `router`, `services`, and `stores`; do not prescribe a `composables` directory that is absent from the tree.
- In `backend/DEV-GUIDELINES.md`, cover every current top-level package: `airfield`, `audit`, `auth`, `battery`, `comment`, `common`, `config`, `datatransfer`, `dev`, `flight`, `maintenance`, `model`, `pilot`, `security`, and `user`. Describe `common`'s current `web`, `engagement`, and `persistence` subpackages as nested under `common`; do not prescribe a top-level `web` package.
- Keep the existing architecture and layering rules. Do not classify a package or directory in a way that conflicts with its current role or nesting, and do not list absent paths as current structure.
- Coordinate the factual structure update with Dev-T14, whose fixed conversion set includes both developer guides, so both the layout correction and any language rewrite are preserved regardless of execution order. Dev-T15 must describe actual source structure rather than introduce alternative package or feature paths.
- Preserve all other guideline content, all product behavior, API contracts, generated files, and tests. Do not change `docs/SPEC.md`, `backend/SPEC.md`, or `frontend/SPEC.md`.
- Out of scope: `docs/user-guide/` and `bugs-and-ideas.md`.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T18.md`
- `harness/tickets/done/Dev-T18.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/DEV-GUIDELINES.md`
- `frontend/DEV-GUIDELINES.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None; this ticket changes developer documentation only and explicitly forbids code reorganization.

Standard project checks:

- Documentation-only change: no project build or test checks are required.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`.

## One-time manual verification

- List `frontend/src/features/`, the shared directories directly under `frontend/src/`, and the packages directly under `backend/src/main/java/com/flightlog/backend/`. Compare them with both guides and confirm that each current feature directory and backend package is covered, no absent path is presented as current, and `common`'s subpackages are described at the correct nesting level.
- Inspect the changed-file list and confirm that only `backend/DEV-GUIDELINES.md`, `frontend/DEV-GUIDELINES.md`, and this ticket's normal closeout files changed; no application code, specifications, contracts, generated files, or tests changed.

## Acceptance criteria (the Evaluator judges)

- Both guides describe the current frontend feature directories, shared directories, backend packages, and package nesting listed in Scope and contract; no absent path is presented as current and no current feature directory or backend package is omitted.
- Frontend and backend code remain unchanged.
- No product behavior, API contract, specification, generated file, or test changes; Markdown checks pass. No project build or test checks are required because this is documentation-only work.

## Optional: Specification changes

None.
