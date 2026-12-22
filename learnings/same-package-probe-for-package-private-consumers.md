# Same-Package Probe for Package-Private Java Consumers

Evaluators can validate package-private backend parsers with a temporary same-package Java probe compiled outside tracked paths.

## What Happened

In FlightLog Dev-T47 run `Dev-T47-20261222-0759`, the Evaluator validated CSV output against package-private `FlightImportParser.parse` and `FlightImportRowParser.parse` without editing the repository. It compiled a temporary `com.flightlog.backend.flight.Probe` class in a disposable directory against `backend/build/classes/java/main` and Gradle-cached jars. The probe parsed 8 of 8 generated rows, confirmed protected event values round-trip, and accepted a 2000-character event while the tool skipped 2001 characters. The probe was an inline observation with no retained command log, recorded in `harness/runs/Dev-T47-20261222-0759/evaluation-1.md`. The consumer sources are `backend/src/main/java/com/flightlog/backend/flight/FlightImportParser.java`, `FlightImportCsvReader.java`, and `FlightImportRowParser.java`.

## Takeaway

When a tool produces files for package-private backend classes, an independent Evaluator can compile a temporary class in the consumer's package outside tracked paths and call the real entry points. Keep the probe temporary, avoid repository edits, and report it as an inline observation unless you retain its output under the run evidence directory. Do not treat an unretained probe result as retained command evidence.

## History

- 2026-12-22 (FlightLog/Dev-T47, run `Dev-T47-20261222-0759`, Evaluator pass 1 discovery, Orchestrator persistence): initial.
