# Mutation Fixture Record Identity

Mutation regressions should bind request payload, response identity, and refreshed collection identity to the same record.

## What Happened

In FlightLog Feature-T9 run `Feature-T9-20261120-1359`, Evaluator 2 found a deferred-create success test whose response ID differed from the record returned by its mocked list refresh. Implementor pass 3 aligned the payload, resolved record, and refreshed result; the test now asserts that same record in the chooser, table, and map, and Evaluator 3 independently verified it.

## Takeaway

In asynchronous mutation tests, use one explicit record identity across the submitted payload, successful response, and authoritative refreshed collection, then assert the rendered result for that identity. A successful callback alone does not prove that the created record was reconciled.

## History

- 2026-11-20 (FlightLog/Feature-T9, run `Feature-T9-20261120-1359`, discovered by Evaluator 2, corrected by Implementor pass 3, independently verified by Evaluator 3): initial.
