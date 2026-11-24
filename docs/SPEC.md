# FlightLog - Product Specification

This is the shared product specification. It defines behavior that both the backend and frontend must understand. Backend implementation details live in `backend/SPEC.md`; frontend behavior lives in `frontend/SPEC.md`.

The three specifications describe one public product contract: shared user-visible rules belong here, endpoint and validation details belong in `backend/SPEC.md`, and screen behavior belongs in `frontend/SPEC.md`. A behavior change that affects more than one surface must keep the relevant statements consistent. URLs, enum values, pagination metadata, validation behavior, and error shapes are stable public behavior; update the appropriate specifications when changing them.

## 1. Product Purpose

FlightLog records radio-controlled model-aircraft pilots, models, airfields, flights, batteries, charging history, maintenance history, comments, and significant changes.

## 2. Domain

### User and pilot

Users authenticate with a username, hashed password, and role: `ADMIN`, `PILOT`, or `VIEWER`.

Passwords submitted for registration or login must not exceed 72 UTF-8 bytes. Registration additionally requires a nonblank password of 8 to 100 characters; login retains its existing nonblank requirement.

A pilot profile is independent from a user account. Every pilot has a profile, but a profile may have no user account or manager. One user may manage multiple pilots, and multiple users may manage one pilot.

Pilot fields include `id`, `name`, `description`, optional unique `registration`, and assigned manager users.

### Models

A model belongs to one or more existing pilots through unique model-pilot associations and has shared `name`, `buildDate`, required `type`, `status`, flights, and maintenance entries. Every associated pilot shares the same model record and its history; a model always retains at least one associated pilot. Type is one of `PLANE`, `HELICOPTER`, `DRONE`, or `OTHER`; existing records without a type are treated as `OTHER`. A model may have a custom image; otherwise its image is the default for its type. Status is one of `BUILDING`, `READY`, `MAINTENANCE_NEEDED`, or `CRASHED`. Every status transition is valid, and changing type does not change pilot associations.

A shared model may have an optional battery compatibility guide with independently optional, inclusive minimum and maximum cell count, capacity (mAh), and combined weight (grams). Cell bounds are positive 32-bit integers from 1 through 2,147,483,647; capacity bounds are decimals of at least 0.01 mAh; weight bounds are positive decimals. Omission or null on full model update clears the guide, as does a guide with no bounds. The guide advises battery selection and never overrides ownership, active status, model association, authorization, or valid request-shape checks.

### Airfields

An airfield has `id`, `name`, `latitude`, `longitude`, optional `elevationMeters`, optional independently selectable `types`, optional `websiteUrl` and optional manually entered `madbId`, plus recorded flights. Coordinates are decimal degrees; latitude is from -90 through 90 and longitude is from -180 through 180, inclusive. Elevation is metres above sea level, may be negative, and is bounded from -100,000 through 100,000. Types are `CONVENTIONAL`, `SLOPE_SOARING`, `WATER_FLYING`, `HELIPAD`, `INDOOR`, and `OTHER`; an empty set means no known type. Website URLs are absolute HTTP(S) URLs without embedded credentials and are limited to 2048 characters; manually entered MA-DB references are limited to 200 characters. A valid MA-DB reference is an ASCII-decimal ID such as `4238`, an ASCII two-letter country-code plus decimal name such as `AT4238` or `DE4238`, or the canonical absolute HTTPS URL `https://ma-db.com/airfield/` followed immediately by one or more ASCII decimal digits (for example, `https://ma-db.com/airfield/4238`). Surrounding whitespace is trimmed and blank strings clear; other strings are rejected. The decimal ID is extracted from any accepted form and links only to the local canonical target `https://ma-db.com/airfield/{decimal-ID}`; FlightLog does not fetch, verify, copy, or import MA-DB data. Optional strings are trimmed and blank strings mean clear. An omitted optional field on full update preserves stored data; explicit null clears a scalar, and null or an empty type set clears all types. Responses always include nullable scalars and a non-null `types` array. Airfields are shared reference data. Authenticated `ADMIN`, `PILOT`, and `VIEWER` users can browse their paginated list and a complete map overview, and view a read-only map on an airfield record. Web Mercator imagery covers approximately -85.05112878 through 85.05112878 degrees latitude; valid polar coordinates remain exact and readable in an out-of-coverage list and on the detail page.

The administrator creation form retains numeric coordinate inputs and can use a map picker to apply a candidate to them. Applying or cancelling the picker does not create or update an airfield; saving the form remains the creation action.

Maps use externally hosted OpenStreetMap imagery and disclose that the viewed tile area is revealed to the provider. Imagery failures and retry are nonblocking; lists and manual coordinate entry remain available.

### Flights

A flight records one pilot, one airfield, one model, zero or more batteries, an optional `SERIES` or `PARALLEL` battery connection mode, `takeoffAt`, `duration`, one shared positive integer `takeoffLandingCount`, and an optional incident `event`. The count represents the same number of takeoffs and landings; it defaults to `1` when omitted or null and is from 1 through 2,147,483,647. A completed flight is logged after landing; special landing circumstances remain in the existing event. In series, cells sum and effective capacity is the lowest selected pack capacity. In parallel, all cell counts must match, effective cells are that common count, and capacities sum. Total weight sums only when every selected weight is known; if any is unknown, the complete weight comparison is unknown rather than based on a partial sum.

Each flight occupies the half-open interval `[takeoffAt, takeoffAt + durationSeconds)`. Two flights for the same aircraft model may not overlap, even when they involve different pilots, airfields, or batteries; intervals that touch at an endpoint are valid, and different models may fly simultaneously. Flight creation and correction, CSV/XLSX Merge and scoped Replace, versioned and legacy JSON backup Merge and Replace, and development seed startup enforce this rule. An HTTP write or transfer rejected for an overlap reports a `409` standard API error and makes no partial changes.

A battery may be used for multiple flights before it is charged. Recording a flight never increments a battery cycle count.

### Batteries and charges

A battery has `name`, `cellCount`, `capacity`, `cRating`, optional positive decimal `weightGrams`, `cycles`, `purchaseDate`, `status`, and charges. A missing or null weight is unknown, not zero. Status is `ACTIVE` or `RETIRED`.

A charge stores `chargedAt`, `capacityCharged`, and one pre-charge voltage for every cell. Resistance readings in milliohms (mΩ) are optional per charge; when recorded, every cell has one positive reading in cell order, and the values appear beside their matching cells in charge history. Each successful charge increments the battery cycle count exactly once. Retired batteries remain visible in history but cannot be used for new flights or charges.

### Maintenance

A maintenance entry belongs to a model and stores only `date` and `testEntry` in the current version. Administrators may correct maintenance entries.

### Comments and audit

Authenticated users may add append-only comments to visible pilots, models, airfields, flights, batteries, and maintenance entries.

The audit log is read-only to clients and records significant changes, including registration, role and manager changes, model changes, flight recording/correction, battery changes and charging, maintenance recording/correction, and comments.

## 3. Access Rules

- `ADMIN` can read and modify all users and flight-log data, assign managers, and correct historical flight and maintenance records.
- `PILOT` can read all flight-log data but can modify only pilots they manage and the related models, flights, batteries, charges, and maintenance entries. A pilot manager may use a model when they manage any pilot associated with it; only `ADMIN` may change model-pilot associations. A pilot may correct a flight only when they currently manage both its existing and requested actual pilot; the flight's creator and model associations do not grant this permission.
- `VIEWER` can read all flight-log data and add comments but cannot otherwise modify it.
- Only `ADMIN` can create or edit airfields. All three authenticated roles can use read-only airfield maps; map access does not grant write access.
- A pilot profile can exist without a user account or manager.
- Only `ADMIN` may change roles or manager assignments.

## 4. Shared Invariants

- A flight references exactly one pilot, airfield, and model; battery associations are optional.
- Flights for the same model cannot occupy overlapping half-open intervals `[takeoffAt, takeoffAt + durationSeconds)`; endpoint adjacency and flights on different models are allowed.
- The flight's one actual pilot must be associated with its model, and its batteries must belong to that actual pilot.
- Battery compatibility guides are shared selection advice, not a hard flight prohibition. A recorder may explicitly show and save an incompatible combination with a warning; unknown weight alone is not incompatibility.
- Existing flights and clients may have an unspecified connection mode, including multi-battery flights. Do not silently classify historical or omitted-mode flights.
- A model status transition is never rejected solely because of the previous status.
- A battery can be used by multiple flights before charging.
- A flight does not change battery cycles.
- A charge stores the charged capacity and all pre-charge cell voltages; optional per-cell resistance readings are either present for every cell in cell order or absent, and recorded values appear beside the matching cells in milliohms (mΩ). Each successful charge increments cycles once.
- Flight corrections preserve record identity and remain auditable; `ADMIN` may correct every flight, and a `PILOT` may correct a flight only when they currently manage both the existing and requested actual pilot. Maintenance corrections remain administrator-only.
- Every collection view is paginated.
- URLs, roles, enum values, pagination metadata, and error shapes are stable public behavior.

## 5. Administrator JSON backup

`ADMIN` can download one complete, coherent, version-1 JSON snapshot of supported business data and retained history from `GET /api/data-transfers/backup`. The snapshot uses typed stable keys for records and associations, contains every collection including empty arrays, and preserves removed-target metadata separately from live targets; a historical-target record carries its entity `type`, stable `key`, and `removed: true`. This export includes stored password hashes and private history, so administrators must protect the file and remove it when no longer needed. The endpoint fails rather than returning an incomplete or over-64-MiB snapshot.

`ADMIN` can preview and import either an unversioned legacy seed JSON file or a complete version-1 backup snapshot. Merge is the default: it matches records by collection-local stable `key`, updates matching records in place, creates missing records, preserves absent records, and replaces incoming complete relationship arrays. Explicit Replace atomically removes the current application state and restores every supported collection and association from the selected snapshot; absent extra collections in a legacy six-array file become empty. Version-1 flight exports always include `takeoffLandingCount`; older version-1 snapshots that omit the count or provide null, legacy six-array files, and dev seeds default it to `1`. Explicit positive values are preserved and count-only changes are real updates. Versioned snapshots preserve stored hashes, histories, image bytes, typed keys, associations, and explicit historical-target metadata. Preview is read-only and its short-lived token binds the administrator, exact file bytes, selected mode, and affected state. Replace requires separate destructive confirmation and a usable restored ADMIN account. Imports revalidate authorization, file, token, mode, confirmation, and resulting state atomically; invalid files and stale previews fail without partial writes. Imports validate the complete resulting flight set and reject overlapping same-model intervals with `409`, without partial writes. Replacement invalidates all existing sessions, including the current ADMIN session, and requires reauthentication even when usernames or public IDs are reused. The existing default/dev-profile seed startup remains a separate fresh-database path and rejects a conflicting seed before importing any collection.

## 6. Flight history transfer

Authenticated `ADMIN`, `PILOT`, and `VIEWER` readers can download every flight they may read from `GET /api/flight-transfers/export`, filtered by pilot, model, airfield, battery, and inclusive UTC `fromDate`/`toDate`. `format=csv|xlsx` is required; `bom` defaults to false and is valid only for CSV. The endpoint returns an attachment named `flight-history.csv` or `flight-history.xlsx`, uses the exact CSV or Office Open XML media type, sets `Cache-Control: no-store`, negotiates `Accept`, and fails rather than truncating output above its inclusive limits.

CSV and the `Flights` worksheet share these ordered 15 columns: `key`, `pilotKey`, `airfieldKey`, `modelKey`, `batteryKeys`, `takeoffAt`, `durationSeconds`, `takeoffLandingCount`, `event`, `eventIsNull`, `batteryConnectionMode`, `pilotName`, `airfieldName`, `modelName`, and `batteryNames`. The first five keys are durable identities; battery key and display-name columns are JSON string arrays. `takeoffAt` is a UTC ISO-8601 instant, duration and `takeoffLandingCount` are positive integers, and `eventIsNull` distinguishes a null event from an empty event. CSV count values are decimal integer text and XLSX count cells are numeric. Imports also accept the previous 14-column format and default its count to `1`; an empty count cell in the new format defaults to `1`. Display names and other context never identify records. XLSX keys, timestamps, events, and context are text cells, duration/count are numeric, the null flag is boolean, and formula-like text is never a formula.

CSV is UTF-8, RFC 4180-style quoted, and preserves Unicode and multiline text; its optional UTF-8 BOM is present only when requested. To make spreadsheet software treat CSV values as text, a leading literal apostrophe is doubled, and a leading `=`, `+`, `-`, `@`, tab, or carriage return is prefixed with an apostrophe. This leading-character escape is deterministic and reversible by removing one escape apostrophe, while preserving the original literal apostrophe. XLSX stores such values directly as text.

`GET /api/flight-transfers/references` is authenticated and paginated with `kind=pilot|model|airfield|battery`. Entries expose stable `key`, `name`, and non-secret `context`, never internal numeric identifiers or credentials. Pilot entries also expose `writeEligible`, true only for `ADMIN` or a current `PILOT` manager of that pilot. The `/flights` **Export flights** controls are available to all authenticated roles, retain the current filters and page, and report pending and failed downloads without blocking navigation. They offer CSV, optional CSV BOM, and XLSX; import is a separate feature.

Transfers enforce inclusive limits of 64 MiB for the download, 128 MiB for expanded workbook content, 256 ZIP entries, and 1,048,576 worksheet rows including the header. Each limit fails explicitly when exceeded.

`POST /api/flight-transfers/preview` and `/import` accept multipart `file`, required `format=csv|xlsx`, and `mode` defaulting to `merge`; import also requires the preview token. `ADMIN` can import across pilots. A `PILOT` must currently manage every selected and affected actual pilot, including both the existing and requested actual pilots when reassigning a flight; creator identity and shared-model ownership do not grant permission. `VIEWER` and unauthenticated callers cannot import.

Imports use exactly the ordered flight-transfer schema above, or the supported previous 14-column schema, and resolve references only by stable keys. Merge creates missing flight keys or updates matching flights in place, preserving public IDs, comments, and audit history. Complete battery arrays replace prior associations. New or changed relationships must satisfy current flight rules, while unchanged supported historical relationships remain round-trippable after a battery retirement or model/pilot disassociation.

Explicit `mode=replace` requires a nonempty repeated `pilotKeys` set naming actual-pilot stable keys and accepts optional inclusive UTC `fromDate`/`toDate`; no dates means all history for those pilots. Every selected pilot and every existing, updated, created, or removed flight's actual pilot must be authorized. Incoming rows and existing matches must both be in scope; out-of-scope rows or matched keys are rejected, never silently skipped. Preview reports exact creates, updates, matching no-ops, removals, and scope without writes; it binds identity, file bytes, format, mode, pilot keys, dates, and affected state. Import additionally requires `confirmReplace=true`, then revalidates authorization and state transactionally. Merge and Replace validate incoming rows against one another and against existing flights that remain; Replace excludes flights removed by that operation. A same-model overlap is `409`, and concurrent writes cannot both persist conflicting flights. A valid header-only file clears exactly the confirmed scope. Matching flights retain IDs and comments/audits; removed flights leave comments and audits linked to their typed stable historical target, never rebound to a later record reusing a numeric ID. New flight audits record creation, correction, and removal. Flight-only import cannot change cycles, charges, maintenance, accounts, memberships, images, or shared references, and cannot provide source audit actors or history. Invalid input or missing scope/confirmation is `400`, missing authentication `401`, unauthorized pilots `403`, and stale preview, identity conflict, or flight overlap `409`, with no partial changes.

CSV accepts UTF-8 with no BOM or one leading BOM, LF or CRLF records, quoted commas, escaped quotes, Unicode, and quoted multiline fields. It reverses the documented apostrophe protection without losing literal text and distinguishes null from empty events. XLSX imports only the `Flights` worksheet and supports shared and inline strings, numeric durations, boolean flags, and explicit ISO instant text; Excel date serials are invalid. Malformed UTF-8 or quoting, invalid headers or row shapes, formulas, corrupt or missing workbook relationships, macros/OLE, invalid schemas, external entities, duplicate/traversal/absolute ZIP names, and unsupported required cell types are rejected. Parsing uses standard JDK ZIP/XML APIs with DTD and external entity resolution disabled. Enforce inclusive limits of 64 MiB for the data file, 128 MiB expanded XLSX content, 256 ZIP entries, and 1,048,576 worksheet rows including the header using actual streamed counts. Invalid files, values, schemas, and limits return `400`; missing authentication returns `401`; insufficient role or pilot authority returns `403`; stale previews and identity conflicts return `409`. The existing 5 MiB model-image upload limit and diagnostics remain unchanged.
