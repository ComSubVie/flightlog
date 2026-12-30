# Viewer guide

## Before you begin

Sign in with a `VIEWER` account. Viewers can browse permitted records and use supported comment controls, but cannot create or edit managed records, change model status, or import flight history. Backend authorization remains authoritative.

The profiles shown are fictional, including Mara Feldner, Eva Moser, Sophie Brandt, Martin Koller, Hanna Neumann, and Franziska Hofer. Model names refer to the real [E-flite Apprentice STS 1.5m](https://www.horizonhobby.com/product/apprentice-sts-1.5m-rtf-basic/EFL3700.html) (**Plane**), [HobbyZone AeroScout S 1.1m RTF](https://www.horizonhobby.com/product/aeroscout-s-1.1m-rtf/HBZ3800.html) (**Plane**), [DJI Mini 4 Pro](https://www.dji.com/mini-4-pro) (**Drone**), and [DJI Air 3S](https://www.dji.com/air-3s) (**Drone**) products; no ownership or flying claim is made about any fictional pilot. [Flugfeld der FMG Amstetten](https://fmg-amstetten.at/fluggelaende/) is a real field at approximately `48.10422, 14.82294`. **Fictional guide field near Graz (Austria)** is created at approximately `47.07, 15.44` and edited to `47.071, 15.441`; its city-area coordinates are illustrative, not a real club or site. Neither example implies any pilot affiliation.

The browser walkthrough recreates the same public examples as the bundled development seed through its own UI. It does not load pre-created records. The seed includes Mara Feldner's ready Plane and active **Guide Battery Feldner** (3 cells, 1800 mAh, 35C, purchased `2026-02-01`). It also includes Eva Moser's shared ready Drone and active **Guide Shared Battery Feldner** (3 cells, 2000 mAh, 40C; the seed date is `2026-01-02`). The journey enters seven earlier cycles for Mara's pack and leaves Eva's lifetime count and purchase date unknown. It charges both packs and retires Mara's pack. It also assigns Eva to the shared model. The guide's synthetic PILOT account manages both fictional profiles. Guide-only edits and flight, charge, and maintenance histories belong to the isolated browser journey.

## Browse permitted records and related history

Use the sidebar to open **Pilots**, **Models**, **Airfields**, **Flights**, or **Batteries**. The sidebar also opens **Statistics**, the read-only aggregate flight statistics page, and **Calendar**, the read-only flying-day view with a UTC month grid and flying-day summaries. Open a record to review its permitted details, related flights, maintenance or charge history, comments, and audit history. Flight registers, dashboards, flight details, and related-flight rows show the same shared positive-integer takeoff/landing count. Pilot registers and pilot detail pages show each pilot's image or shared placeholder in the same positions and sizes as model images. Viewers can see pilot images but have no upload, replace, or remove controls. Battery registers and detail pages show every associated pilot name and the shared charge history; viewers cannot edit, charge, retire, or change battery-pilot associations and see no association controls. Battery registers also show a **HEALTH** column after **LIFETIME CYCLES**. It shows `Unknown` when no score exists, or an aligned status badge, score, and trend icon whose accessible name is `Trend: Improving`, `Trend: Declining`, `Trend: Stable`, or `Trend: Unknown` when the trend is not known. Viewers can open a battery record to read its **Health** summary cell and the read-only **Battery health** charts, including the per-battery **Health score over time** chart and its data table, without changing any record. Viewers can also open **Health** on the Batteries page to compare the filtered battery set in the all-battery charts, including the all-battery **Health score over time** chart. Pilot and model registers also show the new flight metric columns and **Sort by** and **Sort direction** controls with sortable headers, and pilot and model records show the read-only **Flight statistics** sections with the **Open in Statistics** link. On flight records and expanded maintenance entries, the **Attachments** section lists photos, videos, and telemetry files; viewers can use **Download** to save a file and photos show a thumbnail preview, but see no upload or delete controls.

{{capture:viewer-pilots-register-desktop|VIEWER Pilots workspace showing fictional Mara Feldner's permitted profile and image in its register.}}

{{capture:viewer-pilot-record-desktop|Full VIEWER application viewport with fictional Mara Feldner's permitted details and pilot image marked.}}

{{capture:viewer-model-register-desktop|VIEWER Models workspace showing the E-flite and HobbyZone Plane examples plus a DJI Drone, without a create control.}}

{{capture:viewer-model-record-desktop|VIEWER model workspace showing the DJI Mini 4 Pro Drone without edit or status-management controls.}}

Airfield registers and detail maps are read-only for VIEWERs. Viewers can read public airfields, but cannot create or edit airfields or use the creator-coordinate picker. Eligible ADMIN and PILOT creators can use the coordinate picker. Use **List** or **Map** to browse the public airfields; the map covers the complete collection, and exact coordinates remain available for locations outside imagery coverage. OpenStreetMap receives the viewed tile area; a tile failure does not remove the list or stored coordinates.

{{capture:viewer-airfields-register-desktop|VIEWER Airfields workspace showing read-only guide fields without an Add Airfield control.}}

{{capture:viewer-airfield-record-desktop|Full VIEWER application viewport with the fictional Graz-area example and its saved coordinates marked.}}

{{capture:viewer-flights-register-desktop|VIEWER Flights workspace showing a synthetic recorded flight in its register.}}

{{capture:viewer-flight-record-desktop|VIEWER flight workspace showing its permitted details, comments, and audit history.}}

{{capture:viewer-batteries-register-desktop|VIEWER Batteries workspace showing a synthetic battery and its status in the register.}}

{{capture:viewer-battery-record-desktop|VIEWER battery record context showing the battery details, health summary and charts, and permitted charge history.}}

### Statistics

Open **Statistics** in the sidebar to review aggregated flight activity. The page is read-only for every role, so viewers see no create, edit, delete, import, export, charge, retire, correction, or association controls. Use the **Pilot**, **Model**, **Airfield**, and **Battery** selectors and the inclusive UTC **Takeoff on or after** and **Takeoff on or before** date inputs, then select **Apply** or press Enter; active filters are saved in the page address and **Reset filters** clears them. The seven sections are **Headline totals** (flights, total flight time, average and median duration, and takeoffs and landings), **Flight timeline** (`Flight calendar heatmap`, `Monthly flights`, `Monthly flight hours`), **Duration distribution** (`Flight duration distribution` and the shortest, longest, and percentile durations), **Time patterns** (`Flights by weekday`, `Flights by hour of day`, `Flights by month`), **Rankings** (`Top pilots`, `Top models`, `Top airfields` with the **Rank by** choice `Flights` or `Flight time`), **Battery usage** (average battery packs per flight, total packs used, and the `Batteries` table), and **Year-over-year** (`Yearly totals` and `Monthly totals`). Viewers receive the same statistics as other roles, except that private airfields they cannot read still count in every total and appear only in one combined `Hidden airfield` ranking row with no name, ID, link, or coordinates. Each chart shows a text legend, an accessible data table, and an empty state when no flight matches.

Use **Back to ...** on a record to return to its register. Management controls are not available in viewer record views: viewers cannot create or edit managed records, change model status, change pilot images, or import flight history. Users & access is not shown in the sidebar, and direct navigation to `/users` returns to the non-admin view.

## Export flight history

Open **Data transfer** under Administration in the sidebar. Select **CSV** or **XLSX**; **Include UTF-8 BOM** applies only to CSV. Select **Export flights** to save every readable flight across all pages. The control applies no Flights filters. The export-controls image shows the format before download, and the browser verifies the actual saved file.

{{capture:viewer-flight-export-controls|VIEWER Data transfer workspace showing the selected export format before download.}}

Flight details display the shared takeoff/landing count without a control to change it, and CSV/XLSX exports include the count. CSV stores it as decimal integer text and XLSX as a numeric cell. Older 14-column flight histories and empty count cells default to `1` on import. The count represents the same number of takeoffs and landings; special landings such as crashes belong in the event/comment, not another count. Flight-history export files do not include attachment metadata or bytes.

Every authenticated viewer also sees **Battery transfers** on **Data transfer**. Choose **SQLite** (the default), **JSON**, **CSV**, or **XLSX**; **Include UTF-8 BOM** appears only for CSV and starts off. Select **Export batteries** to download every battery, including retired batteries, and its complete charge history across all pages without filters. CSV and XLSX flatten the data into 19 ordered columns and protect formula-like text; JSON and SQLite keep the complete structured data. Downloads show pending, saved, and error states and fail instead of truncating above their documented limits. Battery transfers exclude attachments.

The Data transfer workspace does not show **Import batteries** to VIEWER accounts. Battery import is available only to ADMIN and authorized PILOT users, and direct battery import calls from VIEWER accounts are rejected. Viewers can export battery data but cannot preview or import batteries or charges.

The Data transfer workspace does not show **Import flights** to VIEWER accounts. Import is available only to ADMIN and authorized PILOT users. Merge is the default for those roles; Replace requires an explicitly selected pilot/date scope and separate destructive confirmation. Viewers cannot import flight history, and the complete JSON backup controls are not shown to viewers.

## Add a supported comment

On a record with a **Comments** panel, enter a note and select **Add comment**. The form is shown before submission; after the successful save and reload, the comment remains on the record. Comments are append-only, and viewers have no comment edit or delete controls.

{{capture:viewer-comment-form|VIEWER supported model comment form with the synthetic note and Add comment control before submission.}}

{{capture:viewer-comment-record|VIEWER model comment row showing the synthetic note's text, author, and timestamp after reloading the record.}}
