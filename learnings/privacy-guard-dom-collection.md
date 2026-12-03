# Privacy Guard DOM Collection

Browser-capture privacy checks must validate the full live-DOM collection path, including formatting and visible form-control content.

## What Happened

In FlightLog Dev-T3, successive independent evaluations found false negatives for an omitted generated password, punctuated credentials, visible input/button values, and credential strings split across adjacent mixed-font nodes. The fixes were verified with synthetic probes through the actual collector and guard, along with output-preservation checks; no credential exposure in retained screenshots was established. See `harness/runs/Dev-T3-20261114-0933/evaluation-1.md` through `evaluation-4.md`.

## Takeaway

Test the actual runtime values from setup through DOM collection and privacy veto. Include synthetic forbidden strings with punctuation and mixed styling, visible control values, hidden controls, clipping, and an allowed-label control. Verify rejection preserves prior output, and do not retain real credentials or sensitive diagnostic text.

## History

- 2026-11-14 (FlightLog/Dev-T3): initial
