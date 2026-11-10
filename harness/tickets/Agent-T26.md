# Agent-T26. Clarify Learner history and output contract

## Intent

The Learner's run-history instructions follow continuation links but do not require independently discovering every earlier run for the same ticket, and its general ticket/compliance flow does not specify the distinct evidence and authority rules for each. Make those decisions explicit and strengthen the lesson and reply format while preserving the proposal-tracking workflow.

## Scope and contract

- Prerequisites: Agent-T23 and Agent-T24 are accepted. Preserve Agent-T23's exact lesson provenance, Application Status, and ticket reconciliation requirements, and continue to use Agent-T24's Ticket Author contract when authoring follow-up tickets.
- Update only `harness/roles/learner.md` and the existing `harness/gates/lesson-application-test.py`. Use `harness/templates/lesson.md` as the authoritative lesson shape; do not change the template or other role contracts in this ticket. If its requirements conflict with this scope, report the exact conflict rather than silently changing the template or weakening Agent-T23.
- For ticket continuations, independently inspect `harness/runs/` and `harness/runs/archive/runs/` for folders named with the exact supplied ticket ID and a valid `YYYYMMDD-HHMM` timestamp, in addition to following continuation links. Resolve archived basenames through the run archive indexes when needed. Identify all earlier runs of that exact ticket, order them oldest first, and inspect their relevant logs, handoffs, verdicts, stop reasons, and human-acceptance records. Include only earlier runs; do not match a longer ticket ID, unrelated ticket, or later continuation. Do not guess from malformed or ambiguous folder names; report them when they affect history resolution. Preserve each human response and disposition as evidence; a missing response is not acceptance. Missing, ambiguous, or inconsistent history must remain explicit rather than being inferred away.
- Keep ticket and Compliance audit procedures distinct. For ticket runs, judge against the canonical ticket specification and relevant ticket roles. For Compliance runs, judge against the check definition in `harness/checks/`, the Auditor and Orchestrator contracts, the Compliance ledger in `harness/plan.md`, and the audit report. Discover earlier runs of the same check in `harness/runs/` and `harness/runs/archive/audits/` using the exact check ID and valid `YYYYMMDD-HHMM` folder timestamps; resolve archived basenames through the audit archive indexes. Count only earlier orchestrated runs with a `run.log` as run history. A standalone report-only folder may provide context but is not an orchestrated history leg. Do not apply ticket Evaluator-verdict procedures or ticket specifications to an audit run unless the check explicitly requires them.
- Follow `harness/templates/lesson.md` exactly: use its title and headings, one numbered `## Proposal N: <imperative title>` section per actionable proposal, the specified opening sentences for prompting evidence and owning-document edit, and its exact `## No proposals` form when appropriate. Remove the template comment block. Do not add a run summary or verdict. Preserve Agent-T23's one truthful Application Status entry per proposal, its required initial statuses, and all later reconciliation rules.
- When resolving a matching ticket, treat it as done if either its plan row has status `done` or its specification is located under `harness/tickets/done/`. In either case, do not edit or move the specification. If those signals conflict or the plan row is missing, report that inconsistency without changing the index or ticket. A done signal alone does not establish application: follow Agent-T23's requirements for accepted evaluation, exact provenance, current owning-document evidence, and scope authorization before recording application; otherwise keep the proposal unresolved or tracked as appropriate.
- Return a concise response containing the exact lesson path and proposal-section count, plus the exact created or reconciled ticket IDs/specification paths and unresolved proposals or authoring errors required by Agent-T23. Count proposal sections, not distinct tickets. Do not return a run summary, verdict recap, or other narrative.
- Do not alter run records, ticket outcomes, completed ticket specifications, proposal text, application code, or unrelated lessons. Do not claim static contract tests establish runtime behavior. Prerequisites or dependencies: accepted Agent-T23 and Agent-T24.

### Lesson provenance

- None. This ticket is based on the user's requested Learner workflow changes, not a lesson proposal.

### Scope-gate allowances

- `harness/gates/lesson-application-test.py`
- `harness/plan.md`
- `harness/roles/learner.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Extend `python3 harness/gates/lesson-application-test.py` with static contract assertions and negative controls for exact-ID continuation discovery across `harness/runs/` and `harness/runs/archive/runs/`; timestamp filtering and chronological ordering; exclusion of longer IDs and later/unrelated runs; and preservation of each earlier paused leg's human-acceptance response and disposition, including the rule that missing acceptance is not approval.
- Add static assertions that distinguish ticket-run authority and evidence from Compliance-run authority and evidence, including the `harness/runs/archive/audits/` location and treatment of earlier orchestrated audit folders with `run.log` versus standalone report-only folders.
- Assert the Learner contract requires the existing lesson template's headings, proposal openings, no-proposals form, and no-summary rule without removing Application Status or Agent-T23's per-proposal ticket reconciliation and response details.
- Add positive and conflicting synthetic completion-state cases: a plan row marked `done` with a specification in `tickets/`, and a non-done or absent plan row with a specification in `tickets/done/`, both count as done for protecting the specification; conflicts are reported without rewriting either signal. Assert that neither signal alone changes a proposal to applied without accepted evaluation and owning-document evidence.
- The test output must explicitly state that static contract checks and synthetic examples do not prove that the Learner follows these instructions at runtime.

Standard project checks:

- This role-and-harness-test-only change requires no application build, test suite, Checkstyle, or API generation.
- Run the durable test above, inspect Markdown structure, and run `git diff --check`. Before a Markdown commit, confirm `frontend/node_modules/.bin/prettier` is executable and run `make -o install format-markdown FILES="harness/roles/learner.md harness/plan.md harness/tickets/Agent-T26.md"` from the repository root.

## One-time manual verification

- The Evaluator reviews the Learner contract against the lesson template and Agent-T23 to confirm the new history, audit, completion-state, and response rules are consistent and preserve existing proposal provenance and closeout requirements. This source/contract review does not demonstrate live agent behavior.

## Acceptance criteria (the Evaluator judges)

- The Learner explicitly discovers all earlier same-ticket runs across active and archived locations, orders them chronologically, excludes later, unrelated, and longer-ID matches, and preserves each earlier human-acceptance record as evidence without treating missing acceptance as approval.
- Ticket runs and Compliance runs have distinct source-of-truth and history procedures, including the rule for report-only standalone audits versus orchestrated audit runs.
- Lessons and responses follow the existing template and its exact proposal/no-proposal forms, while preserving Agent-T23's Application Status, ticket paths, and unresolved-case reporting.
- A ticket is treated as done for specification-protection purposes when either the plan row is `done` or its specification is under `tickets/done/`; inconsistent signals are surfaced without rewriting either, and neither signal alone is treated as application evidence.
- The named durable regression passes, source/contract review is complete, and no runtime compliance claim is made from static tests.

## Optional: Specification changes

None.
