# Feature-T20. Add airfield metadata and manual MADB links

## Intent

Let administrators enrich an airfield with optional height, multiple flying types, a website, and a manually entered MADB identifier. These fields are independently useful without importing or synchronizing another site's data.

## Scope and contract

- Extend `POST /api/airfields`, `GET /api/airfields`, `GET /api/airfields/{id}`, and `PUT /api/airfields/{id}`, persistence, the airfield register, detail, and create/edit forms. Existing ADMIN-only mutation and authenticated read permissions remain unchanged in this ticket. Existing records retain their names, coordinates, stable keys, flights, and access.
- Add optional numeric `elevationMeters` in metres above sea level, optional `types` with the independently selectable values `CONVENTIONAL`, `SLOPE_SOARING`, `WATER_FLYING`, `HELIPAD`, `INDOOR`, and `OTHER`, one optional `websiteUrl`, and an optional manually entered `madbId` string. Empty types represent no known type; duplicate choices are not stored. Accept finite elevations including negative values. Trim surrounding whitespace from optional strings, treating blank as a clear. Display the height, chosen types, and links when present. Do not fetch, import, scrape, or copy data from MADB; construct an ordinary external link to `https://ma-db.com/airfield/{ID}` from the entered identifier, safely encoding it as one path segment. Validate website links as absolute HTTP(S) URLs and prevent unsafe link schemes.
- An omitted new field on an existing full update preserves that field for pre-existing clients; explicit null clears an optional scalar and an empty or null type set clears types. Creation without new fields and upgraded existing rows have no metadata. All four response properties are present; the scalars are nullable and `types` is a non-null array. Request properties are optional and nullable; document and test any necessary storage bounds and generated schemas, and retain existing required name and coordinate validation. Unchanged optional data must not be silently erased.
- Extend the ADMIN-only version-1 JSON backup export, Merge, and Replace to round-trip all new metadata and preserve existing stable identities. For older version-1 or legacy inputs lacking these fields, Merge preserves metadata on matched records and creates unmatched records without it; Replace creates records without omitted metadata. Explicit values, including explicit clears, are honored. Keep legacy six-array dev seed startup valid and its existing behavior unchanged. Validate input and preview/commit state consistently, rejecting invalid data atomically.
- Accessible `/airfields` and `/airfields/:id` forms retain drafts on failure. Save refreshes the authoritative record and returns focus to the edit trigger; cancel discards the draft, makes no mutation request, and restores focus. Preserve list pagination, map behavior, and unrelated workflows. The website and MADB links are usable but do not disclose credentials to those sites.
- Update all affected occurrences in `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, and the backup/seed guidance in `backend/DEV-GUIDELINES.md` without leaving conflicting statements. Update backend annotations, regenerate and review ignored `contracts/openapi.yaml`, and regenerate and review tracked frontend API declarations.
- Prerequisites: None. Pilot ownership, privacy, sharing, and Aeroclub synchronization are separate follow-ups.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths: `harness/plan.md`, `harness/tickets/Feature-T20.md`, `harness/tickets/done/Feature-T20.md`. Additional Orchestrator-closeout-only paths: `harness/tickets/Feature-T21.md`, `harness/tickets/Feature-T23.md` for relative dependency-link repair only. Additional implementation paths: `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `backend/DEV-GUIDELINES.md`, `frontend/tools/browser-check.mjs`.

## Mechanical checks (the Evaluator re-runs)

- `airfield-metadata-api`: exercise ADMIN create/update and all authenticated list/get roles, including multiple types, height, optional values, safe URLs and MADB link construction, explicit clearing, omitted-field preservation, rejected invalid URLs/types, existing name/coordinate boundaries, unauthorized mutation, and no writes on rejection. Upgrade an existing record and verify identity, coordinates, and flight links remain unchanged. Assert request and response OpenAPI requiredness, nullable/omission semantics, formats, supported choices, and actual validation limits; compare complete property, required, and nullable sets for every changed response schema and verify serialized null versus omitted fields.
- `airfield-metadata-backup`: through public ADMIN backup preview/import/export, round-trip populated and cleared metadata through Merge and Replace; prove older omitted metadata preserves a matching record on Merge, creates an unpopulated new record, and defaults on Replace. Include stale previews, malformed metadata, no partial writes, and the unchanged legacy seed startup.
- `airfield-metadata-ui`: use component and browser tests for multiple selections, links, draft retention, save refresh, and actual keyboard focus. Observe requests across cancel to prove it starts no mutation and observe that entering or viewing the MADB ID does not fetch MADB data. Cover navigation during pending loads or saves and ensure stale completions do not replace the current visit.
- From `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, and `./gradlew generateOpenApi`; review the ignored OpenAPI output. From `frontend/`, run `npm run api:types`, review the tracked type diff, then run `npm run typecheck`, `npm test`, and `npm run build`. Run the configured browser checks. Format exactly changed Markdown paths and run `git diff --check`.

## One-time manual verification

Using `make run-dev`, sign in as the bundled ADMIN and use `/airfields` to create a fictional airfield with valid coordinates, height, two types, a synthetic website, and a synthetic MADB ID. Verify its refreshed detail, then edit and cancel with the keyboard and verify focus and unchanged data. External link navigation is not required; do not copy source-site data into fixtures. If a UI prerequisite fails, report the failing request rather than bypassing the UI.

## Acceptance criteria

1. ADMIN can maintain and clear the optional metadata and manual MADB link; authenticated readers see it, with no MADB data access, as verified by `airfield-metadata-api` and `airfield-metadata-ui`.
2. Existing data, pre-existing clients, legacy seed startup, and backup Merge/Replace are preserved as specified, verified by `airfield-metadata-api` and `airfield-metadata-backup`.
3. Forms and links are accessible and safe, the specifications and generated API types agree, and all applicable checks pass.
