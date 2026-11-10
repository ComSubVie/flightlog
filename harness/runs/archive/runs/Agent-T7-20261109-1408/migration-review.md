# Agent-T7 retry: verification in place

No archive operation was rerun. No historical run, lesson, index, ticket/check record, or prior Agent-T7 evidence was edited. The original migration remains at `fcf6630515ad1557af801c2f57a6b2cea895d460`. Its original [report](../Agent-T7-20261109-1312/migration.json), [eligibility and exact-link review](../Agent-T7-20261109-1312/migration-review.md), and preserved [Evaluator findings](../Agent-T7-20261109-1312/evaluator-verdict-1.md) were inspected before implementation.

## Reconstructed tracking and ignore evidence

`python3 harness/runs/Agent-T7-20261109-1408/verify-existing.py` passed. Its [new JSON report](migration-reconstructed.json) contains every exact source/destination path, all folder inventories, 92 file hashes and tracking results, all 17 lesson hashes, ignore-policy provenance, and exact executed command arrays/results. It checks the original immutable starting tree `4df8cbd3c7e0630640119da27ba535ec6ad5ba5e`, not just the previous reconstruction's assertions.

All 17 original mixed-index rows map exactly once to 13 ticket-run and four audit destinations, preserving identifier, date/time, original location, outcome, evidence filename, and lesson association. All 92 source paths exist as tracked blobs in that starting tree; each source SHA-256 equals its original inventory hash. Current recursive destination inventories equal the original migration report's after-inventories. Comparing actual bytes to source blobs allows only the two enumerated run-log target substitutions; all other run bytes and all 17 lesson files, including proposal text and Application Status, are unchanged. The lesson index's 19 repaired target occurrences resolve. No original source directory remains.

Every destination file is currently tracked (`git ls-files --error-unmatch` exit 0), and every source/destination path and recursive entry passes current `git check-ignore --no-index -q` with exit 1 (nonignored). All applicable versioned ignore policy is byte-identical to the starting tree, with no intervening edits/reversions and no new applicable untracked `.gitignore`. Current `core.excludesfile` is unset, local exclude contains comments only, and the default global ignore file is absent.

These are **post-migration reconstructed** checks, not contemporaneous pre-migration observations. Immutable Git proves source tracking/content and unchanged versioned ignore rules. No historical unmanaged Git config/exclude snapshot exists; current checks cannot prove those settings' historical contents. This limitation is retained rather than overstating the result.

## Evidence reference correction

Git verified the actual evidence/handoff commit as `5ce609773f9796b2b348da693c362f76d65b4a06` with `git rev-parse --verify 5ce609773f9796b2b348da693c362f76d65b4a06^{commit}`. Its exact four changed paths and the reviewed original diff endpoint `4df8cbd3c7e0630640119da27ba535ec6ad5ba5e..5ce609773f9796b2b348da693c362f76d65b4a06` were verified against Git and are recorded in the JSON. Both endpoints are ancestors of current HEAD. This correction is recorded in the current run log; prior logs and verdicts are preserved.

## Navigation and durable checks

Manually followed root navigation to both partition indexes, then `Agent-T1-20261108-1653/run-log.md` and `Compliance-01-20261108-1625/report.md`, and their exact archived lessons. The run is done and the audit is clean; the lesson index separates prompting identifier/date-time and retains disposition evidence. All four indexes' generated links resolve. The active plan has no links requiring repair.

`python3 harness/gates/archive-migration-test.py` passed all 17 disposable tests outside repository records. These include source-only ignored/untracked, nonignored/untracked, and ignored-but-tracked sources, plus ignored destinations; every rejected batch preserves file bytes, directory sets, and Git index. Successful fixtures verify exact repairs, inventories/hashes, and ordinary subsequent ticket/audit archival without changing nonselected active or historical records.

`python3 harness/gates/archive-migration-test.py --check` passed all 17 existing split entries; `python3 harness/gates/archive-migration-test.py --verify-report harness/runs/Agent-T7-20261109-1312/migration.json` passed original associations, inventories, hashes, and repaired links. `java harness/gates/commit-scope.java --self-test` passed all 114 fixtures. No application builds, tests, Checkstyle, or API generation are required for these harness-only changes.
