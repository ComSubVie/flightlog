# Administrator guide

## Before you begin

Sign in with an `ADMIN` account. Administrators can manage records, shared airfields, account details, roles, and pilot-manager assignments.

Examples shown in the generated guides use fictional pilot profiles, including Mara Feldner, Eva Moser, Sophie Brandt, Martin Koller, Hanna Neumann, and Franziska Hofer. Model names are real product examples—[E-flite Apprentice STS 1.5m](https://www.horizonhobby.com/product/apprentice-sts-1.5m-rtf-basic/EFL3700.html) (**Plane**), [HobbyZone AeroScout S 1.1m RTF](https://www.horizonhobby.com/product/aeroscout-s-1.1m-rtf/HBZ3800.html) (**Plane**), [DJI Mini 4 Pro](https://www.dji.com/mini-4-pro) (**Drone**), and [DJI Air 3S](https://www.dji.com/air-3s) (**Drone**)—and do not claim that any fictional pilot owns or flies them. [Flugfeld der FMG Amstetten](https://fmg-amstetten.at/fluggelaende/) is a real field at approximately `48.10422, 14.82294`. **Fictional guide field near Graz (Austria)** is created at approximately `47.07, 15.44` and edited to `47.071, 15.441`; its city-area coordinates are illustrative, not a real club or site. Neither example implies any pilot affiliation.

The browser walkthrough recreates the same public examples as the bundled development seed through its own UI in separate ADMIN and PILOT journeys rather than loading pre-created records: Mara Feldner's ready Plane and active **Guide Battery Feldner** (3 cells, 1800 mAh, 35C, purchased `2026-02-01`), and Eva Moser's shared ready Drone and active **Guide Shared Battery Feldner** (3 cells, 2000 mAh, 40C; the seed date is `2026-01-02`). The PILOT journey enters seven earlier cycles for Mara's pack and leaves Eva's lifetime count and purchase date unknown, then charges both and retires Mara's pack. Both fictional profiles are managed by the guide's synthetic PILOT account. ADMIN journey records are separate synthetic records; pilot-management captures are not reused for ADMIN tasks.

## Edit a pilot profile

Use this task when an existing pilot's profile details need updating. You need an existing pilot profile; the ADMIN account can open any pilot record.

1. Select **Pilots** in the sidebar and open the pilot's record. The pilot register shows the new flight metric columns and sorting controls, and the pilot record shows the read-only **Flight statistics** section with an **Open in Statistics** link.
2. Select the **Edit details** icon in the pilot header to open the **Edit pilot** dialog. Update the **Name**, **Registration**, or **Description** fields. To add or replace the image, select a JPEG or PNG file up to 5 MiB and check the preview. To restore the shared placeholder, select **Remove custom image**. Then select **Save changes**.
3. Confirm the dialog closes, the refreshed profile shows the saved value and its image or placeholder, and focus returns to the **Edit details** icon.

{{capture:admin-pilot-profile-edit-form|ADMIN pilot record context with the Edit pilot dialog open and synthetic profile values and image control visible before saving.}}

{{capture:admin-pilot-profile-record|ADMIN pilot record context after refresh showing the saved synthetic profile details and image.}}

## Create and edit a shared airfield

Create an airfield before recording flights that use it. Airfields are shared locations available for flight records.

1. Select **Airfields** in the sidebar, then **Add Airfield**.
2. Enter the airfield name, latitude, and longitude. Numeric entry is always available. Optionally select **Choose coordinates on map**, choose a loaded map point or **Select map center**, then **Use these coordinates** to fill both numeric fields. **Cancel**, Escape, or **Close** discards the picker candidate without closing the form or creating an airfield.
3. Before saving, check the values in the open form; select **Save airfield**.
4. Open the saved airfield and select the **Edit details** icon to open the **Edit airfield** dialog and change its name or coordinates. To discard the draft, select **Cancel**, select **Close form**, press Escape, or select outside the dialog; the record stays unchanged and focus returns to the **Edit details** icon. Review the dialog, then select **Save changes**.
5. Confirm the dialog closes, the refreshed airfield record shows the saved values, and focus returns to the **Edit details** icon.

{{capture:admin-airfield-create-form|ADMIN Airfields workspace with the Add Airfield form open and synthetic name and coordinates visible before saving.}}

{{capture:admin-airfield-edit-form|ADMIN airfield record context with the Edit airfield dialog form open and edited coordinates visible before saving.}}

{{capture:admin-airfields-register-desktop|ADMIN Airfields workspace showing the real Amstetten field, the fictional Graz-area example, and the Add Airfield task control.}}

{{capture:admin-airfield-record-desktop|ADMIN airfield record context showing the saved fictional Graz-area example and its edited coordinates.}}

Choose **List** or **Map** to switch views; the complete map includes records beyond the current list page, and duplicate or coincident locations remain separately available by record. Valid polar coordinates outside imagery coverage remain exact and appear in a fallback list or with a detail-page coverage notice. Map imagery is requested from OpenStreetMap, which learns the viewed tile area; each map links contributor attribution. If imagery is blocked or fails, retry it or continue using the numeric fields. The map does not submit a record, use device location, or change the accepted latitude range of -90 through 90 and longitude range of -180 through 180.

## Create and manage a model

Create a model before recording flights for it. Choose the pilot it belongs to; model type and initial status are required.

1. Select **Models** in the sidebar, then **Add Model**. The model register shows the new flight metric columns and sorting controls, and the saved model record shows the read-only **Flight statistics** section with an **Open in Statistics** link.
2. Choose the assigned pilot, enter a model name, choose a **Type** and **Status**, and optionally enter a build date or battery compatibility guide. Review the populated Add form before selecting **Save model**.
3. Open the saved model and select the **Edit details** icon to open the **Edit model** dialog. Update the fields you need, select **Save changes**, and confirm the dialog closes and the refreshed record shows the saved details.
4. Use **Change status** on the model record to choose a new status. Confirm the refreshed status badge shows the selection.

**Retired** is available for a model that is no longer in the hangar; a retired model stays readable and editable.

{{capture:admin-model-create-form|ADMIN Models workspace with the Add Model form open and synthetic pilot, name, type, and status visible before saving.}}

{{capture:admin-model-edit-form|ADMIN model record context with the Edit model dialog open and updated synthetic model details visible before saving.}}

{{capture:admin-model-record|ADMIN model record context after refresh showing the saved model details and selected Maintenance Needed status.}}

## Create, charge, or retire a battery

Create a battery for an existing pilot. A battery can belong to one or more pilots and keeps one shared metadata, charge-history, and lifetime-count record for every associated pilot. Only an administrator can change pilot associations. To charge or retire it, first open its saved record; retired batteries cannot be charged.

1. Select **Batteries** in the sidebar, then **Add Battery**.
2. Choose the initial pilot and enter the battery name, cell count and capacity. Manufacturer, free-text type, purchase date, weight, lifetime cycles and all three C-ratings are optional; blank means unknown, not zero. Enter a single known discharge rating as continuous discharge; maximum discharge is separately known or blank, and charge rating is independent. Review the populated Add form, then select **Save battery**.
3. Open the saved battery and select **Edit pilot associations** to add or remove pilot profiles across all pages. The battery register and record show every associated pilot name. The last association cannot be removed. Battery **Edit details** changes fields only and has no pilot selector.
4. On the saved battery, select **Record charge**. Enter the charged date and capacity, then enter the visible cell voltages; cell resistance is optional. Select **Save charge**.
5. Confirm the refreshed history shows the saved charge. The recorded-entry count advances independently; a known lifetime count advances once and an unknown lifetime count stays unknown. Earlier untracked charges may already be included in the lifetime count.
6. To retire the battery, select **Retire** and confirm the status changes to **Retired**. Retired batteries cannot be charged or selected as active flight batteries.

The **Batteries** register has a **HEALTH** column after **LIFETIME CYCLES** and before **STATUS**. It shows `Unknown` when a battery has no score. Otherwise it shows an aligned status badge, the score number, and a trend icon; for example, a good battery with score 86 and a stable trend shows the **Good** badge, `86`, and a stable trend icon. The trend icon's accessible name is `Trend: Improving`, `Trend: Declining`, `Trend: Stable`, or `Trend: Unknown`; `Trend: Unknown` means there are not enough scored charges yet. Open a battery record to see its matching **Health** summary cell and the read-only **Battery health** charts, including the per-battery **Health score over time** chart and data table for its complete charge history. Open **Health** on the Batteries page to compare the filtered battery set in the all-battery charts, including the all-battery **Health score over time** chart. Health scores use the recorded pre-charge voltages, capacity, and optional resistance. Recording a charge or changing capacity updates the stored scores.

{{capture:admin-battery-create-form|ADMIN Batteries workspace with the Add Battery form open and synthetic battery values visible before saving.}}

{{capture:admin-battery-charge-form|ADMIN battery record context with the charge form open and synthetic capacity and cell readings visible before saving.}}

{{capture:admin-battery-record|ADMIN battery record context after refresh showing the saved charge, cycle count, retired status, health summary, and Battery health charts.}}

## Record or correct a flight

You need an existing pilot, a model associated with that pilot, an airfield, and optionally an active battery associated with the selected pilot. The model selector loads options for the selected pilot; wait for it to be enabled and choose the exact visible model name and status.

1. Select **Flights** in the sidebar, then **Add Flight**.
2. Choose the pilot, model, and airfield from their visible selectors. Optionally choose one or more batteries associated with that pilot; shared batteries appear for every associated pilot. Enter the takeoff time, duration, and one shared **Takeoffs and landings** count; the count defaults to `1` and accepts positive integers from `1` through `2,147,483,647`. Add an incident or event note if needed. Optionally enter flight context fields — **Purpose**, **Weather**, **Temperature (°C)**, **Wind speed (km/h)**, **Wind gust (km/h)**, **Wind direction (°)**, **Air pressure (hPa)**, **Humidity (%)**, **Sun duration (seconds)**, **Weather category**, **Energy used (Wh)**, **Fuel used (ml)**, and **Motor run time (seconds)**; blank fields record no value. The form can request a weather suggestion for the selected airfield and takeoff time with **Use weather suggestion**, and you may overwrite any suggested values before saving.
3. Review the open Add form, then select **Save flight**. Confirm the refreshed flight record shows the selected resources and saved count.
4. To correct a flight, open its record and select the **Edit details** icon to open the **Edit flight** dialog. Update the takeoff time, duration, shared takeoff-and-landing count, event, or optional context fields, then select **Save changes**. Confirm the dialog closes and the refreshed record shows the correction.
5. To delete a flight, an eligible caller selects **Delete flight**, confirms the deletion, and returns to the refreshed Flights register.

In the Add Flight form, **Copy last flight** fills the form from the latest flight for the selected pilot. On a flight record, **Copy flight** opens a prefilled Add Flight form from that flight. Review the draft and select **Save flight** to save the new flight.

On a flight record, the **Attachments** section lists the flight's photos, videos, and telemetry files. Use **Download** to save a file; photos show a thumbnail preview. An ADMIN or a PILOT who manages the flight's actual pilot can use **Choose file**, **Kind**, and **Upload attachment** to add a file, or **Delete attachment** and the confirmation to remove one. Files can be up to 64 MiB: **Photo** accepts JPEG or PNG, **Video** accepts MP4 or WebM, and **Telemetry** accepts text, CSV, JSON, GPX XML, ZIP, or octet-stream.

{{capture:admin-flight-create-form|ADMIN Flights workspace with the Add Flight form open and synthetic pilot, model, airfield, count, and event visible before saving.}}

{{capture:admin-flight-correction-form|ADMIN flight record context with the Edit flight dialog open and corrected time, count, and event visible before saving.}}

{{capture:admin-flight-record|ADMIN flight record context after refresh showing the saved correction and shared takeoff-and-landing count.}}

The same takeoff-and-landing count is shown in the flight register, dashboard, detail, and related-flight views. A flight occupies the half-open interval `[takeoffAt, takeoffAt + durationSeconds)`; flights for the same model cannot overlap, even across pilots, airfields, or battery selections. Endpoint-adjacent intervals are valid. The server reports overlap as an accessible `409` conflict; the recorder and correction editor retain the draft so you can adjust it and retry.

## Fill missing flight weather values

Use this task to fill missing weather and wind measurement values on existing flights. You need an `ADMIN` account. Only null measurement fields are filled; existing values, the free-text **Weather** field, and all other flight fields stay unchanged.

1. Select **Flights** in the sidebar and select **Fill missing flight weather** in the page heading. If no flights are missing values, the page shows `No flights are missing weather values.` and sends no apply request.
2. Review the confirmation count, then select **Fill weather values** to run the backfill or **Cancel** to keep the flights unchanged. The Geosphere Austria service is rate-limited, so the run can stop early.
3. Confirm the dialog closes and the status message shows the updated and skipped counts. When the rate limit stops the run, the message says to retry later for the remaining flights.

## Calendar

Open **Calendar** in the sidebar to review flying days by UTC month. Use **Previous month**, **Next month**, and **Today** to change the displayed month, and the page saves the selected `YYYY-MM` month in the page address. The month grid uses UTC dates; each day with flights shows the total flight count and duration and links to the filtered flight register. The **Flying days** section lists one row for each UTC date and readable airfield group with its flight count and duration. Rows for airfields you cannot read appear as one combined `Hidden airfield` row with no name, ID, link, or coordinates. The page is read-only for every role and shows no create, edit, delete, import, export, charge, retire, correction, or association control.

## Statistics

Open **Statistics** in the sidebar to review aggregated flight activity. The page is read-only for every role, so it shows no create, edit, delete, import, export, charge, retire, correction, or association control and writes no audit entry. Use the **Pilot**, **Model**, **Airfield**, and **Battery** selectors and the inclusive UTC **Takeoff on or after** and **Takeoff on or before** date inputs, then select **Apply** or press Enter; active filters are saved in the page address and **Reset filters** clears them. The seven sections are **Headline totals** (flights, total flight time, average and median duration, and takeoffs and landings), **Flight timeline** (`Flight calendar heatmap`, `Monthly flights`, `Monthly flight hours`), **Duration distribution** (`Flight duration distribution` and the shortest, longest, and percentile durations), **Time patterns** (`Flights by weekday`, `Flights by hour of day`, `Flights by month`), **Rankings** (`Top pilots`, `Top models`, `Top airfields` with the **Rank by** choice `Flights` or `Flight time`), **Battery usage** (average battery packs per flight, total packs used, and the `Batteries` table), and **Year-over-year** (`Yearly totals` and `Monthly totals`). `ADMIN` can read every airfield; when another role cannot read an airfield, its flights still count in every total and appear only in one combined `Hidden airfield` ranking row that shows no name, ID, link, or coordinates. Each chart shows a text legend, an accessible data table, and an empty state when no flight matches, and no value relies on color alone.

## Record maintenance and comments

Open a saved model record. An ADMIN can record maintenance and add a comment to the model.

1. In the model record's **Maintenance history** section, select **Add entry**.
2. Enter the service date and choose whether this is a test entry, then select **Record maintenance**. Confirm the new entry appears in the refreshed maintenance history.
3. In **Comments**, enter a note and select **Add comment**. Confirm the saved comment appears in the activity list after refresh.

Expand a maintenance entry in **Maintenance history** to view its **Attachments**. Use **Download** to save a file; photos show a thumbnail preview. As ADMIN, use **Choose file**, **Kind**, and **Upload attachment** or **Delete attachment** with confirmation to manage files. The same attachment kinds and 64 MiB limit apply.

{{capture:admin-maintenance-form|ADMIN model record context with the maintenance form open and synthetic service date visible before recording.}}

{{capture:admin-comment-form|ADMIN model record context with the comment form open and a synthetic note visible before adding it.}}

{{capture:admin-maintenance-record|ADMIN model record context after refresh showing the saved maintenance entry and comment.}}

## Manage account roles

Use **Users & access** to change an existing member account's role.

1. Select **Users & access** in the sidebar.
2. Find an account in **Member accounts** and use its **ACCESS** selector to choose `ADMIN`, `PILOT`, or `VIEWER`.
3. Confirm the selected role is shown in the refreshed account row.

{{capture:admin-account-role-form|ADMIN Users & access row for the synthetic PILOT account with its role selector ready to change to ADMIN.}}

{{capture:admin-users-access-desktop|ADMIN Users & access workspace with synthetic account rows and the role selector marked.}}

## Edit an account

Use **Users & access** to update an account's display name, username, email address, role, or password. The member list shows each account's name, username, and email address (or **No email**).

1. Select **Users & access** in the sidebar.
2. Find the account in **Member accounts** and select **Edit**.
3. Update the **Name**, **Username**, **Email**, **Role**, or **New password** fields. A username uses 3 to 64 letters, digits, dots, underscores, or hyphens. An email accepts common addresses such as `pilot+club@example.org`; leave it blank for no email. A blank password leaves the current password unchanged; a new password uses 8 to 100 characters and at most 72 UTF-8 bytes.
4. Select **Save changes**. Confirm the refreshed row shows the saved values.
5. To discard an edit, select **Cancel**. No request is sent and focus returns to the **Edit** control.

## Delete an account

Use **Users & access** to delete an account. Pilot profiles, flights, comments, and history are kept; the account's manager assignments are removed.

1. Select **Users & access** in the sidebar.
2. Find the account in **Member accounts** and select **Delete**.
3. Read the confirmation, then select **Delete account** to continue, or **Cancel** to keep the account. Cancel sends no request and returns focus to the **Delete** control.
4. Confirm the account no longer appears in the refreshed member list. If you delete your own account, the application returns you to sign-in.

The last administrator cannot be deleted.

## Assign or remove a pilot manager

Assign a manager when a PILOT account should manage a particular pilot. Choose an eligible member in the visible selector.

1. In **Users & access**, find a pilot under **Manager assignments**.
2. Choose an eligible member in **Add manager**.
3. Select **Assign** beside the member selector.
4. Confirm the refreshed pilot row lists the assigned manager and shows the pilot image or shared placeholder in its circular avatar. It does not show a first-letter monogram. To remove an assignment, select the remove control beside that manager.

{{capture:admin-manager-assignment-form|ADMIN Users & access workspace with a synthetic pilot manager selected before assigning.}}

{{capture:admin-manager-assignments-desktop|ADMIN Users & access workspace with Mara Feldner's fictional pilot manager assignment and pilot image avatar marked.}}

## Transfer flight history

### Export flight history

1. Select **Data transfer** under Administration in the sidebar.
2. Select **CSV** or **XLSX**. For CSV, optionally select **Include UTF-8 BOM**.
3. Select **Export flights** and keep the downloaded file in an appropriate access-controlled location.

The export includes every readable flight across all pages, not only one page, and it does not apply Flights filters. Stable keys identify records, while names are display context. The 15-column CSV and `Flights` worksheet place `takeoffLandingCount` after duration; CSV uses decimal integer text and XLSX uses a numeric cell. The shared count is the same number of takeoffs and landings. An empty event differs from a null event, and spreadsheet formula-like text is safely escaped. These export files do not contain account credentials or attachments.

### Export battery data

1. On **Data transfer**, find the **Battery transfers** section.
2. Choose **SQLite** (the default), **JSON**, **CSV**, or **XLSX**. For CSV, optionally select **Include UTF-8 BOM**.
3. Select **Export batteries**. The download includes every battery, including retired batteries, and every charge across all pages. It applies no battery filters or pagination.

JSON and SQLite keep the complete structured battery metadata and charge history, including ordered cell voltages and optional cell resistances. CSV and XLSX flatten the same data into the ordered 19 columns `batteryKey`, `pilotKeys`, `batteryName`, `cellCount`, `capacity`, `cRating`, `chargeCRating`, `maxDischargeCRating`, `manufacturer`, `batteryType`, `weightGrams`, `cycles`, `purchaseDate`, `status`, `chargeKey`, `chargedAt`, `capacityCharged`, `cellVoltages`, and `cellResistances`; a battery without charges has one row with blank charge columns. Unknown values are blank in CSV/XLSX and null in JSON. CSV protects formula-like text safely, and XLSX stores formula-like text as text. Downloads fail instead of truncating above their documented limits, and they do not contain internal IDs, versions, or account credentials. The browser shows pending, saved, and accessible error states; leaving the page while an export is pending does not start a stale download. Battery transfer files do not include attachments.

### Import battery data

1. On **Data transfer**, find **Battery transfers** and select **Import batteries**.
2. Choose **JSON** or **SQLite**, select a battery data file through the visible file input and file-selection button, and select one or more writable pilots under **Default pilots**. Leave the file format and default selections in place if an error appears.
3. Select **Preview merge**. Review the exact battery and charge create, update, and no-op counts and each incoming battery's name, action, and **Current pilots** cell. No data changes during preview.
4. In the **Current pilots** column of the preview table, optionally choose a per-battery override. The cell keeps the current pilot names or `None` beside an **Override pilots** selector. An override replaces the default pilots for that battery; selected pilots are added to existing associations and never remove them. Changing an override keeps the preview table visible, marks the preview stale, and disables **Import merge**; select **Preview merge** to refresh the preview with the current overrides before importing. Changing the file, format, default pilots, identity, or route clears the preview; a file change also clears override choices.
5. Select **Import merge** to merge by stable key. Existing public IDs and transfer keys are preserved, absent records remain unchanged, and nothing is deleted. The success message shows the authoritative server counts and focus returns to **Import batteries**. **Cancel** closes the draft without starting a request and restores focus.

Administrators may import for any selected pilot and any existing battery. A PILOT must currently manage every selected and currently associated pilot. JSON and SQLite files use the Feature-T32 schemas and the 64 MiB inclusive limit. Use `python3 tools/battery_log_convert.py --input <legacy.db> --output <new.json>` to prepare the legacy `batteries.db` as a version-1 JSON file; the converter writes atomically and never applies changes to FlightLog.

### Import flight history

1. Select **Data transfer** under Administration in the sidebar, then **Import flights**.
2. Leave **Merge** selected for an upsert, or choose **Replace scoped history**.
3. For Replace, select one or more writable pilots and optional inclusive UTC dates. Review the removal warning and exact scope. Choose CSV or XLSX, select a flight history file through the visible file input and file-selection button, and preview the operation.
4. Review the exact create, update, matching-no-op, and removal counts. For Replace, select the separate confirmation checkbox before **Confirm replacement**. **Cancel** dismisses the draft without an import request. A successful import shows the server counts and returns focus to **Import flights** on **Data transfer**.

Administrators may import for any actual pilot. Stable keys identify flights and resources; names are display context only. Both incoming rows and existing matched flights must be inside the confirmed pilot/date scope. The previous 14-column format and an empty count cell in the new format default to `1`; count-only changes are updates. A valid header-only Replace clears that scope. Preview is read-only and commit rechecks current authority and state atomically. Merge and Replace reject overlapping half-open intervals for the same model among incoming rows and flights that remain; Replace excludes flights it removes. Touching endpoints and overlapping flights on different models are valid. An overlap returns `409` without partial writes. Matching flight IDs and pre-existing linked comments and audits are retained. Actual corrections append local actor-attributed audit evidence. Removed flights retain typed historical targets in complete JSON backups and cannot be rebound to a later flight. Flight-import validation and state hashing include each battery's complete sorted pilot association set. Flight-only import does not change battery cycles or other resource collections. Flight import never creates attachments; Merge leaves existing attachments unchanged, and scoped Replace removes attachments for removed flights and keeps attachments for kept flights.

{{capture:admin-flight-import-desktop|ADMIN Data transfer workspace showing exact counts, two selected pilots, inclusive UTC dates, and separate confirmation for a synthetic scoped replacement preview.}}

## Back up or import application data

### Download a complete backup

1. Select **Data transfer** in the sidebar.
2. Read the sensitive-file warning, then select **Download JSON backup**.
3. Keep the downloaded file in an access-controlled location and delete it when it is no longer needed.

The versioned backup contains all supported business data and private history, including stored password hashes, model images, pilot images, and each flight's `takeoffLandingCount`. Older version-1 snapshots that omit the count or provide null default it to `1`; explicit positive counts are preserved by Merge and Replace. Older files that omit `pilotImages` keep existing pilot images on Merge and leave pilots on the placeholder after Replace. Do not send the file to support, share it, or commit it to source control. An administrator can preview and merge or replace a complete version-1 backup. A backup includes no flight or maintenance attachment metadata or bytes.

Battery exports include unknown metadata as null and a sorted `pilotKeys` array of all associated pilots. Older version-1 battery records with only `pilotKey` load as one association, and a record with both or neither property is rejected. Merge and Replace apply complete battery pilot lists and preserve battery histories and lifetime totals. When an older version-1 file omits the four newly added battery metadata fields, Merge preserves those fields on matched batteries; new unmatched Merge and Replace records default them to unknown. Explicit null clears a field. Lifetime totals and recorded charges are restored separately without replaying charges.

{{capture:admin-data-transfer-desktop|ADMIN Data transfer workspace, workspace-only crop of the sensitive JSON backup warning and download action, with application navigation and account identity excluded.}}

### Merge a JSON file

Use a trusted complete version-1 backup. Preview is read-only; it does not change application data.

1. Select **Data transfer**, choose the JSON file through the visible Version-1 backup file input and file-selection button, and leave **Merge** selected.
2. Select **Preview merge** and review the exact create, update, and unchanged counts.
3. Select **Import merge** to apply the validated file, or **Cancel** to dismiss the preview without importing.

Version-1 backups include supported records, associations, image bytes, password hashes, and source history; imported hashes remain unchanged. Merge matches records by stable key, updates matching records, creates new records, preserves records absent from the file, and replaces incoming complete relationship arrays. Use only a trusted file, because backups contain sensitive hashes and private history. The inclusive file limit is 64 MiB. If your own account is changed by a merge, sign in again when prompted. Merge leaves existing attachments unchanged and creates no attachment.

{{capture:admin-json-merge-preview|ADMIN Data transfer workspace with a synthetic version-1 JSON merge preview visible before import.}}

### Replace all application data

Replace is destructive. It replaces all accounts, credentials, records, associations, images, comments, audits, and histories, and invalidates every session including yours. Use only a trusted backup.

1. Select the JSON file and choose **Replace all application data**.
2. Select **Preview replace**. Read the warning and review the exact existing and incoming record counts.
3. If the preview is correct, select the separate confirmation checkbox, then **Confirm replacement**. **Cancel** dismisses the preview without changing data.

Replace requires the restored file to contain all supported collections and a valid ADMIN account. After success, sign in again with an ADMIN account from the restored backup. If validation or the state-bound preview fails, the selected file and mode remain available so you can review or correct the choice.

{{capture:admin-json-replace-preview|ADMIN Data transfer workspace with a synthetic version-1 JSON replace preview and destructive warning visible before confirmation.}}

Backup Merge and Replace validate the complete resulting flight set. Overlapping flights for the same model return `409` and leave the existing records, histories, and unrelated resources unchanged. Replace removes every existing attachment because the backup contains no attachment metadata or bytes.
