# Pilot guide

## Before you begin

Sign in with a `PILOT` account. An administrator must assign you as a manager of a pilot profile before you can create or edit that profile's related records. You can browse all flight-log data; management controls are available only for records you are allowed to manage.

The profiles in these examples are fictional, including Mara Feldner, Eva Moser, Sophie Brandt, Martin Koller, Hanna Neumann, and Franziska Hofer. Model records use the real [E-flite Apprentice STS 1.5m](https://www.horizonhobby.com/product/apprentice-sts-1.5m-rtf-basic/EFL3700.html) (**Plane**), [HobbyZone AeroScout S 1.1m RTF](https://www.horizonhobby.com/product/aeroscout-s-1.1m-rtf/HBZ3800.html) (**Plane**), [DJI Mini 4 Pro](https://www.dji.com/mini-4-pro) (**Drone**), and [DJI Air 3S](https://www.dji.com/air-3s) (**Drone**) product names; this does not claim that any fictional pilot owns or flies these models. [Flugfeld der FMG Amstetten](https://fmg-amstetten.at/fluggelaende/) is a real field at approximately `48.10422, 14.82294`. **Fictional guide field near Graz (Austria)** is created at approximately `47.07, 15.44` and edited to `47.071, 15.441`; its city-area coordinates are illustrative, not a real club or site. Neither example implies any pilot affiliation.

The browser walkthrough recreates the same public examples as the bundled development seed through its own UI, rather than loading pre-created records: Mara Feldner's ready Plane and active **Guide Battery Feldner** (3 cells, 1800 mAh, 35C, purchased `2026-02-01`), and Eva Moser's shared ready Drone and active **Guide Shared Battery Feldner** (3 cells, 2000 mAh, 40C, purchased `2026-01-02`). The batteries start at zero cycles; the isolated journey assigns Eva to the shared model and later charges and retires its own copy of Mara's battery. Both fictional profiles are managed by the guide's synthetic PILOT account. Guide-only edits and flight, charge, and maintenance histories belong to the isolated browser journey.

## Manage a pilot profile

1. Select **Pilots** to find the profile you manage and open its record.
2. Select **Edit details**, update the permitted profile fields, and save.
3. Confirm the refreshed profile shows your change.

{{capture:pilot-profile-record-desktop|Full PILOT application viewport with fictional Mara Feldner's saved profile details marked.}}

## Manage models

1. Select **Models**, then **Add Model**.
2. Choose the managed pilot, enter the model name, type, and required details, then save. Optionally enter independent inclusive battery-guide limits for cells, capacity in mAh, and combined weight in grams; leave a bound blank for no limit.
3. Open the model record, select **Edit details** to save an update, and use the visible status control to change its status.
4. Confirm the saved model details, status, flight history, and maintenance history on its record.

{{capture:pilot-model-register-desktop|Pilot Models workspace showing Mara Feldner's E-flite Plane and DJI Drone examples and the Add Model control.}}

{{capture:pilot-model-record-desktop|Pilot model workspace showing the DJI Mini 4 Pro Drone's saved details, status, and permitted management controls.}}

## Record a flight

1. Select **Flights**, then **Add Flight**.
2. Choose the managed pilot, its model, and an airfield; battery selection is optional. If you assign batteries, choose active packs for that pilot. Battery weight in grams is optional and an unrecorded value is unknown.
3. For two or more selected packs, choose Series or Parallel. Series adds cell counts and uses the lowest capacity; Parallel requires matching cell counts and adds capacity. Combined weight is only evaluated when every selected weight is known.
4. The default list filters definite incompatible candidates but allows an incomplete combination to be assembled. Use **Show all batteries** to include and mark incompatible eligible packs. It does not expose retired or another pilot's batteries. An incompatible choice can be saved with the visible warning; Show all never bypasses access or ownership rules.
5. Enter the takeoff time, duration, and the shared **Takeoffs and landings** count. It starts at `1` and accepts a whole number from 1 through 2,147,483,647; the same number is recorded for takeoffs and landings. A missing battery weight is reported as unknown rather than treated as zero.
6. Confirm the count appears in the register and on the dashboard, flight detail, and related pilot, model, airfield, and battery histories. Its saved details show Series, Parallel, or an unspecified legacy mode.

Recording a flight does not increase a battery's cycle count. On a flight record, **Edit details** is available only when you currently manage that flight's actual pilot. You can correct its takeoff time, duration, takeoff/landing count, and incident/event, but not reassign its pilot, model, airfield, or batteries. The flight's original creator and management of another pilot associated with its shared model do not grant this permission.

The server prevents flights for the same model from overlapping in `[takeoffAt, takeoffAt + durationSeconds)`, even across pilots or airfields. A flight starting exactly when another ends is allowed, as are simultaneous flights for different models. If recording or correcting a flight conflicts, an accessible server error appears and your draft remains available to edit.

{{capture:pilot-flights-register-desktop|Pilot Flights workspace showing Mara Feldner's saved flight with the DJI Mini 4 Pro Drone.}}

## Export flight history

1. On **Flights**, apply the pilot, model, airfield, battery, and UTC date filters you want.
2. Choose **CSV** or **XLSX**. For CSV, optionally select **Include UTF-8 BOM**.
3. Select **Export flights** to save every matching readable flight; the selected filters and page remain in place.

Use stable keys to identify flights and resources. Names are display context only. The 15-column CSV and `Flights` worksheet place `takeoffLandingCount` after duration; CSV uses decimal integer text and XLSX uses a numeric cell. The previous 14-column format and an empty count cell in the new format default to `1`; `eventIsNull` distinguishes a missing incident/event from an empty one. Exports do not include account credentials.

## Import flight history

1. Select **Flights**, then **Import flights**.
2. Leave **Merge** selected for an upsert, or choose **Replace scoped history**.
3. For Replace, select one or more writable pilots and optional inclusive UTC dates. Review the removal warning and exact scope. Choose CSV or XLSX, select a flight history file, and preview the operation.
4. Review the exact create, update, matching-no-op, and removal counts. For Replace, separately confirm before **Confirm replacement**. **Cancel** dismisses the draft without an import request.

You may select only pilots you currently manage; you must also currently manage every affected old/new actual pilot. The flight creator and shared-model access do not grant permission. Incoming rows and existing matched flights must both fit the selected pilot/date scope. A header-only Replace clears only that scope. Preview is read-only and commit rechecks permissions and state atomically. Merge and Replace reject overlapping half-open intervals for the same model among incoming rows and flights that remain; Replace does not conflict with flights it removes. An overlap returns `409` without partial changes. Matching IDs and linked histories are retained; removed flight targets remain typed in JSON backups. Flight-only import never changes cycles or other resources. The previous 14-column format and empty new count cells default to `1`, and a count-only difference is an update.

{{capture:pilot-flight-import-desktop|PILOT Flights workspace showing exact counts, two currently managed pilots, inclusive UTC dates, and a separate confirmation for a synthetic scoped replacement preview.}}

## Add a battery, record a charge, and retire a battery

1. Select **Batteries**, then **Add Battery** to add a pack to a managed pilot. Enter its cell count, capacity, C rating, and purchase date.
2. Open the battery record and select **Record charge**.
3. Enter the charged-at time, capacity charged, and a pre-charge voltage for every cell. Resistance is optional: leave every resistance blank or enter a positive value in milliohms (mΩ) for every cell, then select **Save charge**.
4. Confirm the charge appears in **Charge history**, any resistance value appears beside its matching cell, and the cycle count advances once.
5. Retire the synthetic battery when needed. It remains visible in history but cannot be charged or selected for flights.

{{capture:pilot-batteries-register-desktop|Pilot Batteries workspace showing the retired synthetic battery, its status, and cycle count.}}

{{capture:pilot-battery-record-desktop|Pilot battery workspace showing its saved charge history and retired state without a charge action.}}

## Record maintenance and comments

1. Open a managed model record and find **Maintenance history**.
2. Select **Add entry**, enter the service date, choose whether it is a test entry, and select **Record maintenance**.
3. Add a comment in the model's **Comments** panel on a supported record.
4. Expand the maintenance entry's **Notes & audit** section and add a note.

Saved maintenance entries and notes appear in their histories. Comments are append-only.

{{capture:pilot-maintenance-record-desktop|Pilot model workspace showing the saved maintenance entry, its note, and persisted synthetic comment.}}

## Browse shared airfields

Select **Airfields** and use **List** or **Map** to browse all shared locations available for flight records. The list retains pagination; Map includes the complete collection, and its location list keeps duplicate names and coincident markers separately selectable by record. Open a location to see its read-only map and exact stored coordinates. Valid polar coordinates outside imagery coverage remain listed with their exact values and are identified on the detail page. Only ADMIN can create or edit an airfield or use the coordinate picker. Map imagery is requested from OpenStreetMap, which learns the viewed tile area; if tiles fail, the list and exact coordinates remain available. PILOT and VIEWER have the same read-only Airfields controls, so both guides share this verified view captured in the less-privileged VIEWER session.

{{capture:viewer-airfields-register-desktop|Shared read-only Airfields workspace captured in the VIEWER session, showing the real Amstetten field and the fictional Graz-area example.}}
