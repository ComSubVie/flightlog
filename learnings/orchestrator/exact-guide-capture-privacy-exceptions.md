# Exact Guide Capture Privacy Exceptions

Full-application screenshot privacy exceptions should be restricted to the explicitly authorized capture names.

## What Happened

In FlightLog Dev-T6 run `Dev-T6-20261121-2232`, Evaluator 1 found that a broad application-scope exception admitted the backup-warning capture beyond Dev-T3's six allowed full-application captures. The Implementor restricted `createCapturePrivacyArguments` in `frontend/tools/browser-check.mjs` to the exact six names and cropped the backup warning; subsequent Evaluators checked the correction and `frontend/tools/user-guide.node-test.mjs` negative privacy assertions, including the fresh tests in continuation `Dev-T6-20261123-0833`.

In FlightLog Dev-T7 run `Dev-T7-20261123-0850`, Implementor 2 used discontiguous task-scoped regions for the saved PILOT maintenance result in `frontend/tools/browser-check.mjs`, including the identity, entry, note, and comment while excluding unrelated details. Evaluators checked the capture and region inventory in `frontend/tools/user-guide.node-test.mjs`.

## Takeaway

Bind exceptional identity permissions to the precise authorized names as well as scope, and test that a non-authorized capture cannot inherit the exception. A safe crop must still exclude configured identity; inventory consistency alone does not establish that privacy boundary.

When one task's saved evidence spans separate parts of a page, use narrowly selected task-relevant regions and verify both the resulting image and its privacy boundaries.

## History

- 2026-11-23 (FlightLog/Dev-T6, run `Dev-T6-20261121-2232`, Evaluator 1 and Implementor revision, verified by later Evaluators): initial.
- 2026-11-23 (FlightLog/Dev-T7, run `Dev-T7-20261123-0850`, Implementor 2 and Evaluators): added task-scoped discontiguous result captures.
