# Compliance-03. Agent role and harness consistency

## Purpose

Agent wrappers, role contracts, gates, templates, and the plan index form one workflow. This check detects broken references, inconsistent requirements, and scope gates that allow undeclared deliverables.

## Inspect

- `.github/agents/*.agent.md` and their referenced `harness/roles/*.md`.
- All `harness/roles/*.md`, `harness/roles/procedures/orchestrator/*.md`, `harness/roles/procedures/evaluator/*.md`, `harness/roles/procedures/implementor/*.md`, `harness/roles/procedures/ticket-author/*.md`, `harness/roles/procedures/auditor/*.md`, `.github/agents/*.agent.md`, `harness/gates/`, `harness/scripts/`, `harness/templates/`, `harness/checks/`, `harness/README.md`, and `harness/plan.md`.
- Ticket specifications linked by the plan, excluding archived run evidence.

Role files own detailed agent behavior; agent wrappers identify the role and must point to the matching complete contract. For a role with a core and conditional procedures, the role core and its loaded procedures share ownership of the role contract and must agree; the wrapper points to the core. Ticket specifications own acceptance criteria; the plan is the status/navigation index.

## Topics to check

1. Every agent wrapper has valid frontmatter and references an existing, correctly named role contract; role-only agents have discoverable wrappers. The Orchestrator wrapper hint accepts a ticket ID with starting/merge-target branch, or one or more Compliance check IDs in supplied order with a starting branch.
2. Orchestrator commands and preflight requirements match the actual Java gate and Gradle/Node project toolchain. Execution profiles route eligible tickets to the lightweight lane without a separate evaluation. Full-lane tickets retain independent evaluation. Recurring Compliance audits use the Auditor without independent evaluation. Shared lifecycle commands preserve these boundaries.
3. Plan ticket links, ticket locations, statuses, and check links resolve and use the defined status vocabulary.
   - Every one-off plan row has the same cells as its table header, including the trailing `Tokens` cell where the header has it, and role instructions that tell a role how to add a plan row name the current column set.
   - The `Specification` description cell is a navigation label, so a row is consistent when its link resolves and its title ID matches the row ID, and a description that differs from the current ticket heading is not a finding.
4. The ticket template requires bounded intent, measurable tests, project checks, manual verification when applicable, and exact additional scope-gate paths.
5. The commit-scope gate rejects undeclared paths and accepts only exact, supported ticket-declared paths outside its built-in allowlist.
6. Learner instructions and lesson template agree on run-specific paths, evidence, owning documents, and the no-proposals form.
7. Auditor check definitions and ledger fields agree with the Auditor role, including per-check run IDs, start timestamps, baselines, Compliance ledger fields, and Auditor ownership of fixes, ledger changes, and follow-ups.
8. One-off ticket IDs, types, locations, and statuses are consistent: Agent/Feature/Bug/Dev rows link to specifications whose title IDs match their row IDs; `done` specifications are in `tickets/done/`, and non-done specifications are in `tickets/`; canonical IDs are unique; Feature, Bug, Agent, and Dev requirements follow the documented primary-deliverable classification; and Compliance definitions remain recurring audits under `checks/` with their cadence and most-recent-run ledger rather than one-off tickets.
9. Retired ticket IDs are not reused for new work. Current plan rows use supported IDs. Historical run and lesson names remain unchanged. The plan does not require a retired-ID mapping.
10. Each role contract has a clear owner, purpose, authority boundary, inputs, outputs, and non-goals; responsibilities have no unexplained gaps or conflicting ownership.
11. Role-to-role handoffs identify the initiating role, receiving role, required artifact or evidence, and expected next action; human decisions, stopped work, and unresolved findings have an explicit owner and disposition.
12. Compliance audit batches agree on batch boundaries and branch lifecycle: one or more check IDs run in supplied order on one `compliance-<yyyymmdd-hhmm>` branch created from the cleanly preflighted starting branch and exact starting HEAD; a direct standalone Auditor run is a one-check batch; a separate request starts a new batch unless it explicitly continues a stopped batch; an unresolved compliance branch stops for disposition; per-check run IDs, timestamps, baselines, reports, and ledger rows remain distinct; branch checks precede run-folder creation or Auditor dispatch; existing branch names are not reused; and merge happens once into the recorded starting branch after every requested check completes. Findings do not block a completed batch from merging; branch creation or validation failure, an incomplete audit or required artifact or mechanical boundary check, an unresolved targeted correction under the retry limit, or a starting branch advanced before merge leaves the branch unmerged without reset, rebase, or overwrite. Audit merges follow the shared commit message contract.
13. Recurring Compliance audits never dispatch or require an independent Evaluator and create no evaluation artifacts, dispatch, verdict, or pass. An audit completes on the Auditor's normal `clean` or `findings` outcome when required artifacts, commits, and mechanical boundary checks are complete. Full-lane ticket evaluation remains independent.
14. Compliance audit ownership agrees: in an orchestrated batch the Orchestrator creates, tracks, verifies, and merges the compliance branch, while the Auditor commits fixes, the check's ledger change, and follow-up tickets and their plan rows on that branch and does not create or merge a branch; in a direct standalone run the Auditor creates and merges the one-check branch and records the starting branch, starting HEAD, compliance branch, and merge result in the report. Audits create no ticket branch and set no ticket status, and the Orchestrator never edits the Compliance ledger.
15. Compliance batch closeout evidence agrees: each check report and run log record the shared compliance branch, batch starting branch and SHA, per-check baseline, merge target, and merge SHA or `none`; later check logs link to the first log in the batch; the final merge result is in the last log; Orchestrator return fields report batch branch, starting branch and SHA, merge target, and merge SHA or `none`; per-check run folders and reports remain distinct; and authorized continuation on the same branch with a new linked run and fresh per-check timestamp and baseline is stated consistently.

## Finding and fix rules

- Broken references, contradictory role instructions, or a gate behavior that violates the documented exact-path policy are findings.
- Report unclear ownership, overlapping authority, missing handoffs, or workflow states with no accountable role as findings; do not resolve policy ambiguities by inference.
- Fix only unambiguous documentation defects. Changes to gate behavior or role workflow require an authorized ticket; do not alter active run history.

## Commands and verification

- Enumerate current files with `git ls-files` using the check's exclusions, and read working-tree state only for explicit in-scope paths with `git status --short -- <paths>`. Whole-worktree `git status` belongs only to the Orchestrator's preflight clean-tree check and is not an Auditor check in an orchestrated run.
- Start current-source searches from a `git ls-files` path list that excludes `harness/archive/**` as well as the check's excluded paths. If a search unintentionally reaches `harness/archive/`, report it as a limitation; it cannot support a finding.
- Run `java harness/gates/commit-scope.java` against temporary positive and negative path lists to verify declared and undeclared cases. Do not alter the worktree to stage test paths.
- Run `node --test harness/scripts/run-ticket.node-test.mjs harness/scripts/run-ticket-lifecycle.node-test.mjs harness/scripts/run-ticket-closeout.node-test.mjs harness/scripts/run-ticket-topics.node-test.mjs harness/scripts/run-ticket-gate-extensions.node-test.mjs harness/scripts/run-ticket-amendments.node-test.mjs harness/scripts/run-ticket-metadata.node-test.mjs harness/scripts/run-ticket-revision.node-test.mjs` to exercise shared lifecycle commands in temporary repositories.
- Record exact commands and outputs; do not inspect archived run content unless needed to resolve a specific finding.

## Report requirements

List each topic and its result, cite the affected paths, and state the exact positive and negative scope-gate cases exercised. Include a role interaction matrix with each role's owner, authority boundary, handoffs, and any overlap or unowned workflow state; mark unknown or unverified behavior explicitly. For the Compliance audit batch topics, verify that the Orchestrator core and selected audit procedure, Auditor and Evaluator contracts, Orchestrator wrapper, README, and this check agree on batch boundaries, branch ownership, merge conditions, stop and continuation handling, and the absence of a required audit evaluation. Confirm the wrapper hint accepts one or more check IDs and a starting branch. Report the checked closeout evidence fields: shared compliance branch, batch starting branch and SHA, per-check baseline, merge target, merge SHA or `none`, linked check run logs, distinct per-check run folders and reports, no ticket branch or ticket status change, and no evaluation artifacts. In the role interaction matrix, identify the owner and disposition for stopped or unmerged batches and confirm that only the Auditor edits the Compliance ledger.

## Cadence

Run after any agent, gate, ticket-template, or plan-workflow change and at least monthly. This includes changes to Compliance audit batch branch lifecycle, ownership, closeout evidence, or the no-Evaluator rule.
