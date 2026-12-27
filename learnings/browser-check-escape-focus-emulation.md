# Browser-Check Escape Focus Emulation

A browser check that presses Escape on a focused SVG mark in headless Chrome needs focus emulation to keep waiting on rendered frames.

## What Happened

In FlightLog Feature-T47 run `Feature-T47-20261227-0107`, the Implementor pressed Escape with real CDP keyboard input while an SVG mark had focus in the configured headless Chrome. After Escape, the page became hidden in the automation environment and promises that awaited `requestAnimationFrame` never settled. The timeout is retained in `harness/runs/Feature-T47-20261227-0107/check-3/02-profile-1.log`. Restoring visibility only with `Page.bringToFront` then reopened the tooltip through the focus path, retained in `harness/runs/Feature-T47-20261227-0107/check-4/02-profile-1.log`. Sending `Emulation.setFocusEmulationEnabled` with `enabled: true` before Escape and restoring page visibility with `Page.bringToFront` fixed both effects in [browser-check.mjs](../frontend/tools/browser-check.mjs) (`verifyBarChartTooltipSurface`, `verifyGroupMarkTooltipSurface`, and `verifyHeatmapTooltipSurface`). Evaluator pass 1 verified the practice against the retained logs and passing checks `check-8` and `check-9`, and check `check-12/01-profile-1.log` passed after the revise pass. The logs do not retain the `document.visibilityState` value itself, so the hidden-visibility mechanism is an unproven attribution; the focus-emulation practice is verified.

## Takeaway

When a real-browser scenario presses Escape on a focused element and then awaits rendered frames or checks focus or tooltip state in headless Chrome, enable `Emulation.setFocusEmulationEnabled` before the key press and restore page visibility with `Page.bringToFront` afterwards. Check that the restore does not trigger a focus-open handler that reopens the element that Escape just closed. Do not claim the hidden-visibility mechanism from symptoms alone.

## History

- 2026-12-27 (FlightLog/Feature-T47, run `Feature-T47-20261227-0107`, Implementor pass 1 candidate verified by Evaluator pass 1): initial.
