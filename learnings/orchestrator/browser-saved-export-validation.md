# Browser-Saved Export Validation

Real-browser download checks should inspect completed saved bytes and compare parsed records with independent fixture expectations, not stop at click or response-header assertions.

## What Happened

In FlightLog Feature-T15 run `Feature-T15-20261119-1000`, the Implementor extended `frontend/tools/browser-check.mjs#downloadFlightExport` to wait for each Chrome download to finish, inspect the saved CSV/XLSX bytes, validate filename and media/cache metadata, and compare parsed fields against authenticated synthetic flight and paginated-reference fixtures. Evaluators 1 through 4 independently reviewed or reran the configured role journeys, covering ADMIN, PILOT, and VIEWER, both CSV BOM variants, XLSX, retained filter/page state, and pending-navigation/error behavior. The final fresh evidence was recorded under the ignored run folder's `evidence/evaluator-4/`.

## Takeaway

For browser-based exports, establish completion of the browser download, read the saved artifact, and validate both representation-level details and every expected row against an independently obtained fixture. Cover each authorized role and format, preserve the current filter/page while verifying full-result export, and separately exercise stale navigation and error behavior. Clicks, initiated downloads, or response headers alone do not prove the file users receive.

## History

- 2026-11-19 (FlightLog/Feature-T15, run `Feature-T15-20261119-1000`, Implementor 1 and Evaluators 1–4): initial.
