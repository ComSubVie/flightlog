# Rendered Table Header Assertions Match CSS Text Transform

Rendered table header text can differ from the source label because application CSS applies `text-transform`.

## What Happened

In FlightLog Bug-T19 run `Bug-T19-20261219-163001`, check attempt 1 failed in the data-transfer browser scenario with `"header":"CURRENT PILOTS"` while the assertion expected `current pilots`. `frontend/src/style.css:108` sets `.data-table th { text-transform: uppercase; }`. The Implementor made the rendered header comparison case-insensitive in `frontend/tools/browser-check.mjs` (`openBatteryImportForPreview`), and check attempts 2 through 5 passed. The failing output is `harness/runs/Bug-T19-20261219-163001/check-1/11-profile-4.log` and the passing output is `harness/runs/Bug-T19-20261219-163001/check-5/11-profile-4.log`. Implementor candidate verified by Evaluator pass 1.

## Takeaway

When a browser check reads rendered table header text, compare it case-insensitively or against the value after the applied CSS `text-transform`. Compare the source label directly only when the check explicitly verifies unstyled text.

## History

- 2026-12-19 (FlightLog/Bug-T19, run `Bug-T19-20261219-163001`, Implementor candidate verified by Evaluator pass 1): initial.
