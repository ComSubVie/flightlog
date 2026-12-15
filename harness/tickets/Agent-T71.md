# Agent-T71. Fix stale preflight dispatch-guidance self-test

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Intent

`java harness/gates/preflight.java --self-test` fails because its dispatch-guidance fixture still expects four Orchestrator phrases in the core `harness/roles/orchestrator.md`. Agent-T70 moved those rules into the selected conditional procedures, where the text still exists. The documented preflight self-test must pass against the current split contract.

### Source

Source: Compliance-03-20261214-2225, report `## Findings` entry 2, at revision `31d7f4c945085f3c001568c409b8c4f250dea537`: `java harness/gates/preflight.java --self-test` exited 1 with `FAIL: dispatch-guidance missing: defer its full probe until the authorized extension`, `FAIL: dispatch-guidance missing: normal handoff-completeness and pass-only scope checks`, `FAIL: dispatch-guidance missing: Start the child from the resulting parent ticket-branch HEAD`, `FAIL: dispatch-guidance missing: Resume the parent only after the child merge succeeds`, and `FAIL: 4 preflight assertion(s)`; `harness/gates/PreflightTest.java:797-815` reads `harness/roles/orchestrator.md` and requires those phrases, while the phrases live in `harness/roles/procedures/orchestrator/gate-exceptions.md:7`, `harness/roles/procedures/orchestrator/gate-exceptions.md:9`, `harness/roles/procedures/orchestrator/blocking-child.md:17`, and `harness/roles/procedures/orchestrator/blocking-child.md:21`.

## Scope and contract

- Update only `harness/gates/PreflightTest.java`. In `testDispatchGuidance`, check each required dispatch phrase in the document that owns it under the split Orchestrator contract.
- Keep the seven existing core guidance checks against `harness/roles/orchestrator.md`: `java harness/gates/preflight.java <expected-branch>`, the two-part `java harness/gates/preflight.java --active-ticket <ticket-id> --expected-branch <ticket-id>` entry, `initial preflights, branch creation or switching, new runs, and continuations`, `after the Orchestrator has independently attributed pending state`, `does not prove authorship`, `unattributed or ambiguous state`, and `Ticket-assigned gate extensions`. Keep `Ticket-assigned gate extensions` checked in the core document even though `gate-exceptions.md` also mentions it.
- Check the two moved gate-extension phrases against `harness/roles/procedures/orchestrator/gate-exceptions.md`: `defer its full probe until the authorized extension` and `normal handoff-completeness and pass-only scope checks`. Check the two moved blocking-child phrases against `harness/roles/procedures/orchestrator/blocking-child.md`: `Start the child from the resulting parent ticket-branch HEAD` and `Resume the parent only after the child merge succeeds`.
- Keep the existing positive fixture check for the documented active-ticket preflight invocation and keep all 11 phrase assertions. Do not drop a phrase check, rewrite the role text to satisfy the old test, change preflight gate behavior, or change any other preflight self-test scenario or Orchestrator role rule.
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

- `harness/gates/PreflightTest.java` (exact path already supported by the current scope gate; no gate extension is assigned).

## Mechanical checks

Durable automated tests:

- `dispatch-guidance` scenario in `PreflightTest.testDispatchGuidance`: runs the public preflight command with the documented `--active-ticket <ticket-id> --expected-branch <ticket-id>` invocation, then requires the seven core phrases in `harness/roles/orchestrator.md`, the two gate-extension phrases in `harness/roles/procedures/orchestrator/gate-exceptions.md`, and the two blocking-child phrases in `harness/roles/procedures/orchestrator/blocking-child.md`. Assert it prints `PASS: dispatch-guidance`; a missing phrase prints `FAIL: dispatch-guidance missing: <phrase>` and fails the command.
- `java harness/gates/preflight.java --self-test` exits 0 and prints `OK: 14 named preflight scenario groups`, including all 14 existing scenario pass lines.
- `java harness/gates/commit-scope.java --self-test` exits 0 (unchanged).

Standard project checks (retain only those that apply):

- Harness-only change: no backend or frontend application build or test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Implementor-performable source review of the `PreflightTest.java` diff: confirm each of the 11 phrases is checked against its owning document, the positive active-invocation check remains, and the failure branch still prints each missing phrase and increments the failure count. Confirm no role document changed and no other preflight scenario changed. No human-only acceptance is required.

## Acceptance criteria

- `java harness/gates/preflight.java --self-test` exits 0, prints `OK: 14 named preflight scenario groups`, and the `dispatch-guidance` scenario passes.
- `testDispatchGuidance` still requires all four moved phrases in their current owning documents and all seven existing core Orchestrator guidance assertions; the documented active-invocation check remains.
- `java harness/gates/commit-scope.java --self-test` exits 0.
- No Orchestrator role rule, preflight behavior, unrelated self-test scenario, or outside-scope file changes. Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
