# Native File Selector Button Style Assertions

A browser check can read a native file input's `::file-selector-button` computed style without replacing the browser file picker.

## What Happened

In FlightLog Bug-T19 run `Bug-T19-20261219-163001`, `frontend/src/features/dataTransfer/DataTransferView.vue` styles `.transfer-file-input::file-selector-button` on the native file inputs. The `data-transfer-import-file-controls-browser` scenario in `frontend/tools/browser-check.mjs` calls `getComputedStyle(input, "::file-selector-button")` for `#flight-import-file`, `#battery-import-file`, and `#backup-file` and asserts a visible border or contrasting background. The scenario passed in `harness/runs/Bug-T19-20261219-163001/check-5/11-profile-4.log`, and the retained screenshots show the styled native button. Implementor candidate verified by Evaluator pass 1.

## Takeaway

To verify visible styling on a native file input, keep the native `<input type="file">` and read `getComputedStyle(input, "::file-selector-button")` for its border and background. Do not replace the native picker with a custom control only to make its button style assertable.

## History

- 2026-12-19 (FlightLog/Bug-T19, run `Bug-T19-20261219-163001`, Implementor candidate verified by Evaluator pass 1): initial.
