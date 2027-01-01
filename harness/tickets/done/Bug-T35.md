# Bug-T35. Make the calendar browser-check scenarios independent of the host date

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": ["frontend/tools/browser-check.mjs"],
  "checks": [
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "browser-check"]
    }
  ]
}
```

## Intent

The `ADMIN: calendar-admin` and `VIEWER: calendar-viewer` scenarios in `frontend/tools/browser-check.mjs` fail when the host date falls inside January 2027. Earlier shared-state scenarios create flights whose takeoff time is relative to the host clock (`localDateTime`), so those flights land in the host's current UTC month. The calendar scenarios navigate to the fixed month `2027-01`, inject a synthetic server failure, click Retry, and then require that month to be empty. Once the host date enters January 2027 the shared-state flights sit in that month, so the emptiness requirement fails and the required `npm run browser-check` command cannot pass on that host date. The same scenarios pass on every 2026-12-31 host date.

### Source

Source: blocking parent ticket `Bug-T34` (open, awaiting human disposition of the recorded blocker), run `harness/runs/Bug-T34-20270101-0706/` (if the active run folder is absent, read the same run-folder basename under `harness/archive/runs/Bug-T34-20270101-0706/`), handoff `handoff-1.md` `## What's uncertain` OUT OF SCOPE entry, check log `check-1/01-profile-1.log` with `cwd: frontend`, `command: ["npm","run","browser-check"]` and `exit: 1`: "ADMIN: calendar-admin: FAIL — ADMIN calendar Retry did not reload the active January 2027 month. Last state: …" and "VIEWER: calendar-viewer: FAIL — VIEWER calendar Retry did not reload the active January 2027 month. Last state: …", where the settled page state reports `"monthLabel":"January 2027"` and the day cell `{"date":"2027-01-01","label":"January 1, 2027: 24 flights, 45m 32s","text":"1 24 flights · 45m 32s","href":"/flights?fromDate=2027-01-01&toDate=2027-01-01","hasLink":true}`, while every other scenario in that log ends in `PASS`. The same scenarios passed on the previous host date in run `Feature-T60-20261231-1717` (`harness/runs/Feature-T60-20261231-1717/check-1/04-profile-3.log:89` `ADMIN: calendar-admin: PASS`). At baseline revision `d3329d819e8e189841d9f22943888681ce3a28d8`: `frontend/tools/browser-check.mjs:5364-5372` defines `localDateTime` as the host clock minus one hour and `frontend/tools/browser-check.mjs:5432` uses it as the default takeoff time of flights created through the flight editor; `frontend/tools/browser-check.mjs:13823-13925` is `createCalendarFixture` with the four fixed 2026-12-05 and 2026-12-20 fixture flights and the exact December 2026 sanity check; `frontend/tools/browser-check.mjs:13927-14252` is `verifyCalendarRole`; `frontend/tools/browser-check.mjs:14204-14212` clicks Retry and requires `current.empty === "No flights in January 2027." && current.rows.length === 0`; `frontend/tools/browser-check.mjs:14104-14128` is the empty November 2026 check that stays; and `frontend/tools/browser-check.mjs:14142-14149` is the synthetic-failure listener that matches `fromDate=2027-01-01`.

## Scope and contract

- The existing defect: the post-Retry `waitForCalendarState` predicate in `verifyCalendarRole` requires the navigated month `2027-01` to be empty. The `calendar-admin` and `calendar-viewer` scenarios must not require a navigated future or next month to be empty, and must not assert an exact flying-day row inventory, an exact row count, or an exact flying-day date count for a month that can hold host-date-relative shared-state flights.
- After the Retry click, each of the two scenarios must require all of these observable outcomes: the URL query still holds `month=2027-01` and the month label is `January 2027`; the page shows no loading text and no server error; a `GET /api/flight-days` response with status 200, `fromDate=2027-01-01` and `toDate=2027-01-31` is observed with a sequence number greater than the sequence recorded immediately before the Retry click, which proves Retry reloaded the requested month; and the settled grid holds the 31 January 2027 day cells.
- After the Retry reload, each of the two scenarios must require content assertions that pass for an empty month and for a month that contains shared-state flights: the empty message `No flights in January 2027.` is shown exactly when no flying-day row renders and is absent when at least one flying-day row renders; every rendered flying-day row carries a January 2027 date whose day cell label does not end with `: no flights` and whose day cell links to `/flights`; and every January 2027 day cell that links to `/flights` has at least one rendered flying-day row for that date, because the page loads every page of the month response (`frontend/SPEC.md:58`).
- Keep every other existing assertion of both scenarios unchanged: the `calendar-admin` and `calendar-viewer` scenario names and their ADMIN and VIEWER roles; the December 2026 view at 1280 by 900 with the `Calendar` heading, the `Dates use UTC.` note, the three month controls, the weekday headings, the 31 cells and 4 blank cells, the `December 5, 2026: 3 flights, 1h 45m`, `December 20, 2026: 1 flight, 20m 00s` and `December 6, 2026: no flights` cell labels, the fixture flying-day rows in API order, the hidden-airfield rules for VIEWER, the single initial `2026-12` flight-day request query, and the overflow checks; the `2026-12-05` day-link navigation to the date-filtered flight register with three rows and its recorded request; the readable flying-day row link to the airfield-filtered flight register with two rows; the keyboard Tab order and visible focus outlines from `Previous month` to `Next month` to `Today` to the `December 5, 2026: 3 flights, 1h 45m` day link; the `Enter` activation of `Previous month` that shows the empty November 2026 month with `No flights in November 2026.`, 30 no-flight cells, no day links, `month=2026-11`, and the `2026-11-01` to `2026-11-30` flight-day request; the return to December 2026 before and after the keyboard check; the synthetic 500 `Synthetic calendar failure.` message with a `Retry` button and usable month controls and the saved `month=2027-01` query; the observed 500 response and the removal of the exact `500 /api/flight-days` entry from the scenario `issues` list; the return to December 2026 after Retry; the check that the page sends no mutation request; the 390 by 844 layout without horizontal overflow; the two VIEWER evidence captures; and the restored 1280 by 900 viewport.
- The two retained VIEWER evidence captures stay in place with the same names and states: `harness/runs/<run-id>/evidence/calendar-desktop.png` at 1280 by 900 showing the December 2026 calendar with the day summary and the flying-day rows, and `harness/runs/<run-id>/evidence/calendar-narrow.png` at 390 by 844 showing the same December 2026 content in the narrow layout. These files remain run evidence, not implementation-commit paths. An Evaluator fresh check rerun writes its own per-pass directory such as `evidence/calendar-desktop.png` under `evidence/evaluator-1/` instead of the shared folder.
- Keep `createCalendarFixture` unchanged, including the four fixed 2026-12-05 and 2026-12-20 fixture flights and its exact December 2026 sanity check. Do not add, remove, or re-date any fixture flight, and do not create new shared-state data.
- Do not change application code, backend code, API contracts, generated types, seed or other data, dependencies, or any other browser-check scenario. Do not rename or remove the `calendar-admin` and `calendar-viewer` scenarios, and do not remove any browser scenario. Keep the existing `FLIGHTLOG_BROWSER_ONLY_SCENARIOS` development narrowing as it is; a narrowed run is a development diagnostic only and never replaces the required command.
- Any new helper in `frontend/tools/browser-check.mjs` must be a hoisted `function` declaration or must be initialized before the first `await scenario(...)` call, because the scenario calls run immediately.
- Verified host-date facts for this scope: no scenario creates a flight with a fixed takeoff date inside December 2026 or inside January 2027, other fixed flight dates in the script are `2026-03-01`, `2031-02-01` to `2031-02-05`, `2041-…`, `2043-…`, `2044-…`, and `2099-…`, and every host-relative flight uses `localDateTime`. The fixed-month assertions for December 2026 and November 2026 therefore hold on any host date at or after the recorded baseline, and the only host-date-dependent assertion in the two calendar scenarios is the January 2027 emptiness requirement.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T35.md`
- `harness/tickets/done/Bug-T35.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `frontend/tools/browser-check.mjs`

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks. A profile's checks add to the automatic project checks. They do not replace acceptance criteria.

Durable automated tests:

- The required profile check `npm run browser-check` from `frontend/` is the durable regression for both scenarios: it must exit 0 and report `ADMIN: calendar-admin: PASS` and `VIEWER: calendar-viewer: PASS`. Run the unmodified command; a run narrowed with `FLIGHTLOG_BROWSER_ONLY_SCENARIOS` is a development diagnostic only. The run exercises the non-empty January 2027 content path when the host date is inside January 2027, and the empty January 2027 path on later host dates. The handoff and the verdict must record which of the two paths the required run exercised, and must state that the other path is confirmed by source review of the post-Retry assertions, because both paths share the same reload evidence and the two content branches named in the next bullet.
- In `frontend/tools/browser-check.mjs`, replace the post-Retry requirement `current.empty === "No flights in January 2027." && current.rows.length === 0` in `verifyCalendarRole` with assertions that hold on any host date: the month label `January 2027`, no loading text, no server error, the `month=2027-01` query, 31 January 2027 day cells, and the content branches described in Scope and contract (the empty message shown exactly when no flying-day row renders, and the two day-cell and row consistency rules when rows render). Add the reload evidence next to the November `emptyResponse` pattern: wait for a `GET /api/flight-days` response with status 200, `fromDate=2027-01-01` and `toDate=2027-01-31`, whose sequence is greater than the sequence recorded immediately before the Retry click, and fail the scenario when that response is not observed. Keep the existing failure message naming the calendar Retry reload, so a failure still names the month.
- Keep the November 2026 empty-month assertion at `frontend/tools/browser-check.mjs:14104-14128` unchanged, and keep the December 2026 fixture assertions, day-link, keyboard, failure, issue-consumption, no-mutation, responsive, and evidence-capture assertions listed in Scope and contract unchanged. The `500 /api/flight-days` entry removal must still check that the issue was recorded before removing it.
- Standard project checks: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`; all must pass. The profile check runs `npm run browser-check`. No Markdown file changes, so Markdown formatting does not apply; run `git diff --check` from the repository root.
- Changed-path check: `git show --name-only --format= <implementation-commit>` must list only `frontend/tools/browser-check.mjs`.
- No test file under `npm test` needs an edit at the recorded baseline: `frontend/tools/browser-check.lifecycle.mjs` and `frontend/tools/user-guide.node-test.mjs` contain no assertion on the January 2027 post-Retry requirement or on `verifyCalendarRole`, and the vitest sources, including `frontend/src/features/calendar/CalendarView.test.ts` with its mocked `2027-01` flight-day data, stay valid because the ticket changes no application code. Record that confirmation in the handoff instead of editing a test file.
- Retained evidence: cite the literal paths of the two VIEWER captures written by the run, `harness/runs/<run-id>/evidence/calendar-desktop.png` at 1280 by 900 and `harness/runs/<run-id>/evidence/calendar-narrow.png` at 390 by 844, both showing the December 2026 calendar; the Evaluator's fresh rerun keeps its own per-pass directory.

## One-time manual verification

- None. Every required outcome is observable in the required browser check.

## Acceptance criteria

- Neither `ADMIN: calendar-admin` nor `VIEWER: calendar-viewer` requires any navigated future or next month to be empty, and neither asserts an exact flying-day row inventory, row count, or date count for January 2027. Verified by the required profile check and by source review of the post-Retry assertions recorded in the handoff and verdict.
- After the Retry click, both scenarios require the reload evidence: a `GET /api/flight-days` response with status 200, `fromDate=2027-01-01`, and `toDate=2027-01-31` observed after the click, with `month=2027-01`, the `January 2027` month label, no loading text, no error text, and 31 January 2027 day cells.
- After the Retry reload, the content assertions pass for an empty January 2027 month and for a January 2027 month that holds shared-state flights: the empty message `No flights in January 2027.` appears exactly when no flying-day row renders, each rendered row's date is a linked January 2027 day cell whose label does not end with `: no flights`, and each linked January 2027 day cell has at least one rendered row for that date.
- Every other calendar assertion listed in Scope and contract is still present and passing, including the empty November 2026 month, the December 2026 fixture rows and cell labels, the day-link and readable-row navigations, the keyboard focus order with visible outlines, the synthetic 500 message with a usable Retry, the exact `500 /api/flight-days` issue removal, the no-mutation check, the 390 by 844 layout, and the two VIEWER evidence captures.
- `createCalendarFixture` and its fixed December 2026 fixture flights and sanity check are unchanged, and no new shared-state data is created.
- From `frontend/`, `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check` pass on any host date from 2027-01-01 onwards; `git diff --check` passes. The implementation commit changes only `frontend/tools/browser-check.mjs`, and no application, backend, contract, generated type, data, or dependency change is present.

## Optional: Specification changes

None. `frontend/SPEC.md` and `docs/SPEC.md` already require the calendar to load every page of the month response and to show `No flights in <Month>.` only when the month has no groups; both stay unchanged.
