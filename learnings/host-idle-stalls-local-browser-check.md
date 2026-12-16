# Host Idle Display Sleep Can Stall the Local Browser Check

Long local headless-browser checks can fail at a mid-suite scenario when the macOS host turns the display off; identical code passes after keeping the host awake.

## What Happened

In FlightLog Feature-T28 run `Feature-T28-20261216-0911`, `cd frontend && npm run browser-check` failed twice at `ADMIN: resource-detail-dialogs` with `Chrome DevTools command timed out: Runtime.evaluate.` and then repeated `The rendered FlightLog page did not become visible after navigation.` in later scenarios. Outputs are preserved at `harness/runs/Feature-T28-20261216-0911/attempt-1-browser-check.txt` and `attempt-2-browser-check.txt`. Read-only `pmset -g log` evidence reviewed by Evaluator pass 1 showed display-off windows covering both failure windows, and a `caffeinate` helper started before the passing third run; the Evaluator's fresh rerun of the exact command on the same commit also passed while the host stayed awake. The exact Chrome/CDP throttling mechanism and whether full sleep occurred are not proven. The prior stopped run `Feature-T28-20261216-072655` had similar mid-suite browser-check timeouts that later clean reruns did not reproduce.

## Takeaway

When a long local browser check fails at a mid-suite scenario with CDP timeout or page-not-visible cascades, check host power/display-sleep evidence before attributing the failure to code. Keep the host awake for the check or treat the failed attempt as environment-affected only after a clean host-awake rerun of the exact command on unchanged code; record the unproven mechanism rather than claiming a specific browser cause.

## History

- 2026-12-16 (FlightLog/Feature-T28, runs `Feature-T28-20261216-072655` and `Feature-T28-20261216-0911`, Implementor candidate verified by replacement Evaluator pass 1): initial.
