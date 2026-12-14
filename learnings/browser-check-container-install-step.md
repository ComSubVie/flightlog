# Browser Check Container Install Step

The `make browser-check-container` target builds an image and runs `npm ci` before the browser check.

## What Happened

In FlightLog Bug-T16 runs `Bug-T16-20261213-224522` and `Bug-T16-20261214-0814`, Evaluator 1 found that the target in `Makefile` required a dependency install. The automated run could not install dependencies under its applicable restrictions. A separate command using existing dependencies passed, but it did not run the exact target. The owner later ran the exact target and recorded sanitized results for independent review.

## Takeaway

Inspect the full command chain before scheduling a browser check. Distinguish an owner-run exact target from an automated run and from a command that skips installation. Record the source of each result.

## History

- 2026-12-14 (FlightLog/Bug-T16, runs `Bug-T16-20261213-224522` and `Bug-T16-20261214-0814`, Evaluator 1): initial.
