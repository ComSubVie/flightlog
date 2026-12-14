# Added Validation Status Precedence

A new validation rule must not change the order of existing authorization and validation checks.

## What Happened

In FlightLog Feature-T23 run `Feature-T23-20261214-1040`, Evaluator 1 found that moving existing metadata validation after an owner check changed some responses from 400 to 403. The new domain-name rule needed to run after authorization, but the existing metadata rules did not. The Implementor restored the old order in [AirfieldService.java](../backend/src/main/java/com/flightlog/backend/airfield/AirfieldService.java). Evaluator 2 verified that the regression test in [AirfieldWebsiteDomainApiTest.java](../backend/src/test/java/com/flightlog/backend/AirfieldWebsiteDomainApiTest.java) fails against the earlier implementation.

## Takeaway

Place only the new rule after an access check when the contract requires that order. Keep the existing rules in their original positions. Test requests that combine an unauthorized caller with the new violation and with an older invalid field. Choose a caller that reaches the access check under test; a role check can reject the request earlier.

## History

- 2026-12-14 (FlightLog/Feature-T23, run `Feature-T23-20261214-1040`, Evaluator 1 discovery, Implementor 2 correction, Evaluator 2 verification): initial.
