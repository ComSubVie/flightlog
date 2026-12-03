# Immutable Set Null Validation

Java immutable set operations can throw on null before an intended validation error is produced.

## What Happened

In FlightLog Feature-T20 run `Feature-T20-20261123-2020`, the Implementor noted that `AirfieldMetadata.normalizeTypes` checks for null members before `Set.copyOf`; Evaluator 1 verified JDK 23 behavior for `Set.of(...).contains(null)` and copying a collection with null. The public integration test did not establish a null-member HTTP regression.

## Takeaway

When validating nullable set members, check the input using a null-safe operation before immutable-copy or membership operations that reject null. Distinguish a JDK probe from coverage of a public API.

## History

- 2026-11-24 (FlightLog/Feature-T20, run `Feature-T20-20261123-2020`, Implementor and Evaluator 1): initial.
