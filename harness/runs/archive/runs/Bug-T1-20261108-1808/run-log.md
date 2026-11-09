# Bug-T1 run log

- Run: `Bug-T1-20261108-1808`
- Ticket: [Bug-T1](../../../../tickets/done/Bug-T1.md); resolved directly from the canonical plan row. Its acceptance criteria, mechanical checks, and empty scope-gate allowances are authoritative.
- Target branch: `main`.
- Preflight: 2026-11-08 18:08 +01:00 — `java harness/gates/preflight.java main` passed (`OK: preflight clean; backend and frontend toolchains available`). Initial tree was clean and branch was `main`.
- Ticket status set to `in-progress` before dispatch.

## Role dispatches

- Implementor dispatched for Bug-T1 with its canonical specification and required checks. Scope: backend generated-query shape, generated-contract-derived frontend filters/wrapper, durable backend contract-generation assertions, and frontend type/query regression coverage; preserve runtime defaults, filters, and response. Do not edit `contracts/openapi.yaml` or touch Bug-T2–5.
- Implementor returned handoff `implementor-handoff.md` and committed the six application/API paths as `f8c5049fadfdf514083c2c063fb460c88dad1f98` (`Fix generated flight list query contract`). The handoff states that all required checks passed, the ignored OpenAPI was reviewed but not committed, generated frontend declarations were updated, and one intermediate frontend test failed due to a consumed `Response` mock before correction and successful rerun.

## Gates

- Implementor-reported required check results: from `backend/`, `./gradlew test`, `./gradlew checkstyleMain`, `./gradlew generateOpenApi` passed; from `frontend/`, `npm run typecheck`, `npm test` (23 tests), `npm run build`, `npm run api:types` passed; `git diff --check` passed.
- Generated OpenAPI is ignored by `.gitignore` (`git check-ignore -v contracts/openapi.yaml`) and remains outside the implementation commit. Tracked frontend generated declarations are included.
- `java harness/gates/handoff-complete.java harness/runs/Bug-T1-20261108-1808/implementor-handoff.md` failed: missing exact heading `## What was done` (the note used single-`#` headings). Returned this formatting defect to a fresh Implementor as required; no Evaluator dispatch until the gate passes.
- `java harness/gates/commit-scope.java harness/runs/Bug-T1-20261108-1808/implementor-changed-paths.txt harness/runs/Bug-T1-20261108-1808/ticket-allowances.txt` passed (`OK: commit scope clean`); the allowances file is empty per ticket.
- Fresh Implementor corrected only the three heading levels in the handoff, preserving content; no application files or separate commit.
- Gate rerun after correction: `java harness/gates/handoff-complete.java harness/runs/Bug-T1-20261108-1808/implementor-handoff.md` passed (`OK: handoff note complete`). `java harness/gates/commit-scope.java harness/runs/Bug-T1-20261108-1808/implementor-changed-paths.txt harness/runs/Bug-T1-20261108-1808/ticket-allowances.txt` passed (`OK: commit scope clean`); captured paths exactly match `git diff --name-only f8c5049fadfdf514083c2c063fb460c88dad1f98^ f8c5049fadfdf514083c2c063fb460c88dad1f98`.

- Evaluator dispatched after both gates passed, with Bug-T1, the committed diff for `f8c5049fadfdf514083c2c063fb460c88dad1f98`, and the corrected handoff note.

## Verdicts

- Evaluator verdict 1: revise. The generated OpenAPI and frontend changes passed review, and all required evaluator checks passed; however, backend `FlightLogApiIntegrationTest.java` asserted parameter names and rejected `required: true` but did not assert each parameter's `in == "query"` or explicit `required == false`. Returned to a fresh Implementor for those durable contract assertions only; no closeout/archive pending a pass. Full verdict and check results: `evaluator-verdict-1.md`.

Evaluator-reported checks: backend from `backend/`, `./gradlew test checkstyleMain generateOpenApi` passed, and separate `./gradlew test --rerun-tasks` passed; ignored `contracts/openapi.yaml` reviewed with exactly eight optional keys and expected formats and no `filters`. Frontend from `frontend/`, `npm run typecheck`, `npm test` (23 tests), `npm run build`, `npm run api:types` passed; generated declarations unchanged on regeneration. `git diff --check` passed.

- Fresh Implementor completed revise cycle 1 in commit `ac21d5ee2e690cd85dc780516825d60ee21bd7dc` (`Assert flight query parameter contract`), adding exact `in == "query"` and `required == false` assertions for all eight parameters in the backend test only. Handoff: `implementor-handoff-2.md`. Implementor reports all required backend/frontend checks passed, ignored YAML reviewed, tracked declarations unchanged, and diff check passed.

- Revise-cycle gates: `java harness/gates/handoff-complete.java harness/runs/Bug-T1-20261108-1808/implementor-handoff-2.md` passed (`OK: handoff note complete`). `java harness/gates/commit-scope.java harness/runs/Bug-T1-20261108-1808/implementor-changed-paths-2.txt harness/runs/Bug-T1-20261108-1808/ticket-allowances.txt` passed (`OK: commit scope clean`); captured changed paths match `git diff --name-only ac21d5ee2e690cd85dc780516825d60ee21bd7dc^ ac21d5ee2e690cd85dc780516825d60ee21bd7dc`.
- Evaluator dispatched on the cumulative ticket diff from `8b1deeb` through `ac21d5ee2e690cd85dc780516825d60ee21bd7dc`, with ticket and both handoffs.
- Evaluator verdict 2: pass. The final cumulative implementation satisfies the acceptance criteria, including exact query location/optional status assertions, generated contract and formats, frontend operation-derived filters, runtime/default/response preservation, and regression coverage. Full independent verdict and check evidence: `evaluator-verdict-2.md`.

Evaluator-reported final checks: backend from `backend/`, `./gradlew test` passed (Gradle reported `UP-TO-DATE`) and `./gradlew test --rerun-tasks` passed with tasks executed; `./gradlew checkstyleMain` and `./gradlew generateOpenApi` passed. Reviewed ignored `contracts/openapi.yaml`: exactly eight optional query parameters, ID fields `int64`, dates `date`, page/size `int32`, no `filters`. Frontend from `frontend/`, `npm run typecheck`, `npm test` (6 files / 23 tests), `npm run build`, and `npm run api:types` passed; reviewed generated operation types, tracked declarations unchanged. `git diff --check` passed.

## Closeout

- Evaluator passed after one revise cycle. Verified before archiving that the source specification exists and `harness/tickets/done/Bug-T1.md` is absent, then moved the specification unchanged.
- Updated the canonical Bug-T1 row to `done` and link to `tickets/done/Bug-T1.md`; updated retired alias `FL-T3` to link to that same destination.
- Before the final closeout, recreated both implementation commits with required `Ticket: Bug-T1` and `Run: Bug-T1-20261108-1808` trailers, reusing byte-identical trees: original `f8c5049fadfdf514083c2c063fb460c88dad1f98` tree `746326c7e1dcbaf44e587630270c29cb8110b090` is now `17098f945cc897afec4f8c5de07494df7459e326`; original `ac21d5ee2e690cd85dc780516825d60ee21bd7dc` tree `2d0bc69f256d5131cd50591b8842c1134f60902d` is now `3973749e627bb46d6433a57a2feee60546659272`. The evaluator judged the same cumulative source tree; no code or test content changed. Updated both handoffs to preserve the original SHA and identify the final trailer-bearing commit.
- The final closeout commit contains the plan changes, unchanged specification move, and all run artifacts, separate from implementation commits `17098f945cc897afec4f8c5de07494df7459e326` and `3973749e627bb46d6433a57a2feee60546659272`. Closeout commit trailers: `Ticket: Bug-T1`, `Run: Bug-T1-20261108-1808`.
- Re-ran gates against the final trailer-bearing commits: handoff completeness passed for both notes; scope gates passed for both commits using their existing captured path files and empty ticket allowances. `git diff --name-only` verified the captured paths still exactly match each final commit.
- Confirmed `frontend/node_modules/.bin/prettier` exists; `make -o install format-markdown FILES="harness/plan.md harness/runs/Bug-T1-20261108-1808/run-log.md harness/runs/Bug-T1-20261108-1808/evaluator-verdict-1.md harness/runs/Bug-T1-20261108-1808/evaluator-verdict-2.md harness/runs/Bug-T1-20261108-1808/implementor-handoff.md harness/runs/Bug-T1-20261108-1808/implementor-handoff-2.md"` passed; all six files were unchanged by Prettier.
- Reviewed the complete staged/unstaged/untracked path list. `git diff --check` and `git diff --cached --check` passed. SHA-256 of archived Bug-T1 matches `8b1deeb:harness/tickets/Bug-T1.md` byte-for-byte (`d14ff043cb1c67b4cfda62c258dec9978d69808581f7baaca25ffe817144cfee`). The commit's archive/link/status verification is recorded below.
- Committed-state verification passed after archival: `harness/tickets/done/Bug-T1.md` exists and the old path is absent; the archived specification's SHA-256 matches the source at `8b1deeb`; the committed canonical row is `done` and links to the destination; the `FL-T3` alias links to that same destination. The closeout message has `Ticket: Bug-T1` and `Run: Bug-T1-20261108-1808` trailers. This verification is repeated after the final closeout commit.

## Metrics

- Estimated tokens: approximately 18,000 (Orchestrator estimate only; actual per-model usage is unavailable inside this run).
