# Compliance-03. Agent role and harness consistency

## Purpose

Agent wrappers, role contracts, gates, templates, and the plan index form one workflow. This check detects broken references, inconsistent requirements, and scope gates that allow undeclared deliverables.

## Inspect

- `.github/agents/*.agent.md` and their referenced `harness/roles/*.md`.
- All `harness/roles/*.md`, `harness/roles/procedures/orchestrator/*.md`, `.github/agents/*.agent.md`, `harness/gates/`, `harness/scripts/`, `harness/templates/`, `harness/checks/`, `harness/README.md`, and `harness/plan.md`.
- Ticket specifications linked by the plan, excluding archived run evidence.

Role files own detailed agent behavior; agent wrappers identify the role and must point to the matching complete contract. For a role with a core and conditional procedures, the role core and its loaded procedures share ownership of the role contract and must agree; the wrapper points to the core. Ticket specifications own acceptance criteria; the plan is the status/navigation index.

## Topics to check

1. Every agent wrapper has valid frontmatter and references an existing, correctly named role contract; role-only agents have discoverable wrappers.
2. Orchestrator commands and preflight requirements match the actual Java gate and Gradle/Node project toolchain. Execution profiles route eligible tickets to the lightweight lane without a separate evaluation. Full-lane tickets retain independent evaluation. Shared lifecycle commands preserve these boundaries.
3. Plan ticket links, ticket locations, statuses, and check links resolve and use the defined status vocabulary.
4. The ticket template requires bounded intent, measurable tests, project checks, manual verification when applicable, and exact additional scope-gate paths.
5. The commit-scope gate rejects undeclared paths and accepts only exact, supported ticket-declared paths outside its built-in allowlist.
6. Learner instructions and lesson template agree on run-specific paths, evidence, owning documents, and the no-proposals form.
7. Auditor check definitions and ledger fields agree with the Auditor role.
8. One-off ticket IDs, types, locations, and statuses are consistent: Agent/Feature/Bug/Dev rows link to specifications whose title IDs match their row IDs; `done` specifications are in `tickets/done/`, and non-done specifications are in `tickets/`; canonical IDs are unique; Feature, Bug, Agent, and Dev requirements follow the documented primary-deliverable classification; and Compliance definitions remain recurring audits under `checks/` with their cadence and most-recent-run ledger rather than one-off tickets.
9. Retired ticket IDs are not reused for new work. Current plan rows use supported IDs. Historical run and lesson names remain unchanged. The plan does not require a retired-ID mapping.
10. Each role contract has a clear owner, purpose, authority boundary, inputs, outputs, and non-goals; responsibilities have no unexplained gaps or conflicting ownership.
11. Role-to-role handoffs identify the initiating role, receiving role, required artifact or evidence, and expected next action; human decisions, stopped work, and unresolved findings have an explicit owner and disposition.

## Finding and fix rules

- Broken references, contradictory role instructions, or a gate behavior that violates the documented exact-path policy are findings.
- Report unclear ownership, overlapping authority, missing handoffs, or workflow states with no accountable role as findings; do not resolve policy ambiguities by inference.
- Fix only unambiguous documentation defects. Changes to gate behavior or role workflow require an authorized ticket; do not alter active run history.

## Commands and verification

- Use bounded file reads and `git ls-files`/`git status --short` as needed.
- Run `java harness/gates/commit-scope.java` against temporary positive and negative path lists to verify declared and undeclared cases. Do not alter the worktree to stage test paths.
- Run `node --test harness/scripts/run-ticket.node-test.mjs` to exercise shared lifecycle commands in temporary repositories.
- Record exact commands and outputs; do not inspect archived run content unless needed to resolve a specific finding.

## Report requirements

List each topic and its result, cite the affected paths, and state the exact positive and negative scope-gate cases exercised. Include a role interaction matrix with each role's owner, authority boundary, handoffs, and any overlap or unowned workflow state; mark unknown or unverified behavior explicitly.

## Cadence

Run after any agent, gate, ticket-template, or plan-workflow change and at least monthly.
