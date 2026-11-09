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
- Give the Implementor the narrowly scoped ability to dispatch the Learner and Ticket Author roles for Agent-T6 verification. Update the Implementor role contract and wrapper/tool access only as needed to enable these test dispatches; this does not authorize dispatching them for unrelated implementation work.
- Exercise the actual Learner and Ticket Author contracts against disposable fixtures isolated from active lessons, run evidence, production ticket IDs, and the real plan. Test dispatches must not alter real project records; use temporary copies or a fixture workspace, and clean it up after verification. Do not simulate role results and present them as actual dispatch evidence.
- Return the exact lesson path, each created ticket ID/path, and any unresolved proposal or authoring error; do not report only a proposal count.
- Prerequisite: Agent-T5 accepted, so valid new Agent ticket paths can be declared under the refactored commit-scope policy.

### Scope-gate allowances

- `harness/roles/learner.md`
- `harness/roles/ticket-author.md`
- `harness/roles/orchestrator.md`
- `harness/roles/implementor.md`
- `.github/agents/implementor.agent.md`
- `harness/plan.md`
- `harness/tickets/Agent-T6.md`
- `harness/tickets/done/Agent-T6.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Exercise a lesson with one proposal and verify exactly one correctly classified open ticket is created, a canonical plan row links to it, and its Application Status contains the matching ticket ID and link without claiming application.
- Exercise a lesson with multiple proposals and verify each proposal has a corresponding follow-up ticket and status entry; independent proposals remain independently traceable.
- Exercise `## No proposals` and verify no ticket is created and the no-application-required status remains intact.
- Dispatch the actual Learner and Ticket Author against isolated fixtures for one-proposal and multiple-proposal lessons; verify created ticket contents, plan rows, and lesson Application Status follow the contracts.
- Dispatch Ticket Author with ambiguous/insufficient proposal context and verify it requests clarification or reports the blocker, with no fabricated successful ticket or Application Status.
- Verify the Implementor's test-only dispatch permission does not permit unrelated implementation dispatches or edits to real user lessons, archived evidence, or application code.
- Repeat or resume a lesson after one ticket was created; verify no duplicate ID, specification, or plan row is produced and only incomplete proposals are processed.
- Verify ID allocation checks both open and completed specifications, malformed or occupied destinations are rejected, and ticket links resolve relative to the lesson.
- Confirm prompting run evidence, completed tickets, and any proposed application code are unchanged.

Standard project checks:

- Harness-only agent and documentation changes: no application builds, tests, Checkstyle, or API generation are required.
- Run disposable-fixture cases for one proposal, multiple proposals, no proposals, Ticket Author ambiguity/failure, and retry; retain the exact fixture inputs and actual role-dispatch outputs.
- For Markdown changes, inspect changed structure and run `git diff --check`.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; format the exact changed Markdown paths with `make -o install format-markdown FILES="<paths>"` from the repository root and run `git diff --check`.

## One-time manual verification

- Implementor-performed: dispatch the actual Learner and Ticket Author against disposable completed-run and lesson fixtures. Verify the full lesson-to-ticket-to-plan flow without changing any real completed run, active lesson, ticket ID allocation, or plan entry. Inspect the ticket evidence and ensure the proposal is described as ticketed, not applied.
- Human-only verification: None.

## Acceptance criteria (the Evaluator judges)

- A Learner proposal automatically results in a Ticket-Author-refined, correctly classified, linked follow-up ticket and a matching Application Status entry.
- The Implementor can dispatch the Learner and Ticket Author for scoped verification, and the permission is limited to disposable Agent-T6 tests rather than unrelated work.
- Every proposal is accounted for; no-proposal lessons remain unchanged, and ticket-authoring failures remain explicit and unresolved.
- Repeated processing is safe and does not create duplicate tickets or overwrite existing work.
- No application change is implemented by Learner or Ticket Author, and historical run evidence and completed ticket specifications remain unchanged.

## Optional: Specification changes

None.
