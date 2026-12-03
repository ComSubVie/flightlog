# Flight Import Text Interoperability

Import parsers should accept exporter-compatible duration and timestamp precision while rejecting ambiguous instants without an explicit offset.

## What Happened

In FlightLog Feature-T16 run `Feature-T16-20261119-1454`, Evaluator 3 verified numeric duration values and exporter-precision ISO instants in `FlightImportParserTest#acceptsExportedMinutePrecisionIsoInstantsButRequiresAnExplicitOffset` and `FlightImportSafetyTest#flightMergeFormatRoundtripIndependentlyAuthoredSharedInlineAndCsvTextMatrix`.

## Takeaway

Exercise import compatibility with both files produced by the application's exporter and independently authored files. Preserve the export's supported duration and timestamp precision, while rejecting offsetless instants whose UTC meaning is ambiguous.

## History

- 2026-11-19 (FlightLog/Feature-T16, run `Feature-T16-20261119-1454`, Evaluator pass 3): initial.
