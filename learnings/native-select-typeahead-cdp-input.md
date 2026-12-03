# Native Select Type-Ahead CDP Input

The configured Chrome/CDP runner may need a character event as well as keydown and keyup to select a native option by type-ahead.

## What Happened

In FlightLog Feature-T6 run `Feature-T6-20261116-1438`, native Series/Parallel selection did not respond to keydown/keyup alone in retained retries. The runner added a character event for the typed letter; independent Evaluators verified the selected options and persisted modes in successful real-Chrome journeys.

## Takeaway

When automating native-select type-ahead through this configured Chrome/CDP path, dispatch the character input along with the key events and verify the selected option and resulting application state. Keep this guidance scoped to the exercised browser setup rather than assuming identical behavior across all automation APIs.

## History

- 2026-11-17 (FlightLog/Feature-T6, run `Feature-T6-20261116-1438`, discovered by Implementor and verified by Evaluators): initial.
