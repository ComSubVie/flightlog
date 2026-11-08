## What was done

Added explicit post-archive-commit verification recovery instructions to `harness/roles/orchestrator.md`: mark the plan failed and restore its original link; move the specification back only if the original path is absent and archived bytes match the source in the archive commit's parent; otherwise preserve both paths unchanged, report unsafe recovery, and never claim success. Require a separate correction commit and preserve prior run evidence. Revised deliverable commit: `a5032dbdb44d67e108efee978c2ac8b520fbc666`. The previous handoff was preserved.

## What was verified

Confirmed the repository-local Prettier is available; ran `make -o install format-markdown FILES="harness/roles/orchestrator.md"` (unchanged) and `git diff --check` (pass). The reviewed deliverable diff contains only `harness/roles/orchestrator.md`.

Repeated all commit-scope fixtures: exact declared role path passed; undeclared exact path, unsupported allowance, unrelated changed path, and child path failed; pre-existing supported allowance and built-in source path passed. Repeated disposable closeout fixtures: accepted archival preserved bytes and updated the committed plan/artifact; failed, stopped, and awaiting-human cases did not archive; missing-source and existing-destination cases failed without overwrite. Post-commit-verification-failure fixture passed for both safe restoration (source restored, archive removed, failed plan/original link, prior evidence retained) and unsafe source collision (both copies preserved, failed plan/original link, unsafe recovery recorded). Application tests are exempt for this documentation-only change.

## What's uncertain

The recovery fixture models the written workflow in disposable Git repositories; it does not execute an Orchestrator runtime. Pre-existing `harness/plan.md` modification and run artifacts were left untouched.
