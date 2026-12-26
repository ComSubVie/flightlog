# Feature-T50. Show hours in long flight durations

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "docs/SPEC.md",
    "frontend/SPEC.md",
    "frontend/src/features/dashboard/DashboardView.test.ts",
    "frontend/src/features/resources/ResourceDetailView.vue",
    "frontend/src/features/resources/ResourceListView.test.ts",
    "frontend/src/features/resources/ResourceListView.vue",
    "frontend/src/features/resources/ResourceStatisticsSection.test.ts",
    "frontend/src/features/resources/resourceDetailLayout.test.ts",
    "frontend/src/features/statistics/FlightTimeline.test.ts",
    "frontend/src/features/statistics/StatisticsView.test.ts",
    "frontend/src/features/statistics/flightStatistics.test.ts",
    "frontend/src/features/statistics/flightStatistics.ts",
    "frontend/tools/browser-check.mjs"
  ],
  "checks": [
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "browser-check"]
    }
  ]
}
```

## Intent

The shared `formatDuration` formatter renders every positive duration as whole minutes and seconds, so a long total such as 259620 seconds reads `4327m 00s` instead of a readable hour format. The owner asked for hours in the overview total flight time and decided in chat to use the hour-aware format everywhere durations are shown, drop seconds at one hour or more, and keep the existing minutes-and-seconds format below one hour. Change the shared formatter and every duration display to the new format while preserving all non-duration behavior.

### Source

Source: owner request: "In the overview page (and maybe on other sites too) the total flight time is \"4327m 00s\" - please add hours for it to be better readable."; owner chat decisions: use the hour-aware format everywhere durations are shown (`applyGlobally=true`), use `72h 07m` (hours and two-digit minutes) for durations of one hour or more by dropping seconds, and keep the existing minutes-and-seconds format below one hour; baseline revision `6033275cfa5963ae971b5a8b348b351393662ee3` captured immediately before authoring this ticket. The shared formatter and the duplicate duration formatting sites are `frontend/src/features/statistics/flightStatistics.ts`, `frontend/src/features/resources/ResourceDetailView.vue`, `frontend/src/features/resources/ResourceListView.vue`, and the browser-check duration helpers in `frontend/tools/browser-check.mjs`.

## Scope and contract

- Change `formatDuration(seconds?: number | null): string` in `frontend/src/features/statistics/flightStatistics.ts` to this exact behavior for every positive finite duration. Return `—` for `undefined`, `null`, non-finite values, `0`, and negative values, as today. Truncate the value to whole seconds with `Math.trunc` as today. When the truncated whole-second value is at least 3600, render `<hours>h <two-digit minutes>m`, with `hours = Math.floor(whole / 3600)` and `minutes = Math.floor((whole % 3600) / 60)` padded to two digits; seconds are dropped. When the truncated whole-second value is below 3600, keep the existing `<minutes>m <two-digit seconds>s` format with `minutes = Math.floor(whole / 60)` and `seconds = whole % 60` padded to two digits. Examples: `1` -> `0m 01s`, `45` -> `0m 45s`, `3599` -> `59m 59s`, `3599.9` -> `59m 59s`, `3600` -> `1h 00m`, `3600.9` -> `1h 00m`, `3700` -> `1h 01m`, `3725` -> `1h 02m`, `7199` -> `1h 59m`, `7200` -> `2h 00m`, and `259620` -> `72h 07m`. `formatAverageDuration` keeps its existing half-up whole-second rounding and reuses `formatDuration`, so an average of one hour or more uses the hour format too. `formatFlightHours` (`X.X h`) and the monthly flight-hours chart and table values (`Flight hours`) stay unchanged; the monthly flights table `Flight time` values use `formatDuration` and follow the new format.
- Apply the shared formatter at every duration display site. Replace the local duplicate `formatDuration` function in `frontend/src/features/resources/ResourceDetailView.vue` with the shared `formatDuration` import from `frontend/src/features/statistics/flightStatistics.ts` so detail cells, related flight rows, and flight summary cells use the same format and keep the existing `—` behavior and all other formatting unchanged. Replace the inline `durationSeconds` duration formatting in `frontend/src/features/resources/ResourceListView.vue` with the shared formatter as well; keep its `—` result for a missing or non-positive value. Verify no other local or inline duration formatter remains in `frontend/src` and that every surface using `formatDuration` (Dashboard `TOTAL FLIGHT TIME`, `AVERAGE FLIGHT DURATION`, and median footing; Statistics metrics, rankings, period, and battery tables; `FlightTimeline` monthly tables; pilot and model detail `Total flight time` and statistics; register `FLIGHT TIME`/`AVG DURATION` cells; flight register `DURATION`; flight detail and related flight durations) shows the hour format for at least one hour. Do not change non-duration values, dates, counts, ratios, `formatFlightHours`, chart geometry, API behavior, or layout.
- Update the browser-check duration helpers to the same rule: `statisticsDuration` in `frontend/tools/browser-check.mjs` must return the new hour format for values of at least 3600 seconds and the existing minutes-and-seconds format below one hour, and any local duration helper or inline duration label such as `correctedDurationLabel` must use the same hour-aware rule instead of formatting minutes only. The existing helper `const duration = (seconds) => statisticsDuration(seconds)` must resolve through the updated formatter. Keep `statisticsHours` (`X.X h`) unchanged. Update existing scenario expectations that use these helpers so long fixture values assert the new format (for example 7500 -> `2h 05m`, 6000 -> `1h 40m`, 5100 -> `1h 25m`, 3600 -> `1h 00m`) and below-hour values keep `Xm YYs`.
- Update all affected frontend test expectations to the new format. Change only duration strings at or above one hour (for example `60m 00s` -> `1h 00m`, `62m 05s` -> `1h 02m`, `761m 00s` -> `12h 41m`) and keep below-hour expectations unchanged (`0m 45s`, `5m 00s`, `20m 42s`, `41m 40s`, `12m 25s`). Add or adjust boundary assertions in `frontend/src/features/statistics/flightStatistics.test.ts` for `45`, `3599`, `3600`, `3725`, and `259620`, the invalid-value cases, and `formatAverageDuration`; update the display expectations in `frontend/src/features/dashboard/DashboardView.test.ts`, `frontend/src/features/statistics/StatisticsView.test.ts`, `frontend/src/features/statistics/FlightTimeline.test.ts`, `frontend/src/features/resources/ResourceStatisticsSection.test.ts`, `frontend/src/features/resources/resourceDetailLayout.test.ts`, and `frontend/src/features/resources/ResourceListView.test.ts`. Keep all non-duration assertions and chart contract assertions unchanged.
- Update duration format documentation in `frontend/SPEC.md` and `docs/SPEC.md` to state the hour-aware rule everywhere they describe duration output, including these fragments where they occur: `` `Xm YYs` with whole minutes not converted to hours and two-digit seconds, or `—` when the total is `0` ``, `` `formatDuration` (`Xm YYs`, or `—` for `0`) ``, and `` `formatDuration` values (`Xm YYs` with `—` for `0`) ``. Remove or correct every contradictory statement; search both files for `Xm YYs`, `whole minutes not converted to hours`, and `formatDuration` and confirm no stale statement remains. If another tracked specification outside the execution profile contains a stale duration format statement, record it as follow-up work instead of editing it. Do not change metric definitions, API rules, permissions, or unrelated product behavior.
- No backend, API, OpenAPI, generated type, dependency, role, or permission changes are part of this ticket. Keep all non-duration behavior unchanged.
- Prerequisites: None.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T50.md`
- `harness/tickets/done/Feature-T50.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `docs/SPEC.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`

The frontend source and test paths are covered by the built-in `frontend/src/` allowance. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `duration-format-unit` in `frontend/src/features/statistics/flightStatistics.test.ts`: assert `formatDuration` returns `—` for `undefined`, `null`, `NaN`, `Infinity`, `-Infinity`, `0`, and a negative number; returns `0m 01s` for `1`, `0m 45s` for `45`, `59m 59s` for `3599` and `3599.9`, `1h 00m` for `3600` and `3600.9`, `1h 01m` for `3700`, `1h 02m` for `3725`, `1h 59m` for `7199`, `2h 00m` for `7200`, and `72h 07m` for `259620`. Assert `formatAverageDuration` uses the same rounding and hour formatting for both below-hour and at-least-hour averages, `formatFlightHours` still returns `X.X h`, `monthlyHourRows` and `monthlyHourBars` keep the flight-hours values, and `monthlyFlightRows` uses the new duration format for its `Flight time` values.
- `duration-format-display-tests`: update and keep the duration assertions in `frontend/src/features/dashboard/DashboardView.test.ts`, `frontend/src/features/statistics/StatisticsView.test.ts`, `frontend/src/features/statistics/FlightTimeline.test.ts`, `frontend/src/features/resources/ResourceStatisticsSection.test.ts`, `frontend/src/features/resources/resourceDetailLayout.test.ts`, and `frontend/src/features/resources/ResourceListView.test.ts`. Each named file must assert at least one duration of one hour or more in the new hour format and keep its below-hour expectations, so the Dashboard total flight time, Statistics summary and tables, monthly timeline table, pilot/model statistics, detail total flight time, and flight register duration cell all regress to the hour-aware format. Assert `ResourceListView` flight duration cells use the shared formatter for a value such as 259620 seconds (`72h 07m` or a shorter after-hour like `1h 02m`), and assert `ResourceDetailView` detail and related-flight duration displays use the shared formatter through `resourceDetailLayout.test.ts` or an existing flight detail test in that file. Keep every non-duration assertion unchanged.
- `duration-format-browser` in `frontend/tools/browser-check.mjs`: update `statisticsDuration`, any local duration helper, and `correctedDurationLabel` to the hour-aware rule; keep `statisticsHours` unchanged. Run the existing scenarios that display durations, including `statistics-admin`, `statistics-pilot`, `statistics-viewer`, `statistics-dashboard`, `pilot-model-statistics-admin`, `pilot-model-statistics-viewer`, `battery-health-admin`, the register and detail scenarios, and the flight correction scenario, and assert the updated expectations for long values (for example `statisticsFixture` totals show `2h 05m` for 7500 seconds and `1h 00m` for 3600 seconds, and no scenario still expects `60m 00s` or `62m 05s`). Assert below-hour fixture values keep `Xm YYs` and no rendered duration of at least one hour uses minutes only. Keep every existing scenario and helper assertion passing.
- `duration-format-documentation-review`: update `frontend/SPEC.md` and `docs/SPEC.md` as described in Scope and contract. Search both files for `Xm YYs`, `whole minutes not converted to hours`, and `formatDuration`; confirm every duration format statement uses the new hour-aware rule and no contradictory statement remains. If another tracked specification outside the execution profile contains a stale duration format statement, record it as follow-up work instead of editing it. Record the exact search commands and results in the handoff.
- Automated rendered-text assertions in the component, display, and browser tests verify the visible format; retained screenshots are not required because no visual-only state remains.

Standard project checks:

- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- Profile checks: the execution profile lists `npm run browser-check` because the runner adds the automatic frontend typecheck, test, and build checks. Confirm every changed path stays inside the execution profile paths. No backend, API annotation, OpenAPI generation, frontend API type generation, dependency, or role/permission change is part of this ticket; no harness gate self-test is required.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`.

## One-time manual verification

None. The unit boundaries, updated display tests, and real-browser rendered duration assertions verify the format on every display surface. If the browser check cannot run, report the exact command and failure; do not claim visual verification.

## Acceptance criteria

1. `formatDuration` returns `<hours>h <two-digit minutes>m` for positive finite durations whose truncated whole-second value is at least 3600 (`3600` -> `1h 00m`, `3725` -> `1h 02m`, `259620` -> `72h 07m`), keeps `<minutes>m <two-digit seconds>s` below one hour (`45` -> `0m 45s`, `3599` -> `59m 59s`), and returns `—` for absent, null, non-finite, zero, or negative values; `formatAverageDuration` reuses it, while `formatFlightHours` and the monthly flight-hours values stay unchanged. `duration-format-unit` verifies this.
2. Every duration display, including the local `ResourceDetailView.vue` duplicate and the `ResourceListView.vue` flight duration cell, uses the shared hour-aware format, and no view still shows a long duration such as `4327m 00s`. `duration-format-display-tests` and `duration-format-browser` verify the Dashboard, Statistics, FlightTimeline, register, detail, and statistics surfaces.
3. All affected frontend test expectations and browser-check helpers are updated to the new format, below-hour values and all non-duration behavior remain unchanged, and all frontend typecheck, test, production build, and browser-check commands pass.
4. `frontend/SPEC.md` and `docs/SPEC.md` document the hour-aware duration format with no contradictory statement, and no backend, API, OpenAPI, generated type, dependency, or role/permission change is present.

## Optional: Specification changes

`frontend/SPEC.md` and `docs/SPEC.md` may change only in their duration format and `formatDuration` presentation statements as described in Scope and contract. Do not change metric definitions, API rules, permissions, or unrelated product behavior, and review all duration output statements in both files so no contradictory statement remains. No other specification change is required.
