# Hover Overlay and Transition Capture Readiness

Hover-created overlays and active layout transitions need rendered-frame waits before capture or geometry checks.

## What Happened

In FlightLog Feature-T26 run `Feature-T26-20261215-0807`, the 390 px Aeroclub popover screenshot initially omitted the newly inserted popover until two animation frames were awaited after opening. The narrow airfield detail capture also caught the sidebar slide-out transition until `sidebar.getAnimations().finished` was awaited. The updated `frontend/tools/browser-check.mjs` scenario now waits for both readiness steps and the Evaluator verified the retained screenshots. This extends the existing `learnings/browser-resize-render-readiness.md` theme to hover-created overlays and active CSS transitions. In FlightLog Bug-T18 run `Bug-T18-20261217-0724`, Implementor pass 1 added shared computed-style checks for buttons in `frontend/tools/browser-check.mjs`; `settleSharedButtonPresentation` moves the pointer away and waits 220ms, above the 160ms `.button` transition in `frontend/src/style.css:591`, before reading button colors. Evaluator pass 1 verified the button comparisons passed in the fresh browser run. Earlier intermediate-color observations came from unretained development attempts. In FlightLog Bug-T19 run `Bug-T19-20261219-163001`, the narrow PILOT screenshot `harness/runs/Bug-T19-20261219-163001/evidence/data-transfer-pilot-battery-preview-390x844.png` caught the fixed `.sidebar` mid-slide-out (`transform: translateX(-102%); transition: transform .22s ease` in `frontend/src/style.css:729`) and covered the left edge of the preview counts paragraph and caption. The browser scenario awaited only two `requestAnimationFrame` calls after `setBrowserViewport` before `captureTicketEvidence`. Evaluator pass 1 recorded this as an advisory capture artifact, not a layout defect; the table, selector, pilot name, and page-level overflow checks passed.

## Takeaway

After opening a hover/focus overlay and before capturing it, await rendered animation frames. After a viewport emulation change, await active layout transitions, including the sidebar transform transition, before measuring bounds or calling `captureTicketEvidence`. Do not treat a stale overlay or mid-transition sidebar as a layout defect. When reading computed colors after pointer movement in browser checks, move the pointer away and wait longer than the CSS transition before the style read, because a click can leave the pointer over the control or a neighboring control.

## History

- 2026-12-15 (FlightLog/Feature-T26, run `Feature-T26-20261215-0807`, Implementor and Evaluator pass 1): initial.
- 2026-12-17 (FlightLog/Bug-T18, run `Bug-T18-20261217-0724`, Implementor candidate verified by Evaluator pass 1): added computed-style settling after pointer movement before button color reads.
- 2026-12-19 (FlightLog/Bug-T19, run `Bug-T19-20261219-163001`, Evaluator pass 1): added the narrow `captureTicketEvidence` sidebar slide-out observation after a viewport resize.
