# Separate Creation and Existing-Record Authorization Prose

Specification prose must not group creation with existing-record mutation authorization when creation has no existing relationship to check.

## What Happened

In FlightLog Feature-T31 run `Feature-T31-20261217-2100`, Evaluator pass 1 finding R2 showed that `backend/SPEC.md` grouped `POST /api/batteries` with `PUT /api/batteries/{id}` and `POST /api/batteries/{id}/retire` under authorization by a manager of "any currently associated pilot". Creation has no existing association; the ticket route inventory requires a `PILOT` who manages the request's initial `pilotId`, and `BatteryService.create` enforces `requirePilotManager(request.pilotId())`. Implementor pass 2 corrected the wording, and Evaluator pass 2 verified it.

## Takeaway

Describe creation authorization through the request's initial related identity separately from existing-record mutation authorization through current associations. Compare the specification wording with the ticket route inventory and the service authorization code for each route group.

## History

- 2026-12-17 (FlightLog/Feature-T31, run `Feature-T31-20261217-2100`, Evaluator pass 1 finding R2, Implementor pass 2 correction, Evaluator pass 2 verification): initial.
