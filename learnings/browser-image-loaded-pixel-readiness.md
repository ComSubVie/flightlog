# Browser Image Assertions Wait for Loaded Pixels

Browser checks for replaced or loaded images must verify rendered geometry and expected pixel content, not only image element presence or `complete`.

## What Happened

In FlightLog Feature-T30 run `Feature-T30-20261217-1643`, `assertPilotImageRoot` in `frontend/tools/browser-check.mjs` polls rendered geometry, loaded state, accessible name, expected size class, and the expected center pixel alongside `complete` and `naturalWidth` before accepting a pilot image. A replaced image can still show stale object-URL bytes while its new request is pending, so readiness signals alone can accept the old content. The fresh `npm run browser-check` passed the ADMIN, PILOT, and VIEWER pilot image scenarios with the pixel check. Implementor candidate and Evaluator pass 2 verified this practice.

## Takeaway

For browser image assertions, require nonzero rendered geometry, loaded state, the expected accessible name and presentation class, and the expected pixel color for custom images and the placeholder. Poll the pixel after state changes with a bounded wait instead of relying on element presence or load flags alone.

## History

- 2026-12-17 (FlightLog/Feature-T30, run `Feature-T30-20261217-1643`, Implementor and Evaluator pass 2 verification): initial.
