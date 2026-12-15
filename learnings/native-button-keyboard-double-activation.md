# Native Button Keyboard Double Activation

An explicit keydown toggle on a native button can double-activate with the default Enter or Space click.

## What Happened

In FlightLog Feature-T26 run `Feature-T26-20261215-0807`, the Aeroclub trigger button combined explicit `@keydown.enter.prevent` and `@keydown.space.prevent` toggles with `@click`. The first real-CDP Enter run double-activated the native button and failed the pin second-toggle assertion. Suppressing the remaining `keypress` and `keyup` defaults alongside keydown made the real-browser keyboard toggles pass. The Evaluator verified the bindings and `ADMIN: linked aeroclub info control` checks with real keyboard input.

## Takeaway

When a native button combines explicit keydown Enter/Space toggling with click activation, suppress the remaining default activation events (`keypress`/`keyup`) or route all activation through click. Verify the second toggle under real browser keyboard input, not only component-dispatched events.

## History

- 2026-12-15 (FlightLog/Feature-T26, run `Feature-T26-20261215-0807`, Implementor and Evaluator pass 1): initial.
