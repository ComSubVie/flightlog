# Agent-T71. Fix stale preflight dispatch-guidance self-test

Draft from Compliance-03-20261214-2225: needs Ticket Author refinement before implementation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Intent

`java harness/gates/preflight.java --self-test` fails because its dispatch-guidance fixture still expects four Orchestrator phrases in the core `harness/roles/orchestrator.md`. Agent-T70 moved those rules into the selected conditional procedures, where the text still exists. The documented preflight self-test must pass against the current split contract.

### Source

Source: Compliance-03-20261214-2225, report `## Findings` entry 2, at revision `31d7f4c945085f3c001568c409b8c4f250dea537`: `java harness/gates/preflight.java --self-test` exited 1 with `FAIL: dispatch-guidance missing: defer its full probe until the authorized extension`, `FAIL: dispatch-guidance missing: normal handoff-completeness and pass-only scope checks`, `FAIL: dispatch-guidance missing: Start the child from the resulting parent ticket-branch HEAD`, `FAIL: dispatch-guidance missing: Resume the parent only after the child merge succeeds`, and `FAIL: 4 preflight assertion(s)`; `harness/gates/PreflightTest.java:797-815` reads `harness/roles/orchestrator.md` and requires those phrases, while the phrases live in `harness/roles/procedures/orchestrator/gate-exceptions.md:7`, `harness/roles/procedures/orchestrator/gate-exceptions.md:9`, `harness/roles/procedures/orchestrator/blocking-child.md:17`, and `harness/roles/procedures/orchestrator/blocking-child.md:21`.

## Scope and contract

- Update `harness/gates/PreflightTest.java` so `testDispatchGuidance` checks each required dispatch phrase in its current owning document under the split Orchestrator contract. Keep all four phrase assertions and the existing core guidance assertions.
- Keep every other preflight self-test scenario and every orchestrator role rule unchanged. Do not drop a phrase check, rewrite the role text to satisfy the old test, or change preflight gate behavior.
- If an owning document for a phrase is unclear or a phrase is missing from the current contract, stop and report the conflict instead of weakening the fixture.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T71.md`
- `harness/tickets/done/Agent-T71.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/gates/PreflightTest.java`

## Mechanical checks

Durable automated tests:

- `java harness/gates/preflight.java --self-test` exits 0 and prints `OK: 14 named preflight scenario groups`, including the `dispatch-guidance` scenario.
- `java harness/gates/commit-scope.java --self-test` still exits 0.

Standard project checks (retain only those that apply):

- Harness-only change: no backend or frontend application build or test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Confirm each of the four cited phrases still appears in the owning procedure file and that the updated test still fails if any required phrase is absent.
- Confirm the preflight self-test passes and no other PreflightTest scenario changed.

## Acceptance criteria

- `java harness/gates/preflight.java --self-test` exits 0 and the dispatch-guidance scenario passes.
- The fixture still requires all four moved phrases in their current owning documents, and the existing core Orchestrator guidance checks remain.
- No Orchestrator role rule, preflight behavior, or unrelated self-test scenario changes.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
