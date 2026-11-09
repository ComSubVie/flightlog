# Agent-T22. Check actual Evaluator response formatting before return

## Intent

An Evaluator response can contain a trailing-space hard break even when its formatting guidance and a representative fixture pass. Check the actual response before return so it can be retained unchanged and pass both repository formatting and whitespace checks.

## Scope and contract

- Source: `harness/lessons/lesson-Agent-T19-20261109-2129.md`, Proposal 1. The prompting evidence is `harness/runs/Agent-T19-20261109-2129/run.log` and `harness/runs/Agent-T19-20261109-2129/evaluator-verdict-1.md`.
- Update `harness/roles/evaluator.md` to require checking the actual complete response before returning it against both the repository Markdown formatter and whitespace requirements when the required capability is available. If checking cannot be performed, report the limitation rather than claiming success.
- Preserve independent evaluation, complete response content, verbatim retention, and failure handling. Do not edit or reconstruct returned responses or historical records, change application behavior or permissions, or add dependencies.
- Extend the existing standard-library regression `harness/gates/evaluator-response-format-test.py` with positive and negative checks for the written guidance and representative response formatting. Static checks do not prove an agent follows the guidance at runtime.
- Prerequisites or dependencies: If the assigned Evaluator cannot check its actual response before return under its documented tool permissions, surface that capability conflict for human clarification rather than claiming the check passed.

### Scope-gate allowances

- `harness/roles/evaluator.md`
- `harness/gates/evaluator-response-format-test.py`
- `harness/plan.md`
- `harness/tickets/Agent-T22.md`
- `harness/tickets/done/Agent-T22.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Run `python3 harness/gates/evaluator-response-format-test.py`. Verify guidance requires checking the actual response against both formatter and whitespace requirements before return, reporting unavailable capability, and preserving returned evidence; include a negative control for the omitted actual-response check and retain existing format and failure checks.
- Check a representative complete response with the repository-local formatter and whitespace checks, including a hard-break example accepted by Prettier but rejected by the whitespace check. Confirm the valid example passes unchanged. Do not represent static fixtures as proof of runtime agent compliance.
- Confirm independent review, required response content, incomplete-response handling, and historical evidence are unchanged.

Standard project checks:

- Harness-only guidance and test changes require no application builds, tests, Checkstyle, or API generation.
- Inspect changed Markdown. Before a Markdown commit, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the changed-file list, and run `git diff --check`.

## One-time manual verification

- Implementor-performed: examine the assigned Evaluator's documented tool permissions and demonstrate how the actual response can be checked before return without changing returned evidence. If infeasible or ambiguous, identify the human decision needed.

## Acceptance criteria (the Evaluator judges)

- The contract requires checking the actual complete response against both formatting and whitespace requirements before return when feasible, and honestly reports unavailable checking capability.
- The regression and representative positive and negative checks pass; static checks are not claimed to establish runtime agent compliance.
- Existing independence, evidence retention, failure handling, historical records, application behavior, and permissions remain unchanged.

## Optional: Specification changes

None.
