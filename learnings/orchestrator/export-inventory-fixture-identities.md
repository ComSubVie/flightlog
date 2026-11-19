# Export Inventory Fixture Identities

Export fixtures should bind persisted stable keys to expected rows and exercise optional fields with populated as well as null values.

## What Happened

In FlightLog Feature-T15 run `Feature-T15-20261119-1000`, Evaluator 2 found that comparing unique events and UUID-shaped keys did not prove that each stable key identified the expected flight row. Evaluator 3 also found that a null-only connection-mode fixture did not establish non-null serialization. Implementor pass 3 updated `FlightExportApiTest#exportIncludesEveryMatchingPageAndAppliesEachFilterForAllReaderRoles` to retain each persisted transfer key with its expected event and assert exact key-to-row inventories, including duplicate-key rejection, across roles, pages, and filters. The serialization regression persists `SERIES` and checks it in both CSV and XLSX. Evaluator 4 independently verified both additions.

## Takeaway

After creating fixture records, retain their persisted stable keys and compare exports against an exact key-to-row expectation, rejecting duplicates; row counts, display names, events, or valid-looking key shapes alone do not prove identity. Exercise populated optional values in each representation as well as the null/empty case. Scope this guidance to transfer outputs whose stable identities and optional fields are part of the public schema.

## History

- 2026-11-19 (FlightLog/Feature-T15, run `Feature-T15-20261119-1000`, Evaluator 2 discovery; Implementor 3 correction; Evaluators 3 and 4 verification): initial.
