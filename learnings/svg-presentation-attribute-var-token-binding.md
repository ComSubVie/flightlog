# SVG Presentation Attribute Binding for CSS Custom Property Tokens

When a chart mark color becomes a CSS custom property token, bind it through an inline style property instead of an SVG presentation attribute.

## What Happened

In FlightLog Bug-T34 run `Bug-T34-20270101-0823`, Evaluator pass 1 recorded in `harness/runs/Bug-T34-20270101-0823/evaluation-1.md` that `frontend/src/features/batteries/BatteryHealthChart.vue:84-85` moved the box-pattern `rect` fill from the `:fill` presentation attribute to an inline `:style="{ fill: box.color }"` binding in the same change that made `box.color` a `var(--battery-health-series-N)` token from `frontend/src/features/batteries/batteryHealth.ts:58`. Custom-property substitution applies to style declarations, so the inline style binding resolves the token. The computed `patternFill` assertion in `verifyBatteryHealthThemeSeriesColors` (`frontend/tools/browser-check.mjs:19988`) passes in `harness/runs/Bug-T34-20270101-0823/evidence/evaluator-1/frontend-browser-check.log` (exit 0), and the jsdom tests assert the token on the rect `style.fill`. No run that failed with the attribute form was retained, so the attribute form is a design decision and verified practice, not an observed run failure.

## Takeaway

When a chart mark color becomes a CSS custom property token, bind it through an inline style property rather than an SVG presentation attribute: custom-property substitution applies to style declarations. Keep the real-browser computed-color assertion as the proof, and assert the token on the inline style in component tests. This extends the token guidance in [split-role-hex-token-dark-override.md](split-role-hex-token-dark-override.md) and [exact-theme-core-value-source-assertion.md](exact-theme-core-value-source-assertion.md).

## History

- 2027-01-01 (FlightLog/Bug-T34, run `Bug-T34-20270101-0823`, Evaluator pass 1 candidate, Orchestrator persistence): initial.
