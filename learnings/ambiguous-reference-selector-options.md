# Ambiguous Paginated Reference Selector Options

Paginated reference selectors should use visible context to distinguish choices and disable ambiguous options rather than expose internal identifiers.

## What Happened

In FlightLog Feature-T17, the original Implementor pass in run `Feature-T17-20261119-1914` found that pilot names could be ambiguous across paginated choices. `ResourceListView.vue` derives labels from visible name and context and disables duplicate or non-writable options. Evaluators verified the later-page and duplicate-label component coverage, the browser runner's unique-reference selection, and the final controlled-promise test `disables ambiguous pilot options and renders only their visible name and context`, which checks disabled options and absence of internal keys.

In FlightLog Feature-T33 run `Feature-T33-20261219-1121`, the battery-import browser helper selected the first enabled pilot checkbox and assumed it matched `setup.pilotName`. Because `PilotRepository.findAll` does not guarantee row order and earlier scenarios change pilot rows, Evaluator pass 1 observed a failure in `PILOT: battery-import-pilot-preview`. Implementor pass 2 made the helper select the unique enabled option whose complete visible label starts with the preferred pilot name (or equals it) and prefer a different enabled label for the per-battery override.

## Takeaway

For paginated reference selectors, compare visible name/context labels across all loaded pages, disable choices that are ambiguous or not writable, and keep internal keys out of user-visible labels. Test duplicate labels, a later-page choice, disabled controls, and rendered text without relying on sleeps or internal identifiers. In browser automation, select a unique option by its complete visible label rather than a substring or hidden key. When a reference API does not guarantee row order, never assume the first enabled option is a specific record; select by complete unique visible label or derive the expected identity from the selected option.

## History

- 2026-11-19 (FlightLog/Feature-T17, run `Feature-T17-20261119-2139`, Implementor initial pass and Evaluator passes 1 and 3): initial.
- 2026-12-19 (FlightLog/Feature-T33, run `Feature-T33-20261219-1121`, Evaluator pass 1 discovery and Implementor pass 2 fix, Evaluator pass 3 verification): added unsorted-backend first-enabled-option failure detail.
