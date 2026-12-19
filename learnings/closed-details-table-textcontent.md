# Closed Details Table Text Content

Real-browser assertions over accessible data tables inside collapsed details controls should read `textContent` or open the control, because `innerText` omits unrendered content.

## What Happened

In FlightLog Feature-T34 run `Feature-T34-20261219-135010`, the Implementor pass 1 candidate from `harness/runs/Feature-T34-20261219-135010/handoff-1.md` reported that the first browser check failed all three new battery-health role scenarios on the selected three-cell battery's per-cell resistance values. The retained failure is `harness/runs/Feature-T34-20261219-135010/check-1/17-profile-8.log`. Chrome `innerText` omits table content inside a closed `<details>` control, so the assertion read no table rows. Changing the browser assertions in `frontend/tools/browser-check.mjs` to read `textContent` for chart legends and accessible tables (the `chartTextExpression` helper and the figure table read) made check-2 through check-5 pass. Evaluator passes 1 and 2 independently verified the candidate and the passing runs.

## Takeaway

When a real-browser check reads an accessible data table inside a collapsed `<details>` control, inspect `textContent`, or open the details control first. `innerText` reflects only rendered text and returns an empty or partial table while the control is closed. This is a browser assertion pitfall, not a product defect.

## History

- 2026-12-19 (FlightLog/Feature-T34, run `Feature-T34-20261219-135010`, Implementor pass 1 candidate verified by Evaluator passes 1 and 2): initial.
