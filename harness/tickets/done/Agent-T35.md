# Agent-T35. Reconcile all archive repair permissions before migration

## Intent

Archive relocation can involve many distinct historical link repairs. If the complete repair list is not reconciled against ticket scope and prior human decisions before migration begins, the Orchestrator may need successive pauses to authorize additional exact repairs. Make that review complete and auditable without weakening the existing fail-closed authorization boundary.

## Scope and contract

- Update only `harness/roles/archiver.md` and `harness/gates/archive-migration-test.py`, in addition to this ticket, its plan row, and its exact lesson-provenance status entry.
- Before the first migration write, reconcile every entry in the complete no-write repair plan against the ticket's exact scope, generally permitted relocation-only repairs, and any recorded owner authorizations. Distinguish ordinary target changes caused solely by moving their source document from plan-cell, ticket-link, historical-record, or other policy-sensitive changes.
- Present all unresolved policy or scope conflicts together in one exact request, listing each source document, old target, new target, and occurrence count. Do not treat inclusion in a relocation plan as authorization, infer permission from a similar earlier decision, or proceed until every required ticket amendment and human decision is recorded. If the repair plan changes after authorization, repeat the complete reconciliation and stop on any newly uncovered repair.
- Preserve existing human authority, exact-path scope controls, historical-byte protections, and relocation behavior. Do not broaden permitted link repairs or edit archived records as part of this ticket.
- Extend the archive-migration regression with a mixed repair fixture that includes ordinary relocation-relative links and multiple policy-sensitive document categories. Assert the complete no-write plan reports every repair with exact source document, old/new target, and occurrence count, and that planning leaves source files, destinations, and indexes unchanged. Include a bounded authorization-reconciliation assertion that reports every uncovered repair together and does not treat an authorized subset as permission for the remainder.
- Prerequisites or dependencies: None.

### Lesson provenance

- Source: `harness/lessons/lesson-Agent-T14-20261110-1805.md`, Proposal 2.

The source lesson remains `tracked, not applied` until an independent Evaluator pass and verification of the change in the current owning document.

### Scope-gate allowances

- `harness/gates/archive-migration-test.py`
- `harness/lessons/lesson-Agent-T14-20261110-1805.md`
- `harness/plan.md`
- `harness/roles/archiver.md`
- `harness/tickets/Agent-T35.md`
- `harness/tickets/done/Agent-T35.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Run `python3 harness/gates/archive-migration-test.py`; verify the mixed fixture reports the complete exact repair set before writes, reports all uncovered authorizations together, rejects an authorized subset as incomplete, and preserves sources, destinations, and indexes on the no-write path.
- Run `java harness/gates/commit-scope.java --self-test` and the exact changed-path scope gate; verify the declared paths pass and unrelated paths remain rejected.

Standard project checks:

- Harness-only Archiver and migration-tool changes: no application builds, tests, Checkstyle, or API generation are required.
- For Markdown changes, inspect changed structure and run `git diff --check`.
- Before the implementation commit, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="harness/roles/archiver.md"` from the repository root. Before closeout, format `harness/plan.md`, `harness/tickets/Agent-T35.md`, and `harness/lessons/lesson-Agent-T14-20261110-1805.md` with their exact paths; after moving the ticket, verify `harness/tickets/done/Agent-T35.md` is byte-identical. Run `git diff --check` before both commits.

## One-time manual verification

- None; the no-write mixed fixture verifies the complete repair list and preservation boundary.

## Acceptance criteria (the Evaluator judges)

- The Archiver procedure requires complete repair-to-authorization reconciliation and one consolidated request for all unresolved conflicts before migration writes.
- The durable mixed fixture proves the complete exact repair set is reported, an authorized subset does not authorize remaining repairs, and the no-write path preserves source files, destinations, and indexes.
- Existing exact authorization, relocation, link-preservation, and archive-index behavior remains unchanged; no generalized repair permission is introduced.

## Optional: Specification changes

None.
