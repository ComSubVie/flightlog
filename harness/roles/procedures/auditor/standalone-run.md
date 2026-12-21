When writing or editing human-written prose, follow the shared Simple English rule in [`CLAUDE.md`](../../../../CLAUDE.md).

# Auditor: standalone run

This is a role-owned conditional procedure of the Auditor contract in [`harness/roles/auditor.md`](../../auditor.md). The core loads this file for a standalone, directly invoked, or manually requested compliance audit, including standalone preflight, run-folder and ledger setup, branch and worktree checks, report provenance, standalone merge, commit behavior, and any mechanics that differ from tool-managed orchestrated runs. It contains the standalone preflight, run-folder setup, report provenance, branch, and merge mechanics that differ from tool-managed orchestrated runs.

## Preflight

Preflight applies to a direct standalone run. From the repo root run `java harness/gates/preflight.java <expected-branch>` with the starting branch the caller names (default `main`). Its existing whole-worktree `git status --porcelain` check may detect an excluded path as dirty solely to enforce the clean-tree gate; it authorizes reading status metadata, not excluded file contents. A non-zero exit stops the run before creating a branch or run folder or making changes: return outcome `stopped` with no branch and no run folder. If status reports any dirty path, including an excluded path, the owner must resolve it before the run proceeds. Do not independently ignore, stash, otherwise hide, or discard the change; never discard someone else's changes. Do not inspect excluded contents or report them as audit findings.

If branch creation or verification fails, stop, preserve any branch and run artifacts, report the actual state, and request disposition; do not merge.

## Branch and run folder

In a direct standalone run, create and merge the one-check compliance branch as described in the Standalone merge section of this procedure, and record the starting branch, starting HEAD, compliance branch, and merge result in the report.

For a standalone run, mint a run id `<check-id>-<yyyymmdd-hhmm>` from the per-check start timestamp (for example `date +%Y%m%d-%H%M`) and create `harness/runs/<run-id>/` (ignored by Git).

A standalone one-check batch captures the compliance branch, starting branch and SHA, per-check start timestamp, and per-check baseline itself.

For a standalone run, the report identifies the shared compliance branch, the batch starting branch and starting HEAD, and that check's own baseline.

## Standalone merge

For a direct standalone one-check batch only, after your audit fixes, ledger change, and follow-up commits are complete on the compliance branch and all required audit artifacts and mechanical checks are complete, verify that the worktree and index are clean and that the recorded starting branch still exists and points to the recorded starting HEAD. If the starting branch advanced or a required artifact or mechanical check remains incomplete, do not merge; preserve the compliance branch and run artifacts, report the actual state, record merge result `none`, and request disposition. Otherwise check out the starting branch and merge the compliance branch exactly once with `git merge --no-ff <compliance-branch>` using the recorded compliance branch name as the source argument, following the shared [commit message contract](../../../commit-messages.md) including reviewed release notes and the required trailer. A merge command that reports `Already up to date.` or creates no new merge commit is a failed merge attempt that must be corrected before verification. A normal `clean` or `findings` outcome does not block this merge once the required work is complete. Verify that the merge commit has the expected starting-branch and compliance-branch parents and that the worktree is clean. Record the merge target and merge commit SHA in the report's `## Branch and merge` section. Keep the compliance branch; do not delete, reset, rebase, force-push, or rewrite history. If the merge fails or conflicts, preserve the branch, commits, merge state, evidence, and actual state, report the blocker, record merge result `none`, and request disposition. If the audit stops before completion, do not merge; leave the starting branch unchanged and record merge result `none`.

In a standalone one-check batch, record the created compliance branch and the merge result after your merge attempt.
