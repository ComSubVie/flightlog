# Agent-T3. Define ticket types and migrate existing ticket IDs

## Intent

The harness supports Agent and Dev naming and recurring Compliance checks, but application work still uses undifferentiated `FL-T` IDs. Establish five explicit types so authors, implementors, reviewers, and auditors distinguish application features, defect fixes, harness changes, development infrastructure, and recurring audits. Migrate existing open and completed specifications without changing their requirements, status, or historical evidence.

## Scope and contract

### Types and IDs

- Define `Agent-T<n>` for changes to agent wrappers, role contracts, dispatch, gates that govern agent workflow, or the agent harness.
- Define `Feature-T<n>` for new application features or functionality.
- Define `Bug-T<n>` for correcting defects in existing application behavior or its API contract, including missing or inaccurate generated API documentation.
- Define `Dev-T<n>` for development infrastructure and tooling changes, including build systems, containers, local environments, verification tooling, and developer documentation. Do not reclassify an application contract defect as Dev merely because its fix changes annotations or generated types.
- Retain `Compliance-<nn>` for recurring audit definitions under `harness/checks/`, with cadence and the existing most-recent-run ledger. Compliance is a supported work type but retains its Auditor lifecycle, not the one-off implementation ticket lifecycle.
- Document classification by primary deliverable. Audit findings create a separate Agent, Feature, Bug, or Dev ticket as appropriate; they do not turn the recurring audit into a one-off repair ticket. Split genuinely independent deliverables rather than selecting a misleading type.
- Allocate one-off IDs as the next unused positive integer within each type, considering both open and done specifications. Never reuse IDs or silently overwrite an existing destination. Retain existing Agent and Compliance identifiers.

### Migration

Perform the following exact migration in the implementation deliverable, updating filenames, title IDs, and current plan rows while preserving all other specification content and statuses:

| Existing ID and path | New ID and path | Status |
| --- | --- | --- |
| `FL-T1`, `harness/tickets/done/FL-T1.md` | `Feature-T1`, `harness/tickets/done/Feature-T1.md` | done |
| `FL-T2`, `harness/tickets/done/FL-T2.md` | `Feature-T2`, `harness/tickets/done/Feature-T2.md` | done |
| `FL-T3`, `harness/tickets/FL-T3.md` | `Bug-T1`, `harness/tickets/Bug-T1.md` | to-do |
| `FL-T4`, `harness/tickets/FL-T4.md` | `Bug-T2`, `harness/tickets/Bug-T2.md` | to-do |
| `FL-T5`, `harness/tickets/FL-T5.md` | `Bug-T3`, `harness/tickets/Bug-T3.md` | to-do |
| `FL-T6`, `harness/tickets/FL-T6.md` | `Bug-T4`, `harness/tickets/Bug-T4.md` | to-do |
| `FL-T7`, `harness/tickets/FL-T7.md` | `Bug-T5`, `harness/tickets/Bug-T5.md` | to-do |

- Add a permanent legacy-to-canonical ID/path mapping to `harness/plan.md`. This is navigation metadata, not duplicated ticket requirements. Retired IDs must not be allocated to new work. Current rows and links use canonical IDs; legacy references resolve through the mapping.
- Do not rename or edit historical files under `harness/runs/` or `harness/lessons/`, rewrite Git history, or change the IDs inside historical evidence. The new mapping must make the existing FL run/lesson IDs traceable to their canonical specifications.
- Teach Orchestrator and Learner resolution to use the explicit mapping when given a retired ID. New implementation runs use canonical IDs; Learner analysis of a supplied historical run retains that run's exact basename and lesson suffix and resolves only its specification through the map. No guessing by title or numeric suffix.
- Preserve done specifications in `tickets/done/` and open specifications in `tickets/`. This migration is not acceptance of any open ticket. Agent-T3 itself follows the existing accepted-closeout procedure.
- If any migration source, expected status, or destination conflicts with current repository state, report the conflict before moving that ticket; do not overwrite, drop a specification, or silently reclassify it.

### Owning surfaces and exclusions

- Update `harness/plan.md`, `harness/roles/ticket-author.md`, and `harness/templates/ticket.md` with consistent type selection, ID allocation, locations, and lifecycle guidance. Require Feature tickets to identify the added behavior, Bug tickets to identify the defect and regression verification, Agent/Dev tickets to identify affected workflow/tooling, and Compliance definitions to retain cadence, inspection scope, and evidence requirements.
- Correct `harness/roles/implementor.md` to resolve a ticket through its linked specification rather than searching for an obsolete inline plan heading. Keep implementation and evaluation procedures applicable to all four one-off types, with project checks determined by changed surfaces, not the prefix.
- Update `harness/roles/orchestrator.md`, `harness/roles/learner.md`, and `harness/roles/auditor.md` only for type-aware resolution, compatibility, and audit follow-up classification. Preserve preflight, exact scope gates, acceptance, archival/recovery, and historical evidence rules.
- Extend `harness/checks/Compliance-03.md` to inspect type/ID/location/status consistency, the migration mapping, and the distinction between recurring audits and one-off tickets. Do not mark any compliance check run or update its last-run result during implementation.
- Extend `harness/gates/commit-scope.java` only with the exact additional paths below that are not already supported. Deleted source paths and added destination paths must both pass when declared. Do not add directory-prefix allowances or unconditional permission for all harness files.
- No application, API, generated-contract, build-manifest, container, or agent-wrapper changes are required. Do not introduce a new ticket system, scheduler, linter, dependency, or separate workflow per one-off type.
- Prerequisites: Agent-T1 and Agent-T2 are done.

### Scope-gate allowances

The same implementation commit must make these exact paths supported when declared; existing support may be reused:

- `harness/plan.md`
- `harness/roles/ticket-author.md`
- `harness/roles/implementor.md`
- `harness/roles/orchestrator.md`
- `harness/roles/learner.md`
- `harness/roles/auditor.md`
- `harness/templates/ticket.md`
- `harness/checks/Compliance-03.md`
- `harness/tickets/done/FL-T1.md`
- `harness/tickets/done/FL-T2.md`
- `harness/tickets/done/Feature-T1.md`
- `harness/tickets/done/Feature-T2.md`
- `harness/tickets/FL-T3.md`
- `harness/tickets/FL-T4.md`
- `harness/tickets/FL-T5.md`
- `harness/tickets/FL-T6.md`
- `harness/tickets/FL-T7.md`
- `harness/tickets/Bug-T1.md`
- `harness/tickets/Bug-T2.md`
- `harness/tickets/Bug-T3.md`
- `harness/tickets/Bug-T4.md`
- `harness/tickets/Bug-T5.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None; this is a documentation/workflow migration with no executable dispatch system to test. Record and rerun the repository assertions and disposable gate fixtures below; do not claim they exercise autonomous agent behavior.

Standard project checks:

- Documentation and harness-only changes: no application builds, tests, or API generation are required.
- Before committing Markdown, confirm `frontend/node_modules/.bin/prettier` exists, run `make -o install format-markdown FILES="<exact changed repo-relative Markdown paths>"`, and run `git diff --check`. Exclude historical run/lesson artifacts.
- Compare each migrated specification with its pre-migration version: after replacing only its title ID, contents must match. Assert all seven old paths are absent, all seven new paths exist, and all migrated plan rows have the expected canonical ID, path, and unchanged status.
- Check every current plan ticket/check link resolves, canonical IDs are unique, all five type definitions are documented consistently, and the complete seven-entry legacy mapping resolves to the canonical specifications.
- Assert Agent IDs, Compliance definition IDs/paths and last-run ledger values are unchanged. Review the exact implementation changed-path list to confirm no historical run/lesson, application, generated, or container file changed.
- Run `java harness/gates/commit-scope.java` with disposable path lists outside the worktree: each additional exact path passes individually when declared and fails without its declaration; unsupported allowances, an unrelated path, and a child path under a declared file fail. Existing source-prefix and pre-existing declared-path cases still pass.

## One-time manual verification

- Implementor and Evaluator can perform all checks without a human. Walk through classifying an agent contract change, a new application feature, an application bug, a container/build change, and a monthly audit; expect Agent, Feature, Bug, Dev, and Compliance respectively. Verify an API-schema defect remains Bug and an audit finding creates a separate repair ticket.
- Walk through ID allocation against open/done fixtures: after this migration the next unused Feature ID is `Feature-T3` and Bug ID is `Bug-T6`; a collision must not overwrite a file. Verify Dev allocation considers both open and done fixtures rather than assuming none exist.
- Resolve each retired FL ID through the mapping. Verify canonical new-run naming and unchanged historical run/lesson naming. A historical `FL-T1` run must resolve to `Feature-T1` without changing that run's folder or reading unrelated runs.
- Walk through accepted, failed, stopped, and awaiting-human closeout for each one-off type; only accepted specifications move to done. Verify repeated Compliance runs keep their definition active and update only their audit ledger according to the existing Auditor procedure.

## Acceptance criteria (the Evaluator judges)

- The five types, naming conventions, owners, and classification rules are explicit and consistent across the owning documents.
- All seven FL specifications are migrated to the exact Feature/Bug IDs above with requirements and statuses preserved; Agent and Compliance IDs remain unchanged.
- Current navigation uses canonical links, and legacy IDs remain traceable without modifying historical evidence.
- All one-off types retain the existing implementation/evaluation/closeout workflow; recurring Compliance definitions retain cadence and audit semantics.
- Scope-gate allowances remain exact and conditional; all applicable checks pass, with no unrelated changes.

## Optional: Specification changes

None. Product/API/UI requirements are unchanged.
