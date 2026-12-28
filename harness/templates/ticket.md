# <ticket-id>. <Short imperative title>

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

<!-- Use Agent-T<n> for agent workflow/harness changes, Feature-T<n> for new application functionality, Bug-T<n> for correcting defective existing behavior/API contracts (including generated API documentation), Dev-T<n> for development infrastructure/tooling, or Optimization-T<n> for improving performance, resource use, or efficiency. Optimization improves performance, resource use, or efficiency; correcting defective existing behavior remains Bug. Compliance-<nn> is reserved for recurring audit definitions with the Auditor lifecycle, not one-off repair tickets. Classify by primary deliverable; an audit finding gets a separate appropriately typed ticket. Allocate the next unused positive integer independently within each one-off type considering open and done specs. Do not reuse retired IDs or overwrite a destination. -->

One-off specifications use `harness/tickets/<type>-T<n>.md` while open and move to `harness/tickets/done/<type>-T<n>.md` only on accepted Orchestrator closeout. Compliance definitions remain under `harness/checks/`; they are not archived as one-off tickets.

## Execution profile

<Use the [shared lifecycle profile](../README.md) for tool-managed execution. Replace every placeholder with an exact requirement. Select lightweight only for documentation or mechanical changes that preserve behavior, security, API contracts, dependencies, and workflow policy. Use full for uncertainty or required independent review. Remove this entire section for the existing manual full workflow.>

For a tool-managed ticket, list every exact implementation path required to change, create, delete, rename, or generate as a tracked file, including tests and both old and new paths for a rename. Every required implementation path must appear in `paths`; every required path outside built-in scope must also appear as an exact supported scope-gate allowance under `Additional implementation paths`. Allowances do not add runner paths. Do not infer or automatically add paths; resolve an unapproved or unsupported required path before finalizing.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": ["<exact repository-relative implementation path>"],
  "checks": []
}
```

## Intent

<Describe the user-visible problem or desired outcome, who is affected, and the current behavior.>

### Source

<Include this section only for tickets grounded in a report or finding. Put the run ID, report entry, and quoted evidence on one `Source:` line. If the ticket body cites any file line or range, capture the exact full `git rev-parse HEAD` before writing the ticket, and put that SHA and every line citation on the same `Source:` line. Omit this section when there is no source evidence.>

Source: <run ID, report entry, quoted evidence; full revision SHA and all path:line citations when applicable>

## Scope and contract

- <State the exact behavior, constraints, compatibility requirements, exclusions, and affected roles/surfaces.>
- <Feature: identify the added behavior. Bug: identify the existing defect and regression verification. Agent/Dev: identify affected workflow/tooling.>
- <For a lesson-derived ticket, include a `### Lesson provenance` section with one exact relative lesson path and proposal number per confirmed source association. List additional confirmed duplicate proposals separately; do not treat topic similarity as confirmation, and do not create duplicate tickets for one proposal.>
- <For each source or duplicate proposal, start at `pending; not applied`. Once the linked follow-up ticket is opened and indexed, the Orchestrator records `tracked, not applied` and the ticket link. Only after independent Evaluator pass and owning-document verification does the Orchestrator record `applied` with that evidence. If the owner explicitly declines the proposal, record `not applied` with the decision source and reason. Failed, stopped, awaiting-human, partial, or unresolved work is never `applied`.>
- <Compliance definitions: retain cadence, inspection scope, and evidence requirements; do not use this one-off ticket template for routine audit runs.>
- <For API work, name the endpoint/schema changes and required OpenAPI/type generation and review. For constrained numeric query or request filters that arrive as text, state the accepted numeric grammar, say whether tokens the runtime numeric type cannot represent (for example exponent-overflow values) must be accepted or rejected with the standard validation error, and name tests for that outcome on both minimum and maximum bounds. For accepted decimal values, specify precision/scale and rounding or preservation semantics grounded in the existing domain; name mutation-response and later read/list round-trip assertions for accepted values beyond prior storage scale. If persistence representation changes, require an upgrade regression that preserves existing values without prescribing a storage strategy or adding numeric restrictions.>
- <For tickets that handle generated OpenAPI format validation, derive the format inventory from the specified pre-change generated contract, identify every affected format or an owner-approved subset, and keep the scope, checks, and acceptance criteria aligned with that inventory.>
- <For API validation changes, state both the intended runtime constraints and the generated-schema constraints. Say which outcome governs if both cannot be met, or require an owner decision; do not invent a product choice or prescribe a generation strategy.>
- <For dependency changes, inventory the relevant direct and transitive packages, exact dependency paths, manifests and lockfiles, audit findings and advisory IDs (or state that none apply), and deprecation metadata. For npm work, use `npm outdated` for direct updates, `npm outdated --all` for transitive context, `npm audit` for vulnerability status, `npm explain <package>` for dependency paths, and inspect lockfile deprecation metadata as applicable. Include `npm ls <package>` evidence when optional, absent, or invalid graph entries need explanation. Keep commands proportionate to the requested inventory; record unavailable, unpatched, or major-only findings and why they are not changed.>
- <Tracked learning-topic updates are Orchestrator closeout work, not Implementor edits. Workers record candidates in their normal handoff or verdict artifacts. If an update is explicitly required, a manual full-lane ticket may name its exact path under Additional Orchestrator-closeout-only paths, not as an implementation or profile path; a tool-managed ticket may name only a supported `learnings/<lowercase-kebab-case-name>.md` closeout topic and must not list `learnings/README.md` or another tracked learning file under that heading.>
- <For move or rename work, require a read-only link-impact inventory before implementation. List the exact files, plan rows and cells, and old-to-new link targets the ticket authorizes, and name historical links that must stay unchanged. Do not use a blanket instruction to repair broken links; refine the ticket if the inventory finds an unnamed change.>
- <For a ticket that moves UI controls, changes route, navigation, or role access, or changes a shared documented behavior or presentation contract and its documentation-review check finds statements that the ticket's own change makes false, require a read-only documentation-impact inventory of tracked documentation, such as `README.md`, `docs/architecture.md`, and affected specifications, for statements made false by the change. List each exact affected file and stale statement, and either add it to `Execution profile.paths` (and `Additional implementation paths` when it is outside the built-in scope) or name a follow-up ticket for it. Name the exact files the ticket's documentation-review check covers, and require stale statements found outside that set to be recorded as follow-ups. Every file that a documentation-review check asks the Implementor to update must be an exact execution profile path and, when it is outside the built-in scope, have a supported scope-gate allowance. Mark a file that is reviewed without edit permission as review-only, and record stale statements found in a review-only file as follow-up work instead of editing them in the ticket. Limit this to behavior moves, access changes, or shared documented behavior or presentation contract changes where tracked prose can become false by the ticket's own change; do not authorize blanket edits to unrelated documentation or edits to statements the ticket's own change does not make false.>
- <For merge/import behavior that validates resulting relationships while preserving omitted records, explicitly distinguish incoming relationships, unchanged supported historical relationships, and historical relationships newly invalidated by changed records. Name the required strict incoming validation, change-sensitive rejection, and no-op preservation cases; do not require blanket rejection of previously supported stored states.>
- <For nullable or optional API properties with constraints, require semantic validation of the actual generated combined schema, including null, omitted optional requests, valid and invalid values, and required nullable responses. Reuse an existing validator when available; do not require new dependencies.>
- <For UI work, name affected views, states, and accessibility expectations. When a ticket changes text color, name the background surface, text size, minimum contrast target, and a durable assertion or repeatable contrast check; limit this to changed text colors and do not require a new dependency. When a ticket requires matching or reusing the text colors of an existing component, state whether the minimum contrast target applies to those reused colors or only to colors the change introduces. When a reused color misses the target, record its measured contrast and say that the existing token stays unchanged or name a follow-up. Limit this to tickets that reuse or copy existing text colors; do not require contrast assertions for unchanged tokens.>
- <For tickets that change Spring profiles or profile-scoped startup components, state the intended behavior for relevant combined profiles. Name durable tests that verify the selected runtime beans and startup side effects with synthetic configuration and data. If the combined-profile behavior needs an owner decision, record the question in the ticket and leave the affected acceptance criteria unresolved until the owner decides.>
- <List prerequisites or dependencies, or say None.>

### Lesson provenance

- <Source: `harness/lessons/<exact-filename>.md`, Proposal <number>. Add one entry for each confirmed association; use `None` for tickets with no lesson provenance.>
- <Orchestrator closeout: reconcile each exact association only after an independent passing evaluation and current owning-document verification. Verify both ticket and owning-document links resolve; preserve tracked/unresolved status for failed, stopped, awaiting-human, partial, ambiguous, or unverified work, and make retries idempotent.>

### Scope-gate allowances

<Replace `<ticket-id>` below with this ticket's exact ID. Retain the reserved closeout entries and list every exact additional implementation path needed outside the built-in commit-scope allowlist. Each path must already be declarable by the gate unless this ticket explicitly assigns an owner-authorized exact declarable-path extension with independently permitted gate-source changes and preservation tests; that exception follows the [Orchestrator's staged readiness procedure](../roles/orchestrator.md). The Orchestrator preserves the implementation allowance file for implementation checks and creates a separate closeout allowance input that adds all ticket-declared Orchestrator-closeout-only paths; any new closeout-only paths use the [bounded closeout-only refinement](../roles/orchestrator.md). An allowance does not grant an Implementor permission to edit a lifecycle file. Generated files must follow the repository's tracking policy.>

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/<ticket-id>.md`
- `harness/tickets/done/<ticket-id>.md`

Additional Orchestrator-closeout-only paths:

- <List exact known dependent-ticket paths needing relative-link-only repairs, or say None. These do not grant implementation permission.>

Additional implementation paths:

- <List exact paths, or say None.>

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks. For lightweight execution, the responsible agent runs them through the shared lifecycle tool. A profile's checks add to the automatic project checks. They do not replace acceptance criteria.

Durable automated tests:

- <For each acceptance behavior, name the automated test and its observable assertion, including relevant failure, boundary, fallback, and authorization cases.>
- For each narrow path or exception the ticket explicitly allows through a gate, require a durable positive test that passes the gate and at least one later validation step. Keep rejection cases for adjacent disallowed changes beside that test, and do not treat rejection-only tests as coverage for an allowed-path requirement. Keep this bounded to ticket-named allowed paths and their immediate follow-on validation; do not require an exhaustive cross-product or a new test framework.
- <When a ticket names a reusable mechanism or durable test, verify that the test can measure the requested behavior with that mechanism. If no DOM node, rectangle, or other direct object exists, name feasible equivalent evidence, such as a mechanism invariant, wiring assertion, runtime observation, or pre-capture calculation.>
- <For an optional validator, define exactly what makes it available, give acquisition and verification steps without an unapproved project dependency, and state fallback evidence if it cannot be obtained. Require it only when it is the sole local check for syntax the target platform rejects before execution; specify its reproducible acquisition method in that case.>
- Map every testable behavior in Scope and contract to an Acceptance criterion and a named durable assertion; do not omit a requirement merely because it was not repeated in Acceptance criteria. For explicit cancel-no-request requirements, name a browser test that observes request starts across the Cancel action, not just unchanged records or absence of one mutation method. For keyboard/focus requirements, name a browser test using actual browser keyboard input and observed focus before and after the action; component-dispatched events, mouse activation, static screenshots, or a generic manual step do not substitute for that evidence.
- For merge/import behavior covered by the relationship-boundary requirement above, name public regressions proving strict validation of incoming relationships, rejection when an incoming change newly invalidates an omitted dependent record, and preservation of an unchanged supported historical relationship on a no-op merge.
- For tickets already requiring route-bound stale-response handling, identify each deferred request's source record, current visit and eventual revisited record. Name an away-and-back same-record case and an interleaving where stale work finishes while the current visit's reads remain pending. Assert the ticket-relevant selected record, loading, permissions and error state both then and after current reads finish; compare the authoritative result with the actual deferred mutation's target and submitted values where applicable. Use component tests for controlled interleavings and browser checks only where already required; do not prescribe internal component access, a particular production implementation, mandatory mutation tooling or a general concurrency matrix.
- For API authorization behavior affected by a ticket, identify the caller identity or role for each required allowed and denied case. If an operation requires authentication but has no role restriction, require a successful authenticated non-admin caller. Where role or resource rules apply, name allowed and denied callers that exercise those rules; do not rely on an admin-only success or an unspecified authenticated caller. Keep these cases limited to the authorization behavior affected by the ticket.
- For tickets that add or rely on repeatable verification tooling, distinguish reusable test code from per-run reports, manifests, logs, and other evidence. Name the exact repository paths for any new reusable test deliverables, and list exact additional paths in `Scope-gate allowances` when they are outside the built-in allowlist. Keep run-specific outputs and evidence in the active run folder; do not include them as implementation-commit paths.
- For file-seeded fixture tickets, enumerate the ticket-required public fields and complete relationship sets for each relevant record, including timestamps. When the fixture contract fixes the complete set, require test-owned expected sets rather than first-member or membership-only assertions; do not derive expectations from the importer or require complete-set equality for unrelated membership checks.
- When a ticket requires isolated local services or persistence for tests, identify inherited environment/configuration inputs that could redirect persistence and name a synthetic override regression proving the launched runtime remains on an ephemeral per-run store without forwarding those overrides.
- When an opt-in seeded profile must ignore inherited bootstrap identities or credentials, name an active-profile test with synthetic overrides, including a fixture-name collision when replacement is possible. Assert the expected user inventory and successful fixture logins separately from the inactive-profile control preserving ordinary bootstrap behavior. Do not inspect real environment secrets, change login policy, or require identity-isolation tests when the ticket does not require that boundary.
- When a launcher must clean up the process groups it owns, name tests with an owned descendant and an unrelated synthetic process/group. Cover ordinary shutdown and startup failure, asserting termination of owned descendants, survival of the unrelated control, and a nonzero root-command exit for startup failure. Use exact test-owned PIDs/PGIDs for cleanup; do not prescribe a new supervisor, broad process termination, or process-group semantics for launchers that do not own groups.
- When browser-check acceptance requires a control to be visible, name a visible-control success case and a negative regression for a control with layout geometry that is hidden by CSS on itself or an ancestor (for example, `visibility: hidden` or zero opacity); the hidden control must not satisfy the visibility assertion.
- For validation-boundary work, identify applicable bypass paths such as early returns, blank or absent-value guards, and configuration skip conditions; require tests that prove invalid input cannot bypass validation through those paths.
- For API contract work that changes parameter shapes, durable assertions verify each parameter's name, location, explicit `required` boolean, and format.
- For operation-specific error-documentation work, inventory concrete per-operation error sources, including shared exception mappings and persistence constraints, and assert each operation with a distinct error path. Do not require induced race tests or blanket standard statuses.
- For API compatibility work involving persisted legacy data, test reading a persisted legacy record through the public API and distinguish that from rejecting an invalid new request.
- When `Scope and contract` says one failure condition wins over another, name a durable test that submits input failing both conditions and asserts the winning message and status. Keep it to precedence rules the ticket states; do not require a matrix over every condition pair or new tooling.
- When a message named in the contract must use a resolved record field instead of a request input column, name a durable test that sets the input column to different text and then asserts the resolved value, once for each message the ticket ties to resolved values. Limit this to messages the contract already says use resolved values; it requires no fixture change for other tests.
- When a contract groups repeated values into one entry and requires a unique list of source locations, and the input can produce the same exact grouped value twice in one source row, name a durable fixture that does that and an assertion proving the grouped value appears once and the source row appears once in its list. Keep this limited to contracts that already require deduplication and unique source lists; do not add cases where one row cannot produce the same exact value twice, and do not prescribe a new test framework.

Standard project checks (retain only those that apply):

- Backend changes: from `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Backend API annotation changes: from `backend/`, run `./gradlew generateOpenApi` and review `contracts/openapi.yaml`; from `frontend/`, run `npm run api:types` when generated frontend types consume the change, then review the diff.
- Documentation-only or harness-only changes: no application build or test checks are required; state that explicitly. Harness changes must also run the documented gate self-tests in `harness/README.md` that read the changed files. For a change to `harness/gates/`, `harness/roles/`, `harness/templates/`, agent wrappers, `harness/checks/`, or `harness/plan.md`, run `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test`. For a wrapper change, also run the wrapper test in `harness/README.md`: `java harness/gates/TicketAuthorWrapperTest.java`.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, the Implementor confirms `frontend/node_modules/.bin/prettier` is available, runs `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root as the pre-commit step, and reviews the exact changed-file list; the Evaluator reruns Prettier check mode on those exact paths. Run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- <Give reproducible steps and the expected observation, or say None. Distinguish human-only checks from checks the Implementor can perform.>

## Acceptance criteria

The Evaluator judges full-lane changes. The executing agent judges an explicitly eligible lightweight change. Both judge the complete declared scope, not only passing commands.

- <State specific, externally observable outcomes and required regression behavior.>
- <State applicable project checks and that behavior outside the declared scope remains unchanged.>
- <For lesson-provenance work, require that the implementation commit does not edit lesson files or change proposal statuses and that the lesson and owning-document links named in ### Lesson provenance resolve.>

## Optional: Specification changes

<Name which SPEC files may change and the consistency review required, or say None.>
