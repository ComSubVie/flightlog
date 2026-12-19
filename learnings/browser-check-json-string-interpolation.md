# Browser-check JSON string interpolation

When a browser check embeds an expected JSON string inside a generated JavaScript expression, double-encode it with `JSON.stringify` or compare structured arrays instead of interpolating a raw array literal.

## What Happened

In FlightLog Feature-T35 run `Feature-T35-20261219-1850`, the new Health score over time browser scenario built `expectedScoreRows` as a serialized JSON string and interpolated it directly into a generated comparison `${expectedScoreRows}`. The generated expression compared `JSON.stringify(rows)` with a JavaScript array literal, so `JSON.stringify(rows) === [[...]]` could never be true; the retained failure is `harness/runs/Feature-T35-20261219-1850/check-1/17-profile-8.log`. Double-encoding with `${JSON.stringify(expectedScoreRows)}` made check-2 and check-3 pass. Replacement run `Feature-T35-20261219-2105` retains the pattern in `frontend/tools/browser-check.mjs:11536-11551` and the analogous `JSON.stringify(JSON.stringify([...]))` in the null-score scenario, and both Evaluator pass 1 verdicts verified the passing browser runs.

## Takeaway

When embedding an expected JSON string in a browser-check template literal that will be evaluated in the page, interpolate `${JSON.stringify(serialized)}` so the generated expression sees a string literal, or compare structured values. A raw array literal in `JSON.stringify(rows) === ...` compares against an array instead of text and fails even when the table rows are correct.

## History

- 2026-12-19 (FlightLog/Feature-T35, runs `Feature-T35-20261219-1850` and `Feature-T35-20261219-2105`, Implementor pass 1 candidate verified by Evaluator pass 1 and replacement Evaluator pass 1): initial addition.
