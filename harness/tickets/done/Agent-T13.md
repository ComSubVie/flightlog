# Agent-T13. Separate durable tests from run evidence in ticket specifications

## Intent

Tickets that require new repeatable verification tooling can blur the boundary between reusable test code and run-specific reports or manifests. That ambiguity can put durable tests only in local run records or bring those records into scope-gated implementation commits.

## Scope and contract

- Source: `harness/lessons/lesson-Agent-T7-20261109-1408.md`, Proposal 1. The prompting evidence is `harness/runs/Agent-T7-20261109-1257/implementor-handoff.md`, `harness/runs/Agent-T7-20261109-1303/log.md`, `harness/runs/Agent-T7-20261109-1306/log.md`, `harness/runs/Agent-T7-20261109-1312/log.md`, `harness/runs/Agent-T7-20261109-1312/evaluator-verdict-1.md`, and `harness/runs/Agent-T7-20261109-1408/evaluation-1.md`.
- Update `harness/templates/ticket.md` to require tickets that add or rely on repeatable verification tooling to distinguish reusable test code from per-run reports, manifests, logs, and other evidence.
- Require these tickets to name exact repository paths for new reusable test deliverables and list exact additional paths in `Scope-gate allowances` when they are not covered by the gate's built-in allowlist. Specify that run-specific outputs and evidence belong in the active run folder and are not implementation-commit paths.
- Keep the guidance conditional on tickets that need repeatable tooling. Do not prescribe a universal fixture location, broaden commit-scope allowances, change run-record ownership, or require unrelated tooling.
- Source proposal: `harness/lessons/lesson-Agent-T7-20261109-1408.md`, Proposal 1.
- Prerequisites or dependencies: None.

### Scope-gate allowances

- `harness/templates/ticket.md`
- `harness/plan.md`
- `harness/tickets/Agent-T13.md`
- `harness/tickets/done/Agent-T13.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None. This is a ticket-template-only guidance change; do not add scripts or test tooling.
- Review the template against a ticket that adds a reusable fixture runner: it must ask for the runner's exact repository path and its scope-gate allowance if needed, while treating generated reports and manifests as per-run evidence.
- Review the template against a ticket that uses existing test tooling only: it must not require adding a fixture path or treating ordinary test output as a committed deliverable.
- Confirm the guidance does not broaden gate declarations, mandate a single fixture location, or change which run records are committed or retained.

Standard project checks:

- Harness-only template changes: no application builds, tests, Checkstyle, or API generation are required.
- For Markdown changes, inspect changed structure and run `git diff --check`.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; format the exact changed Markdown paths with `make -o install format-markdown FILES="<paths>"` from the repository root and run `git diff --check`.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- The ticket template distinguishes reusable verification code, which is a repository deliverable, from per-run reports, manifests, logs, and evidence, which remain run records.
- Tickets adding reusable tooling name its exact repository path and declare exact additional scope-gate paths when necessary.
- The guidance is conditional and does not broaden scope-gate policy, prescribe a universal fixture location, or alter run-evidence handling.
- No application behavior, agent permissions, or unrelated ticket requirements change.

## Optional: Specification changes

None.
