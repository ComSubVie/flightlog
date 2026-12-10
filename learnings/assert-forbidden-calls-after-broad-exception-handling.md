# Assert Forbidden Calls After Broad Exception Handling

A raising mock does not prove a call was skipped when the code catches broad exceptions.

## What Happened

In FlightLog Dev-T33, the release-note helper catches transport exceptions. A mock that raised on a network call could therefore be swallowed. The test now records the mock call and asserts `urlopen.assert_not_called()` after the helper returns. The Evaluator verified the regression in Dev-T33 run `Dev-T33-20261210-0916`.

## Takeaway

When code catches broad exceptions, record calls to forbidden operations and assert on the call history afterward. Do not rely only on a raising mock, because the code under test may catch its exception.

## History

- 2026-12-10 (FlightLog/Dev-T33, run `Dev-T33-20261210-0916`, Evaluator discovery, Implementor correction, Evaluator verification, Orchestrator persistence): initial.
