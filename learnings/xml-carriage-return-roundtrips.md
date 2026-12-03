# XML Carriage-Return Round Trips

XML text serialization must encode carriage returns explicitly and test exact carriage-return and CRLF preservation.

## What Happened

In FlightLog Feature-T16 run `Feature-T16-20261119-1454`, Evaluator 3 verified `FlightTransferService.XML_ESCAPES` writes carriage returns as numeric character references. `FlightExportApiTest#csvAndXlsxPreserveOrderedSchemaEventsUnicodeBatteriesAndSpreadsheetSafety`, `FlightImportSafetyTest#flightMergeFormatRoundtripIndependentlyAuthoredSharedInlineAndCsvTextMatrix`, and `FlightImportApiTest#flightMergeFormatRoundtripAcrossMoreThanOneMaximumPagePreservesExactStateAndHistory` establish exact carriage-return and CRLF values across the flight transfer round trip.

## Takeaway

XML line-ending normalization can change literal carriage returns in text nodes. For XML-based spreadsheet text, encode carriage returns as numeric character references and assert exact CR and CRLF values in exported and re-imported data rather than normalizing line endings in the tests.

## History

- 2026-11-19 (FlightLog/Feature-T16, run `Feature-T16-20261119-1454`, Evaluator pass 3): initial.
