# Tool-managed pause blocks the revise loop

After an awaiting-human pause commits the ledger row, the tool-managed `revise` command cannot reopen a pass because its HEAD check requires the previous pass implementation commit; an owner-authorized replacement run is required for further implementation.

## What Happened

In FlightLog Feature-T35 run `Feature-T35-20261219-1850`, Evaluator pass 1 returned `revise`; the decision gate paused the run, committed the `awaiting-human` ledger row (`42dbcb6efb21e0082089b761ebfbb7b018dc7d5c`), and later registered an owner-approved ticket amendment (`cdc471242fbd9670bb90c24937f6b40e8ab240b8`). `node harness/scripts/run-ticket.mjs revise ... evaluation-1.md` exited 1 with `FAIL: previous pass implementation commit is not the current HEAD`. The runner's `revise` requires `headSha()` to equal the pass implementation commit, and `harness/README.md` lists an intervening ticket amendment or unrelated commit between passes as unsupported. The replacement path in `harness/roles/procedures/orchestrator/recovery.md` also records that a tool-managed amendment cannot change the protected execution profile. After owner fresh-run authorization in `harness/runs/Feature-T35-20261219-1850/human-acceptance-5.md`, replacement manual run `Feature-T35-20261219-2105` continued on the existing branch and passed.

## Takeaway

Do not plan a tool-managed `revise` pass after a pause that commits the ledger row or after registering a ticket amendment; the runner requires the previous pass implementation commit to be HEAD. When a paused run needs a new implementation pass, stop the run and obtain owner fresh-run authorization for a replacement run on the existing branch. Keep execution-profile changes out of `amend` because the profile is a protected boundary, even with an owner decision for the exact hash.

## History

- 2026-12-19 (FlightLog/Feature-T35, runs `Feature-T35-20261219-1850` and `Feature-T35-20261219-2105`, Orchestrator discovery verified by runner output and replacement run pass 1): initial addition.
