# Public API Error Cause Tests

When several invalid conditions return the same status, test the intended error reason.

## What Happened

In FlightLog Bug-T13 run `Bug-T13-20261205-1738`, Evaluator 2 found that missing replacement data or confirmation could return the same HTTP 400 as an unsupported mode. A status and error shape alone could therefore pass for the wrong cause. The tests in `backend/src/test/java/com/flightlog/backend/LegacyBackupImportApiTest.java#unsupportedModeIsBadRequestForPreviewAndImport` now check the exact mode error message for both routes, and Evaluator 3 verified that the competing causes cannot satisfy these assertions.

## Takeaway

Keep status and error-shape checks, but also assert the intended error reason when another invalid condition can produce the same status. Alternatively, make every other prerequisite valid so the tested condition is the only possible cause.

## History

- 2026-12-05 (FlightLog/Bug-T13, run `Bug-T13-20261205-1738`, discovered by Evaluator 2 and verified by Evaluator 3): initial.
