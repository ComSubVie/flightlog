# Agent-T23 implementation checks

## Durable regression

Command: `python3 harness/gates/lesson-application-test.py` from the repository root; exit 0. It verified exact provenance/duplicate guidance and negative controls, then synthetic sourced, duplicate-in-another-lesson, multiple-proposal, unrelated-similar-proposal, archived lesson/index, idempotent retry, and post-completion duplicate cases. Failure fixtures covered failed/stopped/awaiting-human outcomes, failed evaluation, partial work, missing owner evidence, missing accepted-evaluation evidence, missing/ambiguous association, undeclared lesson and archive-index paths, and explicit unresolved status. All passed; the output explicitly states static checks and synthetic fixtures do not prove runtime compliance.

## Scope gates

Command: `set -o pipefail; java harness/gates/commit-scope.java --self-test | tail -n 8`; exit 0, including the gate's built-in exact-declaration, undeclared, neighboring-path, archived-filename, and wrapper fixtures.

After commit `c6d1f5debf21235c558e5a1977d3a83fae99f0e9`, the exact-path gate consumed the paths from `git diff --name-only <commit>^ <commit>` and only exact declarations parsed from Agent-T23's `Scope-gate allowances`; result: `OK: commit scope clean`. The committed paths were `harness/gates/commit-scope.java`, `harness/gates/lesson-application-test.py`, `harness/roles/archiver.md`, `harness/roles/learner.md`, `harness/roles/orchestrator.md`, `harness/roles/ticket-author.md`, and `harness/templates/ticket.md`. The gate self-test also confirms undeclared archived lesson paths and neighboring paths are rejected.

Command: `java harness/gates/handoff-complete.java harness/runs/Agent-T23-20261110-0730/implementor-handoff.md`; result: `OK: handoff note complete`.

## Markdown and repository checks

Confirmed `frontend/node_modules/.bin/prettier` was executable. Ran `make -o install format-markdown FILES="harness/roles/ticket-author.md harness/templates/ticket.md harness/roles/learner.md harness/roles/orchestrator.md harness/roles/archiver.md"`; Prettier reported every requested file unchanged. `git diff --check`, `git diff --cached --check`, and `git diff --check HEAD^ HEAD` passed. No application builds, tests, Checkstyle, or API generation were run because this is a harness-only change.
