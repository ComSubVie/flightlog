# Safe Capture Privacy Must Cover the Written Region

A capture privacy guard must inspect all visible text that can fall inside the written screenshot region.

## What Happened

In FlightLog Compliance-07 run `Compliance-07-20261202-0338`, the Auditor found a safe-scope mismatch: screenshot bounds are the union of crop bounds (`frontend/tools/browser-check.mjs:6417-6422`), while text collection roots are only the crop elements (`:6441-6443`, collector `:1546`). The retained C07 report Finding 3 and Evaluator 1's review confirm that visible content outside those roots was not covered by the privacy check. Evaluator 2 re-verified the source relationship.

In FlightLog Dev-T23 run `Dev-T23-20261207-1807`, the Implementor changed the safe-scope privacy clip to the exact `regionBounds` used by the screenshot and collected from `document.body` so gap text and teleported overlays inside that region are inspected. The Evaluator pass verified synthetic gap, overlay, outside-clip, and hidden-text cases plus the real guide output. The same run narrowed `admin-maintenance-record` to avoid a full-width crop union spanning a sibling Audit-history column in a multi-column grid.

In FlightLog Dev-T25 run `Dev-T25-20261208-1454`, the Implementor widened the privacy-text collection root for padded discontiguous region tiles from the crop element to `document.body`, matching the pixels added around a text region. Padded tiles now inspect the document within their written region. Tiles that still use zero padding retain their existing crop-element root, so that remaining `captureDocumentRegions` case is outside this accepted change.

## Takeaway

Treat any mismatch between the written image region and the inspected text region as a privacy risk. Verify that every visible area the capture can contain is covered by the privacy check, using synthetic data. Do not infer that crop inventory or selected DOM roots cover the final image. For bounding-box captures, set the text clip to the exact written rectangle and collect from the document body when teleports and gap text can appear. Where a full-width union spans an unrelated sibling in a multi-column layout, narrow or discontiguous-region capture instead of retaining the leak.

## History

- 2026-12-02 (FlightLog/Compliance-07, run `Compliance-07-20261202-0338`, Auditor discovery, Evaluator verification, Orchestrator persistence): initial.
- 2026-12-07 (FlightLog/Dev-T23, run `Dev-T23-20261207-1807`, Implementor, Evaluator pass): added the accepted full-region document collection fix and the maintenance-grid narrowing pattern.
- 2026-12-08 (FlightLog/Dev-T25, run `Dev-T25-20261208-1454`, Implementor and Evaluator 1): added padded discontiguous-region privacy coverage and recorded the remaining zero-padding scope.
