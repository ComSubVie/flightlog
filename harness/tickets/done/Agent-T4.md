# Agent-T4. Apply consolidated lesson proposals to harness guidance

## Intent

Lessons identify repeated gaps in API contract verification and disposition of out-of-scope findings. Apply those proposals to their current owning guidance, consolidate duplicates, and record verified per-proposal application status without rewriting historical evidence or reopening accepted application tickets.

## Scope and contract

- Update `harness/templates/ticket.md` for parameter-shape API work: durable assertions must cover parameter name, location, explicit requiredness boolean, and format. Do not prescribe a new test framework. Source: `lesson-Bug-T1-20261108-1808.md`, proposal 1.
- Update the same template for operation-specific error-documentation work: inventory concrete per-operation error sources, including shared exception mappings and persistence constraints, and assert each operation with a distinct error path. Do not require induced race tests or blanket standard statuses. Source: `lesson-Bug-T5-20261108-1946.md`, proposal 1.
- Update `harness/roles/orchestrator.md` so an accepted handoff/verdict's actionable out-of-scope finding receives a disposition: link an existing follow-up, create a separately scoped ticket through Ticket Author, or explicitly record a named decision needed for human review. Do not expand or block the accepted ticket unless the issue is necessary to its acceptance. Consolidate `lesson-Bug-T2-20261108-1826.md` and `lesson-Bug-T4-20261108-1933.md`, proposal 1, into this single rule.
- Record the concrete password-length versus BCrypt byte-limit finding cited by those lessons as decision needed, with evidence and a named human decision about the public password policy; do not implement a password-policy change in this ticket or silently declare the defect resolved.
- Reconcile both paragraphs of `lesson-FL-T1-20261001-1411.md` against current generated-artifact tracking and exact-path policy. Verify and cite existing equivalent guidance where already applied; never make ignored OpenAPI unconditionally committable or duplicate workflow in the Orchestrator wrapper.
- Reconcile both paragraphs of `lesson-FL-T2-20261001-1513.md` against current owning guidance. Add general legacy-data compatibility test guidance to the ticket template where missing, distinguishing a persisted legacy record read through the public API from an invalid new request. Verify existing exact specification allowances and generation/tracking guidance, adding only missing general guidance. Do not edit the done Feature-T2 ticket or put requirements back into the plan.
- Update only each source lesson's `Application Status` section with per-proposal results and current owning-document headings or lines plus implementation commit evidence. Use applied only for verified guidance; already-covered proposals must cite evidence; policy-incompatible historical suggestions must be explicitly dispositioned with the current owning policy. Pending decisions are not applied. Preserve every original proposal paragraph.
- Eight no-proposal lessons need no substantive edits. Do not modify run records, done tickets, application code, API behavior, generated types, containers, wrappers, archive locations, or unrelated harness workflow.
- Prerequisites: Agent-T1 through Agent-T3 and Bug-T1 through Bug-T5 are done. Archive maintenance is performed separately by Archiver, not by this ticket.
- During accepted closeout, update these six lessons' Agent-T4 links to the done destination in the same closeout commit as the ticket move, preserving all proposal bodies and recorded dispositions.

### Scope-gate allowances

- `harness/templates/ticket.md`
- `harness/roles/orchestrator.md`
- `harness/lessons/lesson-Bug-T1-20261108-1808.md`
- `harness/lessons/lesson-Bug-T2-20261108-1826.md`
- `harness/lessons/lesson-Bug-T4-20261108-1933.md`
- `harness/lessons/lesson-Bug-T5-20261108-1946.md`
- `harness/lessons/lesson-FL-T1-20261001-1411.md`
- `harness/lessons/lesson-FL-T2-20261001-1513.md`

Extend `harness/gates/commit-scope.java` in the same implementation commit only for listed paths not already supported. Keep allowances exact and conditional; do not add a lesson-directory prefix. Record the password decision in this ticket's run log, not through an undeclared product edit.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None; these are agent guidance changes. Use reproducible outside-repository fixtures and evidence review, not claims of autonomous agent runtime testing.

Standard project checks:

- Documentation/harness-only work: no application tests, builds, or API generation required.
- Confirm local Prettier exists; format the exact changed Markdown with `make -o install format-markdown FILES="<exact paths>"`, then run `git diff --check`.
- Compare all six source lessons against their starting revision: only Application Status changes are allowed; proposal bodies remain intact. Assert all remaining lessons and historical run evidence are unchanged.
- Run scope-gate fixtures: each listed exact path passes when declared, fails undeclared, and rejects child paths, unsupported allowances, and unrelated lesson files; retain existing source-prefix and declared-path behavior.
- Check status links and cited current guidance, verify duplicate proposals map to one edit, and inventory every historical paragraph's disposition.

## One-time manual verification

- Implementor and Evaluator independently walk through parameter-shape, error-documentation, and persisted-legacy compatibility examples using the revised template, including missing location/requiredness and overlooked persistence error sources.
- Walk through accepted runs with an existing follow-up, a newly scoped finding, and an unresolved product decision. Each must record a concrete disposition without changing the current ticket's scope or suppressing the uncertainty.
- Verify an applied lesson is supported by current guidance, a ticketed proposal remains unresolved, and the password decision remains explicitly pending without a runtime fix.

## Acceptance criteria (the Evaluator judges)

- All six source lessons' proposals/paragraphs have a traceable disposition; duplicates are consolidated and no historical policy-incompatible edit is applied literally.
- The three actionable API/out-of-scope guidance gaps and any missing general legacy compatibility guidance are addressed in current owners.
- Application Status distinguishes ticketed, verified applied/already covered, and explicit non-application or pending decision; no ticket completion alone proves application.
- Historical evidence, application behavior, accepted ticket requirements, and exact scope policy are preserved; applicable checks pass.

## Optional: Specification changes

None.
