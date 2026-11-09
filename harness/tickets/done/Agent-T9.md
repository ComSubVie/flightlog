# Agent-T9. Align ticket verification criteria with available capabilities

## Intent

Two Agent-T6 implementation runs failed because the ticket required the Implementor to dispatch Learner and Ticket Author, but the Implementor session had no agent-dispatch tool. A later continuation succeeded after the ticket was rewritten to use role-contract review as its verification basis. Ticket Authors need to catch this mismatch before a ticket makes an unavailable verification action a blocker.

## Scope and contract

- Source: `harness/lessons/lesson-Agent-T6-20261109-1231.md`, Proposal 1. The prompting evidence is `harness/runs/Agent-T6-20261109-1101/run.md`, `harness/runs/Agent-T6-20261109-1113/run.md`, and the successful continuation `harness/runs/Agent-T6-20261109-1231/run.md`.
- Update `harness/roles/ticket-author.md` so ticket verification steps are checked for feasibility in the assigned role's documented tool/workflow context before authoring is complete.
- For agent-role or harness-contract changes, do not require dispatching another agent unless the dispatch capability is explicitly available to the assigned role. Where runtime dispatch is unavailable and the change is limited to role instructions, define direct source/contract review as the acceptance evidence and explicitly state that runtime behavior was not tested.
- Do not use this guidance to waive or replace behavior-facing automated or runtime tests when the ticket changes executable behavior and those tests can be run by the assigned role.
- Keep each ticket's acceptance criteria meaningful and observable. If verification depends on an unavailable tool, environment, or human action that cannot be handled by the stated review, identify the blocker as a named prerequisite or human-only verification rather than silently claiming success.
- Preserve the distinction between implementation requirements, automated checks, and manual verification in `harness/templates/ticket.md`; change the template only if the role contract alone cannot make this feasibility check clear and reusable.
- Do not modify completed tickets, past run evidence, application behavior, or agent wrapper permissions.
- Prerequisites or dependencies: None.

### Scope-gate allowances

- `harness/roles/ticket-author.md`
- `harness/templates/ticket.md`
- `harness/plan.md`
- `harness/tickets/Agent-T9.md`
- `harness/tickets/done/Agent-T9.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Review the Ticket Author contract and verify it requires checking that ticket verification actions are feasible for the assigned role and available workflow tools before finalizing a ticket.
- Review the resulting guidance against two cases: an agent-contract-only change with no agent-dispatch capability must allow direct role-contract review and explicitly disclaim runtime verification; a behavior change with executable tests available must retain those tests as required acceptance checks.
- Verify unavailable tools, environments, or human-only steps are identified explicitly rather than converted to unperformed pass criteria or silent fallbacks.
- Confirm the guidance does not authorize dispatching agents beyond existing role permissions, weaken the Orchestrator's independent gates, or alter existing accepted tickets and run evidence.

Standard project checks:

- Harness-only role/documentation changes: no application builds, tests, Checkstyle, or API generation are required.
- For Markdown changes, inspect changed structure and run `git diff --check`.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; format the exact changed Markdown paths with `make -o install format-markdown FILES="<paths>"` from the repository root and run `git diff --check`.

## One-time manual verification

- Implementor-performed: walk through the two verification cases above using the final Ticket Author instructions and confirm the authored acceptance criteria distinguish role-contract review from runtime behavior checks.
- Human-only verification: None.

## Acceptance criteria (the Evaluator judges)

- Ticket Author guidance prevents acceptance criteria from requiring role dispatch that is unavailable to the assigned Implementor.
- Role-contract-only changes may be accepted through direct contract review with runtime limitations stated truthfully, while behavior-facing tests are not waived by this rule.
- Unavailable prerequisites and human verification are explicit; no role permission, past evidence, completed ticket, or application behavior changes.

## Optional: Specification changes

None.
