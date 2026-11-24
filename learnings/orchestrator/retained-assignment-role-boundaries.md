# Retained Assignment Role Boundaries

Authorization and derived-permission tests must account for relationships retained after a user's role changes.

## What Happened

In FlightLog Feature-T21 run `Feature-T21-20261124-0951`, the Evaluator found that a demoted VIEWER retained pilot-manager assignments that privacy-sensitive consumers could mistake for current PILOT access. The Implementor added current-role checks in `backend/src/main/java/com/flightlog/backend/security/AccessPolicy.java`, airfield listing and reference selection, and a demotion regression in `backend/src/test/java/com/flightlog/backend/AirfieldPrivacyApiTest.java`. The final Evaluator found the public `canEdit` control was ownerless, so it could not establish the retained assignment's effect; the ticket run failed with that test gap unresolved.

## Takeaway

When policy depends on both a current role and a persistent assignment, check all object, collection and derived-permission consumers after role changes. Make the retained relationship relevant to each test assertion: for an edit-permission control, use an object owned by the assigned profile, not an ownerless object.

## History

- 2026-11-24 (FlightLog/Feature-T21, run `Feature-T21-20261124-0951`, Evaluator discovery and Implementor revision): initial.
