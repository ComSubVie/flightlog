# Redaction-History Diffs Can Expose Context

A diff used to verify a redaction can print the old value from unchanged context.

## What Happened

In FlightLog Compliance-07 run `Compliance-07-20261202-0338`, Evaluator 1 reported that a word-diff between earlier `Dev-T23.md` revisions displayed an unredacted historical value in session output as unchanged context. The value was not copied into the verdict or a file. The event is documented in `harness/runs/Compliance-07-20261202-0338/evaluation-1.md`, "Evaluator process disclosures"; its R2 records the count-only verification used to establish historical retention.

## Takeaway

When checking whether a sensitive value was removed from history, avoid printing diff context that may repeat the old value. Prefer additions-only comparisons, count-only checks, or masked context, and do not retain or reproduce the value in review output.

## History

- 2026-12-02 (FlightLog/Compliance-07, run `Compliance-07-20261202-0338`, Evaluator 1 discovery, Orchestrator persistence): initial.
