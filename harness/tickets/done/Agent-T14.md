# Agent-T14. Move archived records under a shared archive root

## Intent

Archived lessons, ticket runs, and Compliance audits are stored in separate archive locations, so archive roles and indexes must navigate multiple roots. Consolidate the three archives under `harness/archive/` while preserving historical records and reliable lookup.

## Scope and contract

- Move the complete `harness/lessons/archive/` tree to `harness/archive/lessons/`, `harness/runs/archive/runs/` to `harness/archive/runs/`, and `harness/runs/archive/audits/` to `harness/archive/audits/`. Preserve every record basename, nested path, file content except authorized relative-link repairs, identifier, outcome, token-cost value, and lesson association. Do not move active runs or alter ticket/check statuses or results.
- Move the shared archive landing index from `harness/runs/archive/README.md` to `harness/archive/README.md` so it links to the new lesson, run, and audit indexes. Update relative links in the moved indexes and any other authored navigation made stale by relocation.
- Update `harness/roles/archiver.md` and `harness/roles/learner.md` so storage, index lookup, continuation resolution, and lesson lookup use the new paths. Keep active run lookup and all other role responsibilities unchanged.
- T14-specific Compliance `Run`-cell authorization for this migration only: In the existing `Compliance checks` table in `harness/plan.md`, for rows Compliance-01, Compliance-02, Compliance-03, and Compliance-04, the only editable non-`Status` cell in each row is `Run`. Change only these exact href targets: Compliance-01 `runs/archive/audits/Compliance-01-20261109-0847/report.md` to `archive/audits/Compliance-01-20261109-0847/report.md`; Compliance-02 `runs/archive/audits/Compliance-02-20261109-0850/report.md` to `archive/audits/Compliance-02-20261109-0850/report.md`; Compliance-03 `runs/archive/audits/Compliance-03-20261109-0901/report.md` to `archive/audits/Compliance-03-20261109-0901/report.md`; Compliance-04 `runs/archive/audits/Compliance-04-20261109-0911/report.md` to `archive/audits/Compliance-04-20261109-0911/report.md`. Every other cell and row stays byte-identical, including cadence, last-run time, result/status, and description. This authorization does not generalize to any other ticket or path.
- Update `harness/gates/archive-migration-test.py` to exercise the old-to-new layout migration with disposable repositories, including recursive inventory and hash preservation, exact relative-link repair, collisions, missing sources, ignored/untracked descendants, and atomic stop behavior. Update `harness/gates/token-cost-test.py` to read the relocated run and audit indexes.
- Update `harness/gates/commit-scope.java` to declare only the exact new archive index paths listed below, with no `harness/archive/` directory-prefix allowance. Its tests must accept those exact paths only when individually declared and reject neighboring or nested unrelated paths.
- Execute the repository archive relocation as an explicit archive-maintenance operation using `Archive-Maintenance: Agent-T14`, separate from the ordinary implementation commit. Keep a complete exact-path manifest and before/after recursive inventories and hashes as run-local evidence; scope-gate the ordinary implementation commit and the exact archive-index path manifest using the ticket declarations. Do not broaden ordinary scope rules to authorize archived record trees.
- Preserve historical run and lesson evidence byte-for-byte except for exact relative Markdown link targets that become invalid solely because of this move. Record each permitted repair explicitly and verify that no other historical content changes.
- Remove all old archive directories and indexes after migration; do not leave stale or duplicate indexes at old locations.
- Prerequisites or dependencies: None.

### Scope-gate allowances

- `harness/gates/archive-migration-test.py`
- `harness/gates/commit-scope.java`
- `harness/gates/token-cost-test.py`
- `harness/plan.md`
- `harness/roles/archiver.md`
- `harness/roles/learner.md`
- `harness/runs/archive/README.md`
- `harness/runs/archive/audits/README.md`
- `harness/runs/archive/runs/README.md`
- `harness/lessons/archive/README.md`
- `harness/archive/README.md`
- `harness/archive/audits/README.md`
- `harness/archive/lessons/README.md`
- `harness/archive/runs/README.md`
- `harness/tickets/Agent-T14.md`
- `harness/tickets/done/Agent-T14.md`

Add the exact destination index paths to the commit-scope gate's declarable set as needed; do not add a directory prefix or general archive-file allowance.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Run `python3 harness/gates/archive-migration-test.py`. Disposable fixtures must verify all three archive trees and the shared landing index move to their exact destinations, preserve recursive file/directory inventories and hashes, and repair only enumerated relative links.
- The fixture suite must prove missing sources, destination collisions, ignored or untracked descendants, malformed archive names, and unresolved references stop the batch without partial moves or changed evidence.
- Run `python3 harness/gates/token-cost-test.py` and verify token-cost rows and evidence links resolve from the new archive indexes without changing their values or provenance.
- Run `java harness/gates/commit-scope.java --self-test` and verify each new index path is accepted only when exactly declared; nearby files, arbitrary `harness/archive/` descendants, and broad directory declarations remain rejected.
- Compare all repository archived records before and after the migration: every source has exactly one destination, all record basenames and non-link content are preserved, all generated index links resolve, and no archived or active record is lost or duplicated.
- Confirm historical ticket/check outcomes, Compliance ledger rows, archived lesson proposal text and Application Status, and token-cost values remain unchanged.

Standard project checks:

- Harness-only role, gate, and documentation changes: no application builds, tests, Checkstyle, or API generation are required.
- Run the repository archive verification command (`python3 harness/gates/archive-migration-test.py --check`) after migration and retain its result in run evidence.
- For Markdown changes, inspect changed structure and run `git diff --check`.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; format the exact changed authored Markdown paths with `make -o install format-markdown FILES="<paths>"` from the repository root. Do not format historical run or lesson records; run `git diff --check` after formatting.

## One-time manual verification

- Implementor-performed: navigate from `harness/archive/README.md` to a one-off run, a Compliance audit, and an archived lesson; verify each linked record exists at the new location and retains its original basename.
- Human-only verification: None.

## Acceptance criteria (the Evaluator judges)

- All three requested archive trees are located under `harness/archive/`, and the shared landing index resolves the three new indexes.
- Archiver and Learner instructions consistently resolve archived runs, audits, lessons, and continuation links using the new paths.
- The durable migration and token-cost fixtures pass, every migrated record and authorized link repair is accounted for, and no unrelated path is permitted by the scope gate.
- Historical evidence, statuses, outcomes, audit results, and token-cost values are preserved; active run behavior is unchanged.

## Optional: Specification changes

None.
