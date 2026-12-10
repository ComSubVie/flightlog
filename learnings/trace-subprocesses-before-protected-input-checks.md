# Trace Test Subprocesses Before Protected-Input Checks

A test command can reach protected files through a subprocess even when its top-level command does not.

## What Happened

In FlightLog Dev-T33, `DevCommandContractTest` starts root Make. The root `Makefile` conditionally includes and exports `.env` when that file exists. Therefore, a local Gradle test run can load the protected root `.env` indirectly. The Evaluator confirmed this path in Dev-T33 run `Dev-T33-20261210-1444`.

## Takeaway

Before running a required test near protected inputs, inspect its subprocesses, working directories, environment loading, and data sources. If a child command can read a protected file, use an authorized isolated approach or report the exact boundary instead of relying on output redaction.

## History

- 2026-12-10 (FlightLog/Dev-T33, run `Dev-T33-20261210-1444`, Evaluator discovery and Orchestrator verification): initial.
