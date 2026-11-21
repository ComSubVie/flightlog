# Administrator guide

## Before you begin

Sign in with an `ADMIN` account. Administrators can use **Users & access** to manage account roles and pilot-manager assignments, and can manage shared airfields.

Examples shown in the generated guides use fictional pilot profiles, including Mara Feldner, Eva Moser, Sophie Brandt, Martin Koller, Hanna Neumann, and Franziska Hofer. Model names are real product examples—[E-flite Apprentice STS 1.5m](https://www.horizonhobby.com/product/apprentice-sts-1.5m-rtf-basic/EFL3700.html) (**Plane**), [HobbyZone AeroScout S 1.1m RTF](https://www.horizonhobby.com/product/aeroscout-s-1.1m-rtf/HBZ3800.html) (**Plane**), [DJI Mini 4 Pro](https://www.dji.com/mini-4-pro) (**Drone**), and [DJI Air 3S](https://www.dji.com/air-3s) (**Drone**)—and do not claim that any fictional pilot owns or flies them. [Flugfeld der FMG Amstetten](https://fmg-amstetten.at/fluggelaende/) is a real field at approximately `48.10422, 14.82294`. **Fictional guide field near Graz (Austria)** is created at approximately `47.07, 15.44` and edited to `47.071, 15.441`; its city-area coordinates are illustrative, not a real club or site. Neither example implies any pilot affiliation.

The browser walkthrough recreates the same public examples as the bundled development seed through its own UI, rather than loading pre-created records: Mara Feldner's ready Plane and active **Guide Battery Feldner** (3 cells, 1800 mAh, 35C, purchased `2026-02-01`), and Eva Moser's shared ready Drone and active **Guide Shared Battery Feldner** (3 cells, 2000 mAh, 40C, purchased `2026-01-02`). The batteries start at zero cycles; the isolated journey assigns Eva to the shared model and later charges and retires its own copy of Mara's battery. Both fictional profiles are managed by the guide's synthetic PILOT account. The walkthrough's shared real field and fictional Graz-area field retain the qualifications above; guide-only edits and history belong to the isolated browser journey.

When recording or correcting a flight, enter one shared takeoff-and-landing count; it defaults to `1` and accepts positive integers from `1` through `2,147,483,647`. The same count is shown in the flight register, dashboard, detail, and related-flight views. A flight occupies the half-open interval `[takeoffAt, takeoffAt + durationSeconds)`; flights for the same model cannot overlap, even across pilots, airfields, or battery selections. Endpoint-adjacent intervals are valid. The server reports overlap as an accessible `409` conflict; the recorder and correction editor retain the draft so you can adjust it and retry.

## Download a complete backup

1. Select **Data transfer** in the sidebar.
2. Read the sensitive-file warning, then select **Download JSON backup**.
3. Keep the downloaded file in an access-controlled location and delete it when it is no longer needed.

The versioned backup contains all supported business data and private history, including stored password hashes and each flight's `takeoffLandingCount`. Older version-1 snapshots that omit the count or provide null, and legacy six-array imports, default it to `1`; explicit positive counts are preserved by Merge and Replace. Do not send the file to support, share it, or commit it to source control. An administrator can preview and merge or replace a version-1 backup or a legacy seed file.

Backup Merge and Replace validate the complete resulting flight set. Overlapping flights for the same model return `409` and leave the existing records, histories, and unrelated resources unchanged.

{{capture:admin-data-transfer-desktop|Full ADMIN application viewport showing the sensitive JSON backup warning and download action.}}

## Merge a JSON file

1. Select **Data transfer** in the sidebar and choose a version-1 backup or an unversioned legacy JSON seed file.
2. Leave **Merge** selected, then select **Preview merge**. Review the exact create, update, and unchanged counts; preview does not change application data.
3. Select **Import merge** to apply the validated file, or **Cancel** to dismiss the preview without starting an import.

Version-1 backups include supported records, associations, image bytes, password hashes, and source history; imported hashes remain unchanged. Legacy files contain six arrays (`users`, `pilots`, `models`, `batteries`, `airfields`, and `flights`) and use plaintext passwords that are hashed during import. Merge matches records by stable key, updates matching records, creates new records, preserves records absent from the file, and replaces incoming complete relationship arrays. Use only a trusted file, because backups contain sensitive hashes and private history. The inclusive file limit is 64 MiB. If your own account is changed by a merge, sign in again when prompted.

## Replace all application data

1. Select a trusted version-1 backup or legacy six-array seed file and change **Import mode** to **Replace all application data**.
2. Select **Preview replace**. Read the warning that all accounts, credentials, records, associations, images, comments, audits, and histories will be replaced, and that every session—including yours—will be invalidated. Review the exact existing and incoming record counts.
3. If the preview is correct, select the separate confirmation checkbox and then **Confirm replacement**. **Cancel** dismisses the preview without changing data.

Replace treats every collection omitted by a legacy file as empty and requires the restored file to contain a valid ADMIN account. After success, sign in again with an ADMIN account from the restored backup. If validation or the state-bound preview fails, the selected file and mode remain available so you can review or correct the choice.

## Manage account roles

1. Select **Users & access** in the sidebar.
2. Find an account in **Member accounts**.
3. Use its **ACCESS** selector to choose `ADMIN`, `PILOT`, or `VIEWER`.

The selected role is shown in the account table. `ADMIN` can manage all records, `PILOT` can manage records for pilots they manage, and `VIEWER` has read-only records with supported comment controls.

{{capture:admin-users-access-desktop|Full ADMIN application viewport with synthetic account rows and the role selector marked.}}

## Assign or remove a pilot manager

1. In **Users & access**, find a pilot under **Manager assignments**.
2. Choose an eligible member in **Add manager**.
3. Select the assign control beside the member selector.

The member appears in the pilot's assigned-manager list. To remove an assignment, use the remove control beside that manager. Pilot access is scoped to the pilots an administrator assigns.

{{capture:admin-manager-assignments-desktop|Full ADMIN application viewport with Mara Feldner's fictional pilot manager assignment marked.}}

## Manage shared airfields

1. Select **Airfields** in the sidebar.
2. Select **Add Airfield** and enter its name, latitude, and longitude, then save. Numeric entry is always available. Optionally select **Choose coordinates on map**, choose a loaded map point or **Select map center**, then **Use these coordinates** to fill both numeric fields. **Cancel**, Escape, or **Close** discards the picker candidate without closing the form or creating an airfield.
3. Open the airfield record and choose **Edit details** to update its name or coordinates.
4. Select **Save changes** and confirm the refreshed record values.

Airfields are shared locations available for flight records. Choose **List** or **Map** to switch views; the complete map includes records beyond the current list page, and duplicate or coincident locations remain separately available by record. Valid polar coordinates outside imagery coverage remain exact and appear in a fallback list or with a detail-page coverage notice. Map imagery is requested from OpenStreetMap, which learns the viewed tile area; each map links contributor attribution. If imagery is blocked or fails, retry it or continue using the numeric fields. The map does not submit a record, use device location, or change the accepted latitude range of -90 through 90 and longitude range of -180 through 180.

{{capture:admin-airfields-register-desktop|Administrator Airfields workspace showing the real Amstetten field, the fictional Graz-area example, and the Add Airfield task control.}}

{{capture:admin-airfield-record-desktop|Full ADMIN application viewport with the fictional Graz-area example and its edited coordinates marked.}}

## Export flight history

1. Select **Flights** in the sidebar and choose the pilot, model, airfield, battery, and UTC date filters you need.
2. Select **CSV** or **XLSX**. For CSV, optionally select **Include UTF-8 BOM**.
3. Select **Export flights** and keep the downloaded file in an appropriate access-controlled location.

The export includes every matching readable flight, not only the current page; your filters and page remain selected. Stable keys identify records, while names are display context. The 15-column CSV and `Flights` worksheet place `takeoffLandingCount` after duration; CSV uses decimal integer text and XLSX uses a numeric cell. The shared count is the same number of takeoffs and landings. An empty event differs from a null event, and spreadsheet formula-like text is safely escaped. These export files do not contain account credentials.

## Import flight history

1. Select **Flights**, then **Import flights**.
2. Leave **Merge** selected for an upsert, or choose **Replace scoped history**.
3. For Replace, select one or more writable pilots and optional inclusive UTC dates. Review the removal warning and exact scope. Choose CSV or XLSX, select a flight history file, and preview the operation.
4. Review the exact create, update, matching-no-op, and removal counts. For Replace, select the separate confirmation checkbox before **Confirm replacement**. **Cancel** dismisses the draft without an import request.

Administrators may import for any actual pilot. Stable keys identify flights and resources; names are display context only. Both incoming rows and existing matched flights must be inside the confirmed pilot/date scope. The previous 14-column format and an empty count cell in the new format default to `1`; count-only changes are updates. A valid header-only Replace clears that scope. Preview is read-only and commit rechecks current authority and state atomically. Merge and Replace reject overlapping half-open intervals for the same model among incoming rows and flights that remain; Replace excludes flights it removes. Touching endpoints and overlapping flights on different models are valid. An overlap returns `409` without partial writes. Matching flight IDs and pre-existing linked comments and audits are retained. Actual corrections append local actor-attributed audit evidence. Removed flights retain typed historical targets in complete JSON backups and cannot be rebound to a later flight. Flight-only import does not change battery cycles or other resource collections.

{{capture:admin-flight-import-desktop|ADMIN Flights workspace showing the exact counts, two selected pilots, inclusive UTC dates, and separate confirmation for a synthetic scoped replacement preview.}}
