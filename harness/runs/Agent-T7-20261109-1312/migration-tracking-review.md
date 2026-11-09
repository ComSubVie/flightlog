# Agent-T7 reconstructed tracking and ignore evidence

## Timing and preserved evidence

These checks were reconstructed **after migration**, during Implementor revision cycle 1. They are not a claim that detailed tracking/ignore results were recorded contemporaneously before the moves. The original [migration report](migration.json), its inventories/hashes, first handoff, first verdict, and migrated evidence remain unchanged. No migration or archival operation was rerun.

The immutable starting tree is `4df8cbd3c7e0630640119da27ba535ec6ad5ba5e`. The actual evidence/handoff commit and original reviewed endpoint is `5ce609773f9796b2b348da693c362f76d65b4a06`, not the invalid reference described by the preserved evaluator verdict. The reviewed original diff is `4df8cbd3c7e0630640119da27ba535ec6ad5ba5e..5ce609773f9796b2b348da693c362f76d65b4a06`.

## Reproduction and results

Ran `python3 harness/runs/Agent-T7-20261109-1312/reconstruct_tracking.py`. It passed and generated [migration-tracking-reconstructed.json](migration-tracking-reconstructed.json), with the exact source/destination paths of all 92 files, all 17 folder counts, starting blob IDs/SHA-256 values, ignore-policy provenance, and 394 exact command argument arrays, exit statuses, stdout and stderr results. It writes only a new evidence report in this active run folder and refuses to overwrite an existing report. For reproduction, use a disposable checkout without that generated report; never remove or replace this preserved evidence.

For each exact original folder, `git ls-tree -r --name-only 4df8cbd3c7e0630640119da27ba535ec6ad5ba5e -- <source>` exactly matched the report's recursive file inventory. For each file, `git ls-tree <starting-commit> -- <source-file>` returned a blob entry at the exact path (tracked); `git cat-file -e <starting-commit>:<source-file>` exited 0 (present); SHA-256 of `git cat-file blob <starting-commit>:<source-file>` matched its original report hash. All 92 passed, and the complete original archive file set equals the selected set.

For every exact destination file, `git ls-files --error-unmatch -- <destination-file>` exited 0 and `git check-ignore --no-index -q -- <destination-file>` exited **1**, meaning nonignored under actual current Git settings, even though destinations are now tracked. There were 92 successful checks of each kind, not merely checks of partition directories.

| Basename                    | Partition | Verified files |
| --------------------------- | --------- | -------------- |
| Agent-T1-20261108-1653      | runs      | 6              |
| Agent-T2-20261108-1701      | runs      | 9              |
| Agent-T3-20261108-1729      | runs      | 5              |
| Agent-T4-20261108-2125      | runs      | 9              |
| Agent-T5-20261109-1045      | runs      | 6              |
| Bug-T1-20261108-1808        | runs      | 9              |
| Bug-T2-20261108-1826        | runs      | 6              |
| Bug-T3-20261108-1902        | runs      | 6              |
| Bug-T4-20261108-1933        | runs      | 6              |
| Bug-T5-20261108-1946        | runs      | 9              |
| Bug-T6-20261108-2154        | runs      | 9              |
| Compliance-01-20261108-1625 | audits    | 1              |
| Compliance-02-20261108-1628 | audits    | 1              |
| Compliance-03-20261108-1641 | audits    | 1              |
| Compliance-04-20261108-1647 | audits    | 1              |
| FL-T1-20261001-1411         | runs      | 4              |
| FL-T2-20261001-1513         | runs      | 4              |

Total: **17 folders, 13 runs, 4 audits, 92 files**. Exact full old/new paths are recorded in the JSON's `folders` and `files` arrays.

## Ignore-policy comparison and limitation

`git diff --exit-code <starting-commit> HEAD -- .gitignore ':(glob)**/.gitignore'` and the corresponding comparison against the working tree both exited 0. `git log --format=%H <starting-commit>..HEAD -- .gitignore ':(glob)**/.gitignore'` returned no commits: no intervening policy edits or reversions. The starting tree contains only root `.gitignore`; its starting/current SHA-256 is `00ee0d7593a0d7aa55549e6fa3cd92a7c4983a2dd4275d9cef4e3d365acce53a`. Every existing applicable ancestor `.gitignore` for source/destination paths belongs to that unchanged set; there are no new applicable untracked rules.

`git config --show-origin --get-all core.excludesfile` exited 1 (unset); the effective relevant config reports only `file:.git/config core.ignorecase true`. `.git/info/exclude` contains comments only, and the default global `/Users/markusschabel/.config/git/ignore` is absent. Both `.git/config` and `.git/info/exclude` have modification times on 2026-10-01, before this run. Their current content/hashes/metadata are recorded in the JSON. These observations support unchanged applicable local settings, and this pass made no ignore/config changes.

Unlike versioned `.gitignore`, unmanaged config and exclude files cannot be recovered from the starting commit. No pre-migration snapshot exists to prove their historical contents immutably. This limitation is retained rather than falsely labeling current checks as contemporaneous. All destination results are current real no-index ignore checks.

## Regression verification

`python3 harness/runs/Agent-T7-20261109-1312/archive_tool.py --self-test` passed all **16** fixtures, including source-only ignored/untracked and nonignored/untracked sources. The second candidate fails tracking validation while the first remains unmoved. Fixtures assert unchanged source/destination bytes, directory sets, and Git index, and confirm the source-only ignore pattern does not ignore the destination.

`--check` passed all 17 split entries and links. `--verify-report harness/runs/Agent-T7-20261109-1312/migration.json` passed all original mappings, inventories, hashes, outcomes, lessons and repair links. All 107 commit-scope fixtures and both existing exact-path scope gates passed; declarations and allowances were not changed.
