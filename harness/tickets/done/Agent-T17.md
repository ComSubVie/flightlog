# Agent-T17. Record human decisions and acceptance in paused ticket runs

## Intent

When a one-off ticket run cannot proceed without human input, the run needs a clear, durable record of what is being asked and how the human responded. The Orchestrator contract allows an `awaiting-human` status but does not define a standard `human-acceptance.md` record in the ticket's run folder.

## Scope and contract

- Update the local Orchestrator, Implementor, Evaluator, and Learner role contracts and add `harness/templates/human-acceptance.md` so human-dependent pauses use one consistent run-local record.
- The Implementor must surface a blocking human decision explicitly in its handoff without choosing a product or policy option. The Evaluator must distinguish human-only acceptance or decision gaps from defects an Implementor can fix and identify the exact unresolved items when recommending `awaiting-human`.
- When a ticket run pauses for human-exercisable acceptance or an unresolved decision required to continue, the Orchestrator must create `harness/runs/<run-id>/human-acceptance.md` from the template. The record must identify the canonical ticket ID, originating run ID, pause kind, relevant implementation commit when one exists, each unmet criterion or decision, its evidence/context, the exact human observation or answer needed, and blank fields for the human's response and disposition. It must not imply acceptance or select an answer for the human.
- The Orchestrator must record the artifact path and pause reason in the run log, mark the ticket `awaiting-human`, and stop implementation/evaluation dispatch until an authorized continuation. Do not create a human pause record for a preflight stop, ordinary revision, actionable implementation defect, or non-blocking follow-up.
- On continuation, the Orchestrator must read and preserve the prior human record and response, link the paused run from the new run's record, and avoid silently overwriting or dropping prior human input. The Learner must inspect the human record for earlier paused legs when analyzing a continuation.
- Keep current ticket lifecycle and role boundaries: only the Orchestrator manages the pause and resume; the Implementor does not decide policy; the Evaluator does not accept on a human's behalf; the Learner records lessons but does not resolve or modify the human decision. Do not change application behavior or add dependencies on files outside this repository.
- Add a standard-library regression test at `harness/gates/human-acceptance-test.py` for the template and role-contract requirements. Add exact declarable paths to `harness/gates/commit-scope.java` only where necessary; do not broaden path prefixes.
- Prerequisites or dependencies: None.

### Scope-gate allowances

- `harness/roles/orchestrator.md`
- `harness/roles/implementor.md`
- `harness/roles/evaluator.md`
- `harness/roles/learner.md`
- `harness/templates/human-acceptance.md`
- `harness/gates/human-acceptance-test.py`
- `harness/gates/commit-scope.java`
- `harness/plan.md`
- `harness/tickets/Agent-T17.md`
- `harness/tickets/done/Agent-T17.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Run `python3 harness/gates/human-acceptance-test.py`; assert the template provides all required identity, pause-kind, unresolved-item, evidence, human-response, and disposition fields, with response fields initially blank.
- Assert the Orchestrator contract requires creation in the exact current run folder, records the path and pause in the run log, updates the ticket to `awaiting-human`, and does not continue dispatch before human response.
- Assert the Implementor and Evaluator contracts distinguish a human decision or human-only check from an actionable code defect, and the Learner contract requires reading the human record from earlier paused legs of a continuation.
- Assert the contracts preserve human responses across continuation and do not authorize any role to invent or accept a human decision.
- Run `java harness/gates/commit-scope.java --self-test` and the exact changed-path scope gate; verify the new template, test, and role paths require exact ticket declarations and unrelated paths remain rejected.

Standard project checks:

- Harness-only role, template, and regression-test changes: no application builds, tests, Checkstyle, or API generation are required.
- For Markdown changes, inspect changed structure and run `git diff --check`.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; format the exact changed Markdown paths with `make -o install format-markdown FILES="<paths>"` from the repository root and run `git diff --check`.

## One-time manual verification

- Evaluator-performed: inspect a paused run record and its continuation evidence to confirm the record names the exact human action or decision, leaves response fields for the human, and preserves the response without an Implementor or Evaluator claiming it.

## Acceptance criteria (the Evaluator judges)

- A one-off ticket paused for a required human decision or human-only acceptance check has a correctly populated `human-acceptance.md` in its exact run folder, and the run log identifies it.
- The record and role contracts clearly distinguish a human-dependent pause from an actionable defect, ordinary revision, and non-blocking follow-up.
- A continuation preserves the prior human record and input, and the Learner can discover and read it when analyzing the continuation.
- The Implementor, Evaluator, Orchestrator, and Learner retain their existing responsibilities; no role fabricates, assumes, or substitutes for a human response.
- Regression and scope-gate tests pass; unrelated agent behavior and application behavior remain unchanged.

## Optional: Specification changes

None.
