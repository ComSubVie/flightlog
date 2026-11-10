# Agent-T29. Strengthen Implementor boundaries and verification

## Intent

The Implementor contract covers scoped implementation, checks, and handoff, but lacks da-db's detailed safeguards for ticket and file ownership, evidence-driven verification, protected inputs, and reporting. Extend the role so implementations remain within the Orchestrator-assigned ticket and completion claims are supported by appropriately bounded evidence.

## Scope and contract

- Update only `harness/roles/implementor.md` and the existing durable contract regression `harness/gates/implementor-guidance-test.py`, in addition to this ticket and its plan row. Preserve FlightLog-specific ticket workflows, evidence handling, handoff requirements, and project guidance; merge the additions coherently without copying conflicting or redundant requirements.
- Clarify ticket classification and resolution: use the appropriate ticket group and ID type, distinguish Agent harness work from general Dev documentation/tooling, read and implement only the matching specification supplied by the Orchestrator, and use `harness/plan.md` only as the status/index ledger except for the narrow authorized row-edit exception. An exception requires the ticket to identify the exact existing row by ID, group/table, editable non-Status cells, and intended changes; require the supplied baseline and implementation-entry bytes; leave lifecycle changes to the Orchestrator and report a boundary conflict if authorization or evidence is missing or inconsistent. Apply the shared protected-file rule to `bugs-and-ideas.md`.
- Before implementation, check applicable supported/non-deprecated API requirements and run the module's enforced deprecation diagnostics and declaration-resolved frontend check without suppressing findings or omitting owned source categories. Preserve the existing requirement to review only applicable approved project specifications and guidelines and to pause on ambiguous or conflicting requirements.
- Distinguish demonstrated out-of-scope defects from suspicions or incidental fixture observations. Report the exact violated requirement and fixture/record context for a demonstrated defect, leave it unchanged, and do not use `OUT OF SCOPE:` for unverified suspicion; retain uncertain observations with their limitation.
- When a ticket or owner requires a local file to remain unread, inspect non-protected command definitions and input-selection rules before prescribed checks; establish and verify an isolated input context that excludes the protected file while retaining required check inputs and behavior. Record provenance and invocation, or report the check blocked if the boundary cannot be established. Redaction alone does not establish non-reading.
- Before long browser exploration or implementation, verify an editing tool is actually available through supported discovery and create the exact requested handoff artifact with a truthful in-progress note; replace it with the required final handoff. Do not assume tool availability or bypass restrictions with shell writes. If editing is unavailable, state the discovery result and do not claim unperformed work or checks.
- Define the SPEC exception narrowly: when correctness requires a change to `docs/SPEC.md`, `backend/SPEC.md`, or `frontend/SPEC.md`, allow only the minimum change needed to match ticket behavior in the same commit, never to excuse a failure or weaken requirements. Require a `SPEC CHANGE:` declaration in the handoff with file, change, and rationale; repeat judgment-call changes under uncertainty.
- Strengthen evidence-driven verification proportionally to the ticket:
  - For API changes, regenerate and inspect required generated contracts/types without manual edits; follow tracking policy, and require generated-output review without automatically requiring a commit. For API contract tests, derive test-owned expectations from the ticket and verified source, not production response inventories/customizers; for complete matrices, verify every route/status condition. For API preservation, capture the specified pre-change baseline, complete schemas and status/error inventories as required, identify authorized differences, and preserve the rest. For moved/renamed operations, compare metadata such as tags and operation IDs with the baseline.
  - For UI message requirements, inspect all relevant rendered text, shared components, visibility conditions, and resolved locale strings before reporting a blocker; use a focused rendered-state assertion when feasible and report a source-based suspicion as uncertain if reproduction is unavailable. For keyboard checks, distinguish component events, actual browser input, and truly human/device-only observations; retain input sequence, viewport, focus/selection, and relevant errors. Check supported page-level tooling before declaring it unavailable.
  - For complete source-derived inventories or producer-to-consumer mappings, trace each producer, emitted variants, persisted resource/relationships where applicable, consumer mapping, and proving test. Verify test-owned expectations and fixture stored shapes. Before claiming coverage of all items/roles/matrices, list test files and cases and verify their assertions bind to the intended item/object; report gaps.
  - For required workflow prerequisites, record each distinct setup branch's provenance, separate directly seeded state from public-workflow transitions, and identify temporary setup records and cleanup where the exercised record must be the workflow result. Keep direct fixtures for unrelated setup.
  - For ticket-required negative boundaries, identify the rejection predicate and isolate it from other sufficient rejection causes. Hold compared callers/payloads equivalent, establish prerequisites explicitly, and separately cover each required prohibition. For process-level failure, retain the command and observed exit status and trace intended assertion through runner result and persisted diagnostics, distinguishing setup failure.
  - For state-must-not-change claims, trace relevant direct and indirect writers and compare the required record types, fields, and relationships. For type-only API changes, preserve existing runtime shape guards and normalization unless explicitly authorized, and test affected compatibility paths. For all-record pagination, inspect query and traversal together and establish deterministic traversal that cannot skip records as processing changes membership/order.
  - For JSON response fields and membership assertions, validate node, presence, type, and exact property/member values before coercion or substring matching where required. Complete-set equality is required only when the ticket asks for it.
  - For suite resource failures, record the exact command, failure site, effective worker heap, and concurrency before changing configuration. Compare the pinned pre-change baseline under equivalent settings and isolate the failing class/new tests where feasible; environment-variable values alone do not prove worker settings. If controlled comparison is unavailable, state that attribution is unverified and keep diagnostic overrides separate from required checks.
  - For changes to developer guides, verify profile, fixture, and setup claims against their creating source and name inspected files. For conditional instructions in shared templates, check condition-present and condition-absent behavior against each documented consumer's independently required fields.
- Keep each check within the ticket's scope; do not infer new browser requirements, investigate unrelated fixtures, or add frameworks, instrumentation, audit tooling, production changes, or unrelated repairs.
- Require module-local commands from the ticket's specified directory and prescribed configuration. A wrong-directory invocation is not evidence; rerun from the specified location and report that result. Inspect dependency-mutating startup targets before parallelizing; serialize dependency preparation with consuming checks and probes. Restore dependencies only after a missing-tool/dependency failure.
- Preserve the exact three-heading handoff format and write to the exact path supplied by the Orchestrator. Do not edit or commit `harness/plan.md`, `harness/runs/`, run records, evaluations, manifests, or other Orchestrator-owned artifacts except the requested handoff and evidence. Keep evidence in the active run's `evidence/`, cite exact relative links and enough context, redact sensitive data, and label screenshots to match their viewport/state. Report SPEC changes and decision conflicts exactly as required. Before committing, follow active repository/session commit-message and trailer requirements.
- When behavior already meets the ticket on the current branch, permit a no-op/resolved handoff only if every criterion is verified, all required checks pass, and the exact inspected HEAD SHA and criterion-by-criterion evidence are reported. Do not create a redundant diff or commit; missing tests or failed checks block a no-op.
- Extend `harness/gates/implementor-guidance-test.py` with named static contract checks and negative controls for the new ownership boundaries, protected inputs, tool/SPEC rules, evidence families, check-directory and dependency rules, handoff path/artifact ownership, and no-op conditions. Keep tests focused on written requirements and representative counterexamples; explicitly state that static tests do not establish runtime agent behavior.
- Do not alter application behavior, general build/test targets, agent permissions, unrelated specifications, historical tickets/runs/lessons, or ticket lifecycle rules. Prerequisites or dependencies: None.

### Lesson provenance

- None. This ticket is based on the user's explicit request to extend the Implementor with da-db's additional procedures.

### Scope-gate allowances

- `harness/gates/implementor-guidance-test.py`
- `harness/plan.md`
- `harness/roles/implementor.md`
- `harness/tickets/Agent-T29.md`
- `harness/tickets/done/Agent-T29.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Run `python3 harness/gates/implementor-guidance-test.py`. Add named positive checks and negative controls for the specified contract additions while preserving existing guidance regressions. Confirm output documents that static assertions do not prove runtime compliance.
- Run `java harness/gates/commit-scope.java --self-test` to confirm the exact declared paths are accepted under existing scope rules; do not broaden the gate.
- Manually review the updated role against every acceptance criterion and the existing FlightLog handoff/evidence rules. Use representative ticket scenarios to check that each instruction is bounded and does not conflict with existing ownership. Runtime agent dispatch is unavailable and is neither required nor claimed.

Standard project checks:

- This role-and-harness-test change requires no application build, project test suite, Checkstyle, or API generation.
- Inspect changed Markdown structure and run `git diff --check`. Before a Markdown commit, confirm `frontend/node_modules/.bin/prettier` is executable; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the changed-file list, and run `git diff --check`.

## One-time manual verification

- Review the resulting Implementor contract against every acceptance criterion, including the distinction between ticket requirements, Orchestrator-owned records, protected-file boundaries, confirmed defects, uncertain observations, and human decisions. Confirm verification guidance remains proportional to the ticket and that no live runtime compliance is claimed.

## Acceptance criteria (the Evaluator judges)

- Implementor ticket resolution, scope, plan/row ownership, protected-file boundaries, pre-work, editing-tool, and SPEC-change rules are explicit, bounded, and consistent with the existing FlightLog workflow.
- Scenario-specific verification guidance covers applicable API/generated outputs, UI/keyboard behavior, producer inventories, fixtures/workflow provenance, negative and process-level failures, preservation, compatibility, JSON, pagination, guides/templates, and suite resource failures without requiring unrelated investigations.
- Check execution uses specified module directories/configuration, handles dependency-mutating setup safely, and reports no-op only with complete verified acceptance and checks. Handoffs use the exact supplied path, cite evidence accurately, and do not modify Orchestrator-owned artifacts.
- The durable contract regression and scope-gate self-test pass; existing handoff/evidence rules remain intact. Static tests and source review are not represented as proof of runtime agent compliance.

## Optional: Specification changes

None.
