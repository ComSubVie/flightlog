# Agent-T23. Track lesson application through ticket closeout

## Intent

Lessons can remain marked “tracked, not applied” after a follow-up ticket is accepted, even when the requested guidance is present. Connect ticket closeout back to every applicable source or duplicate lesson proposal so their application statuses remain truthful and discoverable.

## Scope and contract

- Update `harness/roles/ticket-author.md`, `harness/templates/ticket.md`, `harness/roles/learner.md`, and `harness/roles/orchestrator.md` to preserve and process exact lesson provenance. A ticket sourced from a lesson must identify its exact lesson path and proposal number; when an existing ticket is known to address a duplicate proposal, associate that exact additional lesson and proposal too. Support multiple proposals and lessons per ticket without creating duplicate tickets or treating an unrelated similar topic as a confirmed duplicate.
- When a ticket is authored, refined, or an existing open ticket is reconciled with a duplicate proposal, retain its existing sources and record each confirmed association in the ticket specification and in the relevant lesson's Application Status as tracked, not applied. If a duplicate is discovered after a ticket is done, do not edit the completed specification: record the association in the lesson status only after verifying the existing accepted evaluation and owning-document evidence; otherwise report it as unresolved. Resolve current active or archived lesson locations through the existing indexes; use exact IDs and proposal numbers. If an association, proposal, ticket, path, or required permission is missing or ambiguous, preserve existing evidence and surface the specific blocker instead of guessing or silently omitting it.
- Before accepted closeout, have the Orchestrator reconcile every associated proposal against the accepted implementation and its current owning document. Only after a passing independent evaluation and verified application, update each matching status to applied, linking the completed ticket and the actual owning-document evidence. If a proposal is only partially addressed, not verified, or the ticket fails, stops, or awaits human input, do not mark it applied; retain a truthful tracked or unresolved status and report the evidence and required disposition.
- Commit verified status updates with accepted closeout, not in the Implementor's implementation commit. Make the workflow safe to resume without duplicate associations, status entries, or overwritten changes; verify each associated lesson and its link after closeout. Do not equate ticket creation, a done row alone, or a duplicate claim with evidence of application. Preserve independent evaluation, existing ticket outcomes, and existing run evidence.
- Support active and archived lessons without changing proposal text or historical run records. For an archived lesson, allow only its explicitly associated Application Status entry and corresponding archive-index disposition to change; preserve all other content and links, verify exact changes, and keep the archive index accurate and discoverable. Update `harness/roles/archiver.md` only as necessary to permit this narrow closeout update while preserving archive safeguards. No archive moves or retrospective reconciliation are part of this ticket.
- Respect exact scope-gate authorization: for any lesson-status or archive-index change, the relevant ticket must declare the exact paths; do not authorize a directory prefix or silently broaden scope. If archived lesson paths cannot currently be declared, adjust `harness/gates/commit-scope.java` narrowly to permit exact declarations for archived lesson filenames and test declared, undeclared, and unrelated paths. The actual closeout must still validate its exact changed paths and never pass undeclared paths.
- Add the durable standard-library regression `harness/gates/lesson-application-test.py`, and declare only that exact test path in the gate if necessary. Keep reusable tests at that path and per-run fixtures and evidence out of implementation commits. Static role-contract tests and synthetic closeout fixtures do not establish that agents follow instructions at runtime.
- Do not alter application behavior, completed ticket specifications, historical run evidence, unrelated lessons, role permissions, or ticket outcomes. Do not create or edit an actual historical lesson as a test fixture. Prerequisites or dependencies: None.

### Scope-gate allowances

- `harness/gates/commit-scope.java`
- `harness/gates/lesson-application-test.py`
- `harness/plan.md`
- `harness/roles/archiver.md`
- `harness/roles/learner.md`
- `harness/roles/orchestrator.md`
- `harness/roles/ticket-author.md`
- `harness/templates/ticket.md`
- `harness/tickets/Agent-T23.md`
- `harness/tickets/done/Agent-T23.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Run `python3 harness/gates/lesson-application-test.py`. Assert written guidance covers exact source and duplicate provenance, multiple distinct associations, tracked-versus-applied status, independent passing evaluation, owning-document verification, exact scope declarations, and safe retry. Include negative controls for missing guidance and explicitly report that static checks do not prove agent runtime compliance.
- Exercise synthetic closeout scenarios for a sourced proposal, a confirmed duplicate in another lesson, multiple proposals, an unrelated similar proposal, an archived lesson and its index, and a repeated closeout. Also exercise a duplicate discovered after ticket completion, without changing its completed specification. Assert only verified matching statuses become applied, both ticket and owning evidence links resolve, unrelated content and outcomes are unchanged, and retries do not duplicate entries.
- Exercise failed, stopped, awaiting-human, missing or ambiguous association, undeclared path, partial implementation, and missing owning-evidence cases. Assert none is marked applied, no unrelated evidence is overwritten, and the blocker remains explicit.
- Run `java harness/gates/commit-scope.java --self-test` and the exact implementation changed-path scope gate. Verify any newly declarable test or archived lesson path passes only when exactly declared; undeclared and neighboring paths remain rejected.

Standard project checks:

- Harness-only guidance and gate changes require no application builds, tests, Checkstyle, or API generation.
- Inspect changed Markdown structure. Before a Markdown commit, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the changed-file list, and run `git diff --check`.

## One-time manual verification

- Evaluator-performed: trace a ticket linked to one original and one duplicate proposal from ticket authoring through accepted closeout, including an archived lesson, and verify role ownership, evidence requirements, exact scope declarations, archive-index consistency, and failure handling. This is a source/contract review, not a live multi-agent execution.

## Acceptance criteria (the Evaluator judges)

- Sourced and confirmed duplicate lesson proposals remain explicitly associated with the implementing ticket, including multiple associations and archived lessons.
- Only independently accepted and verified application is recorded as applied; failures, partial work, ambiguous matches, and missing evidence never become success-shaped statuses.
- Accepted closeout updates each associated status and any applicable archive index safely and idempotently, preserves unrelated historical content, and uses exact authorized paths.
- The durable regression and scope-gate checks pass, and their runtime-compliance limitation is explicit. Existing application behavior, independent evaluation, run evidence, and unrelated records remain unchanged.

## Optional: Specification changes

None.
