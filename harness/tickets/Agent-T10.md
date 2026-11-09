# Agent-T10. Check project rules before choosing an implementation

## Intent

Bug-T7's first implementation passed its local checks but used a name-based OpenAPI customizer that conflicted with the approved backend specifications; the Evaluator required a revision to annotation-driven requiredness. The Implementor role should make it less likely that an otherwise avoidable design conflict reaches evaluation.

## Scope and contract

- Source: `harness/lessons/lesson-Bug-T7-20261109-0931.md`, Proposal 1. The prompting evidence is `harness/runs/Bug-T7-20261109-0931/verdict-1.md` and `harness/runs/Bug-T7-20261109-0931/log.md`.
- Update `harness/roles/implementor.md` to require reading the approved specifications and development guidelines relevant to the ticket's changed surfaces before selecting an implementation approach, and checking the approach against their applicable requirements.
- If an applicable rule is ambiguous or conflicts with the ticket, require the Implementor to pause and report the specific conflict before coding rather than silently selecting an incompatible approach.
- Keep the check scoped to relevant documents; do not require reading unrelated specifications or guidelines.
- Do not change ticket scope or requirements, implementation/evaluation independence, role permissions, application behavior, completed ticket specifications, or historical run evidence.
- Prerequisites or dependencies: None.

### Scope-gate allowances

- `harness/roles/implementor.md`
- `harness/plan.md`
- `harness/tickets/Agent-T10.md`
- `harness/tickets/done/Agent-T10.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Review the Implementor contract and verify it requires consulting relevant approved specifications and development guidelines before choosing an implementation approach.
- Use Bug-T7's API-contract scenario as a contract-review case: relevant backend API and development guidance must be consulted, and annotation-driven contract requirements must rule out a name-based customizer.
- Verify unrelated-document reading is not required and that an ambiguity or conflict causes a specific pause/report before coding.
- Confirm the change does not weaken ticket acceptance checks, independent evaluation, or existing role permissions.

Standard project checks:

- Harness-only role/documentation changes: no application builds, tests, Checkstyle, or API generation are required.
- For Markdown changes, inspect changed structure and run `git diff --check`.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; format the exact changed Markdown paths with `make -o install format-markdown FILES="<paths>"` from the repository root and run `git diff --check`.

## One-time manual verification

- Implementor-performed: apply the revised instructions to the Bug-T7 example and confirm the applicable backend contract guidance is consulted before choosing an approach, while unrelated specifications are not required.
- Human-only verification: None.

## Acceptance criteria (the Evaluator judges)

- The Implementor contract directs the role to check relevant approved project specifications and development guidelines before choosing how to implement a ticket.
- Ambiguous or conflicting requirements are reported before coding; no incompatible approach is silently chosen.
- Existing ticket scope, evaluation independence, permissions, application behavior, and historical records remain unchanged.

## Optional: Specification changes

None.
