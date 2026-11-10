## What was done

Revised `harness/gates/lesson-application-test.py` to check the full missing-acceptance prohibition and reject its reversal. Fixture-based reconciliation now attempts specification edits and moves, checks both done signals and inconsistency reports, and includes non-done controls and independent missing-evaluation and missing-owner cases. Revision commit: `189a3ca78dc1a59cc89c441ac0b22060cce4959a`.

## What was verified

`python3 harness/gates/lesson-application-test.py` passed. Confirmed Prettier is executable, ran the ticket-specified `make -o install format-markdown FILES="harness/roles/learner.md harness/plan.md harness/tickets/Agent-T26.md"` successfully with all three unchanged, and inspected Markdown structure. `git diff --check`, `git diff --cached --check`, and `java harness/gates/handoff-complete.java harness/runs/Agent-T26-20261110-1024/implementor-handoff-2.md` passed. No application checks were required for this harness-only revision.

## What's uncertain

Static contract checks and synthetic fixtures do not prove Learner runtime behavior. The Evaluator's independent source and contract review remains pending. The Orchestrator-owned plan and run records were not committed.
