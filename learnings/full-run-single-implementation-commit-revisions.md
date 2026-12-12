# Full-run revisions after implementation commit

A tool-managed full-lane run expects one implementation commit; a later revision needs an owner-directed recovery.

## What Happened

Feature-T24 in run `Feature-T24-20261212-193244` passed implementation commit `248bf9dbccabb62983269945732106a24f2684e0`, then an independent Evaluator found a contrast defect. The Implementor could not run the lifecycle `check` or `commit` command again because the run was already committed and the binding expected the earlier HEAD. The revision used `commit-staged` and created `43a3661bb4792c5f6407d38963562da9a09c105c`. The Evaluator verified the revision, but the original lifecycle runner also rejected closeout because its binding still expected the first implementation commit.

## Takeaway

Preserve the existing commits and request owner disposition when a tool-managed run needs a revision after its implementation commit. The `commit-staged` command verifies a commit, but it does not change the runner's binding or authorize a fallback. Follow the recovery disposition without changing runner state, and retain the independent verdict and applicable check results.

## History

- 2026-12-12 (Feature-T24, run `Feature-T24-20261212-193244`, Implementor revision and Evaluator pass 2): initial addition.
- 2026-12-12 (Feature-T24, owner-directed recovery): correct the fallback claim after the runner also rejected closeout.
