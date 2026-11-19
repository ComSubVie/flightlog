# FlightLog - Frontend Specification

This document defines the Vue application behavior. Shared product behavior lives in `docs/SPEC.md`; API details and the generated contract live in `backend/SPEC.md` and `contracts/openapi.yaml`.

## 1. Application

The frontend is a Vue 3 application using Vite, TypeScript, and Tailwind CSS. It communicates with the backend through `/api` and must not duplicate backend authorization decisions. API request and response types come from the tracked generated declarations derived from `contracts/openapi.yaml`; do not maintain a second handwritten copy of the same API shape.

## 2. Navigation and Screens

Provide authenticated views for:

- Dashboard with flight, model, and battery summaries.
- Paginated pilots and pilot detail views, including assigned managers.
- Paginated models with all associated pilot names, type, image, status, optional battery compatibility guide, flight history, and maintenance history. A model is one shared record for one or more pilots; model detail provides an accessible administrator-only association editor, while pilot details show every associated model.
- Paginated airfields with coordinates and flight history.
- Paginated flights with filters for pilot, model, airfield, battery, and date range, showing each flight's model image.
- A paginated `/flights` register with accessible authenticated CSV/XLSX export controls and CSV-only optional UTF-8 BOM.
- Paginated batteries with cycle count, optional known weight in grams, flight usage, and charge history, showing any recorded per-cell resistance beside its matching cell in milliohms (mΩ). Unknown weight is labeled unknown, never as zero.
- Charge-entry form with charged capacity, one required pre-charge voltage input per battery cell, and optional resistance inputs that are either all blank or positive for every cell.
- Maintenance-entry and administrator correction views.
- Audit history views for visible entities.
- Comment lists and append-only comment forms on supported entities.
- Administrator views for users, roles, and pilot-manager assignments.
- An administrator-only `/data-transfer` view with a complete version-1 JSON backup download and preview/import workflows for both version-1 backups and legacy seed files. Warn that downloaded backups contain sensitive stored password hashes and private history. Merge is selected by default; expose an explicit Replace choice with clear destructive and reauthentication warnings.

Authentication provides registration, login, JWT handling, logout, and session-expiry behavior.

Registration and login measure password length in UTF-8 bytes and prevent submission above 72 bytes with an accessible password-field error. Registration retains its nonblank, 8-character minimum, and 100-character maximum; login retains its existing minimum and nonblank behavior. Multibyte passwords within the byte limit are accepted.

## 3. Permissions in the UI

- `ADMIN` sees all management and correction actions.
- `PILOT` sees all data but only edit/create controls for pilots they manage and related records.
- `VIEWER` sees read-only data and comment controls.
- Only `ADMIN` sees the data-transfer navigation and view; direct API authorization remains enforced by the backend.
- Hidden controls must not be treated as security; the backend remains authoritative.

## 4. Interaction Requirements

Every list supports pagination and clearly exposes loading, empty, error, and retry states. Forms show field-level validation and server errors without losing valid user input. Errors use the server's documented error response unchanged; display applicable request failures without presenting a failed request as an empty or successful result.

The UI must make the following behavior clear:

- Battery selection when recording a flight is optional; when selected, batteries must be active and assigned to that flight's pilot.
- Model create/edit forms expose each independently optional, inclusive battery guide bound; cell bounds are positive 32-bit integers from 1 through 2,147,483,647, capacity is at least 0.01 mAh, and weight bounds are positive decimals. Model details summarize the shared guide. Battery create/edit forms accept optional positive weight in grams. Blank weight is unknown, and blank guide bounds mean no limit.
- Flight battery assembly exposes Series and Parallel mode. Series adds cell counts and uses the lowest capacity; Parallel requires equal cell counts and adds capacities. Combined weight is shown only when every selected weight is known; otherwise show an explicit unknown-weight explanation and never compare a partial sum.
- The default flight battery selector filters only definite upper-bound and parallel cell-count mismatches, leaving below-minimum combinations available for assembly. A keyboard-accessible Show all control reveals and marks incompatible eligible batteries and allows a warned save. It never includes retired/foreign-pilot batteries or bypasses authorization/model associations. Selected batteries remain visible when the mode, model, or Show all setting changes.
- Show effective cells, capacity, total or unknown weight, mode, and compatible/incomplete/incompatible/unknown explanations. A multi-battery flight requires an explicit UI mode; no selection and one battery do not. Unknown weight alone never blocks save. Historical flights show their persisted mode or an unspecified legacy state.
- Flight recording does not increase battery cycles.
- **Export flights** is available to every authenticated role. The format chooser offers CSV and XLSX, and the CSV BOM option defaults off. Export uses the active pilot, model, airfield, battery, UTC date, and page state without changing the register; the server includes every matching readable flight. Keep navigation available while an export is pending, show its loading and error states accessibly, and ignore stale completion after route navigation. Downloaded files use stable keys for identity and names only as context.
- **Import flights** is available on `/flights` only to `ADMIN` and `PILOT`; `VIEWER` retains export only. Default to Merge and offer explicitly confirmed Replace with selected writable pilots, optional inclusive UTC date bounds, explicit scope/counts, and a scoped-history removal warning. Load every pilot selector page, expose only unambiguous enabled name/context choices, and never display internal stable keys. Replace requires at least one selected actual pilot; commit requires a separate destructive confirmation. Preview shows exact create/update/matching-no-op/removal counts and makes no writes. Prevent duplicate requests, invalidate the preview on file, format, mode, scope, identity, or route changes, and ignore late responses after reselection or away-and-back navigation. Preserve valid choices after errors. Keep navigation available. Successful commit refreshes authoritative flights and metadata while preserving usable filter/page state, reports counts, and restores focus. Keyboard Cancel discards the draft, starts no request after prerequisite reads settle, and restores focus to its invoker. Backend authorization remains authoritative.
- A charge records capacity and a voltage for every cell; resistance is optional, but when supplied there is one positive milliohm (mΩ) value per cell in cell order, shown beside its matching cell in charge history. Each successful charge increases cycles once.
- Retired batteries cannot be selected for flights or charges.
- Model status can be changed to any status.
- The data-transfer view keeps backup export separate from JSON import. It previews and merges or replaces complete version-1 backups and legacy seed files. File and mode changes invalidate preview; counts are exact and preview makes no writes. Replace shows the exact existing/incoming counts for all collections, separately requires destructive confirmation at commit, and never downgrades to Merge. Prevent duplicate requests, ignore stale responses after file/mode/identity change or navigation, preserve the file and other choices after errors, and provide accessible loading, error, success, and cancel states. Cancel does not start an import request and restores focus to the preview control. Merge success shows authoritative server counts and restores focus; Replace invalidates all old sessions, clears the current session, and directs the administrator to sign in again using a restored account.
- Model creation requires one initial pilot. Updating model fields and changing type never changes pilot associations. Administrators can edit the complete association list; cancel makes no mutation and restores focus to the invoking control. Pilot managers may use shared models associated with any pilot they manage but cannot edit associations.
- Flight model selection includes all models associated with the selected actual pilot, including results beyond default pages, and excludes unassociated models. The selector remains disabled until its data has loaded, distinguishes models by one unambiguous visible name, and changing the pilot clears selected models and batteries.
- Model create and edit forms require a type (`PLANE`, `HELICOPTER`, `DRONE`, or `OTHER`) and allow an optional JPEG or PNG image up to 5 MiB. Preview the selected image and reject unsupported or oversized files before upload. On create, save the model before uploading its image. On edit, retain the current image unless a replacement is selected; allow removing a custom image to restore the default for the current type. Changing type updates the default when there is no custom image.
- Show the model type and current image in model list and detail views. Show the model image in flight lists. Use the API image URL and the type-specific default when no custom image exists.
- Airfield create and edit forms provide separate required numeric latitude and longitude inputs, constrained to inclusive ranges -90 through 90 and -180 through 180. Send coordinates as JSON numbers, and display both coordinates in airfield list and detail views.
- Administrators can correct every flight. A pilot manager can correct a flight only when currently assigned to manage its actual pilot; the correction request must retain that pilot and destination, since the flight editor does not reassign resources. Flight correction may be available only to administrators or the actual-pilot manager; maintenance correction remains administrator-only.

On `/flights/:id`, a pilot manager sees **Edit details** only when they currently manage that flight's actual pilot. The editor changes takeoff time, duration, and incident/event while preserving pilot, model, airfield, and battery IDs. Saving refreshes flight and audit details from the server, then returns focus to **Edit details**; cancel discards the draft, makes no request after prerequisite reads, and restores focus. A save is single-flight while pending, but navigation stays available; responses for a previous flight cannot replace the selected flight's details, permissions, errors, or loading state. Failed saves show the server error and retain the draft while the flight remains selected. If authorization has been revoked, the refreshed UI must not leave the editor available.

Use the generated OpenAPI contract for API types and endpoint details. Do not hard-code duplicated request or response models when generated types are available.

## 5. UX Quality

Use responsive layouts for desktop and mobile, keyboard-accessible controls, visible focus states, semantic labels, and non-color-only status indicators. Confirm destructive or irreversible actions such as retiring a battery. Preserve list filters and pagination when navigating to a detail view and back.
