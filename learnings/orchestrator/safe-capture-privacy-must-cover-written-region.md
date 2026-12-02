# Safe Capture Privacy Must Cover the Written Region

A capture privacy guard must inspect all visible text that can fall inside the written screenshot region.

## What Happened

In FlightLog Compliance-07 run `Compliance-07-20261202-0338`, the Auditor found a safe-scope mismatch: screenshot bounds are the union of crop bounds (`frontend/tools/browser-check.mjs:6417-6422`), while text collection roots are only the crop elements (`:6441-6443`, collector `:1546`). The retained C07 report Finding 3 and Evaluator 1's review confirm that visible content outside those roots was not covered by the privacy check. Evaluator 2 re-verified the source relationship. Dev-T23 remains an unaccepted draft; this records the failure mode, not an implementation prescription.

## Takeaway

Treat any mismatch between the written image region and the inspected text region as a privacy risk. Verify that every visible area the capture can contain is covered by the privacy check, using synthetic data. Do not infer that crop inventory or selected DOM roots cover the final image, and do not prescribe a fix until the owning change is accepted.

## History

- 2026-12-02 (FlightLog/Compliance-07, run `Compliance-07-20261202-0338`, Auditor discovery, Evaluator verification, Orchestrator persistence): initial.
