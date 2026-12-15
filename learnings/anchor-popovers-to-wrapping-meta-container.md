# Anchor Popovers to a Wrapping Meta Container

A wide popover anchored to a small icon inside a wrapping metadata row can overflow the viewport or disappear under fixed chrome.

## What Happened

In FlightLog Feature-T26 run `Feature-T26-20261215-0807`, the Aeroclub popover was positioned with `right: 0` against the small info button inside `.airfield-header-meta`. It extended under the fixed desktop sidebar and left the 390 px viewport. Making `.airfield-header-meta` the relative container and anchoring `.aeroclub-popover` with `left: 0; right: auto` kept the full popover visible. The Evaluator verified the component change and retained desktop and 390 px popover screenshots.

## Takeaway

When a wide popover opens from a small control in a wrapping metadata row near the content's left edge, anchor it to the row container rather than the icon. Measure full viewport containment at desktop and narrow widths in a real browser before accepting it.

## History

- 2026-12-15 (FlightLog/Feature-T26, run `Feature-T26-20261215-0807`, Implementor and Evaluator pass 1): initial.
