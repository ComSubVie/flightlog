# Tool-managed profile path boundaries

The lifecycle runner restricts implementation changes to exact profile paths even when the scope gate permits a broader directory.

## What Happened

During Feature-T24 run `Feature-T24-20261212-193244`, the Implementor changed `frontend/src/style.css`, which is covered by the scope gate's `frontend/src/` allowance. The runner's `check` rejected that path because the ticket's execution profile did not list it. The implementation then kept its styling within the declared component path. The Evaluator verified the runner's profile check and the recorded failure.

In FlightLog Feature-T30 run `Feature-T30-20261217-151451`, the execution profile listed 17 backend production paths under `backend/src/main/java/com/flightlog/backend/dataTransfer/`, while the tracked package directory is lowercase `backend/src/main/java/com/flightlog/backend/datatransfer/`. On a case-insensitive macOS checkout, startup profile validation passed, then `run-ticket.mjs check` rejected every changed lowercase path with `changes outside the profile paths`. The owner-corrected profile in commit `a5c56266cea650f2f2cac326d97c4cd2bfde411e` fixed the casing and added two omitted backend paths; continuation run `Feature-T30-20261217-1643` verified the corrected profile and implementation.

## Takeaway

For tool-managed work, check the exact execution profile as well as the scope gate before editing. A gate allowance does not expand the runner's profile paths. Validate each profile path against exact `git ls-tree` casing before starting a run: profile matching is case-sensitive even on a case-insensitive filesystem, so a wrong-case entry can pass initial validation and fail only at `check`.

## History

- 2026-12-12 (Feature-T24, run `Feature-T24-20261212-193244`, Implementor and Evaluator pass 1): initial addition.
- 2026-12-17 (FlightLog/Feature-T30, runs `Feature-T30-20261217-151451` and `Feature-T30-20261217-1643`, Implementor and Evaluator verification): added case-insensitive filesystem casing failure detail.
