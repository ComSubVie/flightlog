# jsdom Overflow Assertions Need CSS Source and Real-Browser Proof

jsdom has no layout engine, so `document.documentElement.scrollWidth` and `document.body.scrollWidth` read zero; a component no-overflow assertion must pair `scrollWidth` bounds with source-rule assertions and a real-browser overflow assertion at each required geometry.

## What Happened

In FlightLog Feature-T59 run `Feature-T59-20261231-1459`, Evaluator pass 1 finding F1 noted that the `saved-view-component` tests did not assert the ticket-required no page-level horizontal overflow at 1280x900 and 390x844, and that the repository already uses a source-rule plus `scrollWidth` pattern in [CalendarView.test.ts](../frontend/src/features/calendar/CalendarView.test.ts:465) and [SearchView.test.ts](../frontend/src/features/search/SearchView.test.ts:405). Pass 2 commit `96c3e1ce9de0cbdf8f59427d14e59f335dde52a5` added the overflow-safe [style.css](../frontend/src/style.css:107) rule assertions and mounts at both geometries in [SavedViewsControl.test.ts](../frontend/src/features/savedViews/SavedViewsControl.test.ts:387), [ResourceListView.test.ts](../frontend/src/features/resources/ResourceListView.test.ts:3622), and [StatisticsView.test.ts](../frontend/src/features/statistics/StatisticsView.test.ts:1167), and real-browser `scrollWidth` bounds at 1280x900 in [browser-check.mjs](../frontend/tools/browser-check.mjs:21778) and [browser-check.mjs](../frontend/tools/browser-check.mjs:22100). The frontend suite passed in `harness/runs/Feature-T59-20261231-1459/check-5/07-frontend-test.log` and the browser check passed in `check-5/03-profile-3.log` (both exit 0). Evaluator pass 2 accepted the combination and recorded that jsdom `scrollWidth` reads are vacuous alone (`harness/runs/Feature-T59-20261231-1459/evaluation-2.md`).

## Takeaway

For a required no-page-level-overflow component assertion, assert the overflow-safe CSS rules and control markup in the component test, mount at each required geometry with `scrollWidth <= width + 1`, and also assert real-browser `scrollWidth` bounds at those geometries in `browser-check.mjs`. Do not rely on jsdom `scrollWidth` alone, and state the jsdom limit in the handoff.

## History

- 2026-12-31 (FlightLog/Feature-T59, run `Feature-T59-20261231-1459`, Evaluator pass 1 discovery and Implementor pass 2 candidate verified by Evaluator pass 2, Orchestrator persistence): initial.
