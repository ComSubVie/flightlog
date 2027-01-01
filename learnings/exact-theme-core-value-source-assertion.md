# Exact Theme Core Value Source Assertion

A ticket that requires exact dark-theme core values needs a source-level exact-value assertion, not only contrast-ratio sampling.

## What Happened

In FlightLog Feature-T60 run `Feature-T60-20261231-1717`, Evaluator pass 1 own candidate in `harness/runs/Feature-T60-20261231-1717/evaluation-1.md` found (as finding F1) that the `preferences-admin` scenario's real-browser contrast samples and light-theme baselines all passed while the neutral status-chip background was `#35473c` instead of the ticket-required `#27332c`. The substitute color still met the contrast targets (6.01:1 on the neutral text `#c2ccc4`, versus 7.97:1 for the required pair), so a contrast-ratio check could not detect the wrong value. Implementor pass 2 commit `23c14097754899ee5aec605768096ebc7fa0eb89` added the source-level test `theme neutral status-chip token` -> `uses the exact required dark neutral values while preserving the light background` in [theme.test.ts](../frontend/src/theme.test.ts:126), which asserts the exact dark `#27332c`, the light `#edf0ec`, the dark neutral text `#c2ccc4`, the dark `--c-edf0ec` `#35473c`, and the table-row divider rule. `harness/runs/Feature-T60-20261231-1717/check-6/07-frontend-test.log` exited 0, and Evaluator pass 2 verified the value match in `harness/runs/Feature-T60-20261231-1717/evaluation-2.md`.

In FlightLog Bug-T34 run `Bug-T34-20270101-0823`, theme-derived battery-health chart series colors are CSS custom property tokens (`var(--battery-health-series-N)`), and jsdom does not resolve CSS custom properties. Implementor pass 1 and Evaluator pass 1 split the proof: `frontend/src/features/batteries/BatteryHealthChart.test.ts` and `BatteryHealthView.test.ts` assert the token on legend, point, trendline, box, whisker, median, box-pattern stroke, and box-pattern fill elements, resolve each token against the parsed `:root` and `:root[data-theme='dark']` blocks of `frontend/src/style.css`, and prove the light and dark DOM snapshots are equal, while `verifyBatteryHealthThemeSeriesColors` in `frontend/tools/browser-check.mjs` proves the computed colors, contrast ratios, and the live theme switch. Evidence: `harness/runs/Bug-T34-20270101-0823/evidence/evaluator-1/frontend-test.log` and `frontend-browser-check.log`, both exit 0, verified in `harness/runs/Bug-T34-20270101-0823/evaluation-1.md`; the original candidate came from Implementor pass 1 in `harness/runs/Bug-T34-20270101-0706/handoff-1.md`.

## Takeaway

When a ticket names exact theme hex values for a surface, text, or chip, assert each required value in a durable source-level test in addition to real-browser contrast-ratio checks. A representative contrast sample can pass with a different color that still satisfies the ratio, so contrast sampling does not prove the exact required value. Keep the contrast check for rendered-surface coverage and the source-level check for exact value matching.

When chart series colors resolve through CSS custom property tokens, jsdom keeps the `var(...)` reference and does not resolve it. Assert the token on each styled element and resolve it against the parsed `:root` and `:root[data-theme='dark']` stylesheet blocks in the component test, and keep the computed-color, contrast-ratio, and in-place theme-switch proof in the real-browser check. See [svg-presentation-attribute-var-token-binding.md](svg-presentation-attribute-var-token-binding.md) for the inline style binding that lets the token resolve.

## History

- 2026-12-31 (FlightLog/Feature-T60, run `Feature-T60-20261231-1717`, Evaluator pass 1 own candidate, implementor pass 2 fix verified by Evaluator pass 2, Orchestrator persistence): initial.
- 2027-01-01 (FlightLog/Bug-T34, run `Bug-T34-20270101-0823`, prior stopped-run Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): added the jsdom-token and real-browser computed-color proof split for CSS custom property theming.
