# Feature-T53. Add copy-last-flight and clone-flight actions

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "docs/SPEC.md",
    "docs/user-guide-content/admin.md",
    "docs/user-guide-content/pilot.md",
    "frontend/SPEC.md",
    "frontend/src/features/flights/flightCopy.test.ts",
    "frontend/src/features/flights/flightCopy.ts",
    "frontend/src/features/resources/ResourceDetailView.vue",
    "frontend/src/features/resources/ResourceEditor.vue",
    "frontend/src/features/resources/ResourceListView.test.ts",
    "frontend/src/features/resources/ResourceListView.vue",
    "frontend/src/features/resources/resourceDetailLayout.test.ts",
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

Logging many flights at the field repeats the same pilot, model, airfield, batteries, duration, and flight context. FlightLog has no copy or clone action. Add two frontend actions that prefill the existing flight creation form from an earlier flight. The user still reviews the draft and saves a new flight through the existing create endpoint.

### Source

Source: reported missing features in the handoff from another session: "**Quick repeat.** No 'copy last flight' or clone action, which matters when logging many flights at the field."; baseline revision `6d09660e905a7b8ef5aef7c168cf6adb6fb2e1d9` captured immediately before authoring this ticket.

## Scope and contract

- Prerequisite: Feature-T51 must be implemented first. The copy helper copies the flight context fields added by Feature-T51. If the implementation starts before Feature-T51 is accepted, stop and report the dependency instead of omitting those fields.
- Add a shared frontend helper in `frontend/src/features/flights/flightCopy.ts` that converts a `FlightResponse` into the existing flight creation form values and a result message. It must not call the API. The helper:
  - keeps the selected creation-form pilot, and copies the source flight's `modelId` only when that model is in the loaded model options for the pilot; otherwise leaves the model unselected.
  - copies `airfieldId` only when it is non-null and present in the loaded airfield options for the pilot; otherwise leaves the airfield unselected.
  - copies `batteryIds` only for active batteries that are present in the loaded battery options for the pilot and keeps their IDs; if any battery is dropped, the remaining selection is used.
  - copies `batteryConnectionMode` only when at least two batteries remain selected; otherwise sets the mode to empty. Copies `durationSeconds` and `takeoffLandingCount`.
  - sets `takeoffAt` to the current local time in the existing `datetime-local` input format used by the empty flight form. It never copies the source takeoff time.
  - clears `event` so an incident note is not duplicated.
  - copies every Feature-T51 context field (`purpose`, `weather`, `temperatureCelsius`, `windSpeedKmh`, `windGustKmh`, `windDirectionDegrees`, `energyUsedWh`, `fuelUsedMl`, `motorRunTimeSeconds`), using blank or empty draft values for null.
  - returns a message naming every required or optional choice that could not be copied (model, airfield, or batteries), so the user knows what to review.
- Flight creation form in `frontend/src/features/resources/ResourceEditor.vue`:
  - Add one visible button with the accessible name `Copy last flight` near the flight form actions. It is visible only for the flight creation form, not for correction or other resources.
  - Activating it with no pilot selected sends no request and shows `Select a pilot first.`
  - Otherwise it sends exactly one `GET /api/flights` request with `pilotId` set to the selected pilot, `sort=takeoffAt`, `order=desc`, `page=0`, and `size=1` using the existing `flightlogApi.flights.list` method. It sends no request on form open or when the pilot changes.
  - When the response has no flight, it leaves every draft field unchanged and shows `No previous flight to copy.` A failed request leaves the draft unchanged and shows the server message in a `role="alert"` element.
  - On success it applies the helper result to the draft, leaves focus on the button, and shows any helper message in a non-error status element. It never submits the form automatically.
  - A pending request disables only the `Copy last flight` button; a result that arrives after the pilot changes, the form closes, or the component unmounts is ignored.
- Flight detail clone action in `frontend/src/features/resources/ResourceDetailView.vue`:
  - Add one visible header control with the accessible name `Copy flight` for an `ADMIN` caller and a `PILOT` who currently manages the flight's actual pilot. It is hidden for `VIEWER`, unmanaged `PILOT` callers, and while the edit dialog is open. Keep the existing **Edit details** icon and its placement and focus behavior unchanged.
  - Activating it navigates to the Flights register route with the exact query key `copyFrom=<flight id>` and no other flight filters. It sends no create request.
- Flights register in `frontend/src/features/resources/ResourceListView.vue`:
  - On load, if `copyFrom` is a positive integer, fetch that flight with the existing `flightlogApi.flights.get` method, open the Add Flight form, and pass the flight to `ResourceEditor` as the copy source. The selected pilot in the form must be the source flight's actual pilot. Apply the same helper rules and messages as `Copy last flight`. Clear `copyFrom` from the route query with `router.replace` once the form opens, so a browser refresh does not reopen it. Ignore a non-numeric or non-positive `copyFrom` value and leave the register unchanged. If the flight read fails, show the error and do not open the form.
  - The Add Flight form remains the only save action and posts once to `POST /api/flights` when the user selects **Save flight**. No backend endpoint, schema, migration, or audit action changes.
- Update `docs/SPEC.md` and `frontend/SPEC.md` with the two actions, their prefill and non-copy rules, the `copyFrom` query behavior, and the no-auto-submit rule. In `docs/user-guide-content/admin.md` and `docs/user-guide-content/pilot.md`, add a short sentence after the flight creation instructions that `Copy last flight` fills the form from the latest flight for the selected pilot and `Copy flight` opens a prefilled Add form from an existing flight, and that the user reviews and saves the new flight. Keep all other guide text and capture definitions unchanged.
- No backend change, no new state on the server, no automatic copy of the event, no overlap bypass, and no copy of flight attachments are part of this ticket.
- Prerequisite: Feature-T51.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T53.md`
- `harness/tickets/done/Feature-T53.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `docs/SPEC.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`

The frontend source/test paths are covered by the built-in `frontend/src/` allowance. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `flight-copy-helper` in `frontend/src/features/flights/flightCopy.test.ts`: assert the helper copies every context field, duration, count, mode, model, airfield, and active associated batteries; sets `takeoffAt` to the current local minute format; clears `event`; drops unavailable model, airfield, and inactive or unassociated batteries; drops the connection mode when fewer than two batteries remain; and reports each dropped choice in its message. Assert null context values become blank draft values.
- `flight-copy-register` in `frontend/src/features/resources/ResourceListView.test.ts`: assert `Copy last flight` sends exactly one `GET /api/flights` with the exact query for the selected pilot and no request on open or pilot change; assert no pilot sends no request and shows `Select a pilot first.`; assert an empty response shows `No previous flight to copy.` and keeps the draft; assert a failed response keeps the draft and shows the error; assert a success fills the form, never submits, and ignores a stale response after a pilot change or close. Assert a `copyFrom` query fetches the flight, opens the Add Flight form with that actual pilot and copied values, clears the query with the real router, ignores invalid query text, and shows a read failure without opening the form. Assert **Save flight** still sends exactly one `POST /api/flights` with the reviewed draft.
- `flight-copy-detail` in `frontend/src/features/resources/resourceDetailLayout.test.ts`: assert `Copy flight` appears for `ADMIN` and a current manager of the flight's actual pilot, is hidden for `VIEWER` and an unmanaged `PILOT`, is hidden while the edit dialog is open, and navigates to `{ name: 'flights', query: { copyFrom: '<id>' } }` without any create request. Keep the existing **Edit details** focus and dialog assertions passing.
- `flight-copy-browser` in `frontend/tools/browser-check.mjs`: add the `flight-copy-admin` scenario. Create a first flight with context values, then use `Copy last flight` in the Add form and assert the new draft has the same model, airfield, batteries, duration, count, mode, and context, a new current takeoff time, an empty event, and no automatic save. Change one value, save once, and assert the new flight is recorded with the changed value. Then open the first flight and use `Copy flight`, assert the Add form opens prefilled and the `copyFrom` query is cleared after the form opens. Assert the viewer has no copy control. Keep every existing scenario passing.
- `flight-copy-documentation-review`: update the two specification files and two guide files as described in Scope and contract. Search for stale flight form descriptions and verify the new copy sentences exist; record the exact search commands and results in the handoff.

Standard project checks:

- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- Profile checks: the execution profile lists `npm run browser-check`; the runner adds the automatic frontend typecheck/test/build checks. Confirm every changed path stays inside the execution profile paths. No backend, API annotation, OpenAPI generation, frontend API type generation, migration, or dependency change is part of this ticket.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`. The Evaluator reruns read-only Prettier check mode with `frontend/node_modules/.bin/prettier --check <exact Markdown paths>` from the repository root; the tool-managed runner's `format-markdown` log provides the write-mode evidence.

## One-time manual verification

None. Component tests and the real-browser scenario verify both copy actions and the route-query handoff.

## Acceptance criteria

1. `Copy last flight` in the Add Flight form fetches the latest flight for the selected pilot only on activation, prefills the form with the copied values, uses the current takeoff time, clears the event, reports dropped choices, never auto-submits, and ignores stale results. `flight-copy-helper` and `flight-copy-register` verify this.
2. `Copy flight` on a permitted flight detail navigates to the Flights register with `copyFrom=<id>`, opens the prefilled Add form, and clears the query; it is hidden for callers without flight-edit permission and for viewers. `flight-copy-detail` and `flight-copy-register` verify this.
3. The real-browser scenario records new flights only through the existing create endpoint with the reviewed draft, and all existing scenarios remain passing.
4. The specifications and guide sentences are updated and all stated frontend checks pass, with no backend, API, migration, or unrelated behavior change.

## Optional: Specification changes

`docs/SPEC.md`, `frontend/SPEC.md`, `docs/user-guide-content/admin.md`, and `docs/user-guide-content/pilot.md` may change only for the copy-last-flight and clone-flight behavior, their prefill rules, the `copyFrom` query, and the two new guide sentences described in Scope and contract. Do not change unrelated behavior or backend contracts.
