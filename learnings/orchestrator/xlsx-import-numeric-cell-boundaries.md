# XLSX Import Numeric Cell Boundaries

Public XLSX regressions should exercise the actual numeric cell type through import and verify rejected rows leave all state unchanged.

## What Happened

In FlightLog Feature-T19 run `Feature-T19-20261120-2237`, Evaluator 1 found that parser-helper and CSV invalid-count tests did not exercise the changed XLSX numeric-cell reader. Implementor pass 2 added a numeric `t="n"` cell containing `1.5` to a public import-preview request and compared the full public backup snapshot and audit count after the expected `400`; Evaluator 2 independently verified the path.

## Takeaway

For invalid numeric XLSX values, construct a real numeric worksheet cell and exercise the public endpoint. Assert rejection and compare complete persisted state and audit evidence; string cells or parser-helper calls do not prove the worksheet conversion boundary.

## History

- 2026-11-21 (FlightLog/Feature-T19, run `Feature-T19-20261120-2237`, discovered by Evaluator pass 1, implemented by Implementor pass 2, independently verified by Evaluator pass 2): initial.
