# Dev-T18. Reconcile developer-guide code-structure rules with the repository layout

Draft from Compliance-01-20261201-2244: needs Ticket Author refinement before implementation

## Intent

The code-structure rules in both developer guides name feature folders and packages that do not match the current repository tree. Developers and agents who follow the guides are told to place code in locations that do not exist, while the actual code uses other locations the guides do not mention. The owner must decide whether the guides should describe the current layout or the code should be reorganized to match the guides; this ticket does not choose.

Source: Compliance-01-20261201-2244, report `## Findings` entry 1, at revision `e3f3762ca98f5abfdc6523da00a5c831e6d46325`: `frontend/DEV-GUIDELINES.md:7` states "Organize code by user-facing feature below `frontend/src/features`: `auth`, `dashboard`, `pilots`, `models`, `airfields`, `flights`, `batteries`, `maintenance`, `comments`, and `audit`."; `frontend/DEV-GUIDELINES.md:9` states "Keep reusable primitives in `components`, layouts in `layouts`, routes in `router`, application state in `stores`, reusable behavior in `composables`, and HTTP access in `services`."; `backend/DEV-GUIDELINES.md:9` states "Organize packages by feature: `user`, `pilot`, `model`, `airfield`, `flight`, `battery`, `maintenance`, `comment`, and `audit`. Cross-cutting packages are `auth`, `security`, `web`, and `config`."; the repository tree at that revision has `frontend/src/features/` subdirectories `auth`, `batteries`, `dashboard`, `dataTransfer`, `flights`, `maintenance`, `resources`, and `users` (no `pilots`, `models`, `airfields`, `comments`, or `audit`), no `frontend/src/composables/` directory, and backend packages under `backend/src/main/java/com/flightlog/backend/` named `airfield`, `audit`, `auth`, `battery`, `comment`, `common` (containing `web`, `engagement`, and `persistence`), `config`, `datatransfer`, `dev`, `flight`, `maintenance`, `model`, `pilot`, `security`, and `user` (no top-level `web`).

## Scope and contract

- Decision needed before implementation. Competing statements: the structure rules quoted in the `Source:` line (`frontend/DEV-GUIDELINES.md` `## Structure`; `backend/DEV-GUIDELINES.md` `## Architecture`) versus the current repository layout listed there. The owner must decide, for each guide, whether (a) the guide should be updated to describe the current layout, (b) the code should be reorganized to match the guide, or (c) some other combination. The Ticket Author records the decision; this draft does not prescribe one.
- After the decision, every feature folder, package, and directory named by the structure rules in `frontend/DEV-GUIDELINES.md` and `backend/DEV-GUIDELINES.md` must correspond to the repository tree, and every top-level frontend feature folder and backend package in the tree must be covered by those rules.
- Preserve all other guideline content, all product behavior, API contracts, generated files, and tests. Do not change `docs/SPEC.md`, `backend/SPEC.md`, or `frontend/SPEC.md`.
- Out of scope: `docs/user-guide/` and `bugs-and-ideas.md`.
- Prerequisites: owner decision above. Coordinate wording with open Dev-T14 (Simple English rewrite of tracked documentation) and Dev-T15 (C4 architecture page), which also touch developer guidance; neither resolves this mismatch.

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

- None. Both developer guides, `backend/src/`, and `frontend/src/` are within the built-in commit-scope allowlist.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- If only documentation changes: none; state that explicitly.
- If code is reorganized: existing backend and frontend test suites must pass unchanged in behavior.

Standard project checks (retain only those that apply):

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Documentation-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`.

## One-time manual verification

- List `frontend/src/features/`, `frontend/src/`, and `backend/src/main/java/com/flightlog/backend/` and compare each listed directory with the structure rules in both developer guides; expect a one-to-one correspondence consistent with the recorded decision.

## Acceptance criteria (the Evaluator judges)

- The recorded owner decision is implemented for both guides.
- The structure rules in `frontend/DEV-GUIDELINES.md` and `backend/DEV-GUIDELINES.md` name no feature folder, package, or directory absent from the tree, and the tree has no top-level frontend feature folder or backend package the rules omit.
- No product behavior, API contract, specification, or generated file changes; applicable project checks pass.

## Optional: Specification changes

None.
