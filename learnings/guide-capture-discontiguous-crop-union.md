# Guide Capture Discontiguous Crop Union

A safe-scope crop union of separate page sections can exceed the viewport even when each crop element fits, so the capture must use document-region tiles.

## What Happened

In FlightLog Dev-T56 run `Dev-T56-20261228-1444`, the `viewer-battery-record-desktop` safe-scope capture in `frontend/tools/browser-check.mjs:1396-1404` declared `crop: [".detail-heading", ".detail-grid", ".battery-detail-health", ".charge-list"]` without `documentRegionCapture`. `captureGeometry` rejected the single union clip as outside the viewport (`frontend/tools/browser-check.mjs:1439-1464`), failing `VIEWER: browse, back navigation, and read-only controls` (pre-fix evidence `harness/runs/Dev-T53-20261228-1408/evidence/make-user-guide.log:38`, exit 2; Dev-T53 evaluation 1 finding F1). The Implementor kept the same four crop selectors and added `documentRegionCapture: true`, which routes the capture through `captureDocumentRegions` (`frontend/tools/browser-check.mjs:10821-10978`, `:11229-11237`) so each selector becomes its own scrolled, viewport-checked tile with its element-root privacy scan. Evaluator pass 1 verified the retained guide run `harness/runs/Dev-T56-20261228-1444/evidence/evaluator-1/make-user-guide.log:38` reports the VIEWER scenario PASS (overall exit 2 only for still-open Dev-T54 and Dev-T55 scenarios).

In FlightLog Dev-T53 continuation run `Dev-T53-20261228-1517`, after this Dev-T56 fix merged into the Dev-T53 branch at `a2c4f2327399c2f125b9192e016ad6c6b047380a`, the Evaluator's fresh `make user-guide` run (`harness/runs/Dev-T53-20261228-1517/evidence/evaluator-1/make-user-guide.log`, exit 2) reported `PILOT: maintenance and comments: PASS` at line 32 and the VIEWER scenario PASS at line 37. The paused pre-fix log `harness/runs/Dev-T53-20261228-1408/evidence/make-user-guide.log:33,38` (exit 2) had shown the PILOT scenario PASS and the same VIEWER scenario failing at this capture; the prerequisite repair exposed the later capture defect.

## Takeaway

For a safe-scope capture whose crop selectors span sections that together exceed the viewport, add `documentRegionCapture: true` to capture each selector as a separate tile rather than narrowing or padding the union. Verify each written tile fits the viewport and keeps its privacy scan root, and confirm the real guide scenario passes. The sibling open ticket Dev-T54 covers the same crop-union failure on `pilot-battery-record-desktop`; check both role captures when the shared crop list changes. When a prerequisite repair makes an earlier guide assertion pass, rerun the full guide journey: the next failure can be a masked capture defect in the same scenario or a sibling role capture (`frontend/tools/browser-check.mjs:1222-1232`, `:1396-1404`).

## History

- 2026-12-28 (FlightLog/Dev-T56, run `Dev-T56-20261228-1444`, Implementor candidate verified by Evaluator pass 1, Orchestrator persisted): initial.
- 2026-12-28 (FlightLog/Dev-T53 continuation, run `Dev-T53-20261228-1517`, Evaluator pass 1 candidate verified by the same pass, Orchestrator persisted): added the prerequisite-repair observation and the rerun-the-full-journey takeaway.
