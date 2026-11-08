# Compliance-03 run — 2026-11-08 16:41 +01:00

## Result

**Outcome: findings.** All seven required topics were checked. Findings: 1; follow-up tickets created: 1. No documentation-only fix was made because the wrapper inconsistency needs an authorized update to agent wrappers and the exact-path scope gate.

## Run metadata

- Check: `Compliance-03` — Agent role and harness consistency.
- Branch: `main`.
- Start revision: `3b26f6669e2111d0555e88656682589f7a8a0983`.
- Preflight: passed.
- Run folder: `harness/runs/Compliance-03-20261108-1641/`.
- Exact inspected agent wrappers: `.github/agents/auditor.agent.md`, `.github/agents/evaluator.agent.md`, `.github/agents/implementor.agent.md`, `.github/agents/learner.agent.md`, `.github/agents/orchestrator.agent.md`, and `.github/agents/ticket-author.agent.md`.
- Exact inspected role contracts: `harness/roles/auditor.md`, `harness/roles/evaluator.md`, `harness/roles/implementor.md`, `harness/roles/learner.md`, `harness/roles/orchestrator.md`, and `harness/roles/ticket-author.md`.
- Exact inspected gates: `harness/gates/commit-scope.java`, `harness/gates/handoff-complete.java`, and `harness/gates/preflight.java`.
- Exact inspected templates, checks, and index: `harness/templates/ticket.md`, `harness/templates/lesson.md`, `harness/checks/Compliance-01.md`, `harness/checks/Compliance-02.md`, `harness/checks/Compliance-03.md`, `harness/checks/Compliance-04.md`, and `harness/plan.md`.
- Exact inspected plan-linked ticket specifications: `harness/tickets/FL-T3.md`, `harness/tickets/FL-T4.md`, `harness/tickets/FL-T5.md`, `harness/tickets/FL-T6.md`, `harness/tickets/FL-T7.md`, `harness/tickets/done/FL-T1.md`, and `harness/tickets/done/FL-T2.md`.
- Toolchain references inspected: `CLAUDE.md`, `Makefile`, `backend/build.gradle`, `backend/settings.gradle`, `backend/gradlew`, and `frontend/package.json`.
- Prior report layout was consulted in `harness/runs/Compliance-01-20261108-1625/report.md` and `harness/runs/Compliance-02-20261108-1628/report.md`; these archived reports were not modified.

## Topics

1. **Agent wrappers and role contracts — finding 1.** All six wrappers have YAML frontmatter whose `name` matches an existing `harness/roles/<name>.md` file. The frontmatter and file correspondence were verified for all six wrappers. The Auditor, Learner, and Ticket Author wrappers expressly identify their matching role contracts as the complete source of truth (`.github/agents/auditor.agent.md:8`, `.github/agents/learner.agent.md:9`, `.github/agents/ticket-author.agent.md:8`). The Evaluator and Implementor wrappers instead reproduce their role instructions without linking to the contract (`.github/agents/evaluator.agent.md:9-15`, `.github/agents/implementor.agent.md:9-29`). The Orchestrator wrapper also duplicates its workflow and omits the role-contract reference (`.github/agents/orchestrator.agent.md:10-38`). This fails the wrapper requirement in `harness/checks/Compliance-03.md:17-18`. The actionable correction is ticketed as `harness/tickets/Agent-T1.md`.
2. **Orchestrator, preflight, and project toolchain — finding 1.** `java harness/gates/preflight.java main` passed, and the gate checks branch, clean tree, Java 23, Gradle wrapper, and Node/npm (`harness/gates/preflight.java`). `backend/build.gradle` defines the Gradle toolchain and `checkstyleMain`; `frontend/package.json` defines `typecheck`, `test`, `build`, and `api:types`; `CLAUDE.md` and `Makefile` describe compatible project commands. However, the Orchestrator wrapper documents only a one-file `commit-scope.java` invocation and a partial allowlist (`.github/agents/orchestrator.agent.md:23`), while the gate supports exact ticket allowances through its second argument and `DECLARABLE_PATHS` (`harness/gates/commit-scope.java:23-34,64-85`); the authoritative Orchestrator contract describes that two-file process (`harness/roles/orchestrator.md:15`). This is the same wrapper drift counted as finding 1 in topic 1, not a second finding.
3. **Plan ticket/check links, locations, and statuses — checked.** A link-resolution command verified all seven ticket paths (including both `done/` specifications) and all four check definitions referenced from `harness/plan.md`. The listed ticket statuses use the plan's vocabulary (`harness/plan.md:3-11,18-25`), and the Compliance-01 through Compliance-04 links resolve (`harness/plan.md:29-38`). Active ticket specifications were checked for their source-of-truth and acceptance sections; no broken plan link or unsupported status was found.
4. **Ticket template requirements — checked.** `harness/templates/ticket.md:1-44` requires bounded intent and scope, exact scope-gate allowances, measurable durable tests, applicable project checks, one-time manual verification, acceptance criteria, Markdown checks, and optional specification-change boundaries. The linked active and completed ticket specifications use the expected sections. No omission requiring a documentation fix was found.
5. **Commit-scope gate — checked; tested behavior passed.** `harness/gates/commit-scope.java:8-27,29-37,64-85` implements built-in paths plus exact declared paths from the supported set. Temporary files were used outside the worktree; no test paths were staged or added to the worktree. The exact executed gate commands and results are recorded below. The exact declared path passed; missing declarations, unrelated paths, and an unsupported allowance were rejected.
6. **Learner instructions and lesson template — checked.** `harness/roles/learner.md:3-8` requires the exact run folder, evidence, owning documents, the lesson path, and use of the template. `harness/templates/lesson.md:1-29` agrees on run-specific evidence and owners and provides the specified `## No proposals` form. No mismatch was found.
7. **Auditor, check definitions, and ledger — checked.** `harness/roles/auditor.md:1-17` requires a timestamped report, exact inspected paths and commands, topic results, follow-up tickets, and a ledger update. The four check definitions provide scope, topics, report requirements, and cadence; `harness/plan.md:29-38` has timestamp, result, and run-link fields for each check. This report follows those fields, and no ledger/role mismatch was found.

## Commands and results

Commands were run from the repository root unless stated otherwise.

| Exact command | Result |
| --- | --- |
| `java harness/gates/preflight.java main` | Exit 0; `OK: preflight clean; backend and frontend toolchains available`. |
| `git status --short --branch && git log -5 --oneline --decorate` | `## main`; worktree clean; start revision was `3b26f66` (`Audit Compliance-02 OpenAPI contract`). |
| `ruby -e 'require "yaml"; Dir.glob(".github/agents/*.agent.md").sort.each { | p | lines=File.readlines(p); closing=lines.drop(1).index("---\n"); abort("FAIL frontmatter: #{p}") unless closing; front=lines[1...(closing+1)].join; data=YAML.safe_load(front); role="harness/roles/#{data.fetch("name")}.md"; abort("FAIL missing/misnamed role: #{p} -> #{role}") unless File.file?(role); puts "OK #{p}: #{data.fetch("name")} -> #{role}" }'` | Six wrappers validated; each frontmatter name had a matching existing role file. |
| `python3 -c 'from pathlib import Path; import re; p=Path("harness/plan.md"); paths=[Path("harness")/x for x in re.findall(r"\]\(([^)]+)\)",p.read_text()) if x.startswith(("tickets/","checks/"))]; missing=[str(x) for x in paths if not x.is_file()]; print("\n".join("OK "+str(x) for x in paths)); raise SystemExit(bool(missing))'` | All seven plan-linked ticket files and all four check-definition links resolved. |
| Scope-gate test setup: Python `tempfile.TemporaryDirectory(prefix="compliance-03-scope-")` wrote temporary path/allowance lists under `/var/folders/gh/kdsvmsy57c15k3d33k4wfh740000gn/T/compliance-03-scope-zsr9qyi0/`; it removed them on process exit. | No temporary test paths were staged or created in the worktree. |
| `java harness/gates/commit-scope.java /var/folders/gh/kdsvmsy57c15k3d33k4wfh740000gn/T/compliance-03-scope-zsr9qyi0/positive-paths.txt /var/folders/gh/kdsvmsy57c15k3d33k4wfh740000gn/T/compliance-03-scope-zsr9qyi0/positive-allowances.txt` (paths: `frontend/src/App.vue`, `docs/SPEC.md`; allowance: exact `docs/SPEC.md`) | Exit 0; `OK: commit scope clean`. |
| `java harness/gates/commit-scope.java /var/folders/gh/kdsvmsy57c15k3d33k4wfh740000gn/T/compliance-03-scope-zsr9qyi0/negative-undeclared-declarable-paths.txt /var/folders/gh/kdsvmsy57c15k3d33k4wfh740000gn/T/compliance-03-scope-zsr9qyi0/negative-undeclared-declarable-allowances.txt` (path: `docs/SPEC.md`; empty allowances) | Exit 1; `FAIL: out-of-scope path: docs/SPEC.md`. |
| `java harness/gates/commit-scope.java /var/folders/gh/kdsvmsy57c15k3d33k4wfh740000gn/T/compliance-03-scope-zsr9qyi0/negative-unsupported-path-paths.txt /var/folders/gh/kdsvmsy57c15k3d33k4wfh740000gn/T/compliance-03-scope-zsr9qyi0/negative-unsupported-path-allowances.txt` (path: `harness/plan.md`; allowance: `docs/SPEC.md`) | Exit 1; `FAIL: out-of-scope path: harness/plan.md`. |
| `java harness/gates/commit-scope.java /var/folders/gh/kdsvmsy57c15k3d33k4wfh740000gn/T/compliance-03-scope-klkjjhij/paths.txt /var/folders/gh/kdsvmsy57c15k3d33k4wfh740000gn/T/compliance-03-scope-klkjjhij/allowances.txt` (path: `docs/SPEC.md`; unsupported allowance: `harness/plan.md`) | Exit 1; `FAIL: unsupported ticket-declared allowance: harness/plan.md`. |
| `java harness/gates/commit-scope.java /var/folders/gh/kdsvmsy57c15k3d33k4wfh740000gn/T/compliance-03-scope-zr8a3yhy/paths.txt /var/folders/gh/kdsvmsy57c15k3d33k4wfh740000gn/T/compliance-03-scope-zr8a3yhy/allowances.txt` (path: `docs/SPEC.md/child.md`; allowance: exact `docs/SPEC.md`) | Exit 1; `FAIL: out-of-scope path: docs/SPEC.md/child.md`. |
| `git rev-parse HEAD && git status --short --branch` | Start revision recorded as `3b26f6669e2111d0555e88656682589f7a8a0983`; branch `main`, clean at run start. |
| `test -x frontend/node_modules/.bin/prettier && make -o install format-markdown FILES="harness/plan.md harness/tickets/Agent-T1.md harness/runs/Compliance-03-20261108-1641/report.md" && git diff --check` | Exit 0; all three Markdown files were unchanged by Prettier; no whitespace errors. |
| `frontend/node_modules/.bin/prettier --check harness/plan.md harness/tickets/Agent-T1.md harness/runs/Compliance-03-20261108-1641/report.md` | Exit 0; all three Markdown files use Prettier code style. |

No backend/frontend tests, builds, or application runtime checks were run or are claimed.

## Findings and follow-up

**Finding 1 — agent wrappers do not consistently defer to their role contracts, and the Orchestrator wrapper's gate instructions have drifted.** The relevant evidence is in topics 1 and 2. This affects `.github/agents/evaluator.agent.md`, `.github/agents/implementor.agent.md`, `.github/agents/orchestrator.agent.md`, and the exact-path declaration policy in `harness/gates/commit-scope.java`. No fix was applied during this audit because it needs an authorized workflow/gate change. Follow-up ticket: `harness/tickets/Agent-T1.md`.

## Closeout

The intended tracked changes are the Compliance-03 report and ledger entry plus the new bounded follow-up ticket and its plan index row. Archived run reports and all three source role workflows remain unchanged.
