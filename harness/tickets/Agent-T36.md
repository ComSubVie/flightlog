# Agent-T36. Support authorized archive batches with continuation lessons and link repairs

## Intent

The Archiver cannot represent a continuation chain whose earlier runs have no same-basename lesson, and currently stops on historical references that were already unresolved before a move. This prevents the specifically owner-authorized Agent-T14 chain, and the independently eligible Agent-T34 and Agent-T35 runs and lessons, from being archived with their evidence intact and their links kept valid.

## Scope and contract

- Update only `harness/roles/archiver.md` and `harness/gates/archive-migration-test.py`, in addition to this ticket, its single plan row, and its normal closeout paths. Do not edit the selected run or lesson records during implementation.
- Enable the Archiver's reviewed archive operation to move this exact batch: runs `Agent-T14-20261110-1544`, `Agent-T14-20261110-1552`, `Agent-T14-20261110-1618`, `Agent-T14-20261110-1641`, `Agent-T14-20261110-1719`, `Agent-T14-20261110-1726`, `Agent-T14-20261110-1805`, `Agent-T34-20261111-0921`, and `Agent-T35-20261111-0951`; and lessons `lesson-Agent-T14-20261110-1805.md`, `lesson-Agent-T34-20261111-0921.md`, and `lesson-Agent-T35-20261111-0951.md`. Preserve the existing shared archive layout, basenames, full recursive contents, and token-cost values.
- Apply the already explicit owner authorization only to the seven Agent-T14 runs and their identified eligibility blockers: the earlier six recorded outcomes include stopped and awaiting-human, and Agent-T14-20261110-1726 has an Evaluator revise; the final run is done with a passing Evaluator verdict. Earlier legs lack same-basename lessons, and several have no Evaluator verdict. Preserve each recorded outcome, response, missing/incomplete evidence, and verdict exactly. Do not infer acceptance or turn an incomplete or revise evaluation into a pass. Agent-T34 and Agent-T35 remain subject to normal eligibility; each has a done closeout, a passing Evaluator verdict, and an explicit no-proposals lesson.
- Permit the T14 continuation lesson `harness/lessons/lesson-Agent-T14-20261110-1805.md`, which explicitly analyzes the earlier chain, to serve as the Learner lesson association for each of the seven T14 run-index rows. Do not create placeholder lessons or claim a same-basename lesson exists for an earlier run. Associate each Agent-T34 and Agent-T35 run only with its own matching lesson.
- Produce a uniquely named owner-exception report under `harness/runs/archive/` before moving records. It must identify the exact T14 chain, normal eligibility decision, each run's recorded outcome and available evaluation/lesson evidence, and unresolved blockers. Add discoverable notes outside the run and lesson index tables; preserve the outcome, lesson disposition, and token-cost fields. The report and index entries must not imply that archival resolves any blocker.
- Correct links only when required to preserve a valid reference after these moves or under the exact prior owner authorization. The owner-authorized ticket-link substitutions are:
  - In `harness/runs/Agent-T14-20261110-1544/run.log` and `harness/runs/Agent-T14-20261110-1552/run.log`, change `../../tickets/Agent-T14.md` to `../../../tickets/done/Agent-T14.md` (two occurrences in each file).
  - In `harness/runs/Agent-T14-20261110-1618/run.log`, `harness/runs/Agent-T14-20261110-1641/run.log`, `harness/runs/Agent-T14-20261110-1719/run.log`, and `harness/runs/Agent-T14-20261110-1726/run.log`, change `../../tickets/Agent-T14.md` to `../../../tickets/done/Agent-T14.md` (one occurrence in each file).
  - In `harness/runs/Agent-T14-20261110-1805/run.log`, change `../../tickets/done/Agent-T14.md` to `../../../tickets/done/Agent-T14.md` (one occurrence).
  - In `harness/runs/Agent-T14-20261110-1805/evidence/implementor-revision-checks.md` and `harness/runs/Agent-T14-20261110-1805/evidence/orchestrator-revision-checks.md`, change `../../../tickets/Agent-T14.md` to `../../../../tickets/done/Agent-T14.md` (one occurrence in each file).
  - In `harness/runs/Agent-T34-20261111-0921/run.log`, change `../../tickets/done/Agent-T34.md` to `../../../tickets/done/Agent-T34.md` (two occurrences); in `harness/runs/Agent-T35-20261111-0951/run.log`, change `../../tickets/done/Agent-T35.md` to `../../../tickets/done/Agent-T35.md` (one occurrence).
  - In `harness/lessons/lesson-Agent-T14-20261110-1805.md`, change `../tickets/done/Agent-T34.md` and `../tickets/done/Agent-T35.md` to the corresponding `../../tickets/done/...` targets (one occurrence each).
- The preceding authorization covers 13 exact source-document/old-target/new-target mappings and 16 occurrences only. Do not generalize it to other ticket links or records. Ordinary relative-link rebasing is permitted only where a link resolves before the move and would resolve to a different target after the move; this includes the T14 lesson's links to the Orchestrator and Archiver roles and the T34 run log's `../../plan.md` link.
- Distinguish references that were already unresolved before the move from links made stale by relocation. Preserve pre-existing unresolved historical references byte-for-byte, report them as pre-existing rather than repaired, and do not claim they resolve. Stop on any newly unresolved reference, any additional ticket-link change, or any mismatch in the exact authorized repair set. Keep inline historical paths, link labels, surrounding text, and unrelated evidence unchanged.
- Keep run-folder-relative links between continuation legs unchanged when they resolve after the entire chain moves together. Verify every selected source is tracked and non-ignored, every destination is absent and non-ignored recursively, and all before/after inventories and hashes match except for the exact enumerated href-target changes.
- Preserve the distinct normal eligibility of Agent-T34 and Agent-T35; do not extend the T14 owner exception to any other record. Preserve the existing fail-closed behavior for unselected runs and unapproved repairs.
- Prerequisites or dependencies: None.

### Lesson provenance

- None. This ticket is based on the user's explicit request to enable archival of the named runs and lessons.

### Scope-gate allowances

- `harness/gates/archive-migration-test.py`
- `harness/plan.md`
- `harness/roles/archiver.md`
- `harness/tickets/Agent-T36.md`
- `harness/tickets/done/Agent-T36.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Extend `harness/gates/archive-migration-test.py` with a disposable-repository end-to-end fixture for the exact nine-run, three-lesson batch. Assert that the complete chain and shared continuation-lesson association are represented without placeholder lessons; the run-index outcomes, lesson fields, token costs, exception report, and discoverability notes preserve their specified values; and the run, lesson, and index links resolve after the move.
- In the same fixture, assert all 13 authorized target mappings and 16 occurrences exactly, plus the required ordinary relative-link rebases. Compare source and destination bytes so only those href targets differ; assert labels, inline historical text, valid intra-chain links, all other ticket links, and unrelated files remain unchanged.
- Seed pre-existing unresolved references in immutable historical evidence and assert that planning reports them as pre-existing, leaves their bytes unchanged, and does not misclassify them as relocation repairs. Add negative controls proving a newly unresolved reference, unlisted ticket-link repair, unlisted run, missing chain leg, missing continuation lesson, mismatched association, or missing owner-exception evidence is rejected before any source, destination, index, report, or Git index change.
- Add positive and negative checks for Agent-T34 and Agent-T35 normal eligibility, preservation of T14's per-run outcomes and incomplete/revise/pass Evaluator evidence, recursive tracking/ignore checks, destination collisions, exact index associations, and rollback on execution failure.
- Run `python3 harness/gates/archive-migration-test.py`; all existing archive fixtures and the new named scenarios must pass.
- Run `java harness/gates/commit-scope.java --self-test` and the exact changed-path scope gate; the declared paths must pass and undeclared neighboring paths must remain rejected.

Standard project checks:

- Harness-only Archiver and migration-tool changes: no application builds, tests, Checkstyle, or API generation are required.
- For Markdown changes, inspect changed structure and run `git diff --check`.
- Before the implementation commit, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="harness/roles/archiver.md"` from the repository root. Before closeout, format `harness/plan.md`, `harness/tickets/Agent-T36.md`, and `harness/roles/archiver.md` using their exact paths; after moving the ticket, verify `harness/tickets/done/Agent-T36.md` is byte-identical. Run `git diff --check` before both commits.

## One-time manual verification

None. The disposable-repository fixture can verify the exact reviewed batch, evidence preservation, link resolution, and rejection behavior without moving the live records.

## Acceptance criteria (the Evaluator judges)

- The Archiver contract and reviewed archive operation can represent and archive the complete named T14 continuation chain using its actual later lesson, while preserving all earlier outcomes and unresolved eligibility evidence in an exception report; no earlier run is falsely represented as done or as having a same-basename lesson.
- Agent-T34 and Agent-T35 remain normally eligible and are associated only with their own explicit no-proposals lessons.
- The tool makes exactly the 13 owner-authorized ticket-link mappings and 16 occurrences, plus only links that are otherwise valid before the move and require ordinary relocation rebasing. It preserves pre-existing unresolved historical references and rejects newly unresolved references or any unapproved repair before writes.
- Recursive inventories, hashes, source tracking, destination ignore checks, links, index associations, exception-report discoverability, and failure atomicity are verified by the named durable fixture; all unselected archive candidates and authorization boundaries retain existing fail-closed behavior.
- No application behavior, ticket/check status, historical outcome, human response, Evaluator record, lesson text/disposition, or unrelated archive record changes.

## Optional: Specification changes

None.
