# Feature-T9. Display airfield maps and choose creation coordinates

## Intent

Display airfields on an interactive map and allow an administrator to choose an airfield's coordinates on a map while creating it. Use externally hosted OpenStreetMap tiles, as confirmed by the owner, while retaining the existing numeric coordinate inputs and backend permissions.

## Scope and contract

### Display and selection surfaces

- Add accessible `List` and `Map` view controls to `/airfields`, retaining List as the default and preserving its existing pagination. Map view displays the complete readable airfield collection, not just the current table page; reuse/extract existing all-pages loading helpers rather than introducing a duplicate pagination implementation. Keep the list usable while map data loads or fails, expose loading/empty/error/retry states, and never label partial-page results as a complete map.
- Show every map-representable airfield at its stored coordinates with its name and a link to `/airfields/:id`. Keep out-of-coverage records in an accessible named fallback list with exact coordinates and record links, so the complete overview does not silently omit polar locations. Identify records by ID, not name. Coincident markers and duplicate names must remain independently selectable through an accessible location chooser/list with sufficient name/coordinate/record context; do not silently drop or hide a record behind another marker. Fit the initial overview to its representable records, including locations around the antimeridian.
- Add a read-only location map to `/airfields/:id`, centered on that airfield when representable. Retain the exact textual latitude/longitude display and existing flight/comment/audit history. After an existing ADMIN numeric-coordinate edit, refresh the marker from the authoritative updated record, not stale draft values.
- Maps are readable for ADMIN, PILOT and VIEWER under existing authenticated airfield read access. Airfield creation/editing remains ADMIN-only. Do not enable PILOT/VIEWER mutations, infer write rights from map access, or change any API route, schema, persisted coordinate, authorization rule or backend source.
- In the existing ADMIN `Add Airfield` form, add `Choose coordinates on map`. Open an accessible picker with its own candidate marker and coordinate readout. Click/tap on a loaded map location to select it; support pan/zoom without treating a drag as a location click. Supply keyboard-operable zoom/pan and a `Select map center` action so pointing-device input is not the only way to choose a map location.
- `Use these coordinates` applies the selected candidate to both existing numeric form fields, as numbers, and closes the picker with focus restored to its invoking control. It does not create or update an airfield. Keep the airfield name and other form state unchanged; the existing `Save Airfield` action remains the only creation submission.
- Picker Cancel, Escape or its close control discards the candidate, preserves the exact pre-picker form values, closes only the picker and restores invoking-control focus. A nested picker must not accidentally close the parent creation form. No API request starts across cancellation after prerequisite reads settle; external imagery requests already associated with opening/panning the map are not airfield mutations.
- Initialize a picker from an existing valid, representable draft pair when available. Otherwise show a world overview with no selected point; never populate missing coordinate fields from the map's default center or request device geolocation. Disable `Use these coordinates` until a deliberate valid choice exists. Manual field entry remains usable without opening the map, including for unsupported map latitudes.
- Preserve the existing inclusive coordinate domain: latitude -90 through 90 and longitude -180 through 180. Handle zero coordinates and negative values without truthiness defaults. Preserve manual values/precision, submit JSON numbers and retain the existing required/range errors. Web Mercator imagery covers approximately +/-85.05112878 degrees latitude; a valid stored/manual polar coordinate outside that range must remain readable/savable with an explicit map-coverage message, not be clamped, rejected by the API or drawn at a false location. Wrap the map visually at the antimeridian without rewriting stored +/-180 longitude values.
- Keep map point/marker geometry correct after pan, zoom, responsive resize and differing device pixel ratios. Conversion uses viewport-relative CSS coordinates, not page coordinates or unadjusted device pixels. A known visible location selected after these transformations must produce the expected latitude/longitude to within 0.000001 degrees; marker centers must agree with independently projected viewport positions to within one CSS pixel.
- A successful airfield creation closes the parent editor and refreshes the active register/map dataset so the new record is represented. Retain the selected List/Map mode and usable table page state; refit the refreshed overview when needed to include the created point. A failed save preserves valid form coordinates/name and shows the existing server error, with no optimistic created marker.
- Keep navigation available during map reads, tile loads and airfield saves. Ignore stale completion/error callbacks after navigation, record reselection, picker cancellation/reopening or component disposal; they must not overwrite a different record, candidate or loading/error state. Remove map listeners/resize observers when disposed. Scope these protections to the new airfield map and its directly coupled creation/update refresh paths, not a general resource-view rewrite.

### OpenStreetMap imagery, privacy and resilience

- Request standard raster tiles directly from `https://tile.openstreetmap.org/{z}/{x}/{y}.png`, with zoom constrained to the provider-supported 0-19 range. Use existing Vue/TypeScript and native browser capabilities; add no Leaflet, MapLibre, geocoding, map SDK, proxy/cache server or other dependency. Share the necessary map rendering/coordinate logic across overview, detail and picker instead of building three separate widgets.
- Show visible linked `OpenStreetMap contributors` attribution on every map, linked to `https://www.openstreetmap.org/copyright`. Document and follow the standard tile usage policy at `https://operations.osmfoundation.org/policies/tiles/`, including normal browser caching and a valid browser origin/referrer. Do not bundle copied OSM tiles, bulk-download/offline-prefetch imagery, append cache-busting parameters or force no-cache requests.
- Fetch only imagery needed for the visible map viewport; hidden/disposed maps must not continue launching tile requests. Show a concise notice that externally hosted maps reveal the viewed area to the provider. Restrict tile requests to tile coordinates and ordinary browser metadata, with an origin-only cross-origin referrer policy. Never send airfield names, exact stored point parameters, user identities, credentials, JWTs, payloads or private application paths to the tile service. Do not use the authenticated API client to forward credentials to OSM.
- Do not introduce automatic device-location requests, Nominatim/reverse geocoding, address search, satellite imagery or offline maps. Only selecting/displaying the existing numeric coordinates is requested.
- Tile loading, failed/blocked imagery and retries are explicit nonblocking map states. Do not present a blank/failed basemap as successfully loaded, erase records/drafts or turn a tile failure into an empty airfield collection. Preserve the list, exact numeric coordinates and normal manual save path when OSM is unavailable. Do not allow a new picker choice from an unloaded/failed tile area; retain previously chosen valid coordinates without silently substituting a location.
- Support mouse, touch and keyboard pan/zoom/marker interaction, readable labels and non-color-only selected/error states. Keep controls, attribution, coordinate readout and confirmation/cancel actions usable at desktop and mobile sizes without an unintended page-wide scroll lock.

### Compatibility, documentation and prerequisites

- Current prior art: [Feature-T1](done/Feature-T1.md), `frontend/src/features/resources/ResourceListView.vue`, `ResourceDetailView.vue`, `ResourceEditor.vue`, and `airfieldCoordinates.test.ts` in the same directory; `frontend/src/services/flightlogApi.ts`; `backend/src/main/java/com/flightlog/backend/airfield/AirfieldRequest.java`; and the shared/backend/frontend specifications. References are path-only.
- Retain the existing required numeric input UI and backend ranges even though imagery has narrower projection coverage. The existing backend and generated API declarations need no change or regeneration for this frontend-only feature. Preserve all other resource views, existing airfield histories and any independently added transfer controls.
- Update `docs/SPEC.md` and `frontend/SPEC.md` with the overview/detail/create-picker behavior and unchanged role/range rules. Review all airfield coordinate/map occurrences for contradictions. Add minimal OSM/network/privacy/failure guidance to `README.md` and `frontend/DEV-GUIDELINES.md`; update ADMIN/PILOT/VIEWER guide sources with their corresponding map controls and the administrator-only picker.
- Prerequisites: none beyond the already implemented numeric-coordinate airfields. No dependency on the open flight editing, import/export or battery guide tickets, and no seed/data migration is needed.

### Lesson provenance

None. Source: owner's 2026-11-15 request for airfield maps and map-based creation coordinates, followed by confirmation of externally hosted OSM.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths, not Implementor edit/stage/commit permissions:

- `harness/plan.md`
- `harness/tickets/Feature-T9.md`
- `harness/tickets/done/Feature-T9.md`

Additional implementation paths:

- `docs/SPEC.md`
- `frontend/SPEC.md`
- `README.md`
- `frontend/DEV-GUIDELINES.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `docs/user-guide-content/viewer.md`
- `frontend/tools/browser-check.mjs`

Frontend source and reusable tests are covered by the built-in source prefix. Put shared map implementation/tests under the existing feature/component structure, with focused cases in `frontend/src/features/resources/airfieldCoordinates.test.ts` or nearby airfield tests. Per-run reports, screenshots and synthetic tile evidence remain ignored run artifacts; do not add downloaded map tiles or edit backend files, dependency manifests, seed data or other tickets.

## Mechanical checks (the Evaluator re-runs)

Named durable scenarios, using existing Vitest/Vue tests and real-Chrome browser instrumentation:

- `airfield-map-complete-overview`: load enough synthetic airfields to exceed the API maximum page size, with a required marker after the first page. Verify the exact complete ID/name/coordinate set in Map view, usable paginated List view, empty-state handling, and explicit retry on a later-page failure without falsely complete partial results. Verify duplicate-name/coincident points remain independently selectable and open their correct detail routes. Retain List/Map and page context across record navigation and creation refresh.
- `airfield-map-detail-and-permissions`: ADMIN, PILOT and VIEWER can see the correct read-only airfield map/text/history. Only ADMIN sees creation/edit controls. A successful existing numeric-coordinate edit refreshes the same detail marker; no backend mutation is introduced by map navigation, pan or zoom. Existing role-rejection behavior for a direct non-admin create remains intact.
- `airfield-picker-apply-and-create`: open the real creation form, select a known point through pointer/touch and keyboard map actions, and apply it. Assert both numeric draft values, preserved name, zero create/update requests before Save, and the exact numeric `POST /api/airfields` body on Save. Verify the saved record/map refresh, selected view/page state and failed-save draft/error behavior.
- `airfield-picker-keyboard-cancel`: after prerequisite API reads settle, use actual browser keyboard input to open the picker, choose a different candidate and cancel by button/Escape/close. Assert unchanged pre-picker draft values, no new API request starts across cancel, parent form still open, picker closed and focus on `Choose coordinates on map`. Verify applying a candidate restores focus as well, and later cancellation of the parent does not save it.
- `airfield-map-projection-and-input-boundaries`: use independently specified geographic/viewport fixtures, not the production conversion helper as the expected-value oracle. Exercise pan/zoom/resize/device-pixel-ratio changes and assert selected numeric coordinates within 0.000001 degrees and projected marker centers within one CSS pixel. Cover (0,0), negative coordinates, +/-180 and antimeridian neighbors, blank/incomplete/nonfinite drafts, both inclusive latitude limits, and just inside/outside OSM projection coverage. Preserve accepted manual polar coordinates with an explicit coverage message; invalid/missing values retain their existing field errors and do not submit.
- `airfield-map-pan-touch-and-overlap`: real pointer/touch panning does not accidentally choose a point; deliberate tapping does. Keyboard zoom/pan and `Select map center` work, focusable overlapping-marker choices identify the right record, and mobile controls/attribution/readout/confirmation remain visible and usable.
- `airfield-map-tile-errors-and-privacy`: provide test-owned deterministic tile responses and failed/blocked/pending responses. Verify explicit imagery/error/retry states, no point selection from unloaded areas, retained manual save/draft/list behavior, and no silent empty collection. Inspect actual outgoing tile requests for the declared host/path/zoom, absence of application credentials or point/name/user payloads/private referrers, visible linked attribution, standard cache-friendly URLs, and no requests from hidden/disposed maps. Verify no device geolocation/geocoding calls are made.
- `airfield-map-stale-responses`: defer collection/tile/detail/save completions; navigate or cancel/reopen/reselect before resolving them. Assert that only the current airfield/view/picker may update, errors/loading/candidates do not leak across instances and disposal stops event/observer-driven requests. This is bounded to the changed airfield paths.
- `airfield-map-existing-contract-and-guides`: retain and extend `airfieldCoordinates.test.ts` assertions for required numeric create/edit inputs and exact JSON numbers. Verify all new guide/spec/provider statements match the UI and preserved API range/roles; do not alter generated schemas, backend code, dependency manifests or data fixtures. Baseline: implementation-entry revision with identical numeric input values/callers and map not used; only the added map/selection UI changes.

Standard project checks:

- From `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- Extend the configured `make user-guide` real-Chrome journey with the focused map scenarios. Use test-owned synthetic tile imagery/transport fixtures for deterministic tests, not copied production OSM tiles or live service availability. Keep per-run evidence in the run folder.
- Format the seven changed Markdown sources with `make -o install format-markdown FILES="docs/SPEC.md frontend/SPEC.md README.md frontend/DEV-GUIDELINES.md docs/user-guide-content/admin.md docs/user-guide-content/pilot.md docs/user-guide-content/viewer.md"`, then run `git diff --check`.
- No backend build/test or OpenAPI/type generation is required: backend behavior/annotations and API schemas remain unchanged.

## One-time manual verification

Implementor-performed using the existing isolated synthetic ADMIN/PILOT/VIEWER browser fixtures; no human-only acceptance is required:

1. As ADMIN open `/airfields`, select Map, pan/zoom and open a uniquely named synthetic airfield marker. Confirm its detail map agrees with its displayed numeric coordinates. Return to the overview and verify preserved view/page context. The existing airfield list/detail/history requests must finish successfully; a marker on a later page and coincident records are covered by the durable fixture, not internal injected IDs.
2. Select `Add Airfield`, enter a synthetic name, open `Choose coordinates on map`, select a point and `Use these coordinates`. Inspect the two numeric fields, then `Save Airfield` and verify the new visible record/map location. Open a new form with manual coordinates, choose a different picker candidate and Cancel/Escape; the original numbers/name and parent form remain, with focus restored and no creation.
3. Exercise the same picker with keyboard controls, pan instead of click, and mobile touch/viewport sizing. Enter a valid polar coordinate manually and verify it can still be saved with an explicit map-coverage message, not clamped. Edit an existing airfield numerically and verify its detail marker refreshes.
4. As PILOT and VIEWER, browse both map surfaces without mutation/picker actions. In deterministic blocked-tile mode, verify a visible OSM failure/retry state while list/numeric creation remains usable as appropriate to the role.
5. If live OSM is reachable in the permitted environment, use synthetic records to confirm actual tile display and attribution. If requests are blocked, rate-limited or unavailable, report the exact network condition and verify the declared failure/manual-entry state; use the deterministic transport/geometry fixtures for core acceptance. Do not claim live imagery succeeded when only fixture tiles loaded.

If an application control or airfield cannot be reached, report the actual failed API request and missing prerequisite, rather than changing roles, injecting coordinates into component internals, choosing an ambiguous marker or adding delays. External tile unavailability is only the explicitly stated fallback, not permission to waive incorrect application loading/geometry/authorization.

## Acceptance criteria (the Evaluator judges)

1. All readable airfields appear in an accurate, navigable overview, including later-page and overlapping records; detail maps reflect the current stored point, without losing paginated list/history behavior. Verified by `airfield-map-complete-overview` and `airfield-map-detail-and-permissions`.
2. ADMIN can choose creation coordinates by map with mouse/touch/keyboard, apply them as JSON-ready numbers, save normally and see authoritative refresh; other roles remain read-only. Applying/cancelling a picker does not mutate an airfield, preserves the stated draft/end/focus states and handles failed saves correctly. Verified by `airfield-picker-apply-and-create`, `airfield-picker-keyboard-cancel`, and `airfield-map-pan-touch-and-overlap`.
3. Projection, pan/zoom/resize, device-pixel-ratio and antimeridian handling are accurate; manual input, zero/negative values and the entire existing backend coordinate range remain supported with honest projection-coverage handling. Verified by `airfield-map-projection-and-input-boundaries`.
4. OSM requests, attribution, caching and privacy constraints are implemented; failed imagery and stale/disposed callbacks do not cause hidden requests, incorrect selection, data loss or false success. Verified by `airfield-map-tile-errors-and-privacy` and `airfield-map-stale-responses`.
5. Frontend checks and documentation consistency checks pass. Numeric API shapes, existing authorization, backend/generated artifacts, dependencies, other resource features and seed data remain unchanged against the stated implementation-entry baseline. Verified by `airfield-map-existing-contract-and-guides` and the standard checks.

## Specification changes

`docs/SPEC.md` and `frontend/SPEC.md` describe map display, administrator-only creation selection, external imagery/privacy/failure behavior and unchanged numeric coordinate roles/ranges. `backend/SPEC.md` needs no change; do not weaken its API validation to accommodate the map projection.
