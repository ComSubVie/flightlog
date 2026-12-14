# Browser-Saved Export Validation

Real-browser download checks should inspect completed saved bytes and compare parsed records with independent fixture expectations, not stop at click or response-header assertions.

## What Happened

In FlightLog Feature-T15 run `Feature-T15-20261119-1000`, the Implementor extended `frontend/tools/browser-check.mjs#downloadFlightExport` to wait for each Chrome download to finish, inspect the saved CSV/XLSX bytes, validate filename and media/cache metadata, and compare parsed fields against authenticated synthetic flight and paginated-reference fixtures. Evaluators 1 through 4 independently reviewed or reran the configured role journeys, covering ADMIN, PILOT, and VIEWER, both CSV BOM variants, XLSX, retained filter/page state, and pending-navigation/error behavior. The final fresh evidence was recorded under the ignored run folder's `evidence/evaluator-4/`.

In FlightLog Feature-T8 run `Feature-T8-20261120-0921`, the Implementor added a synthetic Unicode event to the browser-saved XLSX fixture in `frontend/tools/browser-check.mjs`. The exact saved workbook was opened in Microsoft Excel; `harness/runs/Feature-T8-20261120-0921/evidence/excel-opened-xlsx.txt` records the `Flights` sheet, ordered headers, and Unicode H2 cell. The Evaluator independently parsed that workbook and confirmed the same sheet, schema, and inline-string value. A screenshot could not be captured, but the direct workbook and cell reads succeeded.

In FlightLog Feature-T23 run `Feature-T23-20261213-1137`, Evaluators 2 through 4 found the same browser-check failure at the pinned baseline and the ticket revision. `frontend/tools/browser-check.mjs` captured backup bytes, then changed the shared administrator name. A later check compared the saved bytes with the new name and failed before preview.

## Takeaway

For browser-based exports, establish completion of the browser download, read the saved artifact, and validate both representation-level details and every expected row against an independently obtained fixture. Cover each authorized role and format, preserve the current filter/page while verifying full-result export, and separately exercise stale navigation and error behavior. Clicks, initiated downloads, or response headers alone do not prove the file users receive. When external spreadsheet-app interoperability is required, open the exact synthetic browser-saved workbook and verify its sheet, headers, and representative cells including non-ASCII text; distinguish a failed screenshot capture from successful workbook/cell reads.

Bind expected identities to the state at capture time when later scenarios change shared setup. To classify a failure as pre-existing, compare the same command with the pinned ticket baseline.

## History

- 2026-11-19 (FlightLog/Feature-T15, run `Feature-T15-20261119-1000`, Implementor 1 and Evaluators 1–4): initial.
- 2026-11-20 (FlightLog/Feature-T8, run `Feature-T8-20261120-0921`, Implementor and Evaluator 1): added verified external spreadsheet-app cell validation guidance.
- 2026-12-13 (FlightLog/Feature-T23, run `Feature-T23-20261213-1137`, Evaluators 2 through 4): added capture-time identity and pinned-baseline guidance.
