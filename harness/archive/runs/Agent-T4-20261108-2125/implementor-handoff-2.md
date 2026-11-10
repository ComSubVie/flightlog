## What was done

Restored open-ticket links to `../tickets/Agent-T4.md` in all six lesson Application Status sections and corrected FL-T1 paragraph 2 to cite Orchestrator line 17 for gate correction, reruns, and committed-gate verification. Proposal text was preserved. Revision commit: `600b3b2e726b491c5f75dfc910909357926fcd3e` (`Ticket: Agent-T4`, `Run: Agent-T4-20261108-2125`). Changed paths: `harness/lessons/lesson-Bug-T1-20261108-1808.md`, `harness/lessons/lesson-Bug-T2-20261108-1826.md`, `harness/lessons/lesson-Bug-T4-20261108-1933.md`, `harness/lessons/lesson-Bug-T5-20261108-1946.md`, `harness/lessons/lesson-FL-T1-20261001-1411.md`, and `harness/lessons/lesson-FL-T2-20261001-1513.md`.

## What was verified

Confirmed repository-local Prettier exists and ran `make -o install format-markdown FILES="<six exact lesson paths>"` successfully; all six files were unchanged by formatting. `git diff --check` and committed diff check passed. A comparison against baseline `12da7c3247c8931e5d1f1fb27726bd3cc8289952` verified all six proposal sections remain unchanged, each Application Status links to the open Agent-T4 ticket and not the done path, and FL-T1 paragraph 2 cites line 17 without citing the archive-recovery paragraph. Confirmed the commit changes only the six declared lesson paths and contains the requested trailers.

## What's uncertain

This revision only addresses the two actionable evaluator findings; no acceptance judgment is made. Application builds and tests were not run because the change is harness documentation only. The pre-existing modified `harness/plan.md` and untracked run artifacts were left untouched.
