# Exact UI Labels Need an Explicit Map, Not the Generic `humanize` Helper

A shared `humanize` helper that title-cases every word after a space can render an exact required label differently, so render specified labels from an explicit map and assert each label.

## What Happened

In FlightLog Feature-T63 continuation run `Feature-T63-20261231-1333`, Evaluator pass 1 finding F1 found that [ResourceDetailView.vue](../frontend/src/features/resources/ResourceDetailView.vue:1156) rendered the `weatherCategory` detail cell with `humanize(flightItem.weatherCategory)`. The `humanize` helper at line 1236 title-cases every word after a space, so `VERY_CLOUDY` rendered `Very Cloudy` while the ticket and `frontend/SPEC.md` require `Very cloudy`; the detail-cell assertions in [flightContext.test.ts](../frontend/src/features/resources/flightContext.test.ts:266) checked only `Cloudy` and `Fog`. Implementor pass 2 added `weatherCategoryLabels` and `weatherCategoryLabel` (lines 1240-1245) with the exact labels `Sunny`, `Cloudy`, `Very cloudy`, `Fog`, and `—` for null, and added the test `renders the exact human label for every weather category and a dash for null`. Evaluator pass 2 verified the source and the passing frontend test in `harness/runs/Feature-T63-20261231-1333/evidence/evaluator-2/frontend-test.log` (exit 0).

## Takeaway

When a specification names exact human labels for an enum value, render them from an explicit label map instead of a generic title-casing helper, and assert every required label (not only one or two values) in the detail-cell test. The related topic [type-dependent-label-helper-unchanged-attribute.md](type-dependent-label-helper-unchanged-attribute.md) covers deriving labels by record type; this topic covers exact text formatting.

## History

- 2026-12-31 (FlightLog/Feature-T63, run `Feature-T63-20261231-1333`, Implementor pass 2 candidate verified by Evaluator pass 2, Orchestrator persistence): initial.
