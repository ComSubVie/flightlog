# Browser-Check Setup IDs After Backup Replace/Restore

A shared browser-check setup user ID can be stale after backup replace/restore scenarios recreate users, so resolve the current ID by username before use.

## What Happened

In FlightLog Feature-T45 prior run `Feature-T45-20261224-1958`, check attempt 1 failed at local browser-check setup for the first statistics scenario with `POST /api/pilots/53/managers failed (404)` (`harness/runs/Feature-T45-20261224-1958/check-1/04-profile-3.log`, exit 1). The `setup.pilotUserId` value recorded once during browser setup no longer matched the restored PILOT user ID after earlier backup replace/restore scenarios recreated users. The Implementor resolved the current PILOT user ID through `GET /api/users` pages by `setup.pilot.username` (`findPilotUserId` in `frontend/tools/browser-check.mjs:11494-11504`) before manager assignment; check attempt 5 passed the statistics scenarios.

## Takeaway

Do not reuse a user ID captured once in browser-check setup after scenarios that replace or restore the database. Resolve the current user ID by username through `/api/users` immediately before using it in later scenarios.

## History

- 2026-12-24 (FlightLog/Feature-T45, runs `Feature-T45-20261224-1958` and `Feature-T45-20261224-2133`, prior-run Implementor candidate verified against the retained check-1 log and `frontend/tools/browser-check.mjs`, persisted by Orchestrator closeout): initial.
