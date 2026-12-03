# UI Role Journey Permission Expectations

Browser role-journey expectations must track the currently specified permissions rather than outdated role assumptions.

## What Happened

In FlightLog Feature-T21 run `Feature-T21-20261124-0951`, the Implementor identified an outdated PILOT create-control expectation in `frontend/tools/browser-check.mjs`. The Evaluator verified the revised PILOT and VIEWER expectations and reran the configured browser check. The ticket run failed on a separate regression-evidence gap.

## Takeaway

When permissions change, update both positive and negative UI role journeys to match the authoritative ticket. Keep direct mutation denial tests separate: hidden controls alone do not prove server-side authorization.

## History

- 2026-11-24 (FlightLog/Feature-T21, run `Feature-T21-20261124-0951`, Implementor discovery and Evaluator verification): initial.
