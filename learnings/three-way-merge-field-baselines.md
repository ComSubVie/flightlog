# Three-Way Merge Field Baselines

A missing local value can be an intentional edit, not permission to restore the source value.

## What Happened

In FlightLog Feature-T23 run `Feature-T23-20261213-1137`, Evaluator 1 reproduced a local website clear that an earlier CLI revision overwrote. The field merge took the source whenever the local value was null before it compared the last-synchronized value. Later tests in [AeroclubCliRoundtripTest.java](../backend/src/test/java/com/flightlog/backend/AeroclubCliRoundtripTest.java) exercised local clears and source removals through Merge.

## Takeaway

Compare local, baseline, and source values before treating an empty local value as missing. Treat null as a value when it can represent a user edit. If the consumer interprets an omitted field as preserve, emit an explicit null when the operator chooses a clear.

## History

- 2026-12-13 (FlightLog/Feature-T23, run `Feature-T23-20261213-1137`, Evaluator 1): initial.
