# Agent-T31. Strengthen Ticket Author source and evidence safeguards

## Intent

The Ticket Author contract already gives FlightLog-specific ticket classification, lesson provenance, scope-gate, and scenario-driven guidance. Extend it with da-db's additional source-integrity, conditional authoring, evidence-mapping, feasibility, and final-completeness checks while preserving existing requirements and keeping specialized checks conditional.

## Scope and contract

- Update only `harness/roles/ticket-author.md` and the existing durable regression `harness/gates/ticket-verification-contract-test.py`, in addition to this ticket and its plan row. Preserve and integrate Agent-T23 and Agent-T24 requirements; do not duplicate or weaken their lesson provenance, closeout, scenario-specific verification, policy-clarification, or runtime-test boundaries.
- Source: comparison of `harness/roles/ticket-author.md` with `../da-db/harness/roles/ticket-author.md`, based on repository revision `2f13ee0b9666ba43236c05bf44788017b58b58b5`. No line-numbered source citations are used.
- Clarify existing-ticket resolution across all supported grouped plan tables and both open and completed ticket folders. If a plan row is absent, allow checking for a unique matching open or completed specification; stop on missing or ambiguous matches and never guess from title or numeric suffix. Keep the plan an index, not a requirements source. Limit source reading to relevant specifications, guidelines, nearby tickets, and source needed to establish the ticket's current behavior or affected surfaces; do not perform broad code review or alter application code. Apply the repository's protected-file rule to `bugs-and-ideas.md`.
- For each newly authored ticket, capture the complete output of `git rev-parse HEAD` immediately before authoring. When citing source lines/ranges, place that full SHA and all line citations together in the same `Source:` note and verify each against that revision. Do not abbreviate the SHA, use a later/run-start SHA, or retrofit metadata when refining an existing ticket. In the Ticket Author's completion report, include the full captured SHA, ticket path, material requirements, assumptions/clarifications, and checks actually performed; do not claim implementation or project tests that were not run.
- Add conditional authoring guidance for:
  - **Generated validation constraints:** Separate runtime behavior preservation from annotation declaration preservation. Inspect the affected annotations and current generated schema before prescribing one annotation mechanism; specify bounded generated outcomes and runtime-preservation tests, permitting behavior-equivalent adjustments unless the owner explicitly requires declaration identity. Resolve a demonstrated generator conflict through clarification; do not prescribe global generator changes or broaden validation policy.
  - **Framework/container API errors:** For named errors originating before controller handling, inspect configured error dispatch and security flow before asserting public wire status or freezing runtime scope. Distinguish nominal framework status, observed response, and desired behavior; require bounded runtime evidence only when unresolved dispatch behavior determines the ticket's scope. Do not require live probes for unrelated API tickets or prescribe an unauthorized fix.
  - **Ticket-owned index/workflow changes:** Distinguish authoring-time setup facts from implementation/evaluation requirements. State a ticket's initial `to-do` status as a historical prerequisite, not a required final status; preserve other rows independently while allowing normal lifecycle transitions. A follow-up should not depend on a source ticket's transient status unless that status is a genuine prerequisite.
  - **Formatted content with protected bytes:** When formatting requirements conflict with verbatim preservation, require a bounded read-only formatter comparison against the inspected baseline. Explicitly state whether protected bytes must remain unchanged, require formatting of editable content, and provide evidence that remaining differences are confined to protected baseline regions. If full formatting would violate the owner's preservation constraint, obtain authorization to change that constraint rather than adding a broad formatter exemption.
- Strengthen evidence and verification planning, only for applicable ticket surfaces:
  - Map every behavioral acceptance criterion and each explicit failure, fallback, boundary, or authorization constraint to at least one named durable automated test scenario and observable assertion. Identify manual-only criteria with rationale; cross-check the complete acceptance list against Mechanical checks.
  - For API response matrices, ground every route/status condition in the controller binding, authorization, service/domain failure, and exception mapping as applicable. Distinguish observed from desired behavior; a shared exception handler alone does not prove a route can trigger an error. For infrastructure errors, include the configured downstream dispatch path. Resolve source/request discrepancies before finalizing a matrix.
  - For documentation-only tickets that cite existing tests while excluding test edits, inspect setup and assertions and distinguish source facts from facts tests establish. If required proof is missing, reconcile the conflict through authorized bounded test scope or an explicit source-inspection policy and separate follow-up; do not silently waive the proof.
  - For explicit prohibitions and boundaries, name a durable regression scenario for the rejected case and a representative allowed/out-of-scope case; exercise configurations separately where behavior can differ. Do not infer proof from test names.
  - For environment-specific bugs, distinguish required observable recovery, diagnostic evidence needed for fix selection/validation, and optional exploration with explicit triggers/stopping conditions. State whether a verified defect plus durable regression and recovery suffices when historical origin remains unknown; require exhaustive origin reconstruction only when requested. Preserve baseline data and privacy protections.
  - For UI/browser automation, specify reachable route/setup sequences, dependent requests, fixture prerequisites, and recovery when prerequisites are absent. Avoid circular setup and unrelated expected failures that make preview unusable. For asynchronous selectors, require a completed/enabled control with exactly one option matching expected identity/context; cover not-ready, missing, and ambiguous options, and require diagnosis against actual responses rather than internal-value bypasses or arbitrary delays. Keep these requirements limited to affected workflows.
  - For scope gates, verify representative allowed and denied synthetic paths against the current gate before prescribing outcomes. If prohibited paths are accepted, specify an exact, authorized gate correction or bounded alternative; do not require conflicting results or broaden allowances.
  - For developer tooling, inspect owning usage guidance and require a minimal update only when documented capability, invocation, prerequisites, or setup changes. For shared fixtures, inspect affected test assertions and guides; for reusable fixture/preview extensions, require a durable test of the supported opt-in setup and persisted state.
  - For inter-agent dispatch, inspect caller/target frontmatter, permissions, and tool restrictions. Surface permission conflicts or prohibited metadata changes for clarification; never silently expand permissions.
- Before finalizing any ticket, check for leftover placeholders, contradictions, ungrounded assumptions, and whitespace errors. Verify each required deliverable against the exact-path scope gate and declare any needed exact allowance. Ensure manual routes are reachable with named fixture state and dependent requests; describe fallback behavior for each manual check. Never claim unavailable or unperformed verification passed.
- Preserve FlightLog-specific API schema/serialization checks, lesson association and duplicate reconciliation, exact scope allowances, and exact-two-file new-ticket commit behavior. Do not edit the ticket template, product specifications, other role contracts, application code, or unrelated tickets in this change. Static assertions do not prove runtime agent compliance. Prerequisites or dependencies: None.

### Lesson provenance

- None. This ticket is based on the user's explicit request to extend the Ticket Author with da-db's additional safeguards.

### Scope-gate allowances

- `harness/gates/ticket-verification-contract-test.py`
- `harness/plan.md`
- `harness/roles/ticket-author.md`
- `harness/tickets/Agent-T31.md`
- `harness/tickets/done/Agent-T31.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Extend `python3 harness/gates/ticket-verification-contract-test.py` with named positive assertions and negative controls for grouped/open/done ticket resolution, relevant-source-only inspection and protected-file handling, full-SHA capture and citation binding, each conditional authoring family, criterion-to-test mapping, source-fact versus test-proof distinctions, and final completeness checks. Include counterexamples showing specialized/API/UI checks are not imposed on unrelated tickets and that required checks cannot be silently waived. Preserve all existing Agent-T23/Agent-T24-related assertions and state that static checks do not prove runtime compliance.
- Where the contract test probes scope-gate behavior, use isolated synthetic path lists and assert representative exact allowed and rejected cases without modifying the gate or repository paths.
- Run the existing scope-gate self-test, `java harness/gates/commit-scope.java --self-test`, and confirm the exact declared paths are accepted and neighboring/undeclared paths remain rejected.
- Manually review the updated role against this ticket and the existing Agent-T23/Agent-T24 contracts. Confirm each acceptance criterion maps to a named test or justified manual-only check, conditional guidance is scoped to the matching surfaces, and no existing FlightLog requirement conflicts. Direct role review and static contract tests are not evidence of live agent behavior.

Standard project checks:

- This role-and-contract-test change requires no application build, project test suite, Checkstyle, or API generation.
- Inspect changed Markdown structure and run `git diff --check`. Before a Markdown commit, confirm `frontend/node_modules/.bin/prettier` is executable; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the changed-file list, and run `git diff --check`.

## One-time manual verification

- Review every acceptance criterion against the final Ticket Author contract and named regression scenario. Confirm full-SHA/citation requirements, ticket lookup boundaries, conditional API/UI/environment guidance, scope-gate probes, and completion checks are feasible for the Ticket Author's documented execution context. Runtime agent dispatch is unavailable and is neither required nor claimed.

## Acceptance criteria (the Evaluator judges)

- Ticket Author resolves grouped/open/completed ticket references without inventing requirements and confines source inspection to relevant evidence while respecting protected files.
- New tickets capture a full pre-authoring SHA; line citations share the same source note and are verified against it; completion reports include that full SHA and accurately state work and checks.
- Conditional guidance covers generated validation, infrastructure errors, ticket-owned index lifecycle, formatter/preservation conflicts, API matrices, UI setup, environment-specific diagnostics, documentation-only test proof, explicit boundaries, scope-gate denial, developer tooling/fixtures, and inter-agent permissions without imposing unrelated checks or inventing policy.
- Every behavioral/failure/fallback/boundary/authorization criterion maps to named durable evidence or justified manual-only verification; final ticket checks identify placeholders, contradictions, feasibility gaps, and authorization issues.
- The durable regression and scope-gate self-test pass. Existing FlightLog ticket-authoring, lesson-provenance, and scenario-guidance requirements remain intact; no static result is represented as proof of runtime compliance.

## Optional: Specification changes

None.
