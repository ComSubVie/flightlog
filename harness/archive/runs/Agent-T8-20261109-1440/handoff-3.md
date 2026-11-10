## What was done

Committed `7e0402f` on `main`, changing only `harness/gates/token-cost-test.py`. Agent-T8 must have exactly one specification: open with its exact open link and `in-progress`, or done with its exact done link and `done`. Only those validated link/status fields are normalized for the unchanged preservation fingerprint. All other ticket identities, statuses, titles, costs, archive non-cost fields, and the Compliance ledger remain protected. Added lifecycle rejection fixtures and mutation checks for unrelated plan fields.

## What was verified

Started from clean `main` at `4a5800c`; `java harness/gates/preflight.java main` passed. `python3 harness/gates/token-cost-test.py` passed on the live in-progress state and the complete suite also passed against an isolated temporary harness copy with Agent-T8 moved to done and its plan link/status updated. Lifecycle fixtures cover both valid states and invalid combinations of spec presence, links, and statuses. `java harness/gates/commit-scope.java --self-test` passed. The exact scope gate passed for the sole changed test path using allowances extracted from the ticket. `git diff --check` passed; the committed worktree is clean. Exact-path handoff Markdown formatting and `java harness/gates/handoff-complete.java harness/runs/Agent-T8-20261109-1440/handoff-3.md` passed.

## What's uncertain

None. Actual ticket closeout is left to the Orchestrator. No ticket, plan, run.log, heartbeat, application code, or unrelated documentation was edited or committed; the requested handoff is an ignored run artifact.
