# Compliance-03 audit — 2026-11-09 09:01 +01:00

- **Run ID:** `Compliance-03-20261109-0901`
- **Branch:** `main`
- **Start revision:** `24c093ec31f2e5ed02bab9cedae3ce76bf878709`
- **Outcome:** findings (1 finding, corrected; 0 outstanding; 0 follow-up tickets)
- **Preflight:** `java harness/gates/preflight.java main` — exit 0; `OK: preflight clean; backend and frontend toolchains available`.
- **Run ID check:** `harness/runs/Compliance-03-20261109-0901` did not exist before the audit.
- **Initial worktree:** `git status --short --branch` — `## main`; clean.

## Scope inspected

- Agent wrappers: `.github/agents/archiver.agent.md`, `.github/agents/auditor.agent.md`, `.github/agents/evaluator.agent.md`, `.github/agents/implementor.agent.md`, `.github/agents/learner.agent.md`, `.github/agents/orchestrator.agent.md`, `.github/agents/ticket-author.agent.md`.
- Role contracts: `harness/roles/archiver.md`, `harness/roles/auditor.md`, `harness/roles/evaluator.md`, `harness/roles/implementor.md`, `harness/roles/learner.md`, `harness/roles/orchestrator.md`, `harness/roles/ticket-author.md`.
- Gates: `harness/gates/commit-scope.java`, `harness/gates/handoff-complete.java`, `harness/gates/preflight.java`.
- Templates: `harness/templates/lesson.md`, `harness/templates/ticket.md`.
- Checks: `harness/checks/Compliance-01.md`, `harness/checks/Compliance-02.md`, `harness/checks/Compliance-03.md`, `harness/checks/Compliance-04.md`.
- Plan and ticket specifications: `harness/plan.md`; `harness/tickets/Bug-T7.md`, `harness/tickets/Bug-T8.md`; `harness/tickets/done/Agent-T1.md`, `harness/tickets/done/Agent-T2.md`, `harness/tickets/done/Agent-T3.md`, `harness/tickets/done/Agent-T4.md`, `harness/tickets/done/Bug-T1.md`, `harness/tickets/done/Bug-T2.md`, `harness/tickets/done/Bug-T3.md`, `harness/tickets/done/Bug-T4.md`, `harness/tickets/done/Bug-T5.md`, `harness/tickets/done/Bug-T6.md`, `harness/tickets/done/Feature-T1.md`, `harness/tickets/done/Feature-T2.md`.
- Historical-name indexes: `harness/runs/archive/README.md` and `harness/lessons/archive/README.md`. Archived run contents were not inspected.
- Toolchain evidence: `Makefile`, `backend/build.gradle`, `backend/gradle/wrapper/gradle-wrapper.properties`, `backend/gradlew`, and `frontend/package.json`.

Commands used included:

- `git ls-files '.github/agents/*.agent.md' 'harness/roles/*.md' 'harness/gates/*' 'harness/templates/*' 'harness/checks/*' 'harness/plan.md' 'harness/tickets/*' 'harness/tickets/done/*'`
- `nl -ba harness/checks/Compliance-03.md && nl -ba harness/roles/auditor.md | sed -n '1,120p' && nl -ba harness/plan.md | sed -n '1,120p'`
- `rg -n 'toolchain|JavaLanguageVersion|sourceCompatibility|engines|"scripts"|gradle|node|npm|generateOpenApi|typecheck|test|build' backend/build.gradle backend/gradle/wrapper/gradle-wrapper.properties frontend/package.json harness/roles/orchestrator.md harness/gates/preflight.java`
- `rg -n 'Compliance-03|Cadence|monthly|plan-workflow|agent-harness' harness/checks/Compliance-03.md harness/plan.md`
- `java -version; (cd backend && ./gradlew --version); node --version; npm --version`
- `nl -ba harness/checks/Compliance-03.md | sed -n '40,45p'; nl -ba harness/plan.md | sed -n '56,62p'`

## Formatting and post-audit checks

- `test -x frontend/node_modules/.bin/prettier` — exit 0; `prettier available`.
- `make -o install format-markdown FILES="harness/plan.md harness/runs/Compliance-03-20261109-0901/report.md"` — exit 0; both paths formatted; the plan was unchanged by formatting.
- `git diff --check` — exit 0; no output.
- `git check-ignore -v harness/runs/Compliance-03-20261109-0901/report.md` — exit 1 with no output, confirming the report is not ignored.
- Final changed-path review before commit: `git diff --name-only` listed only `harness/plan.md`; `git ls-files --others --exclude-standard` listed only `harness/runs/Compliance-03-20261109-0901/report.md`. The initial worktree was clean, so both paths are audit-owned.

## Topics

1. **Checked — wrappers and role contracts.** All seven wrapper files have frontmatter, matching names and matching references to existing same-named role contracts. All seven role-only agents have discoverable wrappers. No broken wrapper/role references found.
2. **Checked — orchestrator, preflight, and toolchain.** `harness/roles/orchestrator.md` invokes `java harness/gates/preflight.java <expected-branch>` and its stop semantics match `harness/gates/preflight.java`. The gate requires Java 23, the backend Gradle wrapper, and Node/npm; `backend/build.gradle` selects Java 23, `backend/gradle/wrapper/gradle-wrapper.properties` specifies Gradle 8.14.3, and `frontend/package.json` declares the typecheck/test/build/API-type scripts used by the workflow. Observed versions were Java 23.0.2, Gradle 8.14.3, Node v24.22.1, and npm 12.2.0. Preflight passed. No project build or application tests were claimed or run.
3. **Checked — plan navigation and ticket status.** The 33 Markdown links in `harness/plan.md` resolve. All 14 current one-off ticket rows use the documented status vocabulary; their linked specifications exist in the correct open/done locations.
4. **Checked — ticket template.** `harness/templates/ticket.md` requires bounded intent and scope, measurable durable tests, applicable project checks, one-time manual verification, acceptance criteria, and exact scope-gate allowances (or `None`).
5. **Checked — exact-path scope gate.** Temporary path lists were stored under `/tmp/compliance03-20261109-0901/`; no test paths were staged or added to the worktree.

   Positive case — `java harness/gates/commit-scope.java /tmp/compliance03-20261109-0901/positive-builtin-paths.txt`, containing `backend/src/main/java/example/Thing.java`: exit 0, `OK: commit scope clean`.

   Positive exact-declaration case — `java harness/gates/commit-scope.java /tmp/compliance03-20261109-0901/positive-declared-paths.txt /tmp/compliance03-20261109-0901/positive-declared-allowances.txt`, containing `harness/checks/Compliance-03.md` in both files: exit 0, `OK: commit scope clean`.

   Negative undeclared case — `java harness/gates/commit-scope.java /tmp/compliance03-20261109-0901/negative-undeclared-paths.txt`, containing supported path `harness/checks/Compliance-04.md` without an allowance: exit 1, `FAIL: out-of-scope path: harness/checks/Compliance-04.md`.

   Negative unsupported allowance — `java harness/gates/commit-scope.java /tmp/compliance03-20261109-0901/negative-unsupported-paths.txt /tmp/compliance03-20261109-0901/negative-unsupported-allowances.txt`, containing `harness/roles/archiver.md` in both files: exit 1, `FAIL: unsupported ticket-declared allowance: harness/roles/archiver.md`.

   Negative child path — `java harness/gates/commit-scope.java /tmp/compliance03-20261109-0901/negative-child-paths.txt /tmp/compliance03-20261109-0901/negative-child-allowances.txt`, declaring `harness/checks/Compliance-03.md` but supplying `harness/checks/Compliance-03.md/child`: exit 1, `FAIL: out-of-scope path: harness/checks/Compliance-03.md/child`.

   Negative unrelated path — `java harness/gates/commit-scope.java /tmp/compliance03-20261109-0901/negative-unrelated-paths.txt`, containing `README.md`: exit 1, `FAIL: out-of-scope path: README.md`.

6. **Checked — Learner and lesson template.** `harness/roles/learner.md` and `harness/templates/lesson.md` agree on exact run-specific lesson paths, evidence-grounded proposals, owning documents, and the prescribed `## No proposals` form with no-application-required status.
7. **Finding 1 — check definition and ledger cadence were inconsistent; corrected.** `harness/checks/Compliance-03.md:44` says to run after any agent, gate, ticket-template, or plan-workflow change and at least monthly. At the start revision, `harness/plan.md:60` listed only agent-harness changes and monthly cadence. The plan ledger row has been corrected to match the check definition exactly and now records this run at `2026-11-09 09:01 +01:00`, result `findings`, and report link `runs/Compliance-03-20261109-0901/report.md`. This was a clear, non-semantic documentation correction, so no follow-up ticket was needed.
8. **Checked — ticket types, locations, statuses, and IDs.** All 14 indexed one-off specifications have unique canonical IDs matching their filenames and title IDs. `Agent-T1`–`Agent-T4` are in `tickets/done/`; `Feature-T1`–`Feature-T2` and `Bug-T1`–`Bug-T6` are done there; open `Bug-T7` and `Bug-T8` remain in `tickets/` with `to-do` status. Titles and primary deliverables align with Agent/Feature/Bug classification; no Dev ticket is present. Compliance definitions remain in `harness/checks/` with recurring cadence and ledger rows.
9. **Checked — retired-ID mapping and historical traceability.** The plan has all seven legacy mappings (`FL-T1`–`FL-T7`) to exact canonical specifications. Each former specification path is absent, each mapped canonical target exists, and no retired ID is reused by current specifications. The archived run and lesson indexes preserve and link the historical `FL-T1`/`FL-T2` run and lesson names to canonical Feature specifications without editing historical records.

## Finding disposition and changes

- One cadence mismatch was found and corrected in `harness/plan.md`; it is recorded as a finding because it existed at the start revision.
- Outstanding findings: 0. Ticketed: 0. Duplicate: 0. Decision needed: 0.
- No application code, historical evidence, or unrelated files were changed.
