# Shared Flight Weather Suggestion Controller

Keep lazy flight weather suggestion state, draft replacement, and stale-response guards in one composable for the creation form and the edit dialog.

## What Happened

In FlightLog Feature-T52 run `Feature-T52-20261229-2131`, [weatherSuggestion.ts](../frontend/src/features/flights/weatherSuggestion.ts) holds the target validation, the two exact message strings, the four-field `applyWeatherSuggestion` replacement that clears null values, and the generation-based `useWeatherSuggestion` stale guard. Both [ResourceEditor.vue](../frontend/src/features/resources/ResourceEditor.vue) and [ResourceDetailView.vue](../frontend/src/features/resources/ResourceDetailView.vue) use it. The tests in [weatherSuggestion.test.ts](../frontend/src/features/flights/weatherSuggestion.test.ts), [flightCorrection.test.ts](../frontend/src/features/resources/flightCorrection.test.ts), and [ResourceListView.test.ts](../frontend/src/features/resources/ResourceListView.test.ts) cover activation, missing input, pending disablement, stale input, close, and unmount responses, draft replacement and null clearing, focus, unavailable and failure preservation, and POST and PUT saves. Evaluator pass 1 verified this practice and its tests in `harness/runs/Feature-T52-20261229-2131/evaluation-1.md`, with `harness/runs/Feature-T52-20261229-2131/check-3/07-frontend-test.log` exiting 0.

## Takeaway

When two form surfaces share a lazy async suggestion action, put target validation, messages, field replacement, and stale-response invalidation in one shared composable. Invalidate on every input, target, close, and unmount change, and test the behavior through both live parent paths. This supplements the owning UI specification and does not replace it.

## History

- 2026-12-29 (FlightLog/Feature-T52, run `Feature-T52-20261229-2131`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
