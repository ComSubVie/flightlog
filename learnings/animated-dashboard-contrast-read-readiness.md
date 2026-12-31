# Animated Dashboard Contrast Read Readiness

Real-browser contrast reads on revealed dashboard content must wait for descendant reveal animations and hover transitions to end before sampling colors.

## What Happened

In FlightLog Feature-T60 run `Feature-T60-20261231-1717`, the new `preferences-admin` scenario in [browser-check.mjs](../frontend/tools/browser-check.mjs:22504) failed its dark-theme contrast check on the dashboard at `harness/runs/Feature-T60-20261231-1717/check-1/04-profile-3.log` (exit 1) with `ADMIN: preferences-admin: FAIL — ADMIN dark dashboard card label could not be measured: {"error":"no visible match","selector":".stat-card .stat-label"}`. The scenario had waited for the page to become visible, but the dashboard `.stat-card` and chart figure reveal animations were still running, so the cards were observed at opacity zero after navigation. Implementor pass 1 fixed the scenario by waiting for dashboard card and figure reveal completion and opacity (`waitForDashboardContentVisible` at [browser-check.mjs](../frontend/tools/browser-check.mjs:22504)) and by clearing pointer hover and transition state (`moveMouseAway` at [browser-check.mjs](../frontend/tools/browser-check.mjs:3570)) before reading colors. `harness/runs/Feature-T60-20261231-1717/check-2/04-profile-3.log` and the Evaluator's fresh `check-3/03-profile-3.log` passed with exit 0, and Evaluator pass 1 verified the cause and fix in `harness/runs/Feature-T60-20261231-1717/evaluation-1.md`. Existing topics cover related waits but not this case: [completed-animation-fixed-dialog-captures.md](completed-animation-fixed-dialog-captures.md) covers completed fixed-dialog transform displacement for screenshots, and [browser-resize-render-readiness.md](browser-resize-render-readiness.md) covers viewport geometry after resize; neither covers descendant reveal-animation opacity for contrast color reads.

## Takeaway

Before a real-browser contrast or computed-style check reads colors on animated page content, wait until every descendant container and chart figure the check samples has finished its reveal animation and reached full opacity, and clear the pointer hover and transition state. A page-visible wait alone can observe opacity-zero cards and fail with a no-visible-match selector error. Wait on the animation completion and opacity of the specific sampled descendants rather than adding a fixed delay, and keep the contrast assertions unchanged.

## History

- 2026-12-31 (FlightLog/Feature-T60, run `Feature-T60-20261231-1717`, Implementor pass 1 candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
