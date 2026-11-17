# FlightLog - Backend Specification

This document defines the backend behavior and API contract. Shared business behavior belongs in `docs/SPEC.md`; frontend behavior belongs in `frontend/SPEC.md`.

## 1. API Boundary

All endpoints use the `/api/` prefix. Unless specified otherwise, endpoints use JSON request/response bodies. Model image upload uses multipart form data, and image retrieval returns image bytes. The canonical API contract is generated from backend annotations into `contracts/openapi.yaml` by the Gradle task `generateOpenApi`. The generated file must not be edited manually.

Every collection endpoint is paginated. Responses contain `content`, `page`, `size`, `totalElements`, and `totalPages`. `page` is zero-based, the default size is 20, and the maximum size is 100.

Use standard statuses: `200` for successful reads or body-returning mutations, `201` for creation, `204` for bodyless mutations, `400` for invalid input, `401` for missing or invalid credentials, `403` for insufficient authorization, `404` for missing resources, and `409` for conflicts.

Errors use the existing `ApiErrorResponse` shape: `timestamp`, `status`, `error`, `message`, and `fieldErrors`. An operation documents the applicable statuses and validation constraints in its annotations; do not claim every standard error status applies to every endpoint. When behavior or validation changes, update this specification and the relevant controller/DTO annotations, regenerate and review the ignored OpenAPI output, and regenerate tracked frontend types if their schemas change.

## 2. Endpoints

### Authentication and users

- `POST /api/auth/register` registers a user as `PILOT`; a supplied role is ignored.
- `POST /api/auth/login` returns a JWT.
- Registration and login reject passwords exceeding 72 UTF-8 bytes before password hashing or matching. Registration also requires a nonblank password of 8 to 100 characters; login retains its nonblank validation. Invalid passwords return `400` with the existing `ApiErrorResponse.fieldErrors.password` shape. The configured bootstrap-admin password uses the same byte maximum and invalid configured credentials fail startup.
- `GET /api/users` returns a paginated user list for `ADMIN`.
- `PATCH /api/users/{id}/role` changes a role for `ADMIN`. The last administrator cannot demote themselves.

### Pilots and managers

- `POST /api/pilots` creates a profile. A `PILOT` becomes its initial manager.
- `GET /api/pilots` and `GET /api/pilots/{id}` read profiles.
- `PUT /api/pilots/{id}` updates a profile for an assigned manager or `ADMIN`.
- `POST /api/pilots/{id}/managers` and `DELETE /api/pilots/{id}/managers/{userId}` manage assignments for `ADMIN`.

### Models and airfields

- `POST /api/models`, `GET /api/models`, `GET /api/models/{id}`, `PUT /api/models/{id}`, and `PATCH /api/models/{id}/status` manage models. Creation requires `pilotId` and establishes one initial association; update changes model fields only, and `pilotId` is not part of or required by its request contract. An extraneous JSON `pilotId` on update is ignored and does not change associations. Create and update requests require `type`, one of `PLANE`, `HELICOPTER`, `DRONE`, or `OTHER`. Requests accept an optional, nullable `batteryCompatibility` object containing independently optional, nullable positive 32-bit integer cell bounds from 1 through 2,147,483,647, and positive decimal capacity and weight bounds; capacity is at least 0.01 mAh. Each minimum must not exceed its corresponding maximum. The bounds are inclusive. An absent/null object or an object with no bounds means no guide; omission/null on full update clears it. Responses from every operation emitting `ModelResponse`, including query, status, image, and association operations, require the nullable `batteryCompatibility` property; a non-null guide includes all six required-but-nullable bounds, and an all-empty guide is serialized as null. Existing records without a type are treated as `OTHER`. Every model response contains the required, non-null `pilots` array of summaries with required, non-null `id` and `name`, sorted by pilot ID; it contains no singular `pilotId`. The array is complete in create, list, get, update, status, image upload, image removal, and association responses. Model responses also include `type` and `imageUrl`; the URL serves the custom image when present, otherwise the default image for the model's type.
- `GET /api/models` accepts an optional `pilotId` filter and returns only associated models when it is present; an unknown numeric pilot ID returns an empty page and omission preserves the unfiltered pagination behavior. `POST /api/models/{id}/pilots` associates an existing pilot for `ADMIN` and returns the updated model with `200`; repeated additions are idempotent and do not create an audit event. Invalid request data returns `400`, missing model or pilot returns `404`, non-admin callers return `403`, and association uniqueness conflicts return `409`. `DELETE /api/models/{id}/pilots/{pilotId}` returns `204` on removal, `404` for a missing model or association, `409` if the removal would leave no association, and `403` for non-admin callers. Actual adds and removals are audited; rejected operations have no association audit event.
- Model creation allows `ADMIN` or a `PILOT` who manages the request's initial pilot. Existing model-management operations allow `ADMIN` or a `PILOT` who manages any associated pilot. Only `ADMIN` may add or remove associations. Removing an association does not delete the shared model or its flights, maintenance, comments, image, or audit history.
- `PUT /api/models/{id}/image` uploads a multipart `file`; `GET /api/models/{id}/image` returns the current custom or default image; `DELETE /api/models/{id}/image` removes a custom image and restores the default for the current type. Upload and delete authorization matches model update; retrieval authorization matches model retrieval.
- Image uploads accept JPEG or PNG up to 5 MiB, with each source dimension at most 4096 pixels and at most 16 megapixels total. Unsupported, corrupt, or oversized images return `400` using the standard API error shape. Accepted images are normalized to PNG, fitted within 512 by 512 pixels without upscaling and with aspect ratio preserved; only normalized bytes are stored in H2. Each model type has a distinct bundled default. Changing type changes the default when no custom image exists; changing other model fields preserves a custom image.
- `POST /api/airfields`, `GET /api/airfields`, `GET /api/airfields/{id}`, and `PUT /api/airfields/{id}` manage shared airfields; mutations are `ADMIN`-only. Requests and responses use numeric `latitude` and `longitude` in decimal degrees, both required. Latitude is inclusive -90 through 90; longitude is inclusive -180 through 180. The former free-text `location` field is not part of the API.

### Flights

- `POST /api/flights` records a flight with a required `batteryIds` array that may be empty for the actual pilot's assigned manager or `ADMIN`; when supplied, every battery must belong to that actual pilot and be active. An optional nullable `batteryConnectionMode` accepts `SERIES` or `PARALLEL`; omission/null is retained as unspecified for legacy clients and multi-battery requests. Unknown enum values are invalid. Guide, weight, and parallel-layout mismatches are advisory and do not reject otherwise valid flight requests. The model must be associated with the flight's actual pilot. A rejected mismatch creates no flight or flight audit event.
- `GET /api/flights` and `GET /api/flights/{id}` read flights. Lists support pilot, model, airfield, battery, date, and pagination filters. Flight responses require a nullable `batteryConnectionMode`, include `modelImageUrl`, a URL to the model's current custom or default image, and do not embed image bytes.
- `PUT /api/flights/{id}` corrects a flight for `ADMIN` or a `PILOT` who currently manages both the existing flight's actual pilot and the requested destination pilot, regardless of the creator. Managing only another pilot associated with the model grants no permission. Its required `batteryIds` array may be empty, and an empty array removes the flight's battery associations. Successful correction retains the flight ID, does not increment battery cycles, and atomically creates a `FLIGHT_CORRECTED` audit entry with the authenticated actor. Rejected corrections leave the flight, cycles, and audit history unchanged.
- `PUT /api/flights/{id}` also requires the corrected flight's actual pilot to be associated with its model; a rejected mismatch leaves the flight and its audit history unchanged.

### Batteries and maintenance

- `POST /api/batteries`, `GET /api/batteries`, `GET /api/batteries/{id}`, and `PUT /api/batteries/{id}` manage batteries for assigned managers or `ADMIN`. Requests accept optional nullable positive decimal `weightGrams`; omission/null means unknown weight and clears it on full update. Every emitted `BatteryResponse` requires nullable `weightGrams`; existing batteries remain null rather than receiving fabricated values.
- `POST /api/batteries/{id}/charges` records capacity and all pre-charge cell voltages, then increments cycles once. A charge may omit resistance readings or supply one positive milliohm (mΩ) value per cell in cell order; partial readings are invalid. Responses and charge history return `null` when readings are absent and the ordered values when recorded.
- `POST /api/batteries/{id}/retire` retires a battery.
- `POST /api/models/{modelId}/maintenance` and `GET /api/models/{modelId}/maintenance` record and list maintenance entries.
- `PUT /api/maintenance/{id}` corrects maintenance for `ADMIN` only and creates a `MAINTENANCE_CORRECTED` audit entry.

### Comments and audit

Nested comment resources support `POST` and paginated `GET` for pilots, models, airfields, flights, batteries, and maintenance entries. Nested audit resources provide paginated `GET` for the same entities.

### Complete administrator backup

- `GET /api/data-transfers/backup` returns one version-1 JSON attachment only to `ADMIN`; missing or invalid authentication returns JSON `401`, and `PILOT`/`VIEWER` return JSON `403` regardless of `Accept`. An otherwise-valid authorized `ADMIN` request whose `Accept` excludes `application/json` returns a bodyless `406`. Other failures keep their existing status and JSON error response. A successful response is `application/json`, has `Cache-Control: no-store`, and uses the safe timestamped filename `flightlog-backup-YYYYMMDDTHHMMSSZ.json`.
- The top-level object contains `formatVersion: 1` and always-present arrays `users`, `pilots`, `models`, `batteries`, `airfields`, `flights`, `charges`, `maintenanceEntries`, `modelImages`, `comments`, `auditEntries`, and `historicalTargets`. Version 1 record objects use `key` for the record's stable transfer identity, never a numeric database ID. User records contain `username`, `role`, and the explicitly named stored `passwordHash`, never plaintext `password`; pilot records contain the complete `managerKeys`; model records contain complete `pilotKeys`, `buildDate`, `type`, `status`, and the six optional battery-guide bounds; batteries contain ownership, values, weight, cycles, purchase date, and status; airfields contain name and coordinates; flights contain typed pilot/airfield/model references, complete battery keys, takeoff time, duration, event, and connection mode. Charges contain a battery key, stored timestamp/capacity, and ordered cell voltages and optional ordered resistances. Maintenance entries contain model key, date, and test flag. Model images contain model key and the exact stored normalized bytes as base64. Comments preserve typed target, author, text, and timestamp; audit entries preserve typed target, source actor, action, summary, and timestamp. Typed target references resolve by stable key against a live collection or explicit `historicalTargets` metadata. The historical-target array is empty while no legitimate removed targets are retained.
- The export includes retired batteries and persisted historical flight associations even when a model's current pilot set has changed. It excludes plaintext passwords, signing secrets, JWTs, runtime settings, internal entity versions, and sequences. Collections and nested histories are traversed completely in stable order inside a serializable read transaction; an unresolved association, inconsistent read, serialization failure, or body larger than the inclusive 64 MiB limit fails explicitly rather than returning partial JSON (`413` for an oversized body). Normal collection endpoints remain paginated.

## 3. Backend Contract Rules

- Controllers validate HTTP and delegate to one service operation for the requested use case; orchestration between services belongs in the service layer.
- Services enforce roles and pilot-manager assignments.
- Repositories use paginated `Page<T>` queries for all collections.
- Corrections and their audit writes occur in one transaction.
- Audit entries are never writable, editable, or deletable by clients.
- Request, response, validation, and security annotations must describe the generated OpenAPI contract completely, including requiredness, nullability, formats, limits, and applicable responses.
- Battery compatibility is advisory only. Existing permission, active-status, ownership, model-association and request validation rules remain mandatory, while a valid flight is accepted even when it conflicts with a guide or parallel cell layout.
- Password API schemas describe the 72 UTF-8 byte limit in prose, not as `maxLength: 72`; registration continues to expose its 8-to-100-character constraint.
- API tests exercise successful and rejected requests through the public HTTP boundary, including the documented validation, authorization, conflict, pagination, and audit behavior for the changed resource. Do not invent error statuses or validation policy beyond this specification.
- The administrator backup schema and its security, cache, filename, media-type, and size-limit behavior are part of the generated OpenAPI contract; regenerate it after annotation changes and regenerate the tracked frontend declarations.
- From `backend/`, run `./gradlew test` and `./gradlew checkstyleMain` for backend code changes. Run `./gradlew generateOpenApi` when API annotations or schemas change and review the generated contract; the generated contract is ignored and is not committed.
