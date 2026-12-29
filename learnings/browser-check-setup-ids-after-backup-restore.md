# Browser-Check Setup IDs After Backup Replace/Restore

A shared browser-check setup user ID can be stale after backup replace/restore scenarios recreate users, so resolve the current ID by username before use.

## What Happened

In FlightLog Feature-T45 prior run `Feature-T45-20261224-1958`, check attempt 1 failed at local browser-check setup for the first statistics scenario with `POST /api/pilots/53/managers failed (404)` (`harness/runs/Feature-T45-20261224-1958/check-1/04-profile-3.log`, exit 1). The `setup.pilotUserId` value recorded once during browser setup no longer matched the restored PILOT user ID after earlier backup replace/restore scenarios recreated users. The Implementor resolved the current PILOT user ID through `GET /api/users` pages by `setup.pilot.username` (`findPilotUserId` in `frontend/tools/browser-check.mjs:11589-11597`) before manager assignment; check attempt 5 passed the statistics scenarios.

In FlightLog Feature-T53 run `Feature-T53-20261229-2314`, the new `flight-copy-admin` scenario compared form selections against once-captured `setup.modelId` and `setup.airfieldId` values after earlier backup replace/restore scenarios and failed at `harness/runs/Feature-T53-20261229-2314/check-1/02-profile-1.log` line 96 (exit 1). The retained log shows the actual selected resource IDs but not the old expected setup IDs, so the stale-setup cause is inferred from scenario order rather than directly proven. The scenario now records the pilot, model, and airfield IDs and option labels that the flight form actually selects and asserts against those, passing at `harness/runs/Feature-T53-20261229-2314/check-7/01-profile-1.log` line 96 (exit 0). Evaluator pass 1 recorded the inference limit in `harness/runs/Feature-T53-20261229-2314/evaluation-1.md`.

## Takeaway

Do not reuse an ID captured once in browser-check setup after scenarios that replace or restore the database. Resolve the current user ID by username through `/api/users` immediately before using it in later scenarios. Apply the same rule to synthetic resource IDs such as model, airfield, pilot, and battery IDs: read the selected option IDs and labels from the form instead of comparing against setup IDs captured before backup replacement.

## History

- 2026-12-24 (FlightLog/Feature-T45, runs `Feature-T45-20261224-1958` and `Feature-T45-20261224-2133`, prior-run Implementor candidate verified against the retained check-1 log and `frontend/tools/browser-check.mjs`, persisted by Orchestrator closeout): initial.
- 2026-12-30 (FlightLog/Feature-T53, run `Feature-T53-20261229-2314`, Implementor pass 1 candidate verified by Evaluator passes 1 and 2 with a recorded inference limit, Orchestrator persistence): added synthetic resource IDs and form option-label capture.
