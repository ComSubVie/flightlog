# CDP Screenshot Clip Coordinate Spaces

Browser capture clips need coordinates in the space expected by the selected CDP capture mode.

## What Happened

In FlightLog Dev-T6 run `Dev-T6-20261121-2232`, the Implementor distinguished viewport rectangles from document coordinates in `captureGuideState` in `frontend/tools/browser-check.mjs`. The Evaluators checked the branch-specific screenshot parameters and successful guide captures, including again in continuation `Dev-T6-20261123-0833`.

## Takeaway

For this runner's document-relative `captureBeyondViewport` clips, add `window.scrollX` and `window.scrollY` to viewport-relative geometry. For its viewport clip mode, retain viewport coordinates. Check the actual capture mode before converting rather than applying one offset to both.

## History

- 2026-11-23 (FlightLog/Dev-T6, run `Dev-T6-20261121-2232`, Implementor and Evaluators): initial.
