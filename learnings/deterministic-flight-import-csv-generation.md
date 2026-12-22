# Deterministic Flight-Import CSV Generation

Import converters should derive stable flight keys and reject same-model overlaps before writing CSV so FlightLog accepts the generated file.

## What Happened

In FlightLog Dev-T47 run `Dev-T47-20261222-0759`, `tools/flight_log_md_convert.py` derives each flight key as a lowercase UUID5 from a fixed namespace and a canonical JSON identity. It skips a row when the derived key duplicates an accepted row and checks same-model half-open intervals `[takeoffAt, takeoffAt + durationSeconds)` across all inputs in argument order. The tests `test_csv_schema_keys_protection_and_summaries` and `test_same_model_overlap_across_inputs_and_aliases` assert equal keys across runs, distinct keys for distinct rows, endpoint-adjacent acceptance, same-model overlap rejection through an alias, and different-model acceptance in `tools/test_flight_log_md_convert.py`. The checks passed in `harness/runs/Dev-T47-20261222-0759/check-2/01-profile-1.log` exit 0, and Evaluator pass 1 verified the mapping in `harness/runs/Dev-T47-20261222-0759/evaluation-1.md`.

## Takeaway

When a converter writes a file that the product's own importer validates, generate deterministic keys and enforce the importer's duplicate and overlap rules before writing. Use UUID5 over a canonical identity for stable output, and check same-model half-open intervals with endpoint adjacency allowed so re-runs stay idempotent and the generated file passes import preview.

## History

- 2026-12-22 (FlightLog/Dev-T47, run `Dev-T47-20261222-0759`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
