# Agent-T7. Partition archived runs and audits with separate ID and timestamp fields

## Intent

The archived-run directory and its index currently mix one-off ticket runs with Compliance audits, and the index combines the ticket/check identifier with the run timestamp in one Run ID field. This makes it harder to browse the right kind of history and to compare runs for the same ticket or check.

## Scope and contract

- Update the Archiver contract so archived one-off runs are stored under `harness/runs/archive/runs/<run-id>/` and archived Compliance runs under `harness/runs/archive/audits/<run-id>/`. Keep the original run-folder basename and all evidence filenames unchanged.
- Replace the single mixed run index with a root navigation index and separate run and audit indexes. In the runs index, use distinct `Ticket ID` and `Run date/time` columns; in the audits index, use distinct `Check ID` and `Run date/time` columns. Preserve original locations, outcomes, archived evidence links, and Learner lesson links.
- Apply the split consistently to lessons that refer to archived prompting runs: update the archived-lessons index to separate the ticket/check ID from the prompting run date/time, and repair links to the new runs/audits locations. Keep archived lesson filenames and substantive contents unchanged unless an exact relative-link repair is required; do not split lesson text or alter proposal Application Status.
- Add only the exact archive-index and Archiver-role paths listed under `Scope-gate allowances` to the commit-scope gate's declarable set; do not add a directory-prefix allowance.
- As an explicitly authorized part of this ticket, after the new contract and index format pass fixture checks, the Implementor directly performs the migration by following the updated Archiver procedure. Do not require dispatching or separately invoking an Archiver role; the Implementor session may not have role-dispatch capability. The Orchestrator's recorded successful clean-tree preflight at the run's starting commit is authoritative; immediately before migration, verify the expected branch, starting-commit ancestry and preflight evidence, and that dirty/untracked paths are limited to `harness/plan.md` and the exact active run folder, as specified in `harness/roles/archiver.md`. Do not repeat the clean-tree preflight against these expected Orchestrator-owned changes. Migrate every currently indexed run and audit into its corresponding partition, preserve full folder contents and hashes, and stop on any missing source, destination collision, ignored destination, or unresolved link.
- Update the active plan's links to archived run reports if any are affected. Preserve ticket/check IDs, timestamps, outcomes, and historical evidence; do not change audit ledger results or ticket statuses.
- Keep archiving explicit and retain eligibility, continuation-chain, tracking/ignore, and no-overwrite rules. Do not move active runs or change check definitions.
- Prerequisite: Agent-T5 accepted, so the new ticket and its closeout paths are supported by the refactored commit-scope policy.

### Scope-gate allowances

- `harness/roles/archiver.md`
- `harness/plan.md`
- `harness/runs/archive/README.md`
- `harness/runs/archive/runs/README.md`
- `harness/runs/archive/audits/README.md`
- `harness/lessons/archive/README.md`
- `harness/tickets/Agent-T7.md`
- `harness/tickets/done/Agent-T7.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Use temporary fixtures containing one ticket run, one Compliance audit, and their lessons. Verify the Archiver routes each complete folder to the correct partition, preserves the exact run basename, and emits separate identifier and timestamp columns.
- Verify root, run, audit, and lesson indexes link to the correct locations and retain outcome, evidence, and lesson associations; parse each table row and assert the ID and timestamp are separate fields.
- Verify old-format IDs are parsed only when they match the documented ticket/check and timestamp convention; malformed or ambiguous IDs stop before any move.
- Verify destination collision, missing source, ignored destination, incomplete continuation chain, and unresolved lesson prevent the relevant move without overwriting or changing evidence.
- Verify a successful fixture move preserves recursive file inventories and hashes, leaves the source absent, and updates only the explicitly enumerated relative links and indexes.
- Verify archived lessons keep their filenames, proposal text, and Application Status byte-for-byte unchanged except for any specifically authorized link-only repair.
- For the existing archive migration, compare every moved run's recursive inventory and content hashes before and after; verify every original index entry has exactly one destination entry and every generated link resolves.
- Confirm an ordinary new Archiver invocation can locate eligible runs in both partitions and produces the same split index format without changing active run or lesson records.

Standard project checks:

- Harness-only agent and documentation changes: no application builds, tests, Checkstyle, or API generation are required.
- Run the archive behavior against disposable fixtures before migrating repository records; document the exact candidates, source/destination paths, inventory/hash results, and repaired incoming links for the explicit migration.
- For Markdown changes, inspect changed structure and run `git diff --check`.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; format only authored role/index Markdown, not migrated historical run or lesson records, with `make -o install format-markdown FILES="<exact paths>"`, then run `git diff --check`.

## One-time manual verification

- Implementor-performed: inspect the root archive navigation and both partition indexes; follow representative links for a one-off run and an audit through to their evidence and lesson. Confirm the migrated archived lessons show separate prompting-run ID and timestamp fields without substantive lesson edits.
- Human-only verification: None.

## Acceptance criteria (the Evaluator judges)

- Archived ticket runs and Compliance audits have distinct storage partitions and indexes, while their original run IDs and evidence remain intact.
- Run/check identifiers and run date/time are separate index fields in both archived-run indexes and the archived-lessons prompting-run index.
- Existing archived runs are migrated only through the updated Archiver workflow with verified identical inventories/hashes and repaired links; no record is overwritten, omitted, or silently rewritten.
- Archived lesson bodies, filenames, proposal statuses, ticket statuses, audit outcomes, and active run evidence remain unchanged except for exact necessary relative-link repairs.
- The new Archiver instructions preserve existing eligibility, continuation, tracking, ignore, and explicit-invocation safeguards.

## Optional: Specification changes

None.
