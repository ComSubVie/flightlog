# Same-Crop Document-Region Capture Metadata Assertion

A framing-only capture change that keeps its crop selectors needs a metadata assertion for the changed flag, because the crop inventory test still passes against the pre-fix definition.

## What Happened

In FlightLog Dev-T56 run `Dev-T56-20261228-1444`, the fix added `documentRegionCapture: true` to `viewer-battery-record-desktop` without changing its four crop selectors (`frontend/tools/browser-check.mjs:1396-1404`). The exact safe-scope crop expectation in `frontend/tools/user-guide.node-test.mjs:1343-1347` and the authored guide reference at `docs/user-guide-content/viewer.md:35` therefore stayed matched against the baseline. Evaluator pass 1 ran a pre-fix probe against baseline `78e88ab79c8e99998aff70e9315a8ca634e9ebeb` and found the entry differs only by `documentRegionCapture: undefined` versus `true` (`harness/runs/Dev-T56-20261228-1444/evidence/evaluator-1/pre-fix-metadata-probe.log`). The durable proof is the metadata assertion in the discontiguous-region test at `frontend/tools/user-guide.node-test.mjs:1573-1606`.

## Takeaway

When a capture starts or stops using a framing mode such as `documentRegionCapture` while keeping its crop list, add or update an exact metadata assertion on that flag and confirm it fails against the pre-fix definition. Do not rely on the exact crop inventory or guide reference tests to catch a same-crop mode change.

## History

- 2026-12-28 (FlightLog/Dev-T56, run `Dev-T56-20261228-1444`, Evaluator pass 1 discovery verified by the same pass, Orchestrator persisted): initial.
