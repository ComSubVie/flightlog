# Browser-Check CDP Listener Unsubscribe Race

A multi-listener CDP event helper must filter the current listener list at unsubscribe time so a second listener cannot resurrect a stopped one.

## What Happened

In FlightLog Feature-T65 run `Feature-T65-20270102-1000`, check attempt 1 failed `ADMIN: complete JSON backup export` with `Fetch.continueRequest failed: Invalid InterceptionId` and `400 /api/data-transfers/backup` (`harness/runs/Feature-T65-20270102-1000/check-1/04-profile-3.log:42`). `CdpConnection.on` in [browser-check.mjs](../frontend/tools/browser-check.mjs:2215) wrote back a listener array captured at subscribe time, so adding a second `Fetch.requestPaused` listener and later unsubscribing one listener resurrected a stopped tile-fixture listener. The helper now filters the current listener list at unsubscribe time (`frontend/tools/browser-check.mjs:2215-2225`). Check attempt 4 and Evaluator check attempt 5 passed all 98 browser scenarios (`harness/runs/Feature-T65-20270102-1000/check-4/04-profile-3.log`, `harness/runs/Feature-T65-20270102-1000/check-5/03-profile-3.log`, both exit 0). Evaluator pass 1 verified the source and evidence in `harness/runs/Feature-T65-20270102-1000/evaluation-1.md`.

## Takeaway

When a local-stub CDP helper holds a list of listeners for one event method, unsubscribe from the current list rather than from a closure over the array captured at subscribe time. Capturing the subscribe-time array can restore removed listeners and make a stopped fixture intercept requests again after a scenario adds a second listener.

## History

- 2027-01-02 (FlightLog/Feature-T65, run `Feature-T65-20270102-1000`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
