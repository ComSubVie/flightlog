# Effective Merge Result Validation

Rules that span fields must validate the resulting record, not only the incoming fields.

## What Happened

In FlightLog Feature-T23 run `Feature-T23-20261213-1137`, the airfield visibility rule applied to the combined source link and visibility. Merge could omit either field and preserve its stored value. [BackupAeroclubValidator.java](../backend/src/main/java/com/flightlog/backend/datatransfer/BackupAeroclubValidator.java) checked the resulting values, and [AeroclubVisibilityApiTest.java](../backend/src/test/java/com/flightlog/backend/AeroclubVisibilityApiTest.java) exercised omitted and explicit fields.

## Takeaway

For a cross-field rule, calculate the effective state for each import mode before validation. Test stored and incoming combinations separately, including omission, explicit values, invalid results, and valid controls. Preserve each field's existing omission semantics.

## History

- 2026-12-13 (FlightLog/Feature-T23, run `Feature-T23-20261213-1137`, Implementor 2 and Evaluator 2): initial.
