# Full-run revisions after implementation commit

Tool-managed full-lane runs support bounded same-run multi-pass revisions; an exhausted, rejected, or unsupported revision still needs owner-directed recovery.

## What Happened

Feature-T24 in run `Feature-T24-20261212-193244` passed implementation commit `248bf9dbccabb62983269945732106a24f2684e0`, then an independent Evaluator found a contrast defect. The Implementor could not run the lifecycle `check` or `commit` command again because the run was already committed and the binding expected the earlier HEAD. The revision used `commit-staged` and created `43a3661bb4792c5f6407d38963562da9a09c105c`. The Evaluator verified the revision, but the original lifecycle runner also rejected closeout because its binding still expected the first implementation commit.

Agent-T86 in run `Agent-T86-20261217-091134` restored bounded same-run multi-pass support in [run-ticket.mjs](../harness/scripts/run-ticket.mjs). The runner now records contiguous pass entries (`currentPass`, `revisionTally`, `passes`) with numbered `handoff-N.md`, `changed-paths-N.txt`, and `evaluation-N.md` artifacts, and adds the run-scoped `revise <run-folder> <evaluation-N.md>` command. Pass 1 consumes no revision; each `revise` verdict opens one next pass up to three revisions and four Implementor passes. Each pass implementation commit has the previous pass implementation commit as its single parent (the baseline for pass 1) and contains exactly that pass's changed paths. Per-pass checks run from the pass entry HEAD and cumulative checks run from the baseline. Approval, closeout, learning-topic closeout, `check-topics`, `amend`, and `human-acceptance-sha-check` bind to the final implementation commit from the last recorded pass. After the third revision's evaluation, the Orchestrator applies the existing failed or `awaiting-human` outcome and does not dispatch a fourth Implementor. The named scenarios `tool-revision-cycle`, `tool-revision-cycle-budget`, `tool-revision-cycle-artifacts`, `tool-revision-cycle-path-scope`, `tool-revision-cycle-binding`, `tool-revision-cycle-record-check`, and `tool-revision-cycle-preserves-existing-paths` in [run-ticket.node-test.mjs](../harness/scripts/run-ticket.node-test.mjs) passed in `check-7/05-profile-1.log`; Evaluator pass 3 accepted the change in `harness/runs/Agent-T86-20261217-091134/evaluation-3.md`.

## Takeaway

For a tool-managed full-lane run, use the runner's bounded revision loop: after a `revise` verdict and while the revision tally is below three, record it with `revise`, dispatch a fresh Implementor with the next numbered handoff, run both gates on the pass changed paths, run `check`, and dispatch a fresh Evaluator with the cumulative baseline diff and revision tally. Bind final approval and closeout to the final pass implementation commit. Owner-authorized manual recovery and replacement remain for exhausted budgets, rejected or unsupported revisions, malformed or legacy state, missing evaluation evidence, an intervening amendment or unrelated commit between passes, and unsupported verdicts. Preserve the implementation commit and verdict in those cases, stop for owner disposition, and follow the existing recovery path without rewriting the pass chain.

## History

- 2026-12-12 (Feature-T24, run `Feature-T24-20261212-193244`, Implementor revision and Evaluator pass 2): initial addition.
- 2026-12-12 (Feature-T24, owner-directed recovery): correct the fallback claim after the runner also rejected closeout.
- 2026-12-17 (FlightLog/Agent-T86, run `Agent-T86-20261217-091134`, Orchestrator closeout): supersede the single-implementation-commit limitation with the restored bounded multi-pass revision loop and keep the remaining owner-recovery limit.
