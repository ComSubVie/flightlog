# Ruby YAML Can Parse the Workflow `on` Key as Boolean

Some Ruby YAML parsers load GitHub Actions' `on` key as boolean `true`.

## What Happened

In FlightLog Dev-T33, the workflow policy reads `workflow["on"] || workflow[true]` in `.github/workflows/release.yml`. The policy tests and the current workflow checks passed. The Evaluator confirmed the YAML 1.1 behavior in Dev-T33 run `Dev-T33-20261209-2215`.

## Takeaway

When Ruby checks GitHub Actions YAML, test how the repository's YAML parser loads `on`. Read both the string key and boolean key when needed. This is specific to YAML parsers that treat `on` as a boolean.

## History

- 2026-12-10 (FlightLog/Dev-T33, run `Dev-T33-20261209-2215`, Implementor discovery and Evaluator verification, Orchestrator persistence): initial.
