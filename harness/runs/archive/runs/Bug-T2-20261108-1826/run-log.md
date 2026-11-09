# Bug-T2 run log

- Run: `Bug-T2-20261108-1826`
- Ticket: [Bug-T2](../../../../tickets/done/Bug-T2.md); resolved directly from its canonical plan row. Its intent, scope, acceptance criteria, mechanical checks, and empty scope-gate allowances are authoritative.
- Target branch: `main`.
- Preflight: 2026-11-08 18:26 +01:00 — `java harness/gates/preflight.java main` passed (`OK: preflight clean; backend and frontend toolchains available`). Initial tree was clean and branch was `main`.
- Ticket status set to `in-progress` before implementation dispatch.

## Role dispatches

- Implementor dispatched with Bug-T2 scope, backend/frontend specifications and guidelines, runtime-policy preservation, public HTTP boundary regression requirements, all ticket checks, generated-artifact review, and the required commit trailers.
- Implementor returned committed deliverable `a9195ea67c8beffdb373945f3900c2a5bf098fe8`. Its summary reports all backend and frontend checks passed and notes an existing registration DTO/BCrypt password-length mismatch left unchanged as out of scope. Handoff: `implementor-handoff.md`.
- Evaluator dispatched after both gates passed with the ticket, committed diff, and handoff.

## Gates

- Ticket allowances: `None`; `ticket-allowances.txt` is empty.
- `java harness/gates/handoff-complete.java harness/runs/Bug-T2-20261108-1826/implementor-handoff.md` passed (`OK: handoff note complete`).
- Captured `git diff --name-only a9195ea67c8beffdb373945f3900c2a5bf098fe8^ a9195ea67c8beffdb373945f3900c2a5bf098fe8` in `implementor-changed-paths.txt`; verified exact equality to the commit diff.
- `java harness/gates/commit-scope.java harness/runs/Bug-T2-20261108-1826/implementor-changed-paths.txt harness/runs/Bug-T2-20261108-1826/ticket-allowances.txt` passed (`OK: commit scope clean`) using the ticket's empty allowances file.

## Checks and findings

- Implementor and independent Evaluator ran backend `./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi`; all passed. The Evaluator additionally ran `./gradlew test --rerun-tasks` because the first test run was up-to-date; the forced test execution passed. The Implementor reported 17 backend tests.
- Implementor and Evaluator ran frontend `npm run api:types`, `npm run typecheck`, `npm test`, and `npm run build`; all passed. Vitest reported 23 tests passed, and regenerating types matched committed `frontend/src/api/schema.d.ts`.
- `git diff --check` and the Evaluator's committed-diff whitespace check passed.
- Generated-contract assertions inspect the applicable nonblank/length constraints, positive minima, all paged GET operation defaults/bounds, and the six supported engagement entity names. Public HTTP tests cover accepted/rejected text and positive-integer boundaries, paging defaults and bounds, supported/unsupported targets, and case-insensitive target handling.
- Independent review of ignored `contracts/openapi.yaml` found request schemas with required nonblank constraints and applicable lengths, `BatteryRequest.cellCount` and `FlightRequest.durationSeconds` as required int32 values with minimum 1, ten paged GET operations with page default 0/minimum 0 and size default 20/range 1–100, and `entityType` limited to `pilots`, `models`, `airfields`, `flights`, `batteries`, and `maintenance`. Tracked frontend declarations narrow only the three `entityType` parameters to those names.
- No validation or authorization/runtime service policy was weakened or changed; no Bug-T3–5 scope creep was found. Existing registration DTO/BCrypt mismatch was left untouched: a validated 100-character ASCII password exceeds BCrypt's 72-byte input limit. This out-of-scope issue is recorded in the handoff and verdict without inferring a policy change.

## Verdicts

- Evaluator returned **pass** after independently inspecting the full diff, ignored generated OpenAPI, tracked types, generated-contract tests, and public HTTP boundary coverage. Backend checks passed, including `./gradlew test --rerun-tasks`; frontend type generation/typecheck/tests/build and whitespace checks passed. No runtime policy change, Bug-T3–5 scope creep, or actionable blocker found. Full independent evidence: `evaluator-verdict-1.md`.

## Closeout

- Evaluator passed. Verified the source ticket existed and archive destination did not; archived with `git mv` without editing. The original source SHA-256 was `46831eff3c1bac2100952edab773cf437fa55e0f943ac43247f88d9fe1b3f270`.
- Updated the canonical Bug-T2 row to status `done` and link to `tickets/done/Bug-T2.md`; updated retired alias `FL-T4` to the same done destination.
- The ignored `contracts/openapi.yaml` was confirmed ignored and reviewed by the Implementor and independent Evaluator; it is not included in the implementation commit or closeout.
- Closeout commit contains the plan changes, unchanged ticket archive, and run evidence separately from implementation commit `a9195ea67c8beffdb373945f3900c2a5bf098fe8`. Closeout commit trailers are `Ticket: Bug-T2` and `Run: Bug-T2-20261108-1826`.
- Committed-state verification passed: the archived ticket exists and the old path is absent; the archived SHA-256 matches the source blob in the commit's parent; the committed canonical plan row is `done` and links to the archive; `FL-T4` links to the same destination; closeout commit trailers are present; and the working tree is clean.

## Metrics

- Estimated tokens: approximately 11,000 (Orchestrator estimate only; actual per-model usage is unavailable inside this run).
