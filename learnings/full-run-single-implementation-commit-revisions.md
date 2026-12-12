# Full-run revisions after implementation commit

A tool-managed full-lane run expects one implementation commit, so a later code revision needs the documented path-limited commit fallback.

## What Happened

Feature-T24 in run `Feature-T24-20261212-193244` passed implementation commit `248bf9dbccabb62983269945732106a24f2684e0`, then an independent Evaluator found a contrast defect. The Implementor could not run the lifecycle `check` or `commit` command again because the run was already committed and the binding expected the earlier HEAD. The revision therefore used the documented `commit-staged` fallback for a path-limited commit and created `43a3661bb4792c5f6407d38963562da9a09c105c`. The Evaluator verified the commit parent, scope, tree, and trailer.

## Takeaway

Before a revision on an already committed full-lane run, preserve the existing implementation commit and use `commit-staged` only for a focused path-limited revision, as documented in `harness/commit-messages.md`. Do not attempt to reset run state or create a second `run-ticket.mjs commit`; rerun applicable project checks directly and retain a fresh evaluator verdict.

## History

- 2026-12-12 (Feature-T24, run `Feature-T24-20261212-193244`, Implementor revision and Evaluator pass 2): initial addition.
