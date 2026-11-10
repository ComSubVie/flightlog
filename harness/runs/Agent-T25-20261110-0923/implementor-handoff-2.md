## What was done

Committed only the two exact Scope-gate allowance additions in `harness/tickets/Agent-T25.md` on `main` as `625b36c7e657b36f86a97f3e729d5e34bd70b7e6`: `harness/roles/orchestrator.md` authorizes the already-required contract change in implementation commit `34d14a01fc575a3b8525aefc7ab4287eb5e21da6`; `harness/tickets/Agent-T25.md` narrowly authorizes this ticket's own allowance correction. The role path was already declarable, so no gate or template change was needed. All other ticket content and the first handoff were preserved. No runtime evidence artifacts were created.

## What was verified

Confirmed the local Prettier executable and ran `make -o install format-markdown FILES="harness/tickets/Agent-T25.md"` successfully. Reviewed the exact two-line diff and staged path list; only the ticket was committed. `git diff --check`, the staged diff check, and `python3 harness/gates/evaluator-evidence-test.py` passed (13 tests). `java harness/gates/handoff-complete.java harness/runs/Agent-T25-20261110-0923/implementor-handoff-2.md` passed.

## What's uncertain

Independent evaluation remains pending; static contract checks do not prove live agent behavior. The source lesson was not edited or applied. Existing plan changes, run log, heartbeat, first handoff, gate, and template were left untouched. No unexpected conflict or human-only blocker was encountered.
