# Dev-T14. Rewrite tracked documentation in Simple English

## Intent

The project has many tracked Markdown files. Their language and reading level differ. Use Simple English for the project’s documentation and for new documentation written by people and agents. Keep every fact, rule, and technical detail the same.

## Scope and contract

- The exact baseline is commit `1b4eef17808dcbbbe5204294e332fc587b90d053`. The conversion set is the 169 tracked Markdown files listed under `Additional implementation paths`. This set comes from all tracked `*.md` files at that commit, minus `harness/plan.md`, `harness/runs/`, and `harness/archive/`. Do not add Markdown files that were not in that baseline set.
- Rewrite human-written English in every file in the conversion set. This includes headings, paragraphs, lists, table text, captions, image alt text, link labels, template comments, agent descriptions, tickets, completed ticket specifications, and tracked files under `learnings/`. Review every file, even if it already uses Simple English. Record each file as `rewritten` or `already Simple English`; do not skip a file without a reason.
- Keep each completed or active ticket’s ID and exact title unchanged. These titles are the labels used by `harness/plan.md`, which this ticket cannot change. Rewrite the rest of each ticket’s prose. Keep every ticket’s requirements, decisions, status, result, date, and links unchanged.
- In the prose, use common words, short sentences, active voice, and one main idea in each sentence. Explain needed technical terms in plain words. Do not remove a technical detail to make a sentence shorter. Keep proper names, project terms, UI labels, quoted literal text, API names, identifiers, values, commands, paths, and code exactly as they are.
- Keep code, comments inside code, code fences, inline code, commands, YAML or JSON structure, machine-readable metadata, API contracts, generated declarations, and examples unchanged. Human-readable text in an agent `description` may be rewritten, but keep its frontmatter keys and structure unchanged.
- Keep image files, screenshots, and other binary or media assets unchanged. Rewrite prose in an in-scope Markdown caption, alt text, or link label, but keep its image target and file path unchanged.
- Add one shared Simple English rule to `CLAUDE.md`. Make every agent role and agent wrapper point to the same rule, and make all three templates follow it. State the same rule in both developer-guideline files. Keep these instructions consistent: use plain words and short active sentences, explain needed jargon, and never change technical meaning or syntax.
- The only code change allowed is to `harness/gates/commit-scope.java`. Add the exact new declarable paths listed below and tests for them. The current gate does not allow these eleven paths as ticket declarations. The user asked to adapt the agent harness, so this exact-path extension is part of the requested work. Do not add a prefix, wildcard, or other path.
- Do not change application code or behavior, tests outside the gate's built-in self-tests, image files, or generated files. Do not run `make user-guide` or `make openapi`. `docs/user-guide/` is ignored generated output. `contracts/openapi.yaml` is ignored generated output. Leave generated API declarations unchanged.
- Do not use existing content under `harness/runs/` or `harness/archive/` as source material. Do not rewrite, format, move, stage, or commit files there. Normal active run records required by the harness are workflow evidence, not conversion targets. Do not read or change untracked or ignored project files. In particular, `harness/lessons/` is ignored by `.gitignore` and is not part of the tracked conversion set. Do not add any project files.
- `harness/plan.md` is a status index with Orchestrator-owned lifecycle changes, so do not edit it for this ticket. The new `Dev-T14` ticket is also not part of the conversion set. The Orchestrator changes only the new plan row and ticket status as required by the normal ticket workflow.
- Do not change the file path part of any Markdown link. If changing a heading changes its link fragment, update only that fragment and verify that it reaches the same section. Do not fix unrelated links or make other content changes.
- Prerequisites or dependencies: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T14.md`
- `harness/tickets/done/Dev-T14.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `.github/agents/archiver.agent.md`
- `.github/agents/auditor.agent.md`
- `.github/agents/evaluator.agent.md`
- `.github/agents/implementor.agent.md`
- `.github/agents/learner.agent.md`
- `.github/agents/orchestrator.agent.md`
- `.github/agents/ticket-author.agent.md`
- `CLAUDE.md`
- `README.md`
- `backend/DEV-GUIDELINES.md`
- `backend/README.md`
- `backend/SPEC.md`
- `docs/SPEC.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `docs/user-guide-content/viewer.md`
- `frontend/DEV-GUIDELINES.md`
- `frontend/README.md`
- `frontend/SPEC.md`
- `harness/checks/Compliance-01.md`
- `harness/checks/Compliance-02.md`
- `harness/checks/Compliance-03.md`
- `harness/checks/Compliance-04.md`
- `harness/checks/Compliance-05.md`
- `harness/checks/Compliance-07.md`
- `harness/commit-messages.md`
- `harness/roles/archiver.md`
- `harness/roles/auditor.md`
- `harness/roles/evaluator.md`
- `harness/roles/implementor.md`
- `harness/roles/learner.md`
- `harness/roles/orchestrator.md`
- `harness/roles/ticket-author.md`
- `harness/templates/human-acceptance.md`
- `harness/templates/lesson.md`
- `harness/templates/ticket.md`
- `harness/tickets/Agent-T1.md`
- `harness/tickets/Feature-T23.md`
- `harness/tickets/done/Agent-T44.md`
- `harness/tickets/done/Bug-T1.md`
- `harness/tickets/done/Bug-T10.md`
- `harness/tickets/done/Bug-T2.md`
- `harness/tickets/done/Bug-T3.md`
- `harness/tickets/done/Bug-T4.md`
- `harness/tickets/done/Bug-T5.md`
- `harness/tickets/done/Bug-T6.md`
- `harness/tickets/done/Bug-T7.md`
- `harness/tickets/done/Bug-T8.md`
- `harness/tickets/done/Bug-T9.md`
- `harness/tickets/done/Dev-T1.md`
- `harness/tickets/done/Dev-T10.md`
- `harness/tickets/done/Dev-T11.md`
- `harness/tickets/done/Dev-T12.md`
- `harness/tickets/done/Dev-T13.md`
- `harness/tickets/done/Dev-T2.md`
- `harness/tickets/done/Dev-T3.md`
- `harness/tickets/done/Dev-T4.md`
- `harness/tickets/done/Dev-T5.md`
- `harness/tickets/done/Dev-T6.md`
- `harness/tickets/done/Dev-T7.md`
- `harness/tickets/done/Dev-T8.md`
- `harness/tickets/done/Dev-T9.md`
- `harness/tickets/done/Feature-T1.md`
- `harness/tickets/done/Feature-T10.md`
- `harness/tickets/done/Feature-T11.md`
- `harness/tickets/done/Feature-T12.md`
- `harness/tickets/done/Feature-T13.md`
- `harness/tickets/done/Feature-T14.md`
- `harness/tickets/done/Feature-T15.md`
- `harness/tickets/done/Feature-T16.md`
- `harness/tickets/done/Feature-T17.md`
- `harness/tickets/done/Feature-T18.md`
- `harness/tickets/done/Feature-T19.md`
- `harness/tickets/done/Feature-T2.md`
- `harness/tickets/done/Feature-T20.md`
- `harness/tickets/done/Feature-T21.md`
- `harness/tickets/done/Feature-T22.md`
- `harness/tickets/done/Feature-T3.md`
- `harness/tickets/done/Feature-T4.md`
- `harness/tickets/done/Feature-T5.md`
- `harness/tickets/done/Feature-T6.md`
- `harness/tickets/done/Feature-T7.md`
- `harness/tickets/done/Feature-T8.md`
- `harness/tickets/done/Feature-T9.md`
- `learnings/README.md`
- `learnings/learner/isolation-for-local-test-runtimes.md`
- `learnings/learner/privacy-guard-dom-collection.md`
- `learnings/learner/trace-rendered-ui-observations.md`
- `learnings/orchestrator/accept-negotiation-contract-tests.md`
- `learnings/orchestrator/ambiguous-reference-selector-options.md`
- `learnings/orchestrator/async-view-visit-generations.md`
- `learnings/orchestrator/backup-decimal-merge-equality.md`
- `learnings/orchestrator/backup-relationship-omission-semantics.md`
- `learnings/orchestrator/backup-snapshot-test-evidence.md`
- `learnings/orchestrator/browser-dot-segment-normalization.md`
- `learnings/orchestrator/browser-resize-render-readiness.md`
- `learnings/orchestrator/browser-saved-export-validation.md`
- `learnings/orchestrator/cdp-parsed-response-readiness.md`
- `learnings/orchestrator/cdp-screenshot-clip-coordinate-spaces.md`
- `learnings/orchestrator/changed-fixture-consumer-regressions.md`
- `learnings/orchestrator/classpath-resource-precedence-tests.md`
- `learnings/orchestrator/combined-openapi-schema-semantics.md`
- `learnings/orchestrator/complete-nested-dialog-draft-snapshots.md`
- `learnings/orchestrator/completed-animation-fixed-dialog-captures.md`
- `learnings/orchestrator/dependent-selector-failure-diagnostics.md`
- `learnings/orchestrator/direct-role-mutation-denial-tests.md`
- `learnings/orchestrator/disabled-control-actionability.md`
- `learnings/orchestrator/ecmascript-schema-runtime-whitespace.md`
- `learnings/orchestrator/empty-state-create-focus-return.md`
- `learnings/orchestrator/exact-decimal-api-semantics.md`
- `learnings/orchestrator/exact-declarations-for-built-in-scope-paths.md`
- `learnings/orchestrator/exact-guide-capture-privacy-exceptions.md`
- `learnings/orchestrator/exclusive-browser-evidence-directories.md`
- `learnings/orchestrator/export-inventory-fixture-identities.md`
- `learnings/orchestrator/fail-closed-active-run-preflight.md`
- `learnings/orchestrator/fixture-isolation-for-count-sensitive-browser-flows.md`
- `learnings/orchestrator/flat-json-dto-grouping.md`
- `learnings/orchestrator/flight-import-text-interoperability.md`
- `learnings/orchestrator/flush-replacement-deletes-before-reuse.md`
- `learnings/orchestrator/format-specific-export-limit-tests.md`
- `learnings/orchestrator/generated-client-declaration-sync.md`
- `learnings/orchestrator/geospatial-browser-assertions.md`
- `learnings/orchestrator/guide-capture-fixture-reachability.md`
- `learnings/orchestrator/h2-lock-wait-state-visibility.md`
- `learnings/orchestrator/history-derived-target-metadata-requires-retained-references.md`
- `learnings/orchestrator/idempotent-password-upserts.md`
- `learnings/orchestrator/immutable-set-null-validation.md`
- `learnings/orchestrator/isolated-build-output-directory-prerequisite.md`
- `learnings/orchestrator/jackson-java-time-module.md`
- `learnings/orchestrator/json-numeric-token-scale.md`
- `learnings/orchestrator/legacy-merge-nullable-destinations.md`
- `learnings/orchestrator/legacy-preview-token-state-binding.md`
- `learnings/orchestrator/legacy-transfer-response-count-defaults.md`
- `learnings/orchestrator/make-install-fallback-directory.md`
- `learnings/orchestrator/method-specific-browser-api-waits.md`
- `learnings/orchestrator/migration-preservation-fixture-evidence.md`
- `learnings/orchestrator/modal-close-save-generations.md`
- `learnings/orchestrator/mutation-fixture-record-identity.md`
- `learnings/orchestrator/native-select-typeahead-cdp-input.md`
- `learnings/orchestrator/nonblank-size-openapi-precedence.md`
- `learnings/orchestrator/normalized-response-schema-patterns.md`
- `learnings/orchestrator/preserving-historical-flight-edges-in-merges.md`
- `learnings/orchestrator/process-group-cleanup-regressions.md`
- `learnings/orchestrator/profile-scoped-share-authorization.md`
- `learnings/orchestrator/repeated-query-parameter-contracts.md`
- `learnings/orchestrator/replacement-session-epoch-invalidation.md`
- `learnings/orchestrator/retained-assignment-role-boundaries.md`
- `learnings/orchestrator/reuse-canonical-pagination-validation.md`
- `learnings/orchestrator/role-result-provenance-after-transport-failure.md`
- `learnings/orchestrator/runtime-merge-and-dev-seeding.md`
- `learnings/orchestrator/scenario-scoped-browser-api-waits.md`
- `learnings/orchestrator/scope-manifest-commit-diff-parity.md`
- `learnings/orchestrator/scrollable-ancestor-capture-clipping.md`
- `learnings/orchestrator/separate-live-assembly-and-final-submit-status.md`
- `learnings/orchestrator/shared-seed-guide-projections.md`
- `learnings/orchestrator/spa-transition-visibility-readiness.md`
- `learnings/orchestrator/static-documentation-credential-scans.md`
- `learnings/orchestrator/status-specific-openapi-success-responses.md`
- `learnings/orchestrator/synchronous-mockmvc-fixture-lifetime.md`
- `learnings/orchestrator/teleported-map-picker-mobile.md`
- `learnings/orchestrator/transfer-identity-backfill-and-seed-keys.md`
- `learnings/orchestrator/ui-mutation-readiness-requires-rendered-state.md`
- `learnings/orchestrator/ui-role-journey-permission-expectations.md`
- `learnings/orchestrator/user-guide-capture-inventory-tests.md`
- `learnings/orchestrator/validate-legacy-input-before-adaptation.md`
- `learnings/orchestrator/variable-url-examples.md`
- `learnings/orchestrator/versioned-image-import-preserves-canonical-bytes.md`
- `learnings/orchestrator/xlsx-import-numeric-cell-boundaries.md`
- `learnings/orchestrator/xml-carriage-return-roundtrips.md`

The following paths are new exact declarations in `harness/gates/commit-scope.java`; do not add any other path:

- `.github/agents/archiver.agent.md`
- `.github/agents/auditor.agent.md`
- `.github/agents/learner.agent.md`
- `CLAUDE.md`
- `backend/README.md`
- `frontend/README.md`
- `harness/commit-messages.md`
- `harness/templates/lesson.md`
- `learnings/learner/isolation-for-local-test-runtimes.md`
- `learnings/learner/privacy-guard-dom-collection.md`
- `learnings/learner/trace-rendered-ui-observations.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- `commit-scope-documentation-declarations` in `harness/gates/commit-scope.java --self-test`: each of the eleven new exact paths passes as both a changed path and a ticket declaration when that exact path is declared, and fails when the declaration is missing. Keep the existing accepted-path, rejected-path, malformed-path, prefix, wildcard, and unrelated-path controls passing. The new declarations must not allow a nearby or unrelated path.
- `documentation-inventory-coverage` (manual): use a name-only list from the baseline commit, keep only tracked `*.md` files, and remove exactly `harness/runs/`, `harness/archive/`, and `harness/plan.md`. Compare it with the 169 paths listed in this ticket. Keep a per-file review record in the active run report, with each path marked `rewritten` or `already Simple English`. The Implementor and Evaluator must each review every path, not a sample. The record is evidence only; do not add a project file. The repository has no separate documentation-inventory tool.
- `documentation-boundary` (manual): compare changed paths with the ticket's exact list and `harness/gates/commit-scope.java`. Confirm that no application source, unrelated test, image, generated output, user-owned untracked file, `harness/plan.md`, or conversion content under `harness/runs/` or `harness/archive/` changed. Confirm that no project file was added. Do not count normal active run records required by the harness as implementation files.
- `documentation-links` (manual): use the link review process in `harness/checks/Compliance-04.md` for every file in the conversion set. Report relative links and image targets as resolved, broken, or not checked, and external links as skipped. There must be no new broken local link. If a changed heading breaks a local link fragment, update only that fragment and verify it reaches the same section. Do not inspect targets under the excluded run or archive paths.
- `documentation-format` (automated): run the repository Prettier check on the exact Markdown conversion set, format changed Markdown with `make -o install format-markdown FILES="<exact changed Markdown paths>"` before commit, and run `git diff --check`. Do not format paths outside the conversion set.

Standard project checks:

- This is a documentation and harness change. No application build or application test is required. Run `java harness/gates/commit-scope.java --self-test`, the link review, the Markdown checks above, and `git diff --check`.
- Before a commit with Markdown, confirm `frontend/node_modules/.bin/prettier` exists. Run the required Make target with exactly the Markdown paths in that commit.

## One-time manual verification

- The Implementor and Evaluator each compare every in-scope file with its version at the baseline commit. Check that the prose is simple and direct, every section and requirement remains, technical facts and examples remain exact, and no new rule or meaning was added. Mark each reviewed path in the run record. Do not use a sample as a substitute for a full review; the repository has no Simple English checker.
- Review `CLAUDE.md`, both developer-guideline files, all seven role files, all seven agent wrappers, and all three templates together. Confirm that each future documentation author is told to use the same Simple English rule and that no instruction conflicts with it.
- Review every changed Markdown link and image reference. Confirm that file paths still resolve and that any changed heading fragment reaches the same section. Report pre-existing broken links separately; do not repair unrelated links.

## Acceptance criteria (the Evaluator judges)

- All 169 paths in the exact conversion set have an Implementor and an independent Evaluator review record. Every path is either rewritten in Simple English or is confirmed to already meet the rule. No path is silently skipped.
- All human-written English prose in the conversion set uses common words, short active sentences, and clear explanations for needed technical terms. Each file keeps its original facts, requirements, decisions, examples, and technical meaning. Code, commands, identifiers, API contracts, values, paths, machine-readable syntax, and assets remain unchanged.
- The shared Simple English rule appears in `CLAUDE.md` and is followed consistently by all agent roles, agent wrappers, templates, and both developer-guideline files. The ticket IDs and titles remain consistent with the unchanged plan index.
- Completed ticket specifications and tracked `learnings/` notes are rewritten only for language. Their recorded requirements and outcomes remain unchanged. No existing run or archive content, or any user-owned untracked or ignored project file, is used or changed. Normal active run records required by the harness are not conversion targets.
- Only the exact eleven new gate declarations are added. Their positive and negative tests pass, and all existing scope-gate controls still pass. No other path becomes allowed.
- The link review reports no new broken local link. All changed Markdown passes Prettier and `git diff --check`. No application behavior changes, application builds, or application tests are part of this ticket.

## Optional: Specification changes

`docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md` may change only to make their English simpler. Keep every product rule, API contract, name, value, and technical detail unchanged. Check all three files for conflicting wording after the rewrite.
