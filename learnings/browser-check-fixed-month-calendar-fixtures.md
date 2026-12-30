# Fixed-Month Calendar Fixtures in Shared-State Browser Checks

A browser-check calendar fixture that targets a fixed month shares that month with earlier scenarios' current-date flights, so assertions must target the fixture dates and rows among all rendered rows.

## What Happened

In FlightLog Feature-T56 stopped run `Feature-T56-20261230-1033`, the new `calendar-admin` and `calendar-viewer` scenarios in `frontend/tools/browser-check.mjs` created synthetic flights in December 2026. Earlier shared-state scenarios had already created 2026-12-30 flights because the host date was 2026-12-30, so check attempt 1 failed at `harness/runs/Feature-T56-20261230-1033/check-1/04-profile-3.log` (exit 1) with `The synthetic calendar fixture did not produce the expected December 2026 groups` (`totalElements: 5`) and `Missing synthetic calendar fixture.` Implementor pass 1 scoped the fixture sanity check to the fixture dates and located fixture rows and day cells among all rendered rows. Check attempt 2 then failed at `harness/runs/Feature-T56-20261230-1033/check-2/04-profile-3.log` (exit 1) because the shared-month rows pushed the `Hidden airfield` row below the 1280 by 900 evidence viewport (third row bottom 944.3 > 900); the evidence viewport helper now scrolls minimally so the month heading, day summary, readable row, and `Hidden airfield` row are visible in one captured viewport. Continuation run `Feature-T56-20261230-1147` passed both scenarios (`evidence/frontend-browser-check.log`, exit 0) and retained `evidence/calendar-desktop.png` (1280x900) and `evidence/calendar-narrow.png` (390x844); Evaluator pass 1 verified the screenshots in `harness/runs/Feature-T56-20261230-1147/evaluation-1.md`.

## Takeaway

For a browser-check scenario that must show a fixed calendar month such as a December 2026 fixture, expect earlier shared-state scenarios to have created flights in that month when the host date falls in it. Assert the fixture dates and locate fixture rows and day cells among all rendered rows instead of asserting exact month inventory. When an evidence screenshot must show named rows that extra shared-month rows push below the fold, scroll minimally before capture rather than assuming the default viewport shows them all.

## History

- 2026-12-30 (FlightLog/Feature-T56, runs `Feature-T56-20261230-1033` and `Feature-T56-20261230-1147`, Implementor candidate verified by continuation Evaluator pass 1 in `evaluation-1.md`, Orchestrator persistence): initial.
