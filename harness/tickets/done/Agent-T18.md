# Agent-T18. Preserve evidence for every Evaluator invocation

## Intent

Some ticket runs record an Evaluator verdict in the run log without preserving the full returned evaluation. In `harness/runs/Agent-T15-20261109-1535/run.log`, both revise verdicts lack corresponding full verdict artifacts; in `harness/runs/Agent-T8-20261109-1440/run.log`, the first revise verdict lacks an artifact while later evaluations have `evaluator-verdict-2.md` and `evaluator-verdict-3.md`. Future runs need complete, discoverable evidence for every Evaluator invocation, not only the final pass.

## Scope and contract

- Update the Orchestrator and Evaluator role contracts to assign responsibility for retaining each one-off ticket run's full Evaluator response as a distinct canonical record at `harness/runs/<run-id>/evaluator-verdict-<n>.md`, numbered in dispatch order starting at 1. Include the invocation's reviewed commit or diff, verdict, check results, and actionable reasons or unresolved acceptance items as returned; do not replace the response with a summary or invent missing details.
- Require the Orchestrator to link each record from the corresponding dispatch and outcome in the run log and preserve prior records across revise cycles, post-pass re-evaluation, failed or awaiting-human closeout, and continuation runs. Continuations retain their own sequence and link to earlier runs without overwriting their records.
- If an Evaluator fails, returns no usable verdict, or its full response cannot be retained, record the dispatch, failure and available evidence truthfully in the run log; do not fabricate a verdict or claim successful evaluation or closeout. Follow the existing failure and closeout rules, preserving any partial response that is available.
- Update the Learner and Archiver contracts as needed to discover all linked evaluation records, recognize missing or inconsistent records as incomplete evidence, and preserve the records with the run folder. Keep canonical verdict records at the run root, consistent with the separation from supporting runtime artifacts in Agent-T12; do not depend on Agent-T12 being implemented first.
- Keep independent evaluation and existing role boundaries, gate ordering, revision limits, and ticket lifecycle unchanged. Limit the change to future one-off ticket runs; do not reconstruct, edit, or migrate historical runs or change Compliance audit requirements.
- Add a durable standard-library regression test at `harness/gates/evaluator-evidence-test.py` covering the contract and representative run evidence. Add only exact necessary paths to the commit-scope gate's declarable set; do not broaden path prefixes.
- Prerequisites or dependencies: None.

### Scope-gate allowances

- `harness/roles/orchestrator.md`
- `harness/roles/evaluator.md`
- `harness/roles/learner.md`
- `harness/roles/archiver.md`
- `harness/gates/evaluator-evidence-test.py`
- `harness/gates/commit-scope.java`
- `harness/plan.md`
- `harness/tickets/Agent-T18.md`
- `harness/tickets/done/Agent-T18.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Run `python3 harness/gates/evaluator-evidence-test.py`. Assert the role contracts specify separate numbered full-response records and run-log links for every dispatch, including revise, pass, and post-pass re-evaluation; verify the responsibilities and failure handling are consistent across roles.
- Exercise representative run fixtures with multiple revise/pass invocations, a post-pass re-evaluation, and a continuation. Assert each dispatch resolves to its own complete matching record, previous records remain unchanged, and the continuation links earlier evidence.
- Exercise missing, duplicate, mismatched, overwritten, and unavailable or partial response cases. Assert they cannot be represented as complete successful evaluation, and failure evidence is recorded without inventing a verdict.
- Run `java harness/gates/commit-scope.java --self-test` and the exact changed-path scope gate; verify newly supported role and test paths require their exact declarations and unrelated neighboring paths remain rejected.

Standard project checks:

- Harness-only changes: no application builds, tests, Checkstyle, or API generation are required.
- Inspect changed Markdown structure. Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`.

## One-time manual verification

- Evaluator-performed: inspect a representative multi-invocation run fixture and its continuation, following every run-log link to the corresponding full response. Confirm failed or missing responses are explicitly distinguished from actual verdicts and cannot be mistaken for successful closeout.

## Acceptance criteria (the Evaluator judges)

- Every future one-off Evaluator invocation has a distinct, discoverable full response record in dispatch order, or an explicit failure and available partial evidence when no complete response can be retained; prior evaluations are never silently overwritten or omitted.
- Revision, pass, post-pass review, paused or failed closeout, and continuation evidence remain traceable to the correct invocation and reviewed change. A missing or unusable response is not represented as a successful evaluation.
- Learner and Archiver can find and retain evaluation records and identify incomplete evidence; historical runs and Compliance audit requirements remain unchanged.
- Durable regression and scope-gate checks pass, and unrelated workflow and application behavior remain unchanged.

## Optional: Specification changes

None.
