# Agent-T6. Create follow-up tickets automatically from Learner proposals

## Intent

The Learner currently writes a lesson with actionable proposals marked pending and returns the lesson path, leaving someone to manually turn each proposal into a ticket and update its Application Status. This loses the connection between lessons and follow-up work and can leave proposals untracked.

## Scope and contract

- After writing a lesson with one or more actionable proposals, automatically create one bounded follow-up ticket per proposal and add each ticket to `harness/plan.md`. The user must not need to invoke Ticket Author separately.
- Use the Ticket Author role contract to refine each proposal into an evaluable ticket, preserving its evidence, intended owner, and limits. Classify each ticket by its actual primary deliverable and allocate the next unused canonical ID without overwriting existing tickets.
- Update the same lesson's `## Application Status` after each ticket is successfully created, recording the proposal number, canonical ticket ID, and a relative link to its open specification. A ticketed proposal is tracked, not applied; do not mark it applied merely because a ticket exists.
- Ensure every proposal receives a corresponding status entry. If ticket creation fails or requires a human decision, retain the proposal as unresolved, record the failure or decision needed in Application Status, and report it explicitly; never claim that a ticket was created when it was not.
- Lessons with `## No proposals` create no ticket and retain `no application required`.
- Make retries safe: detect tickets already linked from the lesson and the plan before creating another, and resume only the missing ticket/status work without reusing IDs or producing duplicate specifications.
- Preserve the Learner's evidence requirements, archive resolution behavior, lesson format, and prohibition on changing the prompting run or completed ticket. Do not implement proposed application changes.
- The Implementor updates and reviews the Learner and, if needed, Ticket Author role files to encode this workflow. Treat those role-contract updates as the implementation; do not dispatch the Learner or Ticket Author, or any other agent, to verify their behavior.
- Do not update Implementor permissions or wrappers to enable agent dispatch for this ticket.
- When a Learner workflow later processes a lesson, return the exact lesson path, each created ticket ID/path, and any unresolved proposal or authoring error; do not report only a proposal count.
- Prerequisites or dependencies: None.

### Scope-gate allowances

- `harness/roles/learner.md`
- `harness/roles/ticket-author.md`
- `harness/roles/orchestrator.md`
- `harness/plan.md`
- `harness/tickets/Agent-T6.md`
- `harness/tickets/done/Agent-T6.md`

## Mechanical checks (the Evaluator re-runs)

Role-contract review:

- Review the Learner role contract and verify it explicitly describes one ticket per actionable proposal, the no-proposal case, a per-proposal Application Status update, unresolved failures or human decisions, and safe resume behavior.
- Review the Ticket Author role contract and verify the Learner is instructed to follow it for refinement, canonical classification and ID allocation across open and completed tickets, destination collision handling, and a valid plan row.
- Verify the lesson's Application Status wording distinguishes a linked follow-up ticket from verified application; confirm the role instructions do not require or authorize another agent dispatch to validate this workflow.
- Review changed files and the diff to confirm prompting run evidence, archived lessons, completed ticket specifications, and application code are outside the implementation scope.

Standard project checks:

- Harness-only agent and documentation changes: no application builds, tests, Checkstyle, or API generation are required.
- Do not dispatch other agents or claim that role behavior was runtime-tested. The acceptance basis is review of the updated role-contract instructions and their consistency with existing ticket, lesson, and plan conventions.
- For Markdown changes, inspect changed structure and run `git diff --check`.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; format the exact changed Markdown paths with `make -o install format-markdown FILES="<paths>"` from the repository root and run `git diff --check`.

## One-time manual verification

- Implementor-performed: inspect the edited Learner and Ticket Author role instructions and verify they consistently describe how sourced proposals become tickets and how Application Status is updated. Accept the role-file changes as the implementation; do not dispatch another agent or claim an end-to-end agent run.
- Human-only verification: None.

## Acceptance criteria (the Evaluator judges)

- The Learner role instructions prescribe automatic creation of a Ticket-Author-refined, correctly classified, linked follow-up ticket and a matching Application Status entry for each actionable proposal.
- The Learner and Ticket Author role instructions clearly prescribe the workflow and resulting artifacts; acceptance is based on the role-file changes and does not require runtime agent execution.
- The role instructions account for each proposal, preserve the no-proposal disposition, and leave ticket-authoring failures explicitly unresolved.
- The role instructions require safe resumption without duplicate tickets or overwriting existing work.
- No application change is implemented by Learner or Ticket Author, and historical run evidence and completed ticket specifications remain unchanged.

## Optional: Specification changes

None.
