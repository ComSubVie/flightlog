# Dev-T1. Add automated real-browser checks for critical user flows

## Intent

The frontend currently has unit/component tests but no reusable automated checks against the running application in a real browser. This leaves navigation, authentication, and role-specific visible behavior unverified and provides no reliable browser foundation for generated user guides.

## Scope and contract

- Add a repeatable, non-interactive browser-check command for the FlightLog frontend using a real local browser and the existing application stack. Keep the implementation within the repository's supported technologies and dependencies; do not add a browser framework or other package without an explicit decision.
- Document the command in `README.md` and keep the reusable runner, lifecycle tests, and CLI fixture at `frontend/tools/browser-check.mjs`, `frontend/tools/browser-check.lifecycle.mjs`, and `frontend/tools/browser-check.cli-fixture.mjs`, respectively.
- Provide reusable launch, readiness, browser-session, assertion, and cleanup behavior that a later guide generator can invoke without duplicating process or browser lifecycle logic.
- Cover successful sign-in and the visible application shell for ADMIN, PILOT, and VIEWER; assert role-appropriate navigation and visible controls on representative list/detail surfaces, including read-only behavior for VIEWER. UI assertions do not replace backend authorization tests.
- Use an isolated local test setup and synthetic accounts/data. Obtain any bootstrap credentials only through the existing local configuration, never hardcode or print secrets, and fail clearly if required setup is missing.
- The runner must detect unavailable or occupied prerequisites before taking ownership, start only processes it owns, wait for explicit readiness, and clean up its own browser and services on success, assertion failure, or interruption without terminating unrelated processes.
- Keep API, backend business behavior, production configuration, and application product requirements unchanged. If the current stack cannot support the checks without an additional dependency or product change, report the specific blocker instead of silently expanding scope.
- Prerequisites or dependencies: None. Dev-T2 user-guide generation depends on this ticket being accepted.

### Scope-gate allowances

- `README.md`
- `frontend/tools/browser-check.mjs`
- `frontend/tools/browser-check.lifecycle.mjs`
- `frontend/tools/browser-check.cli-fixture.mjs`
- `harness/plan.md`
- `harness/tickets/Dev-T1.md`
- `harness/tickets/done/Dev-T1.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- The documented browser-check command runs from a clean local setup with no prestarted application services and reports a clear result for each browser scenario.
- Automated scenarios authenticate each supported role and verify expected role-specific navigation and visible controls; a failed login, missing route, or unauthorized control assertion fails the run rather than being reported as success.
- Runner tests or deterministic failure-injection checks verify unavailable browser, occupied port, service startup failure, assertion failure, and interruption paths return a nonzero result, release owned resources, and do not terminate an unrelated process or replace user data.
- Verify the runner does not print configured passwords, JWTs, or other credentials in success or failure output.

Standard project checks:

- From `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Run the new browser-check command against the real browser and local app setup.
- Backend tests and Checkstyle are required only if backend source or backend test fixtures change; API contract generation is not in scope.
- Documentation and tooling changes do not otherwise require a full backend build.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; format the exact Markdown paths with `make -o install format-markdown FILES="<paths>"` from the repository root and run `git diff --check`.

## One-time manual verification

- Implementor-performed: run the documented command from a clean checkout with real Chrome and synthetic local accounts. Confirm the summary identifies each role and scenario, and that stopping or failing the run leaves no owned services or browser process behind.
- Human-only verification: None.

## Acceptance criteria (the Evaluator judges)

- A maintainer can run the browser checks from a documented command without manually starting services or installing an unapproved dependency.
- The checks exercise the actual FlightLog UI in a real browser and fail on incorrect sign-in, missing expected navigation, or role-inappropriate visible controls.
- Failure and interruption paths are explicit and resource-safe; the runner never claims success when a prerequisite or scenario did not complete.
- Existing application behavior, backend authorization, API contracts, and ordinary frontend test behavior remain unchanged.

## Optional: Specification changes

None.
