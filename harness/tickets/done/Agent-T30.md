# Agent-T30. Strengthen Orchestrator run and closeout safeguards

## Intent

The Orchestrator contract coordinates preflight, implementation, evaluation, and closeout, but leaves several ownership boundaries and run-record procedures less explicit than da-db's. Strengthen the contract so dispatch, human pauses, continuations, scope gates, and closeout remain auditable and fail safely without changing FlightLog's established ticket lifecycle or artifact conventions.

## Scope and contract

- Update only `harness/roles/orchestrator.md`, `harness/gates/commit-scope.java` to authorize the new exact regression-test path, `harness/gates/orchestrator-contract-test.py`, and targeted assertions in `harness/gates/human-acceptance-test.py` and `harness/gates/evaluator-evidence-test.py`, in addition to this ticket and its plan row. Preserve FlightLog-specific ticket, branch, evaluation-invocation, evidence, and archive conventions; do not copy incompatible da-db filenames, lifecycle semantics, or run-record formats.
- Prerequisites: Agent-T28 (Evaluator review/evidence contract) and Agent-T29 (Implementor boundaries/handoff contract). Implement after both are accepted so Orchestrator dispatch and artifact requirements can be made consistent with their final role contracts.
- Apply the shared `CLAUDE.md` protection for `bugs-and-ideas.md`; do not inspect, derive tasks from, or edit that file unless an explicit owner instruction names it. Preserve all unrelated and historical records.
- Strengthen ticket resolution and startup boundaries:
  - Keep preflight as the first operational gate. On failure, stop before dispatch and preserve the ledger, commit, and tracked tree; do not create a run folder when the existing FlightLog preflight contract requires none.
  - Resolve the canonical ticket using its existing plan row and linked specification, including the repository's supported ticket groups and exact legacy mapping. Stop on missing, conflicting, or ambiguous specifications; do not infer requirements from the plan index.
  - Before ledger changes or temporary scope-gate installation, compare required deliverable paths with the gate's built-in paths and exact ticket-declared allowances. If required paths are not explicitly declared, stop for ticket refinement without changing the ledger or tracked tree. Do not infer allowances or broaden directory permissions.
  - Read the ticket and applicable repository instructions before baseline capture or ticket-specific commands; run commands from their documented module directory or documented root equivalent. A wrong-directory invocation is not evidence; correct and rerun it.
  - Apply the exact plan-row ownership boundary: Orchestrator owns lifecycle status; content changes by another role are permitted only when the authoritative ticket names the existing row/group and every exact editable non-Status cell and intended change, with committed-baseline and implementation-entry byte snapshots supplied and independently compared. Keep lifecycle changes separate and fail closed on missing authorization or unverifiable separation.
- Make dispatch and gate behavior deterministic and auditable:
  - Keep `harness/runs/<run-id>/run.log` as the FlightLog run-log path and preserve its established per-invocation Evaluator verdict filenames. Record timestamped dispatch before each role invocation, update heartbeat at every defined workflow step, and use system-clock timestamps rather than estimates. Keep complete logs append-only and reconcile metrics/artifact counts against the actual run folder.
  - Before every Implementor dispatch, scan the latest handoff and evaluation for an unresolved product/policy decision or a required lifecycle change not authorized by the ticket. Pause for a documented human decision rather than dispatching a fix that would invent policy. Keep actionable findings in the revision brief when they do not depend on that decision.
  - Tell roles the exact ticket specification and run-local artifact paths. Establish handoff/verdict provenance from the dispatched role's own execution; a coordinator-created placeholder does not prove that role could write. If the Evaluator cannot write its artifact, preserve its full returned verdict verbatim at the requested path only after the Evaluator reports that limitation; do not invent, summarize, overwrite, or claim a missing verdict.
  - Preserve the existing handoff and scope gates on every Implementor pass. Install only ticket-declared temporary allowances before implementation, keep them installed through handoff and evaluation, and remove them only in closeout. If closeout changes rely on a temporary allowance, validate the exact complete closeout changed-path list while the allowance is still installed, then remove it and review the final commit. For a rejected path, correct only a ticket-required narrow allowance and rerun against the complete path list; otherwise fail closeout rather than bypassing the gate.
  - Distinguish the prescribed check configuration from diagnostic overrides. Record effective settings relevant to check identity; an override pass does not replace a failed prescribed check unless the ticket allows it. For suite resource failures, retain command, failure site, effective worker heap/concurrency, and bounded equivalent-baseline or isolation evidence; if causal attribution is not established, say so without calling the failure pre-existing.
- Make human pauses and continuations consistent:
  - Create the current run's `human-acceptance.md` from the repository template only for a human-exercisable acceptance gap or unresolved required decision. Include canonical ticket/run identity, exact criteria or decision, evidence, and requested observation/answer; leave human response/disposition blank. Keep actionable defects in the revision loop and non-blocking follow-ups from unnecessarily blocking acceptance.
  - On any continuation request, first reconcile the existing human record and preserve it unchanged. Do not infer an answer from a bare request. Apply authorized decisions to the ticket only through the defined amendment workflow, record their mapping to affected requirements, and continue only when the record authorizes it. Distinguish decision-bearing continuations from verification-only continuations.
  - For verification-only continuations, use the existing continuation run-folder conventions, retain an immutable entry snapshot of prior findings and evidence state, pass the cumulative diff and full prior verdict context to a fresh Evaluator, and do not dispatch an Implementor unless the Evaluator finds an actionable defect. Require all ticket-designated standard checks to be re-executed before a pass; do not count a prior `UP-TO-DATE` task or diagnostic-only run as fresh required evidence.
  - Preserve prior human decisions, verdicts, handoffs, and run evidence. Keep human-authorized acceptance distinct from an Evaluator pass and report unverified checks accurately. Human refusal or explicit stop follows the existing terminal-failure disposition; an unresolved verification pause is not failed only because revise cycles were exhausted.
- Strengthen closeout and recovery without changing existing lifecycle outcomes:
  - Maintain separate implementation and coordinator closeout commits. Inspect staged paths and complete cached diff before coordinator commits; never blanket-stage, discard, or rewrite owner changes. Keep run records under their established ignored/local paths rather than force-adding them.
  - On accepted closeout, move the open ticket specification to `harness/tickets/done/`, update its plan link/status, and repair only relevant links that become stale in the active run and known follow-ups. Verify the committed destination, absent old path, plan row, and links. On failed, stopped, or awaiting-human outcomes, do not move the specification.
  - If post-commit verification fails after ticket archival, preserve the archive commit and evidence, record failure, and perform a separate corrective commit only when the source is absent and the archived ticket is byte-identical to the pre-archive version. Never overwrite or delete conflicting data; report unsafe restoration precisely.
  - Reconcile lesson provenance only after an independent pass and verification in the current owning document; require exact lesson/proposal association and declared paths, preserve unresolved status otherwise, and make retries idempotent.
  - Preserve exactly-once token accounting across all associated one-off runs, using only each run's own metrics/closeout evidence and reporting `not recorded` for missing or ambiguous contributions. Keep Compliance accounting and ledgers separate.
  - Record `OUT OF SCOPE:` findings verbatim as follow-ups and preserve their evidence classification; do not upgrade suspicions or incidental fixture observations into confirmed defects or automatic tickets.
  - Require final run logs to include the existing exact SPEC-change, metrics, follow-up, and machine-readable outcome fields, with real timestamps, correct pass/revision/evaluation counts, and a final closeout entry matching the committed ledger and reported outcome. Derive the return summary from repository state rather than prose assumptions.
- Keep Agent-T16's dedicated-branch workflow and all existing explicit ticket contracts intact. This ticket does not add or revise branch creation/merge semantics, implement application behavior, change generic build/test targets, introduce agent permissions, rewrite historical artifacts, or authorize repository-wide link repair.
- Extend the existing human-acceptance and Evaluator-evidence regressions for their related pause, continuation, dispatch, verdict-record, and closeout invariants. Add `harness/gates/orchestrator-contract-test.py` for the remaining static role-contract checks and representative positive/negative run-record fixtures. Add only that exact test path to `harness/gates/commit-scope.java`; preserve exact-path rejection and do not add prefixes. Static contract tests and source review do not prove live orchestration behavior.

### Lesson provenance

- None. This ticket is based on the user's explicit request to extend the Orchestrator with da-db's additional procedures.

### Scope-gate allowances

- `harness/gates/commit-scope.java`
- `harness/gates/evaluator-evidence-test.py`
- `harness/gates/human-acceptance-test.py`
- `harness/gates/orchestrator-contract-test.py`
- `harness/plan.md`
- `harness/roles/orchestrator.md`
- `harness/tickets/Agent-T30.md`
- `harness/tickets/done/Agent-T30.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Run `python3 harness/gates/orchestrator-contract-test.py`. Add named positive and negative-control cases for preflight/spec/allowance stops; exact plan-row ownership and snapshots; timestamped dispatch/heartbeat ordering and metrics consistency; decision-gate behavior; role/artifact provenance and complete-verdict fallback; temporary allowance validation/removal order; configuration identity and resource-failure attribution; continuation snapshot and prior-record preservation; closeout, archive-recovery, follow-up, and token-accounting rules. Assert the test distinguishes written contract checks from live workflow behavior.
- Run `python3 harness/gates/human-acceptance-test.py`. Extend cases for unresolved decisions before dispatch, preservation/reconciliation of completed human records, decision-bearing versus verification-only continuation, and correct separation of actionable defects, human gaps, and terminal dispositions. Include negative controls for inferred acceptance and dispatch with an unresolved decision.
- Run `python3 harness/gates/evaluator-evidence-test.py`. Extend cases for required Evaluator dispatch-before-verdict ordering, exact requested artifact identity, truthful coordinator-preserved full-text fallback, run-folder/artifact-count consistency, and no success on absent or incomplete verdicts. Preserve existing independent invocation and evidence-retention assertions.
- Run `java harness/gates/commit-scope.java --self-test`. Verify the new test path is accepted only when exactly declared; undeclared, neighboring, and directory-prefix paths remain rejected. Run the ticket's exact changed-path scope gate without broadening the declarable set beyond the named test.
- Manually review the role against each acceptance criterion and the existing branch, lesson, evidence, ticket-archive, and token-cost contracts. Use bounded representative run-log and human-record fixtures to inspect required ordering, links, and failure paths. This direct role/source review is feasible without live dispatch and does not establish runtime compliance.

Standard project checks:

- This Orchestrator-role and harness-gate change requires no application build, project test suite, Checkstyle, or API generation.
- Inspect changed Markdown structure and run `git diff --check`. Before a Markdown commit, confirm `frontend/node_modules/.bin/prettier` is executable; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the changed-file list, and run `git diff --check`.

## One-time manual verification

- Review every added Orchestrator procedure against the final Implementor and Evaluator contracts (after Agent-T29 and Agent-T28 respectively), Agent-T16's branch workflow, the human-acceptance template, and existing evidence/closeout conventions. Confirm no artifact naming, role-ownership, status, or commit-boundary contradiction remains. Runtime dispatch is unavailable and is neither required nor claimed.

## Acceptance criteria (the Evaluator judges)

- Preflight, ticket resolution, scope readiness, protected-file handling, and plan-row ownership fail safely and do not infer ticket requirements or unauthorized paths.
- Every role dispatch, gate, verdict, pause, continuation, and closeout is traceable through correctly ordered run records and heartbeats; artifacts have verified provenance and use FlightLog's established filenames and invocation semantics.
- Human decisions, verification-only continuations, and actionable revisions remain distinct; prior records are immutable, required checks are genuinely re-executed, and unresolved decisions prevent dispatch.
- Scope allowances are exact and remain in force only through evaluation; failed scope, verification, or archive closeout paths cannot be represented as success or silently destroy work/evidence.
- Ticket archival, active/follow-up links, lesson application, token metrics, SPEC changes, follow-up classifications, and machine-readable outcomes agree with committed state and preserve Compliance separation.
- The new and extended durable regressions and scope-gate self-test pass. Existing branch workflow, role contracts, and repository behavior remain consistent. No static test or source review is represented as proof of live runtime orchestration.

## Optional: Specification changes

None.
