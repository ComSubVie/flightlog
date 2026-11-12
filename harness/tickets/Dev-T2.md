# Dev-T2. Generate role-specific user guides from verified browser journeys

## Intent

FlightLog has no user-guide generation workflow. Users and maintainers need concise, current instructions for the product's different roles, with screenshots that show real application states rather than manually maintained or illustrative captures.

## Scope and contract

- Prerequisite: Dev-T1 must be accepted. Reuse its real-browser scenarios and lifecycle helpers rather than duplicating browser or application process management.
- Add a documented repository-root `make user-guide` command that generates local, English-language guides for ADMIN, PILOT, and VIEWER from version-controlled guide content and verified browser journeys.
- Cover representative tasks appropriate to each role: administrators manage users, pilots/managers, and shared airfields; pilots work with managed pilot profiles, models, flights, batteries/charges, maintenance, and supported comments; viewers browse permitted data and use supported comment controls without management actions. Keep task steps consistent with the current UI and `frontend/SPEC.md`.
- Produce navigable Markdown with role prerequisites, task steps, expected outcomes, relevant screenshots, and useful alternative text. Capture screenshots from the actual application at the claimed route and completed state; use only synthetic local data.
- Generate all output under `docs/user-guide/` and ignore that exact subtree. Keep generator code, journey definitions, and authored guide content tracked separately; generated Markdown and images must never be hand-edited, staged, or committed.
- The command must manage its own isolated local setup and processes, require no prestarted application services, and preserve the last complete guide output if generation fails. Report missing prerequisites, unsupported invocation, failed journeys, and cleanup failures explicitly; do not substitute fake screenshots or partial success.
- Do not change application behavior, backend/API contracts, role permissions, or introduce extra libraries. Use the current English UI; application localization is not part of this ticket.
- Prerequisites or dependencies: Dev-T1 accepted browser-check tooling.

### Product-owner decisions

- 2026-11-12: Product-owner decision: “Authorize a bounded runner extension and exact scope allowance (recommended)”. Disposition: Decisions given, continue. Permit only `frontend/tools/browser-check.mjs` changes needed to add capture/integration hooks that reuse Dev-T1's existing journey and lifecycle behavior. Do not duplicate or modify browser/process lifecycle, expand journey behavior, or infer any additional path allowance.

### Scope-gate allowances

- `harness/plan.md`
- `harness/tickets/Dev-T2.md`
- `harness/tickets/done/Dev-T2.md`
- `frontend/tools/browser-check.mjs`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- A clean-environment test invokes `make user-guide` with no prestarted services and verifies successful completion for all three roles, the expected guide and screenshot inventory, and process cleanup.
- Journey assertions verify each documented checkpoint is reached in the real UI for the intended role; authentication failure, wrong-role access, an absent required control, or an incomplete capture fails generation.
- Output validation verifies every generated Markdown link and image reference resolves, every screenshot has meaningful alternative text, and no generated guide or image includes configured credentials or non-synthetic account data.
- Failure tests verify unsupported or missing configuration fails before generation, a failed journey preserves the prior complete output, and only processes started by the command are cleaned up.
- Verify `docs/user-guide/` remains ignored, generated files are absent from Git tracking, and generation does not modify tracked application or harness inputs.

Standard project checks:

- From `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Run Dev-T1 browser checks and the documented guide-generation command in real Chrome.
- Run backend tests and Checkstyle only if backend source or backend test fixtures change; no API contract changes are in scope.
- Documentation and tooling changes do not otherwise require a full backend build.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; format the exact Markdown paths with `make -o install format-markdown FILES="<paths>"` from the repository root and run `git diff --check`.

## One-time manual verification

- Implementor-performed: generate all guides from a clean checkout, then inspect each role's instructions, screenshots, and alternative text against the matching browser journey and current UI. Confirm the output is local and ignored, no credentials or real user data appear, and a forced generation failure preserves the previous complete output.
- Human-only verification: review whether task wording and screenshot framing are understandable to a user unfamiliar with the codebase; record any language or visual presentation judgment separately from automated test results.

## Acceptance criteria (the Evaluator judges)

- `make user-guide` produces complete, navigable, role-specific English guides with verified real-browser captures for ADMIN, PILOT, and VIEWER from an isolated setup without prestarted services.
- Guide content and screenshots match current visible UI behavior and role permissions, use synthetic data, and contain no credentials or private data.
- Generated output is ignored and never committed; authored sources remain tracked and generation leaves unrelated tracked files unchanged.
- Failure is explicit, prior complete output is preserved, and all resources started by the command are cleaned up without affecting unrelated processes.
- Existing application behavior, API contracts, authorization enforcement, and standard frontend test behavior remain unchanged.

## Optional: Specification changes

`frontend/SPEC.md` may be consulted for consistency but must not be changed because this ticket does not alter product behavior.
