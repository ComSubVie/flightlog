# Guide Capture Fixture Reachability

Shared browser-test fixtures can appear in user-guide screenshots even when they originate outside the guide-specific journey.

## What Happened

In FlightLog Dev-T8 run `Dev-T8-20261121-1426`, the Implementor identified that supporting pilot profiles created by shared setup appeared in guide captures. The Evaluators verified that the `GUIDE_EXAMPLES` fixtures and journeys in `frontend/tools/browser-check.mjs` reach role screenshots and that the guide example checks in `frontend/tools/user-guide.node-test.mjs` cover those identities.

## Takeaway

When adapting guide examples, trace shared setup and supporting records through each capture, not just the guide-specific creation flow. Keep every visible example suitable for the guide while preserving synthetic-data and privacy checks.

## History

- 2026-11-21 (FlightLog/Dev-T8, run `Dev-T8-20261121-1426`, Implementor and Evaluators): initial.
