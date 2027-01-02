# Complete Nested-Dialog Draft Snapshots

Nested-dialog regressions should compare the complete populated parent draft, not only the fields the nested action intends to change.

## What Happened

In FlightLog Bug-T10 run `Bug-T10-20261130-1543`, Evaluator pass 2 found that the nested map-picker checks compared only the parent name and coordinates, so loss of other staged fields could pass. Implementor pass 3 snapshots the populated public fields and compares the complete draft across picker Escape, Cancel, Close, and Apply in `frontend/tools/browser-check.mjs:8208-8213, 8263-8296`; Evaluator pass 3 independently verified preservation of non-coordinate values, both applied coordinates, focus, and mutation absence.

## Takeaway

For nested-editor cancellation or apply tests, populate distinguishing values across the parent form, snapshot all public inputs and selections, and compare the entire draft after every action. Start mutation observation before opening the nested dialog; for Apply, separately assert the intended fields changed and all other fields remained equal.

## History

- 2026-12-01 (FlightLog/Bug-T10, run `Bug-T10-20261130-1543`, discovered by Evaluator pass 2, implemented by Implementor pass 3, independently verified by Evaluator pass 3): initial.
