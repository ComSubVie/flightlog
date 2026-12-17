# Cross-Content Rendered Table Cell Height Comparison

Do not compare content-driven rendered table-cell height across tables with different row content or font metrics.

## What Happened

In FlightLog Bug-T18 run `Bug-T18-20261216-174048`, Evaluator pass 1 reran the browser check in `harness/runs/Bug-T18-20261216-174048/check-2/10-profile-4.log` and `frontend/tools/browser-check.mjs` failed `ADMIN: data-transfer-visual-consistency-browser` with `bodyCell.height 59px vs 71px` and `rowHeader.height 59px vs 71px`. The comparison used the rendered height of `tbody td` and `tbody th` cells from the multi-line Users & access member table as the baseline for the single-line JSON backup preview table. The preview cells matched the shared `.data-table td` height in `frontend/src/style.css:109`; the Users & access rows were taller because of their multi-line cell content and font metrics. The same run's Implementor candidate that a 0.5px numeric tolerance covers the difference was unsupported by that 12px difference. In replacement run `Bug-T18-20261217-0724`, Implementor pass 1 removed `height` from `DATA_TABLE_CELL_PRESENTATION_FIELDS` while keeping the shared shell, header, border, padding, color, typography, alignment, and wrapping comparisons, and the fresh Evaluator browser run passed.

## Takeaway

When a browser check compares shared table presentation between tables with different row content, compare computed presentation fields such as borders, padding, typography, colors, and headers, or use matched-content probes. Do not compare content-driven rendered cell height across different-content tables and do not assume a small pixel tolerance covers row-content or font-metric differences.

## History

- 2026-12-17 (FlightLog/Bug-T18, runs `Bug-T18-20261216-174048` and `Bug-T18-20261217-0724`, Evaluator pass 1 candidate verified in fresh `check-2/10-profile-4.log` and replacement fix verified by Evaluator pass 1): initial.
