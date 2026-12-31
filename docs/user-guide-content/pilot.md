# Pilot guide

## Before you begin

Sign in with a `PILOT` account. An administrator must assign you as a manager of a pilot profile before you can create or edit that profile's related records. You can read all flights. Access to other records depends on your role and the profiles you manage.

The profiles in these examples are fictional, including Mara Feldner, Eva Moser, Sophie Brandt, Martin Koller, Hanna Neumann, and Franziska Hofer. Model records use the real [E-flite Apprentice STS 1.5m](https://www.horizonhobby.com/product/apprentice-sts-1.5m-rtf-basic/EFL3700.html) (**Plane**), [HobbyZone AeroScout S 1.1m RTF](https://www.horizonhobby.com/product/aeroscout-s-1.1m-rtf/HBZ3800.html) (**Plane**), [DJI Mini 4 Pro](https://www.dji.com/mini-4-pro) (**Drone**), and [DJI Air 3S](https://www.dji.com/air-3s) (**Drone**) product names; this does not claim that any fictional pilot owns or flies these models. [Flugfeld der FMG Amstetten](https://fmg-amstetten.at/fluggelaende/) is a real field at approximately `48.10422, 14.82294`. **Fictional guide field near Graz (Austria)** is created at approximately `47.07, 15.44` and edited to `47.071, 15.441`; its city-area coordinates are illustrative, not a real club or site. Neither example implies any pilot affiliation.

The browser walkthrough recreates the same public examples as the bundled development seed through its own UI, rather than loading pre-created records: Mara Feldner's ready Plane and active **Guide Battery Feldner** (3 cells, 1800 mAh, 35C, purchased `2026-02-01`), and Eva Moser's shared ready Drone and active **Guide Shared Battery Feldner** (3 cells, 2000 mAh, 40C; the seed date is `2026-01-02`). The journey enters seven earlier cycles for Mara's pack and leaves Eva's lifetime count and purchase date unknown, then charges both and retires Mara's pack. Both fictional profiles are managed by the guide's synthetic PILOT account. Guide-only edits and flight, charge, and maintenance histories belong to the isolated browser journey.

## Edit a managed pilot profile

Open **Pilots**, find the profile an administrator assigned to you, and open its record. Select the **Edit details** icon in the pilot header to open the **Edit pilot** dialog. Change a permitted field and optionally select a JPEG or PNG image up to 5 MiB. Check the preview, then select **Save changes**. To remove a custom image and restore the shared placeholder, select **Remove custom image**. If an image upload fails, the dialog stays open with the saved details and an error. After a successful save and refresh, the dialog closes, focus returns to the **Edit details** icon, and the record displays the updated registration and its image or placeholder. The **Pilots** register shows the new flight metric columns and sorting controls, and the pilot record shows the read-only **Flight statistics** section with an **Open in Statistics** link.

{{capture:pilot-profile-edit-form|PILOT managed pilot profile workspace with the Edit pilot dialog, synthetic registration, and image control before submission.}}

{{capture:pilot-profile-record-desktop|Full PILOT application viewport with fictional Mara Feldner's saved profile details and pilot image marked.}}

## Create and manage a model

Open **Models** and select **Add Model**. Choose a pilot you manage, enter the model name and required type, and save. A model always needs an initial pilot association. You may set independent inclusive battery-guide limits for cells, capacity in mAh, and combined weight in grams; a blank bound means no limit.

{{capture:pilot-model-create-form|PILOT Models workspace with the real create form, managed pilot, model name, and type before submission.}}

The saved model appears in **Models**. Open it and select the **Edit details** icon to open the **Edit model** dialog. Update permitted fields, select **Save changes**, and confirm the dialog closes and the refreshed record shows the change. Use the visible status control to choose a model status; every status transition is allowed. A PILOT cannot change the model's pilot associations. The **Models** register shows the new flight metric columns and sorting controls, and the model record shows the read-only **Flight statistics** section with an **Open in Statistics** link.

{{capture:pilot-model-edit-form|PILOT model detail workspace with the Edit model dialog and synthetic model values before saving.}}

{{capture:pilot-model-register-desktop|PILOT Models workspace showing Mara Feldner's E-flite Plane and DJI Drone examples and the Add Model control.}}

{{capture:pilot-model-record-desktop|PILOT model workspace showing the DJI Mini 4 Pro Drone's saved details, status, and permitted management controls.}}

## Add a battery and record a charge

Open **Batteries**, select **Add Battery**, choose an initial pilot you manage, and enter the pack's name, cell count and capacity. A battery can belong to one or more pilots and keeps one shared metadata, charge-history, and lifetime-count record for every associated pilot. You can edit, charge, or retire a shared battery when you manage any associated pilot, but only an administrator can change pilot associations. Battery **Edit details** changes fields only and has no pilot selector. Manufacturer, battery type, weight, purchase date, lifetime cycles and each C-rating are optional; blank means unknown, not zero. Put a single known discharge rating in **Continuous discharge (C)**; leave **Maximum discharge (C)** blank unless independently known. **Charge rating (C)** is separate. Enter an earlier lifetime count if known; it can include untracked charges. Save and open the battery record.

{{capture:pilot-battery-create-form|PILOT Batteries workspace showing the synthetic pilot and real battery creation form before submission.}}

On the battery record, select **Record charge**. Enter the charged-at time, capacity charged, and a pre-charge voltage for every cell. Resistance is optional: leave every cell blank or provide a positive milliohm (mΩ) value for each cell. Select **Save charge** and verify the refreshed record shows the charge and cell readings. Recorded charge entries increase separately from lifetime cycles: a known lifetime total shows one additional cycle, while an unknown total stays unknown.

{{capture:pilot-battery-charge-form|PILOT battery charge-history workspace showing synthetic capacity and per-cell voltage and resistance controls before saving.}}

The refreshed battery record shows all associated pilot names, the saved charge, and separate counts. A retired battery remains visible in history but cannot be charged or selected for a flight; the example record below shows its saved charge after retirement. Pilot managers see shared batteries for every managed pilot but have no pilot-association controls.

After you record charges, the **Batteries** register shows a **HEALTH** column after **LIFETIME CYCLES**. It shows `Unknown` before the first scored charge. After one scored charge it shows the status badge and score with the trend icon named `Trend: Unknown`; after more scored charges it also shows the improving, declining, or stable trend icon. Open the battery record to see its **Health** summary cell and the read-only **Battery health** charts, including the per-battery **Health score over time** chart and data table for its complete charge history. Open **Health** on the Batteries page to compare the filtered battery set in the all-battery charts.

Administrators can back up batteries with complete version-1 JSON, including a sorted `pilotKeys` array for every associated pilot. Older version-1 records with only `pilotKey` load as one association; a record with both or neither property is rejected. Older version-1 files that omit the new metadata preserve it on matched Merge records and default it to unknown for unmatched Merge and Replace records; explicit null clears it. Restoring charges does not recalculate lifetime cycles.

{{capture:pilot-batteries-register-desktop|PILOT Batteries workspace showing the retired synthetic battery, its status, and cycle count.}}

{{capture:pilot-battery-record-desktop|PILOT battery record context showing the battery details, health summary and charts, saved charge history, and retired state without a charge action.}}

## Record and correct a flight

After you have a managed pilot, model, charged battery, and a shared airfield, open **Flights** and select **Add Flight**. Choose the pilot, an associated model, and an airfield; battery selection is optional, and any selected pack must be active and associated with that pilot. Shared batteries appear for every pilot associated with them. For two or more packs, choose Series or Parallel: Series adds cell counts and uses the lowest capacity, while Parallel requires matching cell counts and adds capacity. Combined weight is only evaluated when every selected weight is known.

The shared **Takeoffs and landings** count is a positive integer that starts at `1`; both takeoff and landing use this one count. Enter the takeoff time, duration, optional context fields, and optional event, then save. Optional context fields are **Purpose**, **Weather**, **Temperature (°C)**, **Wind speed (km/h)**, **Wind gust (km/h)**, **Wind direction (°)**, **Air pressure (hPa)**, **Humidity (%)**, **Sun duration (seconds)**, **Weather category**, **Energy used (Wh)**, **Fuel used (ml)**, and **Motor run time (seconds)**; blank fields record no value. The flight form can request a weather suggestion for the selected airfield and takeoff time with **Use weather suggestion**, and you may overwrite any suggested values before saving. Confirm the flight appears in the refreshed register with the count and open the record to check its details.

In the Add Flight form, **Copy last flight** fills the form from the latest flight for the selected pilot. On a flight you may manage, **Copy flight** opens a prefilled Add Flight form from that flight. Review the draft and select **Save flight** to save the new flight.

On a flight record, the **Attachments** section lists its photos, videos, and telemetry files, and every authenticated role can use **Download** to save a file, while photos show a thumbnail preview. If you manage the flight's actual pilot, use **Choose file**, **Kind**, and **Upload attachment** to add a file, or **Delete attachment** and the confirmation to remove one. Files can be up to 64 MiB: **Photo** accepts JPEG or PNG, **Video** accepts MP4 or WebM, and **Telemetry** accepts text, CSV, JSON, GPX XML, ZIP, or octet-stream.

{{capture:pilot-flight-create-form|PILOT Flights workspace with the real flight form, selected synthetic records, and default takeoff and landing count of one.}}

{{capture:pilot-flights-register-desktop|PILOT Flights workspace showing Mara Feldner's saved flight with the DJI Mini 4 Pro Drone.}}

On a flight you may manage, select the **Edit details** icon to open the **Edit flight** dialog and correct its takeoff time, duration, shared takeoff/landing count, event, or optional context fields. The dialog loads the saved values; select **Save changes** and confirm the dialog closes, the refreshed flight record and count show the correction, and focus returns to the **Edit details** icon. A flight is logged after landing; describe a crash or other special landing in its event/comment rather than a separate count.

On a flight you manage, an eligible caller can select **Delete flight**, confirm the deletion, and return to the refreshed Flights register.

{{capture:pilot-flight-correction-form|PILOT flight detail workspace showing the Edit flight dialog and saved flight values before submission.}}

{{capture:pilot-flight-record-desktop|PILOT flight detail workspace showing the refreshed saved flight and corrected shared takeoff and landing count.}}

One model cannot have overlapping flight intervals across pilots or airfields; different models may fly at the same time. Flight intervals are half-open, so endpoint-adjacent intervals are valid. The UI retains the draft when the server rejects an overlap and shows the error; change the time or model before retrying.

## Record maintenance and comments

Open a managed model record and select **Add entry**. Enter the service date, choose whether this is a test entry, then select **Record maintenance**. Confirm the refreshed model shows the maintenance entry.

{{capture:pilot-maintenance-form|PILOT model detail heading with the model name and the real maintenance form with the synthetic service date before submission.}}

In the model's **Comments** panel, enter a note and select **Add comment**. The saved comment appears on the record and remains after reload; comments are append-only.

{{capture:pilot-comment-form|PILOT model comment form with the synthetic note and Add comment control before submission.}}

Expand **Notes & audit** for the maintenance entry, enter a maintenance note, and select **Add**. Confirm the note appears in the refreshed history.

Expand a maintenance entry to view its **Attachments**. Use **Download** to save a file; photos show a thumbnail preview. If you manage a pilot associated with the model, use **Choose file**, **Kind**, and **Upload attachment** or **Delete attachment** with confirmation to manage files. The same attachment kinds and 64 MiB limit apply.

{{capture:pilot-maintenance-note-form|PILOT maintenance history workspace with the real maintenance-note form and synthetic note before submission.}}

{{capture:pilot-maintenance-record-desktop|PILOT model workspace showing the saved maintenance entry, its note, and persisted synthetic comment.}}

## Browse shared airfields

Select **Airfields** and use **List** or **Map** to browse the locations available to you. You can read public airfields. You can read a private airfield only if you currently manage its owner profile or if it was explicitly shared with a profile you manage. The list retains pagination; Map includes the complete collection, and its location list keeps duplicate names and coincident markers separately selectable by record. Open a location to see its read-only map and exact stored coordinates. Valid polar coordinates outside imagery coverage remain listed with their exact values and are identified on the detail page. You can create an airfield only for an owner profile you currently manage. New airfields are private by default. You can edit an airfield or change who can see it only while you manage its owner profile. Eligible ADMIN and PILOT creators can use the coordinate picker. Map imagery is requested from OpenStreetMap, which learns the viewed tile area; if tiles fail, the list and exact coordinates remain available.

{{capture:pilot-airfields-register-desktop|PILOT Airfields workspace showing the enabled Add Airfield control and guide fields available to the session.}}

### Calendar

Open **Calendar** in the sidebar to review flying days by UTC month. Use **Previous month**, **Next month**, and **Today** to change the displayed month, and the page saves the selected `YYYY-MM` month in the page address. The month grid uses UTC dates; each day with flights shows the total flight count and duration and links to the filtered flight register. The **Flying days** section lists one row for each UTC date and readable airfield group with its flight count and duration. Airfields you cannot read appear only as one combined `Hidden airfield` row with no name, ID, link, or coordinates. The page is read-only for every role and shows no create, edit, delete, import, export, charge, retire, correction, or association control.

### Statistics

Open **Statistics** in the sidebar to review the same aggregated flight activity that administrators see. The page is read-only for every role, with no create, edit, delete, import, export, charge, retire, correction, or association controls. Use the **Pilot**, **Model**, **Airfield**, and **Battery** selectors and the inclusive UTC **Takeoff on or after** and **Takeoff on or before** date inputs, then select **Apply** or press Enter; active filters are saved in the page address and **Reset filters** clears them. The seven sections are **Headline totals**, **Flight timeline** (`Flight calendar heatmap`, `Monthly flights`, `Monthly flight hours`), **Duration distribution** (`Flight duration distribution` and the shortest, longest, and percentile durations), **Time patterns** (`Flights by weekday`, `Flights by hour of day`, `Flights by month`), **Rankings** (`Top pilots`, `Top models`, `Top airfields` with the **Rank by** choice `Flights` or `Flight time`), **Battery usage**, and **Year-over-year**. Private airfields you cannot read still count in every total, and their flights appear only in one combined `Hidden airfield` ranking row with no name, ID, link, or coordinates. Each chart shows a text legend, an accessible data table, and an empty state when no flight matches.

## Export flight history

Open **Data transfer** under Administration in the sidebar. Choose **CSV** or **XLSX**; for CSV, optionally select **Include UTF-8 BOM**. Select **Export flights** to save every readable flight across all pages. The control applies no Flights filters. The export-controls image shows the format before the download; the browser verifies the actual saved file.

{{capture:pilot-flight-export-controls|PILOT Data transfer workspace showing the selected export format before download.}}

CSV/XLSX exports include the count: CSV stores the shared takeoff/landing count as decimal integer text and XLSX as a numeric cell. Older 14-column flight histories and empty count cells default to `1` on import. A count-only difference is an update. Use stable keys to identify records; names are display context only. Exports do not include account credentials or attachments.

The **Battery transfers** section on the same page exports every battery and charge. Choose **SQLite** (the default), **JSON**, **CSV**, or **XLSX**; **Include UTF-8 BOM** appears only for CSV and starts off. Select **Export batteries** to download all batteries, including retired batteries, and their complete charge histories without filters or pagination. CSV and XLSX flatten the data into 19 ordered columns, use blank cells for unknown values, and protect formula-like text safely; JSON and SQLite keep the complete structured data. Downloads report pending, saved, and error states and fail instead of truncating above their limits. Battery transfer files do not include attachments.

## Import battery data

On **Data transfer** under Administration, select **Import batteries** in the **Battery transfers** section. Choose **JSON** or **SQLite**, select the file through the visible file input and file-selection button, and choose one or more writable pilots under **Default pilots** from the selector that loads every pilot page. Only unambiguous pilots you currently manage are enabled. Select **Preview merge** to see exact battery and charge create, update, and no-op counts plus each incoming battery's name, action, and **Current pilots** cell. No data changes during preview.

You may choose a per-battery override in the **Current pilots** column of a preview table row; the cell shows the existing pilot names or `None` beside the **Override pilots** selector. An override replaces the default pilots for that battery. Selected pilots are added to existing battery associations and never remove existing associations. Changing an override keeps the preview table visible, marks the preview stale, and disables **Import merge**; select **Preview merge** to refresh the preview before importing. Changing the file, format, default pilots, identity, or route clears the preview; a file change also clears override choices. Select **Import merge** to commit by stable key, keep public IDs and absent records unchanged, and never delete batteries or charges. The success message shows authoritative server counts and returns focus to **Import batteries**; **Cancel** closes the draft without starting a request and restores focus. A PILOT may import only for currently managed selected pilots and batteries whose existing associations are all managed. **VIEWER** accounts see no import controls.

## Import flight history

Flight transfers follow daily recording and maintenance tasks. On **Data transfer** under Administration, select **Import flights**. **Merge** is selected by default; it upserts matching flight keys and retains records absent from the file. The flight history file input shows a visible control surface and a separate file-selection button. **Replace scoped history** requires selecting one or more writable pilots and optional inclusive UTC dates, reviewing the exact scope and removal warning, then separately confirming replacement. **Cancel** dismisses the preview without an import request.

You may select only pilots you currently manage and must currently manage every affected old and new actual pilot. Incoming rows and existing matched flights must both fit the selected pilot/date scope; a header-only Replace clears only that scope. Preview is read-only, reports exact create, update, matching-no-op, and removal counts, and commit rechecks permissions and state atomically. The same-model overlap rules apply to imported flights as well as UI-created or corrected flights; both Merge and Replace return `409` without partial changes for an overlap. A Replace does not conflict with flights it removes. Matching IDs and linked histories are retained; removed flight targets remain typed in JSON backups. Flight-only import never changes cycles or other resources. Flight import never creates attachments; Merge leaves existing attachments unchanged, and Replace removes attachments for removed flights and keeps attachments for kept flights. A successful import shows the server counts and returns focus to **Import flights** on **Data transfer**.

{{capture:pilot-flight-import-desktop|PILOT Data transfer workspace showing exact counts, two currently managed pilots, inclusive UTC dates, and a separate confirmation for a synthetic scoped replacement preview.}}
