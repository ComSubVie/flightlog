# Format-Specific Export Limit Tests

Different export formats can have different writers and limit-enforcement paths; exercise every actual serialization path at its inclusive and failing boundaries.

## What Happened

In FlightLog Feature-T15 run `Feature-T15-20261119-1000`, Evaluator 3 found that passing XLSX compressed-output tests did not prove the separate CSV `appendBounded(ByteArrayOutputStream, ...)` path. Implementor passes 2 and 4 added an immutable package-private `FlightExportLimits.Budget` seam and actual-output tests. `FlightExportLimitsTest#csvBytesIncludingBomAreInclusiveAndTheNextByteFailsDuringExport` verifies byte-for-byte BOM-inclusive CSV at its exact budget and explicit failure one byte below without a returned download. The same test class drives actual XLSX compressed bytes, expanded worksheet bytes, ZIP entries, and header-inclusive worksheet rows at their boundaries; `FlightExportLimitApiTest#compressedOutputLimitIsReturnedAsTheDocumentedBadRequest` verifies the triggered HTTP error contract. Evaluators 3 and 4 independently confirmed these paths.

## Takeaway

When formats use distinct bounded writers, test each production enforcement call site independently; a shared arithmetic helper or one format's passing test does not establish another format's limit. Use an immutable small test budget to exercise the real writer with exact and over-limit outputs without large fixtures or production-limit changes, and assert failure returns no truncated artifact. For limits with other dimensions, separately exercise expanded content, archive entries, and row counts including headers; verify the public error response when applicable. This guidance does not establish limits for unrelated formats or replace their owning specifications.

## History

- 2026-11-19 (FlightLog/Feature-T15, run `Feature-T15-20261119-1000`, Implementor passes 2 and 4; Evaluators 3 and 4): initial.
