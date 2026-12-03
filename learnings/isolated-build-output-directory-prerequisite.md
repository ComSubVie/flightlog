# Isolated Build Output Directory Prerequisite

Private build mirrors must retain the ignored output directories required by generation tasks.

## What Happened

In FlightLog Feature-T6 run `Feature-T6-20261116-1438`, an isolated OpenAPI generation attempt timed out while its expected output directory was absent; the unchanged task succeeded after the safe directory was restored. The Implementor retained the failure and successful retry, and independent review treated this as bounded setup evidence rather than a product defect.

## Takeaway

Before running generators in a fresh isolated copy, inspect their safe task definitions and create only the required output directories. Preserve the failed attempt and verify the unchanged prescribed command succeeds; a timeout alone does not establish that a task's output polling is generally defective.

## History

- 2026-11-17 (FlightLog/Feature-T6, run `Feature-T6-20261116-1438`, discovered by Implementor and reviewed by Evaluator): initial.
