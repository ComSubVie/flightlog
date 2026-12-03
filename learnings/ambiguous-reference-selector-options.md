# Ambiguous Paginated Reference Selector Options

Paginated reference selectors should use visible context to distinguish choices and disable ambiguous options rather than expose internal identifiers.

## What Happened

In FlightLog Feature-T17, the original Implementor pass in run `Feature-T17-20261119-1914` found that pilot names could be ambiguous across paginated choices. `ResourceListView.vue` derives labels from visible name and context and disables duplicate or non-writable options. Evaluators verified the later-page and duplicate-label component coverage, the browser runner's unique-reference selection, and the final controlled-promise test `disables ambiguous pilot options and renders only their visible name and context`, which checks disabled options and absence of internal keys.

## Takeaway

For paginated reference selectors, compare visible name/context labels across all loaded pages, disable choices that are ambiguous or not writable, and keep internal keys out of user-visible labels. Test duplicate labels, a later-page choice, disabled controls, and rendered text without relying on sleeps or internal identifiers. In browser automation, select a unique option by its complete visible label rather than a substring or hidden key.

## History

- 2026-11-19 (FlightLog/Feature-T17, run `Feature-T17-20261119-2139`, Implementor initial pass and Evaluator passes 1 and 3): initial.
