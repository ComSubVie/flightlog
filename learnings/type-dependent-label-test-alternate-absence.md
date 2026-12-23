# Type-Dependent Label Tests Must Assert the Alternate Label Is Absent

When a type-dependent label replaces a fixed label, the test must assert the new label on the exact UI cell and that the alternate label renders no cell.

## What Happened

In FlightLog Bug-T24 run `Bug-T24-20261223-1344`, the model detail cell label became `Rotor diameter` for `HELICOPTER` models and stays `Wingspan` for other types. Evaluator pass 1 observed that the detail-cell tests in [modelTypeAndImage.test.ts](../frontend/src/features/resources/modelTypeAndImage.test.ts) and [modelPilotSharing.test.ts](../frontend/src/features/resources/modelPilotSharing.test.ts) find the `.detail-cell` by its readable `span` label, assert the expected value, and also assert the alternate label returns no cell. A regression that renders both label cells or keeps the old cell beside the new one therefore fails the test; a positive-only check would still pass. The Evaluator verified this practice against the retained test run `harness/runs/Bug-T24-20261223-1344/check-2/02-frontend-test.log` (exit 0) and recorded it in `harness/runs/Bug-T24-20261223-1344/evaluation-1.md`.

## Takeaway

For a type-dependent label that replaces a fixed label, assert both that the new label appears on the exact named region and that the alternate label does not appear there. Locate the region by its readable label text or exact selector instead of a whole-page text match, so one stale or duplicated cell cannot pass. This is a test-strength practice; it does not add a requirement beyond the type-dependent label criteria.

## History

- 2026-12-23 (FlightLog/Bug-T24, run `Bug-T24-20261223-1344`, Evaluator pass 1 candidate, Orchestrator persistence): initial.
