# Preserving Historical Flight Edges in Merges

Merge validation should reject newly invalidated omitted relationships without rejecting unchanged, supported historical edges.

## What Happened

In FlightLog Feature-T12 run `Feature-T12-20261118-1311`, evaluators found that validating every stored flight against current model and battery rules rejected a baseline-supported historical flight during an empty import. The Implementor separated strict incoming-flight validation from checks on omitted flights and added public regressions for model-association, battery-owner, and battery-status changes as well as a no-op import preserving a retired-battery historical flight.

## Takeaway

For a merge over persistent relationships, validate incoming records against current rules and compare omitted records' prior and proposed dependencies; reject a replacement that newly invalidates an omitted relationship, but do not retroactively reject an unchanged, supported historical edge. Verify both cases through the public boundary and assert rejected or no-op operations leave the full relevant state unchanged.

## History

- 2026-11-18 (FlightLog/Feature-T12, run `Feature-T12-20261118-1311`, Evaluator findings and Implementor correction): initial.
