# Orchestrator independent gate results

Reviewed branch: `ticket/Agent-T14`.

Archive-maintenance commit: `59b7c2d67e88fa796268160ea054dec4b3f4e210` (parent `16945afa2cf227553da8f46c0bd720fcadd41fb8`).

## Required checks rerun by the Orchestrator

All commands ran from the repository root and exited 0:

- `java harness/gates/handoff-complete.java harness/runs/Agent-T14-20261110-1726/archive-maintenance-handoff.md` — PASS, `OK: handoff note complete`.
- `python3 harness/gates/archive-migration-test.py --verify-relocation-report harness/runs/Agent-T14-20261110-1641/evidence/archive-relocation.json` — PASS, four shared roots and exact repairs/inventories verified.
- `python3 harness/gates/archive-migration-test.py --check` — PASS, 67 split archive entries, lesson fields/associations, navigation, and links.
- `python3 harness/gates/archive-migration-test.py` — PASS, all 34 fixtures.
- `python3 harness/gates/token-cost-test.py` — PASS, live archive and plan checks, historical snapshot integrity, aggregation, provenance, audit, and scope fixtures.
- `java harness/gates/commit-scope.java --self-test` — PASS, 183 commit-scope fixtures and 17 static Ticket Author wrapper fixtures.
- `java harness/gates/commit-scope.java harness/runs/Agent-T14-20261110-1641/evidence/archive-index-path-manifest.txt harness/runs/Agent-T14-20261110-1641/evidence/ticket-scope-allowances.txt` — PASS, `OK: commit scope clean`.
- `git diff --check HEAD^ HEAD`, `git diff --check`, and `git diff --cached --check` — PASS.
- `make -o install format-markdown FILES="harness/plan.md harness/archive/README.md harness/archive/runs/README.md harness/archive/audits/README.md harness/archive/lessons/README.md"` — PASS; repository Prettier reported every exact authored Markdown file unchanged. Historical run, lesson, and exception records were not formatted.
- Explicit post-commit assertions — PASS; all four old source roots are absent and all four requested destinations exist.

## Commit and tree scope

`git diff-tree --name-status -r HEAD` contains exactly the four authorized move trees, the two owner-authorized exception report files, and `harness/plan.md`; no path outside those exact archive roots and plan was committed. The commit body includes the required `Archive-Maintenance: Agent-T14` trailer and separately attributes the Agent-T14 `Status` change. The 147 repair entries reconcile with [`historical-link-change-verification.md`](historical-link-change-verification.md); exact historical bytes are independently compared in the same record.

At final verification, branch/HEAD were `ticket/Agent-T14` / `59b7c2d67e88fa796268160ea054dec4b3f4e210`, with zero staged paths and zero modified tracked files. The 44 untracked paths were exactly the preserved run-local evidence: 30 under run 1641, 6 under run 1719, and 8 under run 1726. No active or prior run evidence was staged in the archive commit.

The Implementor's required manual navigation is documented, with the three target paths and basenames, in [`implementor-dispatch-1-verification.md`](implementor-dispatch-1-verification.md).
