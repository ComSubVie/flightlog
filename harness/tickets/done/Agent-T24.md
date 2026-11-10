# Agent-T24. Add scenario-driven Ticket Author safeguards

## Intent

The Ticket Author contract gives general advice on writing bounded, verifiable tickets, but does not consistently require the evidence and scenario analysis needed for specialized API, UI, generated-artifact, data, and agent-workflow changes. Add conditional authoring guidance so tickets describe correct, feasible checks without imposing unrelated checks or inventing policy.

## Scope and contract

- Prerequisite: Agent-T23 must be accepted first. Preserve its exact lesson/proposal provenance, duplicate-association, and closeout requirements in the Ticket Author workflow; this ticket adds scenario-specific guidance and must not weaken or duplicate that workflow.
- Update only `harness/roles/ticket-author.md` and the existing `harness/gates/ticket-verification-contract-test.py`. Keep additions conditional on the ticket’s actual surfaces and claims; do not make every specialized check mandatory for every ticket.
- Before authoring a new ticket, capture the full output of `git rev-parse HEAD`. If the ticket cites line-numbered evidence, include that SHA and the complete citations together in its `Source:` note and verify them against that revision; do not retrofit revision metadata into an existing ticket. Follow repository-wide source exclusions in `CLAUDE.md` during discovery and reading.
- For API tickets, require evidence-based route, authorization, and error analysis when applicable: derive affected routes from bindings and authorization sources; ground each documented error in its actual trigger and mapping, including relevant infrastructure error dispatch; and distinguish observed behavior from desired behavior. For cross-cutting authorization, enumerate affected routes, allowed and denied callers, and no-side-effect assertions. For generated schemas, inspect actual model structures and assignability rather than inferring incompatibility from names. For exhaustive counts, derive and retain a reproducible baseline inventory.
- For generated JSON/YAML preservation, specify parsed-structure versus textual equality, array-order treatment, and exact permitted nondeterministic-field handling. Before requiring whole-document comparison, define reproducible capture conditions. When formatting conflicts with protected verbatim content, require a bounded comparison and an explicit preservation policy rather than silently relaxing either requirement.
- For UI and browser scenarios, specify readiness and missing/ambiguous-option behavior for asynchronously populated controls, coverage beyond default pagination when later pages matter, and reachable fixture/setup sequences for each manual route. Name the route, navigation, controls, dependent requests, and fixture state; avoid circular setup and explain recovery when prerequisites are absent. Do not prescribe arbitrary delays, internal-value bypasses, or a scenario that predictably fails on an unrelated prerequisite request.
- For data, fixture, and environment-specific tickets, require bounded feasibility checks for named local inputs, privacy-preserving evidence, and explicit triggers/stopping conditions for exploratory diagnostics. When shared seeds or fixtures change, require searching affected test assertions and owning developer guidance; when a fixture or preview extension enables manual verification, require a durable test of its supported setup path.
- For documentation, tooling, and agent-workflow tickets, require inspecting cited tests and their assertions before treating them as proof; updating usage guidance when documented tooling capabilities, invocation, or prerequisites change; and checking caller/target permissions before prescribing inter-agent dispatch. For requirements involving specifications or invariants, inspect related statements and all create/convert paths and existing records as applicable, preserve stated cardinality, and ask a focused clarification when approved sources do not settle a material decision.
- When a ticket depends on a scope gate rejecting paths, verify both allowed and denied examples against the current gate; if a prohibited path is accepted, resolve the exact required gate change or bounded alternative rather than specifying conflicting results. Keep scope-gate allowances exact.
- Map every behavioral acceptance criterion and explicit failure, fallback, boundary, or authorization constraint to a named durable automated scenario. Mark manual-only checks and explain why automation is inappropriate. Keep prerequisite/setup status distinct from eventual acceptance state, and ensure the ticket template is completed without placeholders or contradictory requirements; explicitly say when no automated or manual check applies.
- For a new ticket, commit only its specification and its single plan row together after confirming those paths have no unrelated changes; stage the exact paths, follow the repository's required message and trailer, and leave all other changes untouched. When finalizing any ticket, report its path, captured requirements, clarifications or assumptions, and checks actually performed without claiming implementation or project tests that were not run.
- Do not change project code, other role contracts, ticket templates, Agent-T23, or product policy. Do not claim static contract tests establish runtime agent behavior. Prerequisites or dependencies: accepted Agent-T23.

### Scope-gate allowances

- `harness/gates/ticket-verification-contract-test.py`
- `harness/plan.md`
- `harness/roles/ticket-author.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Extend `python3 harness/gates/ticket-verification-contract-test.py` with static contract assertions for each conditional guidance area above, including the requirement to map behavioral criteria to named tests and to surface unresolved policy rather than guessing.
- Include negative contract assertions that specialized API/UI checks remain conditional, that observed behavior is not conflated with desired behavior, that generated model names alone do not prove assignability, and that unavailable or unperformed verification is not reported as passed. The script must state that static checks do not prove runtime compliance.

Standard project checks:

- This role-and-test-only change requires no application build, test suite, Checkstyle, or API generation.
- Run the contract test above, inspect Markdown structure, run `git diff --check`, and before a Markdown commit confirm `frontend/node_modules/.bin/prettier` exists and run `make -o install format-markdown FILES="harness/roles/ticket-author.md harness/plan.md harness/tickets/Agent-T24.md"` from the repository root.

## One-time manual verification

- The Evaluator reviews the updated Ticket Author contract against this ticket and Agent-T23 to confirm each conditional scenario is represented without altering lesson provenance or making out-of-scope checks universal. This is source/contract review; it does not demonstrate runtime agent behavior.

## Acceptance criteria (the Evaluator judges)

- The Ticket Author contract covers the applicable scenario-specific evidence and safeguards listed in Scope and contract, with explicit conditional applicability and clarification behavior where project evidence does not settle a decision.
- Behavioral acceptance criteria, including failure, fallback, boundary, and authorization requirements, are traceable to named durable test scenarios or explicitly justified manual-only checks.
- Agent-T23 provenance and closeout requirements remain intact; no unrelated policy, role, template, or application behavior changes.
- The durable contract test passes and clearly limits its claim to static guidance verification.

## Optional: Specification changes

None.
