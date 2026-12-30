# Accessible Responsive Form Column Flex Basis

A responsive form input with a horizontal `flex-basis` becomes tall when the form switches to a column layout unless the narrow rule resets the basis.

## What Happened

In FlightLog Feature-T58 run `Feature-T58-20261230-1848`, the new search page form lays out its input and submit button in one row at desktop width and one column below 680 px. `.search-page-input` uses `flex: 1 1 220px` in the wide layout. Under `@media (max-width: 680px)` the form switches to `flex-direction: column`, and the input sets `flex: 0 0 auto; width: 100%` ([SearchView.vue:178](../frontend/src/features/search/SearchView.vue), [SearchView.vue:193](../frontend/src/features/search/SearchView.vue)) so the 220 px flex basis does not become a tall vertical size. The 390x844 rendered layout check and the retained narrow screenshot in `harness/runs/Feature-T58-20261230-1848/evidence/global-search-narrow-390x844.png` passed in `harness/runs/Feature-T58-20261230-1848/check-3/08-frontend-test.log` (exit 0), and Evaluator pass 1 verified the rule. The Evaluator confirmed no existing topic covered this basis pitfall.

## Takeaway

When a form row becomes a column at a narrow breakpoint, reset a horizontal `flex: 1 1 <px>` input to `flex: 0 0 auto` with `width: 100%` and `box-sizing: border-box`. Otherwise the basis applies on the column axis and the input grows taller instead of full width. Check the narrow rendered layout, not only the wide one.

## History

- 2026-12-30 (FlightLog/Feature-T58, run `Feature-T58-20261230-1848`, Implementor pass 1 candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
