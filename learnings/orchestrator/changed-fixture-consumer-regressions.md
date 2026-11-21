# Changed Fixture Consumer Regressions

Tests for a shared fixture must carry distinguishing changed values to the dependent consumer, not stop at the projection.

## What Happened

In FlightLog Dev-T9 run `Dev-T9-20261121-1925`, Evaluator 1 found that the altered-master test stopped at the projector while the charge journey assumed three cells. The revision exercised a four-cell synthetic master through `guideBatteryChargeCellIndices` in `frontend/tools/user-guide.node-test.mjs`; the charge loop in `frontend/tools/browser-check.mjs` consumes those indices for form entry and persisted-history assertions.

## Takeaway

Use a distinguishing changed fixture value to test the downstream action or its actual consuming helper. The Dev-T9 evidence proves the helper-to-charge-loop mapping and the default end-to-end browser flow, not a separate persisted four-cell browser execution.

## History

- 2026-11-21 (FlightLog/Dev-T9, run `Dev-T9-20261121-1925`, Evaluator and Implementor): initial.
