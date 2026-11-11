# Agent-T43. Reject placeholder Implementor handoffs in the completeness gate

## Intent

The handoff-completeness gate accepted an Implementor note whose required sections contained only in-progress or placeholder text. The prompting artifacts are `harness/runs/Agent-T38-20261111-1522/run.log` and `harness/runs/Agent-T38-20261111-1522/evidence/terminal-checks.md`; they record the gate's successful exit, the placeholder contents, and that implementation and verification had not occurred. The Orchestrator correctly stopped the failed run, but the passing gate result did not distinguish required headings from a complete handoff.

## Scope and contract

- Update only `harness/gates/handoff-complete.java`. Retain the required headings and add deterministic rejection of empty or clearly placeholder-only section content, including the prompting run's “In progress: ... no changes yet,” “Nothing yet,” and “Pending” content. Keep this check structural: it must not judge whether reported work, tests, or other claims are true. Preserve acceptance of substantive completed handoffs and truthful final failure handoffs that explain what was not done and why.
- Add a durable `--self-test` mode to the handoff gate for positive and negative fixtures. Keep the tests bounded to required headings and placeholder-only content; do not require semantic review or add a new test framework.
- Do not modify role contracts, historical run records or evidence, application behavior, other gate declarations, or unrelated files. Runtime agent behavior is not in scope.
- The source lesson's Proposal 1 must remain `tracked, not applied` until an independent passing evaluation verifies the current gate behavior; verify both the ticket and owning-gate links resolve before any application status changes. Prerequisite: [Agent-T40](Agent-T40.md) must be accepted and merged to `main`, making the exact handoff-gate path declarable before this ticket is dispatched.

### Lesson provenance

- Source: `harness/lessons/lesson-Agent-T38-20261111-1527.md`, Proposal 1.

### Scope-gate allowances

- `harness/gates/handoff-complete.java`
- `harness/lessons/lesson-Agent-T38-20261111-1527.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- `java harness/gates/handoff-complete.java --self-test` rejects empty required sections, the prompting run's placeholder-only handoff, and missing required headings. It accepts a substantive completed handoff and a truthful final failure handoff that explains its blocker and accurately reports that no implementation or checks were completed.
- `java harness/gates/commit-scope.java --self-test` continues to pass with the exact handoff-gate declaration accepted and an unsupported near-match rejected.
- Inspect the self-test assertions and fixtures; test names or headings alone do not prove the gate outcomes. Static tests do not establish live agent behavior.

Standard project checks:

- Harness-only changes require no application builds or project test suites.
- For Markdown changes, inspect changed structure and run `git diff --check`.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; format the exact changed Markdown paths with `make -o install format-markdown FILES="<exact paths>"` from the repository root and run `git diff --check`.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- The handoff gate rejects the prompting run's placeholder-only content and other covered empty or placeholder-only sections, while continuing to require the existing headings.
- The gate accepts both substantive completed content and a truthful final failure report with a concrete blocker; it does not claim to verify the truth of reported work or checks.
- The commit-scope self-test continues to verify the exact handoff-gate declaration and deny an unsupported near-match; this ticket does not change the scope gate.
- Both prescribed self-tests pass, and the source lesson remains `tracked, not applied` until an independent passing evaluation verifies the current owning gate and the association links resolve. No historical evidence, role contract, application behavior, or live runtime claim changes.

## Optional: Specification changes

None.
