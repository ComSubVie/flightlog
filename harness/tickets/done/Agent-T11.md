# Agent-T11. Specify caller identities in authorization tests

## Intent

Bug-T8's first evaluation found that the successful `GET /api/pilots` test used an admin, so it did not prove that an authenticated non-admin could access an operation whose rule requires authentication but no role restriction. The ticket called for an authenticated success but did not make the positive caller's role explicit.

## Scope and contract

- Source: `harness/lessons/lesson-Bug-T8-20261109-0958.md`, Proposal 1. The prompting evidence is `harness/runs/Bug-T8-20261109-0958/verdict-1.md` and `harness/runs/Bug-T8-20261109-0958/handoff-2.md`.
- Update `harness/templates/ticket.md` so API authorization test requirements name the caller identities or roles needed to distinguish allowed from denied access.
- When access requires authentication but has no role restriction, require a successful authenticated non-admin test. Where role or resource rules apply, require relevant allowed and denied caller cases that exercise those rules.
- Keep guidance limited to authorization behavior affected by a ticket; do not require unrelated caller roles or prescribe application implementation.
- Do not alter application behavior, completed ticket specifications, historical run evidence, or role permissions.
- Prerequisites or dependencies: None.

### Scope-gate allowances

- `harness/templates/ticket.md`
- `harness/plan.md`
- `harness/tickets/Agent-T11.md`
- `harness/tickets/done/Agent-T11.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Review the revised template against an authentication-only operation: its positive HTTP assertion must identify an authenticated non-admin caller.
- Review it against role-restricted and resource-authorized operations: required allowed/denied test identities must correspond to those rules, rather than relying on an admin-only success or unspecified authenticated caller.
- Confirm the guidance remains conditional on the ticket's authorization behavior and does not add unrelated test requirements or alter authorization policy.

Standard project checks:

- Harness-only template changes: no application builds, tests, Checkstyle, or API generation are required.
- For Markdown changes, inspect changed structure and run `git diff --check`.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; format the exact changed Markdown paths with `make -o install format-markdown FILES="<paths>"` from the repository root and run `git diff --check`.

## One-time manual verification

- Implementor-performed: use Bug-T8's pilot-list case and one role-restricted or resource-authorized case to confirm the revised template asks for caller identities that distinguish allowed from denied access.
- Human-only verification: None.

## Acceptance criteria (the Evaluator judges)

- API authorization ticket guidance requires caller identities or roles sufficient to prove the allowed and denied cases relevant to the access rules.
- An authentication-only operation's success case uses an authenticated non-admin; role/resource-restricted cases name callers that exercise the relevant rules.
- The change does not prescribe unrelated tests or alter application behavior, role permissions, or existing ticket/run evidence.

## Optional: Specification changes

None.
