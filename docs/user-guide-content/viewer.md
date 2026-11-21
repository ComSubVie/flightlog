# Viewer guide

## Before you begin

Sign in with a `VIEWER` account. Viewers can browse permitted records and use supported comment controls, but cannot create or edit managed records, change model status, or use administrator access.

The profiles shown are fictional, including Mara Feldner, Eva Moser, Sophie Brandt, Martin Koller, Hanna Neumann, and Franziska Hofer. Model names refer to the real [E-flite Apprentice STS 1.5m](https://www.horizonhobby.com/product/apprentice-sts-1.5m-rtf-basic/EFL3700.html) (**Plane**), [HobbyZone AeroScout S 1.1m RTF](https://www.horizonhobby.com/product/aeroscout-s-1.1m-rtf/HBZ3800.html) (**Plane**), [DJI Mini 4 Pro](https://www.dji.com/mini-4-pro) (**Drone**), and [DJI Air 3S](https://www.dji.com/air-3s) (**Drone**) products; no ownership or flying claim is made about any fictional pilot. [Flugfeld der FMG Amstetten](https://fmg-amstetten.at/fluggelaende/) is a real field at approximately `48.10422, 14.82294`. **Fictional guide field near Graz (Austria)** is created at approximately `47.07, 15.44` and edited to `47.071, 15.441`; its city-area coordinates are illustrative, not a real club or site. Neither example implies any pilot affiliation.

The browser walkthrough recreates the same public examples as the bundled development seed through its own UI, rather than loading pre-created records: Mara Feldner's ready Plane and active **Guide Battery Feldner** (3 cells, 1800 mAh, 35C, purchased `2026-02-01`), and Eva Moser's shared ready Drone and active **Guide Shared Battery Feldner** (3 cells, 2000 mAh, 40C, purchased `2026-01-02`). The batteries start at zero cycles; the isolated journey assigns Eva to the shared model and later charges and retires its own copy of Mara's battery. Both fictional profiles are managed by the guide's synthetic PILOT account. Guide-only edits and flight, charge, and maintenance histories belong to the isolated browser journey.

## Browse permitted records and return to registers

1. Use the sidebar to open **Pilots**, **Models**, **Airfields**, **Flights**, or **Batteries**.
2. Open a synthetic record to see its details and the related histories, comments, and audit history available for that entity. Flight registers, the dashboard, flight details, and related-flight rows show the same number of takeoffs and landings.
3. Use the visible **Back to ...** control on a record to return to its register.

Airfield registers and detail maps are read-only for VIEWER. Use **List** or **Map** to browse the shared airfields; the map covers the complete collection, and exact coordinates remain available for locations outside imagery coverage. ADMIN-only airfield creation and the coordinate picker are not available to VIEWER. External map imagery reveals the viewed tile area to OpenStreetMap; a tile failure does not remove the list or stored coordinates.

Management controls are not available in the viewer's record views. Users & access is not shown in the sidebar, and direct navigation to `/users` returns to the non-admin view.

## Export flight history

1. Select **Flights** and apply any pilot, model, airfield, battery, or UTC date filters.
2. Choose **CSV** or **XLSX**. The optional **Include UTF-8 BOM** setting applies only to CSV.
3. Select **Export flights** to save all matching flights you can read; the current filters and page remain selected.

Stable keys identify flights and related resources; names are display context. The 15-column CSV and `Flights` worksheet include `takeoffLandingCount` after duration as decimal integer text and a numeric XLSX cell. The previous 14-column import schema and empty count cells default to `1`; the shared columns distinguish a null event from an empty event. Exports do not contain account credentials.

The Flights register does not show **Import flights** to VIEWER accounts. Import is available to `ADMIN` and authorized `PILOT` users; Merge is the default, and Replace requires an explicitly selected pilot/date scope and separate destructive confirmation. Backend authorization remains authoritative.

### Pilots

{{capture:viewer-pilots-register-desktop|Viewer Pilots workspace showing fictional Mara Feldner's permitted profile in its register.}}

{{capture:viewer-pilot-record-desktop|Full VIEWER application viewport with fictional Mara Feldner's permitted details marked.}}

### Models

{{capture:viewer-model-register-desktop|Viewer Models workspace showing the E-flite and HobbyZone Plane examples plus a DJI Drone, without a create control.}}

{{capture:viewer-model-record-desktop|Viewer model workspace showing the DJI Mini 4 Pro Drone without edit or status-management controls.}}

### Airfields

{{capture:viewer-airfields-register-desktop|Shared read-only Airfields workspace captured in the VIEWER session, showing the real Amstetten field and the fictional Graz-area example.}}

{{capture:viewer-airfield-record-desktop|Full VIEWER application viewport with the fictional Graz-area example and its saved coordinates marked.}}

### Flights

{{capture:viewer-flights-register-desktop|Viewer Flights workspace showing a synthetic recorded flight in its register.}}

{{capture:viewer-flight-record-desktop|Viewer flight workspace showing its permitted details, comments, and audit history.}}

### Batteries

{{capture:viewer-batteries-register-desktop|Viewer Batteries workspace showing a synthetic battery and its status in the register.}}

{{capture:viewer-battery-record-desktop|Viewer battery workspace showing its permitted charge and audit history without management controls.}}

## Add a supported comment

1. Open a record for which the **Comments** panel is available.
2. Enter a note in **Add a note**.
3. Select **Add comment**.

The comment appears with the record and remains after reload. Comments are append-only; viewers do not receive comment edit or delete controls.
