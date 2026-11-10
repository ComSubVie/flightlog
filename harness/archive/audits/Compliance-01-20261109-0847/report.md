# Compliance-01 run — 2026-11-09 08:47 +01:00

## Result

**Outcome: clean.** All six required topics were checked and found consistent. Findings: 0; follow-up tickets created: 0. No documentation fixes were needed. This was a documentation and repository-manifest audit, not a runtime verification.

## Run metadata

- Check: `Compliance-01` — Specification and guideline consistency.
- Branch: `main`.
- Start revision: `3c30288a54441db2823b729e1808dbaf8dff77b2`.
- Preflight: passed.
- Run folder: `harness/runs/Compliance-01-20261109-0847/`.
- Audit criteria: `harness/roles/auditor.md` and `harness/checks/Compliance-01.md`.
- Current harness records reviewed: `harness/plan.md`, `harness/runs/archive/README.md`, `harness/lessons/archive/README.md`, and `harness/runs/archive/Compliance-01-20261108-1625/report.md`. The requested run path was confirmed unused before creation.
- Required documents read in full: `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `backend/DEV-GUIDELINES.md`, `frontend/DEV-GUIDELINES.md`, and `CLAUDE.md`.
- Supporting files inspected to verify command and generated-file claims: `backend/build.gradle`, `backend/gradlew`, `frontend/package.json`, `frontend/src/api/schema.d.ts`, `Makefile`, `.gitignore`, and `.prettierrc.json`. `contracts/openapi.yaml` was not inspected because no contract-generation claim required checking its contents.

## Topics

1. **Roles and authorization — consistent.** The shared permissions in `docs/SPEC.md` “Access Rules” and “User and pilot” agree with `backend/SPEC.md` “Pilots and managers” and resource authorization in “Endpoints.” `frontend/SPEC.md` “Permissions in the UI” mirrors those capabilities and leaves enforcement to the backend; its “Interaction Requirements” restricts corrections to administrators.
2. **Core model and domain invariants — consistent.** `docs/SPEC.md` “Models,” “Airfields,” “Flights,” “Batteries and charges,” “Maintenance,” and “Shared Invariants” agree with the corresponding rules in `backend/SPEC.md` “Endpoints” and `frontend/SPEC.md` “Interaction Requirements.” In particular, model status transitions, flight battery use without cycle increments, one cycle per charge, retired-battery restrictions, and correction rules do not conflict.
3. **API routes, validation, status codes, and pagination — consistent.** `backend/SPEC.md` “API Boundary” and “Endpoints” define routes, pagination, status meanings, validation, and qualified per-operation errors. `docs/SPEC.md` “Shared Invariants” requires paginated collections and stable public behavior; `frontend/SPEC.md` “Navigation and Screens” and “Interaction Requirements” cover the matching views, filters, pagination, and server-error handling. No repeated route or behavior description contradicted the backend contract.
4. **Model type/image and airfield coordinate behavior — consistent.** `docs/SPEC.md` “Models” and “Airfields,” `backend/SPEC.md` “Models and airfields,” and `frontend/SPEC.md` “Interaction Requirements” agree on model types, defaults/custom images, and inclusive numeric decimal-degree coordinate ranges.
5. **Verification, API generation, and generated-file tracking — consistent with repository facts.** `backend/DEV-GUIDELINES.md` “OpenAPI” and “Testing,” `frontend/DEV-GUIDELINES.md` “API and State” and “Verification,” and `CLAUDE.md` “Testing Approach” and “Workflow” specify compatible commands and review steps. `backend/build.gradle` defines `generateOpenApi` and `checkstyleMain`; `frontend/package.json` defines `typecheck`, `test`, `build`, and `api:types`; `backend/gradlew` is executable. `.gitignore` ignores `contracts/openapi.yaml`, while `git ls-files` reports `frontend/src/api/schema.d.ts` as tracked. The root `Makefile` and `.prettierrc.json` support the documented markdown formatter command and `proseWrap: "never"` policy. No runtime or build command was run as part of this documentation audit.
6. **Internal consistency and outdated/duplicated rules — consistent.** Across the audited documents, shared product rules, backend API behavior, frontend behavior, and development workflow remain distinct and consistent. Repeated authorization, pagination, image/coordinate, correction, verification, and generated-file instructions do not conflict. No objectively verifiable typo, stale command/path, or other trivial documentation defect was identified.

## Commands and results

Commands were run from the repository root unless noted otherwise.

| Exact command | Result |
| --- | --- |
| `java harness/gates/preflight.java main` | Exit 0; `OK: preflight clean; backend and frontend toolchains available`. |
| `git status --short --branch && git branch --show-current && git log -1 --oneline` | Branch `main`; clean worktree; latest commit `3c30288 Archive settled runs and lessons`. |
| `find harness -maxdepth 4 -type f -print \| sort` | Listed current harness definitions, records, tickets, and archive indexes; no existing run with the requested ID. |
| `test ! -e harness/runs/Compliance-01-20261109-0847 && printf 'run path available\n' \|\| { printf 'run path already exists\n'; exit 1; }` | Exit 0; run path was unused. |
| `git rev-parse HEAD; git status --short --branch` | Start revision `3c30288a54441db2823b729e1808dbaf8dff77b2`; branch `main`, clean at run start. |
| `nl -ba backend/build.gradle \| sed -n '1,240p'; printf '\\n--- backend wrapper ---\\n'; ls -l backend/gradlew` | Verified task declarations and executable wrapper; tasks were not run. |
| `nl -ba frontend/package.json` | Verified the configured `typecheck`, `test`, `build`, and `api:types` scripts; scripts were not run. |
| `nl -ba Makefile \| sed -n '1,200p'; printf '\\n--- git tracking and ignore ---\\n'; git ls-files contracts/openapi.yaml frontend/src/api/schema.d.ts; git check-ignore -v contracts/openapi.yaml backend/build/openapi-server.log` | Verified formatter target; frontend schema is tracked; OpenAPI YAML and backend build output match ignore rules. |
| `nl -ba .gitignore \| sed -n '1,45p'; printf '\n--- formatter config ---\n'; nl -ba .prettierrc.json; printf '\n--- run collision recheck ---\n'; test ! -e harness/runs/Compliance-01-20261109-0847 && printf 'unused\n'` | Verified ignore/config lines and unused run path before creation. |
| `rg -n '^##\|^###' docs/SPEC.md backend/SPEC.md frontend/SPEC.md backend/DEV-GUIDELINES.md frontend/DEV-GUIDELINES.md CLAUDE.md` | Exit 0; confirmed citation headings for each topic. |
| `test -x frontend/node_modules/.bin/prettier && printf 'Prettier executable available\n' \|\| printf 'Prettier executable unavailable\n'` | Prettier executable available. |
| `make -o install format-markdown FILES="harness/plan.md harness/runs/Compliance-01-20261109-0847/report.md"` | Exit 0; both exact Markdown files were unchanged by Prettier. |
| `git diff --check && git status --short --branch && git diff -- harness/plan.md` | Exit 0; no whitespace errors; only `harness/plan.md` and this run report were changed; the ledger diff matched the recorded run. |

The six required documents and the named harness records were read directly. No backend/frontend tests, builds, API generation, HTTP requests, or application runtime checks were run or are claimed.

## Findings and follow-up

No findings. No tickets were created. No fixes were made.

## Closeout

The report and the `Compliance-01` most-recent-run ledger entry are the only intended tracked changes; these form the audit-closeout commit.
