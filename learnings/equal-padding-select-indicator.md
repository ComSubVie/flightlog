# Equal Padding Select Indicator

Replacing native select chrome with an application indicator must preserve the shared padding and computed style of adjacent form controls.

## What Happened

In FlightLog Feature-T26 run `Feature-T26-20261215-020034`, `frontend/src/style.css` added `select.form-control { appearance: none; background-image: url(...) }` while keeping the shared `.form-control` padding declaration. `frontend/tools/browser-check.mjs` compares computed height, font, color, background, border, radius, padding, focus ring, appearance, and background image against adjacent text inputs, and the Evaluator verified the match. The selector was later kept global by the owner's 2026-12-15 product-owner decision recorded in `harness/tickets/Feature-T26.md`.

## Takeaway

When replacing native select appearance, use `appearance: none` with a background-image indicator and keep the shared padding declaration so the control computes like adjacent text inputs. Scope a broad selector to the intended controls unless the owner explicitly accepts the wider effect; if the owner accepts it, record the decision in the ticket.

## History

- 2026-12-15 (FlightLog/Feature-T26, runs `Feature-T26-20261215-020034` and `Feature-T26-20261215-0807`, Implementor pass 1, Evaluator, and owner disposition): initial.
