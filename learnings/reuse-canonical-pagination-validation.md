# Reuse Canonical Pagination Validation

New collection routes should use the application's shared pagination validator rather than implementing page slicing and boundary rules independently.

## What Happened

In FlightLog Feature-T22 run `Feature-T22-20261124-1620`, Evaluator 1 found that the new share-list service manually sliced results and accepted invalid size/page values. Implementor pass 2 reused `PageParameters.pageable`; Evaluator 4 verified its public boundary tests and generated page/size constraints. The empty-page route edge remains distinct from this verified validation behavior.

## Takeaway

Use the shared `PageParameters.pageable` contract for new paginated endpoints so invalid page numbers and sizes produce consistent validation errors. Add public tests for negative pages, zero and over-limit sizes, ordinary/later pages, and the empty-page boundary; do not mistake a generated schema bound alone for runtime validation.

## History

- 2026-11-24 (FlightLog/Feature-T22, run `Feature-T22-20261124-1620`, Evaluator 1 finding, Implementor pass 2, Evaluator 4 verification): initial.
