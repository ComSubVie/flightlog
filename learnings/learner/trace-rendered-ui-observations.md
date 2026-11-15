# Trace Rendered UI Observations

When browser assertions disagree with API state, verify the actual visible DOM target and locator behavior before attributing the mismatch to production.

## What Happened

In FlightLog Bug-T9, the rendered battery cell displayed `1`, but the observer compared CSS-transformed `innerText` (`CYCLES`) against semantic text (`Cycles`), selected no cell, and converted the missing result to zero. That caused an apparent production defect and an initially non-reproducing view regression. The exact trace is documented in `harness/runs/Bug-T9-20261112-1039/handoff-1.md` and `harness/runs/Bug-T9-20261112-1059/evaluation-1.md`.

## Takeaway

For UI/API mismatches, inspect the matched element count, visibility, semantic and rendered labels, and missing-value handling. Keep the actual rendered element as the acceptance oracle, but fail clearly when the observer has no unique visible target rather than coercing absence into a plausible value.

## History

- 2026-11-14 (FlightLog/Bug-T9): initial
