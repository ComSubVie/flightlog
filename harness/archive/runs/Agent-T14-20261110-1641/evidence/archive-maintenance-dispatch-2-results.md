# Agent-T14 archive maintenance dispatch 2 results

## Boundary and readiness

Before relocation, `git branch --show-current` returned `ticket/Agent-T14`; `git rev-parse HEAD` returned `804f23c81c2ff6fa52e9112f112cd03d8ca7dd72`; `git merge-base --is-ancestor a084e79a8544ffcb63fcb873fac54c6a5e9f2a25 HEAD` returned exit status 0. The complete `git status --short` output matched the Orchestrator readiness record exactly:

```text
 M harness/plan.md
?? harness/runs/Agent-T14-20261110-1641/
```

`git diff -- harness/plan.md` showed only the authorized Orchestrator lifecycle update for Agent-T14, `awaiting-human` to `in-progress`; no plan content cell was changed before relocation. I did not rerun clean-tree preflight.

The exact pre-reviewed move plan, eight-path index manifest, and source inventory are `archive-relocation-plan.json`, `archive-index-path-manifest.txt`, and `archive-before-inventory.json`. The plan authorizes only the four roots and repairs described there and in the retained human authorization records.

## Operation and checks

- Command: `python3 harness/gates/archive-migration-test.py --relocate --report harness/runs/Agent-T14-20261110-1641/evidence/archive-relocation.json`
  - Exit status 0. Output: `OK: shared archive roots relocated; recursive inventories, hashes and links verified; harness/runs/Agent-T14-20261110-1641/evidence/archive-relocation.json`
  - The generated report is `archive-relocation.json`.
- Command: `python3 harness/gates/archive-migration-test.py --check --report harness/runs/Agent-T14-20261110-1641/evidence/archive-relocation.json`
  - Exit status 0. Output: `OK: 67 split archive entries, lesson fields/associations, navigation and links`
- Command: `python3 harness/gates/archive-migration-test.py`
  - Exit status 0; all 34 fixtures passed, including collision/missing-source, ignored and untracked descendants, malformed names, unresolved references, exact repairs, and rollback/atomicity cases. Output ended `Ran 34 tests in 14.360s` and `OK`.
- Command: `java harness/gates/commit-scope.java --self-test`
  - Exit status 0. The self-test reported PASS for exact declarations and rejected undeclared/neighbouring paths, including archive-scope cases.
- Command: `python3 harness/gates/token-cost-test.py`
  - **FAILED; exit status 1.** Live-plan and two live-plan fixture checks printed `OK`, then `test_historical_snapshot_integrity` failed. It attempted `git show 7e0402f6fff8f4d81ef7bfcad927c7f2902afbc0:harness/archive/runs/README.md`; Git reported that the path exists on disk but not in that historical revision. The script raised: `AssertionError: required historical input unavailable: 7e0402f6fff8f4d81ef7bfcad927c7f2902afbc0:harness/archive/runs/README.md; restore the pinned Git objects (do not substitute HEAD)`.

The token-cost check failure is an acceptance-check blocker. In accordance with the dispatch instruction to stop on any failed check, no source changes, follow-up checks, manual navigation, or archive-maintenance commit were made after detecting it. The relocation is present in the working tree and remains uncommitted. Run evidence has not been staged.
