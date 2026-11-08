# Compliance-01 run — 2026-11-08 16:25 +01:00

## Result

**Outcome: clean.** All six required topics were checked and found consistent. Findings: 0; follow-up tickets created: 0. No documentation fixes were needed. This was a documentation and repository-manifest audit, not a runtime verification.

## Run metadata

- Check: `Compliance-01` — Specification and guideline consistency.
- Branch: `main`.
- Start revision: `83e3a1c811d3c5612bd6ed488ce146d42ea1107f`.
- Preflight: passed.
- Run folder: `harness/runs/Compliance-01-20261108-1625/`.
- Exact inspected specification and guide paths: `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `backend/DEV-GUIDELINES.md`, `frontend/DEV-GUIDELINES.md`, and `CLAUDE.md`.
- Supporting files inspected to verify build, generation, and tracking statements: `backend/build.gradle`, `backend/gradlew`, `frontend/package.json`, `frontend/src/api/schema.d.ts`, `Makefile`, and `.gitignore`. `contracts/openapi.yaml` was considered only for its generated-file tracking status; its contents were not relied on as runtime evidence.

## Topics

1. **Roles and authorization — consistent.** The shared `docs/SPEC.md` “Access Rules” assigns read/write rights to `ADMIN`, `PILOT`, and `VIEWER`; `backend/SPEC.md` “Endpoints” and “Backend Contract Rules” describe corresponding manager/admin restrictions; `frontend/SPEC.md` “Permissions in the UI” mirrors those capabilities and explicitly leaves enforcement to the backend. The user/pilot distinction and manager assignment rules in `docs/SPEC.md` “User and pilot” and “Access Rules” do not conflict with the backend’s “Pilots and managers” endpoints.
2. **Core model and domain invariants — consistent.** `docs/SPEC.md` “Models,” “Airfields,” “Flights,” “Batteries and charges,” “Maintenance,” and “Shared Invariants” state model status transitions, one-or-more flight batteries, battery reuse without flight cycle increments, one cycle per charge, retired-battery restrictions, and correction/audit requirements. These align with `backend/SPEC.md` “Flights” and “Batteries and maintenance” and `frontend/SPEC.md` “Interaction Requirements.” No contradictory rule was found.
3. **API routes, validation, status codes, and pagination — consistent.** `backend/SPEC.md` “API Boundary” establishes `/api/`, pagination metadata/defaults/limits, status meanings, and error shape; its “Endpoints” specify routes and resource-specific rules. `docs/SPEC.md` “Shared Invariants” requires paginated collections and stable public behavior; `frontend/SPEC.md` “Interaction Requirements” requires pagination and handling server errors. Frontend screen/filter descriptions do not contradict the backend routes or supported flight filters. Endpoint-specific errors are properly qualified in the backend contract rather than asserted universally.
4. **Model type/image and airfield coordinate behavior — consistent.** `docs/SPEC.md` “Models” and “Airfields”; `backend/SPEC.md` “Models and airfields”; and `frontend/SPEC.md` “Interaction Requirements” agree on the four model types, type-specific defaults/custom images, and numeric decimal-degree latitude/longitude ranges. Backend normalization and API representation are compatible with the frontend’s image upload/preview and coordinate-form requirements.
5. **Verification, API generation, and generated-file tracking — consistent with repository facts.** `backend/DEV-GUIDELINES.md` “OpenAPI” and “Testing,” `backend/SPEC.md` “Backend Contract Rules,” `frontend/DEV-GUIDELINES.md` “API and State” and “Verification,” and `CLAUDE.md` “Testing Approach” and “Workflow” describe compatible verification and generation steps. `backend/build.gradle` defines `generateOpenApi` and `checkstyleMain`; `frontend/package.json` defines `typecheck`, `test`, `build`, and `api:types`; `backend/gradlew` exists and is executable, supporting the root-wrapper command in `CLAUDE.md`. `.gitignore` ignores `contracts/openapi.yaml`, while `git ls-files` reports `frontend/src/api/schema.d.ts` as tracked. The root `Makefile` also agrees with the documented wrapper and formatting commands. No stale command/path or generated-file policy mismatch was found.
6. **Internal consistency and outdated/duplicated rules — consistent.** The reviewed documents consistently distinguish shared product behavior, backend API behavior, frontend behavior, and implementation workflow. Repeated rules for authorization, pagination, image/coordinate handling, tests, corrections, and generated files do not conflict within or across the audited documents. No objectively verifiable typo, stale instruction, or other trivial documentation defect was identified.

## Commands and results

Commands were run from the repository root unless noted otherwise.

| Exact command | Result |
| --- | --- |
| `java harness/gates/preflight.java main` | Exit 0; `OK: preflight clean; backend and frontend toolchains available`. |
| `git status --short --branch && git log -5 --oneline` | `## main`; worktree clean. HEAD was `83e3a1c Harness update`; recent history was recorded before inspection. |
| `mkdir -p harness/runs/Compliance-01-20261108-1625 && git rev-parse HEAD && git status --short --branch` | Run folder created; start revision `83e3a1c811d3c5612bd6ed488ce146d42ea1107f`; branch `main`, clean at run start. |
| `nl -ba backend/build.gradle \| sed -n '1,90p'` | Verified `checkstyleMain` and `generateOpenApi` definitions; no Gradle task was executed. |
| `nl -ba frontend/package.json` | Verified the configured `typecheck`, `test`, `build`, and `api:types` scripts; none was executed. |
| `ls -l backend/gradlew frontend/src/api/schema.d.ts` | Confirmed the Gradle wrapper is executable and the generated frontend schema file exists. |
| `git ls-files contracts/openapi.yaml frontend/src/api/schema.d.ts && git check-ignore -v contracts/openapi.yaml backend/build/openapi-server.log` | `frontend/src/api/schema.d.ts` is tracked; the OpenAPI YAML and backend build output match ignore rules. |
| `test -x frontend/node_modules/.bin/prettier && printf 'Prettier available\\n'` | Formatter executable was available. |
| `make -o install format-markdown FILES="harness/plan.md harness/runs/Compliance-01-20261108-1625/report.md"` | Exit 0; Prettier reported `harness/plan.md` unchanged and formatted the new report. |
| `git diff --check && git status --short --branch` | Exit 0; no whitespace errors; only the plan and this new report are pending. |

The six required documents were read in full. No backend/frontend tests, builds, API generation, HTTP requests, or application runtime checks were run or are claimed.

## Findings and follow-up

No findings. No tickets were created. No fixes were made.

## Closeout

The run report and the `Compliance-01` most-recent-run ledger entry are the only intended tracked changes; these form the audit-closeout commit.
