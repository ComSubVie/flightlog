# Evaluator verdict — invocation 1

**Reviewed commit:** `f40960ff481841c37584fa2da280dbc73edacf26` (`Strengthen Orchestrator run and closeout safeguards`)

**Verdict:** `revise`

## Summary

The ticket-designated regressions, scope checks, and independent Markdown formatting/whitespace checks pass. The implementation is not acceptable yet because it does not preserve the complete Agent-T16 branch workflow in the authoritative Orchestrator contract and regression, and the supplied run evidence shows this implementation was committed directly on `main` instead of a dedicated ticket branch. These are actionable workflow/contract defects, not a human-only acceptance gap. Static tests and source review do not demonstrate live compliance; the run log and handoff specifically record a branch-workflow violation.

## Checks and evidence reviewed

- `python3 harness/gates/orchestrator-contract-test.py` — passed, 15 tests.
- `python3 harness/gates/human-acceptance-test.py` — passed, 10 tests.
- `python3 harness/gates/evaluator-evidence-test.py` — passed, 20 tests.
- `java harness/gates/commit-scope.java --self-test` — passed (exit 0).
- `java harness/gates/commit-scope.java harness/runs/Agent-T30-20261110-1248/changed-paths-1.txt harness/runs/Agent-T30-20261110-1248/ticket-allowances-1.txt` — passed, `OK: commit scope clean`.
- `java harness/gates/handoff-complete.java harness/runs/Agent-T30-20261110-1248/implementor-handoff.md` — passed.
- `frontend/node_modules/.bin/prettier --check harness/roles/orchestrator.md` — passed. The handoff reports the prescribed `make -o install format-markdown FILES="harness/roles/orchestrator.md"` run unchanged; I used the non-writing check independently rather than rerunning the formatter write recipe.
- `git diff --check f40960ff481841c37584fa2da280dbc73edacf26^ f40960ff481841c37584fa2da280dbc73edacf26` — passed with no whitespace diagnostics.
- The committed path list is exactly the five intended files: `harness/gates/commit-scope.java`, `harness/gates/evaluator-evidence-test.py`, `harness/gates/human-acceptance-test.py`, `harness/gates/orchestrator-contract-test.py`, and `harness/roles/orchestrator.md`. The invocation-1 manifests match those paths and the exact Agent-T30 allowances.
- I inspected the handoff, `run.log`, `heartbeat`, and every cited file under `evidence/`: `contract-review.md`, `verification.md`, `preflight.txt`, `scope-readiness.txt`, `gate-results-1.txt`, `changed-paths.txt`, and `ticket-allowances.txt`. They are accessible and the mechanical-check, preflight, and scope claims are consistent with the independent reruns. `contract-review.md` branch-compatibility conclusions do not account for the missing T16 lifecycle requirements or the run recorded on `main`.

## Acceptance-criterion coverage

- **Fail-closed startup, path scope, and plan ownership:** `test_preflight_spec_and_allowance_stops_do_not_change_startup_state` and `test_plan_row_requires_exact_authorization_and_independent_snapshots` exercise positive and negative helper fixtures, while the role clauses and exact changed-path gate establish the prescribed rules. The independent scope gate passes with only the exact declared paths.
- **Dispatch, provenance, heartbeat ordering, and artifact counts:** `test_role_artifact_provenance_and_full_response_fallback` and `test_dispatch_and_heartbeat_fixture_order_and_artifact_counts` cover those static contract cases. The Evaluator-evidence regressions independently cover dispatch-before-verdict, exact artifact identity, full-response fallback, missing/incomplete verdict rejection, and run-folder inventory.
- **Human decisions and continuations:** the Orchestrator contract tests cover unresolved-decision stops and immutable continuation snapshots; the 10 human-acceptance tests cover blank human fields, preservation/reconciliation, decision-bearing versus verification-only continuation, actionable defects, and terminal refusal. The human template was inspected. No human-only acceptance observation is required by this ticket.
- **Allowance lifetime, check identity, and closeout failure safety:** `test_temporary_allowance_must_span_implementation_and_evaluation`, the prescribed-configuration/resource-attribution tests, and archive-recovery fixtures cover the role rules. Evaluator-evidence cases cover accepted, failed, stopped, and awaiting-human closeout/link outcomes and reject missing or incomplete verdicts.
- **Follow-ups, links, and token metrics:** the source assertions and fixtures cover non-blocking follow-ups, aggregation and unavailable token usage, final metrics-footer shape, active-run links, and archive recovery. The ticket declares no lesson provenance and no SPEC change is present.
- These are static role and fixture checks, not proof of live orchestration. The branch-workflow gap below remains a failing acceptance criterion despite the green suites.

## Actionable reasons for revision

1. **Preserve the complete Agent-T16 branch workflow.** `harness/tickets/Agent-T16.md` requires a new one-off ticket to create its canonical `ticket/<ticket-id>` branch from clean `main` before changing status or dispatching roles; implementation, evaluation, and closeout commits stay on that branch; accepted closeout is merged only afterward; failed work and authorized retries retain and reuse the original branch; and collision/dirty/conflict paths fail safely. `harness/roles/orchestrator.md` currently only says to preflight on clean `main` before recording the baseline or creating a branch and mentions the branch argument for retries. It does not specify the required branch creation/switch, commit, merge, or failure/retry lifecycle. The new `CONTRACT_CASES["Agent-T16 branch workflow"]` assertions likewise check only the partial preflight/retry wording. Restore the existing T16 workflow unambiguously in the authoritative role without changing its semantics, and extend this in-scope regression to assert the complete preserved requirements.
2. **The current run violates that workflow.** `harness/runs/Agent-T30-20261110-1248/run.log` records `target branch: main`; the handoff says the commit was made on the existing `main` branch; and the reviewed commit is `HEAD -> main` with no local `ticket/Agent-T30` branch. The log contains no ticket-branch creation/switch or accepted merge. This conflicts with T16 dedicated-branch requirements and cannot be repaired by describing the static tests as runtime proof or by rewriting history. Do not represent this run as accepted/closed; the Orchestrator must preserve its evidence and determine a safe T16-compliant disposition before a pass. This is an Orchestrator workflow defect, not a human acceptance pause.

No application build, project test suite, Checkstyle, API generation, or runtime dispatch is required for this harness-only ticket. No separate human-exercisable acceptance item remains; `awaiting-human` is not warranted.
