# CSV Writer Quotes Carriage Returns

CPython's `csv.writer` double-quotes a field containing a carriage return even when `lineterminator` is `\n`.

## What Happened

In FlightLog Dev-T47 run `Dev-T47-20261222-0759`, Evaluator pass 1 recorded that a `csv.writer(..., lineterminator="\n", quoting=csv.QUOTE_MINIMAL)` probe emitted `"a\rb",x\n` for a field with `\r`. The converter in `tools/flight_log_md_convert.py` (`csv_content`) relies on that writer, and the strict reader in `backend/src/main/java/com/flightlog/backend/flight/FlightImportCsvReader.java` accepts the quoted field. The probe was an inline observation in `harness/runs/Dev-T47-20261222-0759/evaluation-1.md`; the Orchestrator rechecked the quoting behavior with a one-line `python3` probe before persistence.

## Takeaway

Do not assume an LF-only `lineterminator` leaves carriage returns unquoted in CSV output. Inspect the real bytes or test the consumer parser when a strict CSV reader rejects bare carriage returns, and keep LF record terminators for FlightLog import files.

## History

- 2026-12-22 (FlightLog/Dev-T47, run `Dev-T47-20261222-0759`, Evaluator pass 1 discovery, Orchestrator persistence): initial.
