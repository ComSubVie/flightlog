# Hover Overlay and Transition Capture Readiness

Hover-created overlays and active layout transitions need rendered-frame waits before capture or geometry checks.

## What Happened

In FlightLog Feature-T26 run `Feature-T26-20261215-0807`, the 390 px Aeroclub popover screenshot initially omitted the newly inserted popover until two animation frames were awaited after opening. The narrow airfield detail capture also caught the sidebar slide-out transition until `sidebar.getAnimations().finished` was awaited. The updated `frontend/tools/browser-check.mjs` scenario now waits for both readiness steps and the Evaluator verified the retained screenshots. This extends the existing `learnings/browser-resize-render-readiness.md` theme to hover-created overlays and active CSS transitions.

## Takeaway

After opening a hover/focus overlay and before capturing it, await rendered animation frames. After a viewport emulation change, await active layout transitions before measuring bounds or taking a screenshot. Do not treat a stale overlay or mid-transition sidebar as a layout defect.

## History

- 2026-12-15 (FlightLog/Feature-T26, run `Feature-T26-20261215-0807`, Implementor and Evaluator pass 1): initial.
