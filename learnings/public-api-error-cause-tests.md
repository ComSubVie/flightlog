# Public API Error Cause Tests

When several invalid conditions return the same status, test the intended error reason.

## What Happened

In FlightLog Bug-T13 run `Bug-T13-20261205-1738`, Evaluator 2 found that missing replacement data or confirmation could return the same HTTP 400 as an unsupported mode. A status and error shape alone could therefore pass for the wrong cause. The tests in `backend/src/test/java/com/flightlog/backend/LegacyBackupImportApiTest.java#unsupportedModeIsBadRequestForPreviewAndImport` now check the exact mode error message for both routes, and Evaluator 3 verified that the competing causes cannot satisfy these assertions.

## Takeaway

Keep status and error-shape checks, but also assert the intended error reason when another invalid condition can produce the same status. Alternatively, make every other prerequisite valid so the tested condition is the only possible cause.

An earlier validation rule can also mask a later rule with a different status. In FlightLog Feature-T25 run `Feature-T25-20261214-1731`, Evaluator 1 found that an `AccountLoginIdentifiersApiTest` case labeled as a cross-field collision supplied an email-shaped username that failed the username pattern with 400 before the 409 collision rule could run. Implementor pass 2 added [EmailShapedBootstrapLoginApiTest.java](../backend/src/test/java/com/flightlog/backend/EmailShapedBootstrapLoginApiTest.java#registrationEmailEqualToBootstrapUsernameReachesCrossFieldCollisionRuleWithoutWrites), which uses an email equal to an existing email-shaped bootstrap username so the input passes earlier validation and reaches the cross-field rule, asserting 409, no writes, and a positive control. Ensure the distinguishing input passes every earlier validation rule so the targeted rule is the only plausible cause.

## History

- 2026-12-05 (FlightLog/Bug-T13, run `Bug-T13-20261205-1738`, discovered by Evaluator 2 and verified by Evaluator 3): initial.
- 2026-12-14 (FlightLog/Feature-T25, run `Feature-T25-20261214-1731`, Evaluator 1 finding F4, Implementor pass 2 correction, Evaluator 2 verification): added the earlier-validation-rule masking case.
