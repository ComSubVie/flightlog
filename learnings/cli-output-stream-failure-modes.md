# CLI Output Stream Failure Modes

A command can write its result successfully and then fail when it reports that result.

## What Happened

In FlightLog Feature-T23 run `Feature-T23-20261214-0820`, Evaluator 1 found that a generic error claimed no file was written after output encoding failed. Evaluator 2 found that a closed stdout produced a traceback and that a broken pipe caused a second flush error at Python shutdown. Evaluator 4 repeated the public CLI probes after later revisions.

## Takeaway

Test output failures before and after a file write. Make the error describe the actual file state. Use subprocess tests for a closed descriptor and a broken pipe, and check both the exit code and shutdown output.

## History

- 2026-12-14 (FlightLog/Feature-T23, run `Feature-T23-20261214-0820`, Evaluators 1, 2, and 4): initial.
