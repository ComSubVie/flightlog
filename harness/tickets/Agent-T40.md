# Agent-T40. Allow exact handoff gate scope declaration

## Intent

The handoff gate needs a bounded follow-up for the Agent-T38 lesson, but `harness/gates/handoff-complete.java` is not currently declarable. Enable its exact declaration before that follow-up is dispatched; do not change the handoff gate itself.

## Scope and contract

- Update only `harness/gates/commit-scope.java`: add the exact path `harness/gates/handoff-complete.java` to the declarable-path set.
- Extend the existing self-test to prove the exact path is accepted only when declared and that a neighboring unsupported path remains rejected. Do not add a prefix allowance or modify other scope rules.
- This ticket is a prerequisite for [Agent-T43](Agent-T43.md), not an implementation or application of the lesson proposal. Prerequisites: None.

### Lesson provenance

- Prerequisite for `harness/lessons/lesson-Agent-T38-20261111-1527.md`, Proposal 1; the proposal itself is tracked by Agent-T43.

### Scope-gate allowances

- `harness/gates/commit-scope.java`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- `java harness/gates/commit-scope.java --self-test` passes, with fixtures for a declared exact handoff-gate path, its absence when undeclared, and a rejected neighboring path.
- Inspect the implementation diff to verify that no other path or scope rule is broadened.

Standard project checks:

- Harness-only changes require no application builds or project tests.
- For Markdown changes, inspect changed structure and run `git diff --check`.
- Before a commit containing Markdown, format the exact changed Markdown paths with `make -o install format-markdown FILES="<exact paths>"` from the repository root and rerun `git diff --check`.

## One-time manual verification

None.

## Acceptance criteria (the Evaluator judges)

- The exact handoff-gate path can be declared, but is rejected without that declaration; a neighboring path remains rejected.
- Only the exact declarable path and its self-test fixtures change. No role, handoff gate, application behavior, or lesson application status changes.
- Agent-T43 remains blocked until this ticket is accepted and merged to `main`.

## Optional: Specification changes

None.
