# Agent-T28. Strengthen Evaluator review and verification safeguards

## Intent

The Evaluator role requires independent review and rerunning completion checks, but lacks da-db's explicit review boundaries, scenario-specific evidence scrutiny, and detailed continuation and decision rules. Extend the contract so ticket verification is bounded, criterion-driven, and honest about evidence and limitations.

## Scope and contract

- Update only `harness/roles/evaluator.md` and the existing durable contract regression `harness/gates/evaluator-evidence-test.py`, in addition to this ticket and its plan row. Preserve FlightLog-specific paths, existing invocation/evidence retention, actual-response formatting, handoff-only correction, and current verdict semantics; merge requirements coherently rather than copying conflicting or redundant text.
- Restrict `harness/plan.md` inspection to ticket status and indexing. A narrow exception permits inspection only of an existing plan row when the authoritative ticket explicitly names its table/group and row by ticket ID, every exact editable non-`Status` cell, and the intended change. Require the supplied committed baseline and implementation-entry bytes; verify the row existed at entry, only authorized cells changed, the status remains valid, and the Orchestrator-owned lifecycle edit is separately attributed and unstaged. The Evaluator never edits the ledger; missing or inconsistent authorization or evidence is a boundary conflict for coordinator disposition. Apply the repository's protected-file rule to `bugs-and-ideas.md`; do not inspect it absent explicit owner authorization.
- Require every check to run from its ticket-specified module directory and prescribed configuration. A wrong-directory invocation is not evidence; rerun from the correct directory and report that result. Inspect the specific test setup and assertions for every mechanical criterion, map acceptance criteria to evidence, and report missing or false-positive coverage rather than relying on test names, green summaries, or handoff claims.
- Add targeted, proportional review procedures for ticket-relevant scenarios:
  - For API-contract documentation, inventory constrained fields and verify descriptions against DTO/schema and validation annotations plus applicable conditional controller, service, and domain validation. For response matrices, independently source route/status expectations and check every required entry. For API-preservation claims, use the ticket's verified baseline and distinguish submitted, normalized, persisted, and returned representations.
  - For UI behavior, inspect the scenario's test setup, requests, persisted/returned records, and observable assertions. For async controls, verify readiness and missing-option handling; for collection search and pagination, verify ordering/multiplicity, any-member matches where required, query/filter continuity, and later pages when relevant. For edit/cancel, establish the original state, a real draft edit, cancellation, request behavior, and focus restoration as required. Distinguish actual browser input from component events, and require retained trace details before accepting a browser/CDP failure as benign. Keep explicitly human-only checks pending for a human rather than treating missing evidence as a pass.
  - For fixture-backed and producer-derived claims, trace setup through the records and relationships used by the criterion. For complete mapped surfaces, reconcile actual producers and emitted variants/resources with consumers and tests. Verify generated artifacts from their authoritative sources; do not treat generated output or consumer-side lists alone as source evidence.
  - For JSON assertions, verify field presence and JSON type where required, inspect the intended node, and check exact property names or array members; require complete-set equality only when specified. For preservation claims, require direct evidence exercising the named existing behavior. For layered untrusted formats and source-inspection/policy checkers, review changed invariants and relevant valid controls, prior bypasses, and context transitions at the ticket's stated boundaries using isolated inputs.
  - Inspect the whole relevant SPEC document when lifecycle, authorization, or API behavior changes; record the inspected scope and retain any unresolved contradiction. Keep these reviews bounded to the ticket and do not demand unrelated audits, exhaustive fuzzing, new frameworks, instrumentation, or extra browser runs.
- Define rerun and evidence handling: permit the handoff-only exception only when an independent prior evaluation established every technical criterion and metadata is the sole gap; require equivalence of implementation, inputs, generated artifacts, configuration, and toolchain, rerun handoff/scope gates against supplied artifacts (including an intentional empty changed-path list for a no-op), and attribute reused evidence rather than calling it fresh. Missing ticket-required manual evidence or generated reports requires all ticket-designated mechanical checks to be rerun and the missing evidence independently verified. Serialize startup steps that mutate shared dependencies with checks and probes; do not overlap dependency installation/removal with consumers.
- Clarify verdict and continuation decisions: `revise` is for actionable implementation/test defects; `awaiting-human` is for an exact human-exercisable acceptance gap or unresolved policy choice, with each observation or decision stated. Keep authorized human acceptance distinct from an Evaluator pass. For verification-only continuations, inspect the authoritative ticket, cumulative diff, prior evidence, and completed human-acceptance record, rerun applicable checks, and require the ticket's full standard suites with actual re-execution before passing. After three revise cycles, use `awaiting-human` only for a remaining human-exercisable gap; actionable defects remain `revise`. Reassess every criterion on the cumulative diff before each revision, reconcile contradictory handoff evidence, and report all independently established findings and any review blocked by another finding.
- Require the complete verdict at the exact Orchestrator-supplied artifact path, with the full response body returned if file writing is unavailable; never claim an artifact was saved when it was not. Before using additional formatters, generators, or probes on tracked inputs, establish their write behavior and use safe in-memory or disposable inputs where possible; preserve exact probe evidence and report unexpected side effects for coordinator-directed cleanup. Evaluators do not edit implementation, specifications, or run artifacts except for the narrow evidence/probe allowances already defined by the role.
- Extend the existing standard-library regression `harness/gates/evaluator-evidence-test.py` with named positive contract cases and negative controls for the plan boundary and authorization exception, module-directory rule, criterion-to-test evidence review, each scenario-specific review family above, rerun exception boundaries, human-decision versus actionable-revision handling, cumulative review, complete artifact fallback, and probe side-effect safeguards. Keep assertions focused on written contract and representative counterexamples; explicitly state that static checks do not prove runtime agent behavior.
- Do not add a new ticket type, expand scope-gate permissions, alter application behavior, revise project SPECs, change Evaluator dispatch permissions, edit historical tickets/runs/lessons, or require runtime agent dispatch. Prerequisites or dependencies: None.

### Lesson provenance

- None. This ticket is based on the user's explicit request to extend the Evaluator with da-db's additional procedures.

### Scope-gate allowances

- `harness/gates/evaluator-evidence-test.py`
- `harness/plan.md`
- `harness/roles/evaluator.md`
- `harness/tickets/Agent-T28.md`
- `harness/tickets/done/Agent-T28.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Run `python3 harness/gates/evaluator-evidence-test.py`. Add named assertions for every required contract area in scope, with negative controls showing that removing a critical boundary or decision requirement is detected. Cover representative allow/deny and correctly/incorrectly evidenced cases without turning the test into an assertion that the Evaluator actually follows its instructions. Preserve all existing evidence-retention and failure-handling tests.
- Run the existing scope-gate self-test, `java harness/gates/commit-scope.java --self-test`, and confirm the exact declared paths are accepted under existing rules; do not broaden those rules.
- Manually review the final role against this ticket, checking each listed behavior and its distinction between an actionable defect, missing evidence, boundary conflict, and human-only decision. Confirm existing FlightLog protections and role-specific workflows remain intact. Static tests and source review do not prove runtime agent compliance; runtime dispatch is unavailable and is not required for this role-only ticket.

Standard project checks:

- This role-and-harness-test change requires no application build, project test suite, Checkstyle, or API generation.
- Inspect changed Markdown structure and run `git diff --check`. Before a Markdown commit, confirm `frontend/node_modules/.bin/prettier` is executable; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the changed-file list, and run `git diff --check`.

## One-time manual verification

- Review the resulting Evaluator contract against every acceptance criterion above and a representative ticket scenario for each scenario-specific review family. Confirm that each applicable instruction is bounded by the authoritative ticket, that the handoff-only exception cannot waive technical checks, and that human-only acceptance is not converted into a pass. No live agent execution is required or claimed.

## Acceptance criteria (the Evaluator judges)

- The Evaluator contract limits plan access to status/indexing, defines the complete narrow authorization exception, and fails closed on missing or inconsistent authorization/evidence without editing the ledger.
- Verification is performed from the correct module directory and prescribed configuration; required criteria are mapped to inspected test setup/assertions and source/runtime evidence. The ticket-relevant API, UI, pagination, fixture, JSON, preservation, generated-output, and SPEC cases receive the bounded scrutiny described above.
- Rerun exceptions are limited to metadata-only handoff corrections with independently established technical acceptance and proven equivalence; missing manual evidence does not use that exception. Shared dependency mutation is serialized with consuming checks.
- Verdicts, human acceptance, verification-only continuation, revise-cycle handling, cumulative review, and contradictory handoff evidence follow the stated decision rules. The full verdict is retained at the supplied path or returned in full when writing is unavailable; probes do not silently modify tracked inputs.
- The durable regression and scope-gate self-test pass, existing Evaluator evidence/formatting/failure contracts remain intact, and no claim of runtime compliance is based on static tests or source review alone.

## Optional: Specification changes

None.
