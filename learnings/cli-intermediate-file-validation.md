# CLI Intermediate File Validation

A command-line tool must validate intermediate files and report malformed input through its normal error channel.

## What Happened

In FlightLog Feature-T23 run `Feature-T23-20261213-1137`, Evaluator 4 supplied synthetic snapshots to [aeroclub_sync.py](../tools/aeroclub_sync.py). A snapshot with IP-based source links passed review and reached the generated Merge file. The backend test rejects equivalent links without writes; the evaluator did not upload that exact file. The evaluator also supplied a JSON string with an unpaired surrogate. The tool exited with a Python traceback instead of its documented error message.

Existing failure tests in [test_aeroclub_sync.py](../tools/test_aeroclub_sync.py) checked exit code 1 and absence of a sentinel. An uncaught Python exception also exits with code 1, so those assertions did not prove the normal error path.

In continuation run `Feature-T23-20261214-0820`, Evaluator 2 found that removing a broad exception handler exposed number-conversion errors in snapshot and review loaders. Evaluator 3 repeated the numeric probes after the revision.

## Takeaway

Validate output-critical fields when loading intermediate files, even when the tool normally creates those files itself. When rules change, reject incompatible files or update the format version. For malformed Unicode and other invalid inputs, test the expected error prefix, absence of a traceback and sensitive values, and absence of partial output.

After removing a broad exception handler, inspect numeric conversions in every loader for inputs that can raise an exception.

## History

- 2026-12-13 (FlightLog/Feature-T23, run `Feature-T23-20261213-1137`, Evaluator 4): initial.
- 2026-12-14 (FlightLog/Feature-T23, run `Feature-T23-20261214-0820`, Evaluators 2 and 3): added loader-conversion evidence.
