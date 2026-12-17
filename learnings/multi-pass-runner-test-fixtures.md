# Multi-pass runner test fixtures

Multi-pass lifecycle tests need pass-1-seeded artifacts, same-run earlier-pass SHAs, and isolated fixtures with restored tampered state and symlink targets outside the run folder.

## What Happened

In FlightLog ticket Agent-T86, run `Agent-T86-20261217-091134`, [run-ticket.node-test.mjs](../harness/scripts/run-ticket.node-test.mjs) added multi-pass scenarios for the pass-array state in [run-ticket.mjs](../harness/scripts/run-ticket.mjs). The helpers `fullPassCommit` and `multiPassCommitted` build artifacts from pass 1 onward, and `tool-revision-cycle` asserts contiguous `handoff-N.md`, `changed-paths-N.txt`, and `evaluation-N.md` artifacts, single-parent pass commits from the baseline, recorded entry HEADs and path sets, and the final metrics.

Evaluator pass 2 Finding 1 recorded that `tool-revision-cycle-binding` used a SHA from another fixture for the stale `human-acceptance-sha-check` record, which proved only a generic mismatch. Pass 3 replaced it with the same fixture's earlier pass SHA (`freshShas[0]`), asserting the error message names that SHA; the runner message is in `humanAcceptanceShaCheck`. Evaluator pass 2 also verified that tamper helpers restore the original `state.json` bytes after each rejection and that boundary cases use separate fixtures. Symlink targets (`harness/runs/outside-evaluation-1.md`, `handoff-target.md`, `evaluation-target.md`) sit outside the run folder so `scanPassArtifacts` does not treat them as unexpected pass artifacts. Evidence: pass 1 commit `a8bcfb507119d3d5a2719658db6a9e97a90ff50e`, pass 2 commit `b0dc25128ae67c6acd93a6863a703d3a40024986`, pass 3 commit `3c599e152d0fb7830bc4c0163c1b8d971f273f51`, `evaluation-2.md` Finding 1, and `check-7/05-profile-1.log`.

## Takeaway

For multi-pass runner tests, seed split artifacts and commits from pass 1 and assert single-parent order. A test for an earlier-lifecycle SHA must use the same synthetic run's recorded earlier pass SHA, not another fixture's commit. Isolate boundary cases in separate fixtures, restore tampered state bytes after each rejection, and place symlink targets outside the run folder so artifact scanning does not read them.

## History

- 2026-12-17 (FlightLog/Agent-T86, run `Agent-T86-20261217-091134`, Implementor passes 1-3 and Evaluator pass 2 verification): initial addition.
