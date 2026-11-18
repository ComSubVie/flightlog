# Backend Development Guidelines

The backend is a Spring Boot application built with Gradle and the Groovy DSL. Functional backend behavior is defined in `backend/SPEC.md`; shared product behavior is defined in `docs/SPEC.md`.

## Architecture

Use strict feature-based three-layer architecture. Controllers translate and validate HTTP, services hold business rules, authorization, filtering, and transactions, and repositories perform data access only. Dependencies point downward and service call graphs remain acyclic.

Organize packages by feature: `user`, `pilot`, `model`, `airfield`, `flight`, `battery`, `maintenance`, `comment`, and `audit`. Cross-cutting packages are `auth`, `security`, `web`, and `config`.

## Implementation

Use explicit constructor injection with final fields. Do not use Lombok, MapStruct, field injection, or setter injection. Return DTO records rather than entities from controllers. Use `<Aggregate>Request` and `<Aggregate>Response` names and mapper components for conversion.

Use `@PreAuthorize` on protected service methods with `@EnableMethodSecurity`. Parameter-driven access checks must use a typed helper that understands administrator roles and pilot-manager assignments.

Default JPA `@ManyToOne` and `@OneToOne` to lazy loading. Every collection repository method accepts `Pageable` and returns `Page<T>`. Use explicit fetch plans that do not create N+1 queries.

Charge creation plus cycle increment, and correction plus audit write, must each be atomic transactions.

## OpenAPI

Controller, request, response, validation, and security annotations are the source for `contracts/openapi.yaml`. The Gradle task `generateOpenApi` regenerates it. Never edit the generated YAML manually.

Treat the generated OpenAPI file as a review artifact: regenerate and inspect it after endpoint, request/response, validation, or security changes, but do not commit it because the repository ignores it. The generated frontend declarations at `frontend/src/api/schema.d.ts` are tracked; regenerate them with `npm run api:types` when the contract changes and include a resulting type diff in the implementation.

## Testing

Use unit, slice, integration, and limited end-to-end tests. Verify business rules through public HTTP behavior where possible. Every important rule needs positive and negative coverage, including manager assignment, multiple batteries per flight, charge cycle accounting, admin corrections, all model statuses, pagination, validation failures, authorization failures, and audit writes. Tests for an API change must assert both the successful response and the documented rejection behavior; cover each affected endpoint rather than assuming a shared DTO test proves all routes.

From `backend/`, run `./gradlew test` and `./gradlew checkstyleMain` after backend code changes. Run `./gradlew generateOpenApi` whenever API annotations, schemas, or validation rules change, then review the generated contract and update/review the tracked frontend types when needed. Do not hand-edit or commit the ignored OpenAPI output.

## Fresh development fixture

Run `make run-dev` from the repository root to start the backend with the opt-in Spring `dev` profile and the existing Vite frontend. Each backend process gets a fresh process-isolated H2 in-memory database; edits are discarded at restart. The tracked default dataset is `src/main/resources/dev/seed.json`. Set `DEV_DATA_FILE="/absolute/path with spaces/seed.json"` on the root target to replace it for a launch, or edit a copy and append records to extend it without rebuilding. A selected missing, unreadable, malformed, or invalid file fails startup with a sanitized diagnostic; it never falls back to the bundled example.

For direct backend startup from `backend/`, use `SPRING_PROFILES_ACTIVE=dev ./gradlew bootRun`. Select a file with `FLIGHTLOG_DEV_DATA_FILE="/absolute/path with spaces/seed.json"` or `--flightlog.dev.data-file="/absolute/path with spaces/seed.json"`. Only `dev` uses the imported fixture. Its datasource is forced to a fresh in-memory H2 database even when datasource URL or schema-initialization overrides are inherited; ordinary bootstrap-admin behavior and other profiles are unchanged.

The seed JSON requires six arrays: `users`, `pilots`, `models`, `batteries`, `airfields`, and `flights`. Give each record a unique, nonblank file-local `key` of 1–80 characters and use those keys for all references, not generated IDs or array positions. User fields are `key`, `username`, `password`, and `role` (`ADMIN`, `PILOT`, or `VIEWER`); usernames are 3–64 characters matching `[A-Za-z0-9._-]+`, and passwords satisfy the existing 8–100 character registration range and 72 UTF-8-byte maximum. Pilot fields are `key`, `name`, and `managerKeys`; optional `description` and `registration` may be `null`, managers must reference PILOT users, names are 1–120 nonblank characters, descriptions are at most 2000 characters, and registrations at most 40. Model fields are `key`, `name`, `status` (`BUILDING`, `READY`, `MAINTENANCE_NEEDED`, or `CRASHED`), `type` (`PLANE`, `HELICOPTER`, `DRONE`, or `OTHER`), and a nonempty `pilotKeys`; `buildDate` may be `null` and names are 1–120 nonblank characters. Battery fields are `key`, `pilotKey`, `name`, positive `cellCount`, positive `capacity` up to 99999999.99, positive `cRating` up to 999999.99, at most two fractional digits for capacity and rating, nonnegative `cycles`, `purchaseDate`, and `status` (`ACTIVE` or `RETIRED`); names are 1–120 nonblank characters. Airfield fields are `key`, `name`, `latitude`, and `longitude`, with numeric coordinates from -90 through 90 and -180 through 180 and names of 1–120 nonblank characters. Flight fields are `key`, `pilotKey`, `airfieldKey`, `modelKey`, `batteryKeys` (possibly empty), `takeoffAt`, and positive `durationSeconds`; `event` may be `null` and is limited to 2000 characters. Dates use `YYYY-MM-DD` and flight timestamps use ISO-8601 instants. Never put real credentials in a fixture. Flights require a model associated with their pilot and may reference only active batteries belonging to that pilot. Unknown fields, duplicate keys, invalid enum/numeric/date/password values, and unresolved or invalid relationships reject the whole import atomically. The bundled local-only credentials are `dev-admin` / `DevAdmin2026!` (ADMIN) and `dev-pilot` / `DevPilot2026!` (PILOT); dev imports do not use `.env` bootstrap credentials.

### Administrator JSON backup contract

`GET /api/data-transfers/backup` is an ADMIN-only export, not an import or restore endpoint. Version 1 is a flat JSON object with `formatVersion: 1` and always-present `users`, `pilots`, `models`, `batteries`, `airfields`, `flights`, `charges`, `maintenanceEntries`, `modelImages`, `comments`, `auditEntries`, and `historicalTargets` arrays. Every record has its own typed stable `key`; relationships use stable keys. User rows contain `username`, `role`, and the exact stored `passwordHash`; never serialize plaintext `password`. Pilot rows preserve every manager key. Model rows preserve every current pilot key, name, build date, type, status, and all optional battery-guide bounds. Battery rows preserve owner, cell count, capacity, C rating, nullable weight, cycles, purchase date, and status. Flight rows preserve pilot/airfield/model/battery references, time, duration, event, and connection mode, including history with retired batteries or associations later removed from a model. Charge rows preserve timestamps, capacity, ordered voltages, and optional ordered resistances; maintenance rows preserve model, date, and test flag; model-image rows contain the exact stored normalized bytes encoded as base64; comments and audit entries preserve typed targets, source actors, text/action/summary, and timestamps. Typed targets resolve through the live record's stable key or explicit removed-target metadata. A historical-target record has `type`, `key`, and `removed: true`; the array is empty when there are no legitimately removed targets.

Read all pages and nested history within one serializable snapshot. Return no partial data if stable identities or associations cannot be resolved, the snapshot cannot complete, or serialized JSON exceeds 64 MiB; exactly 64 MiB is allowed. Set `Cache-Control: no-store` and a safe timestamped attachment name. Do not include plaintext passwords, signing secrets, JWTs, runtime settings, database IDs, JPA versions, or sequences. The user-facing view must warn that backups contain sensitive password hashes and private history. Treat downloaded backups as secrets: use only access-controlled storage, never commit or share the file, and delete it when no longer needed. Do not imply that import, restore, replacement, or session restoration exists.

## Markdown

Markdown prose and list-item text must not be hard-wrapped across source lines. Use the repository Prettier configuration (`proseWrap: "never"`) and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths>"` from the repository root before committing Markdown; then run `git diff --check`.
