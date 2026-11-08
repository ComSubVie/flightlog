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

- `POST /api/models`, `GET /api/models`, `GET /api/models/{id}`, `PUT /api/models/{id}`, and `PATCH /api/models/{id}/status` manage models for assigned managers or `ADMIN`. Create and update requests require `type`, one of `PLANE`, `HELICOPTER`, `DRONE`, or `OTHER`. Existing records without a type are treated as `OTHER`. Model responses include `type` and `imageUrl`; the URL serves the custom image when present, otherwise the default image for the model's type.
- `PUT /api/models/{id}/image` uploads a multipart `file`; `GET /api/models/{id}/image` returns the current custom or default image; `DELETE /api/models/{id}/image` removes a custom image and restores the default for the current type. Upload and delete authorization matches model update; retrieval authorization matches model retrieval.
- Image uploads accept JPEG or PNG up to 5 MiB, with each source dimension at most 4096 pixels and at most 16 megapixels total. Unsupported, corrupt, or oversized images return `400` using the standard API error shape. Accepted images are normalized to PNG, fitted within 512 by 512 pixels without upscaling and with aspect ratio preserved; only normalized bytes are stored in H2. Each model type has a distinct bundled default. Changing type changes the default when no custom image exists; changing other model fields preserves a custom image.
- `POST /api/airfields`, `GET /api/airfields`, `GET /api/airfields/{id}`, and `PUT /api/airfields/{id}` manage shared airfields; mutations are `ADMIN`-only. Requests and responses use numeric `latitude` and `longitude` in decimal degrees, both required. Latitude is inclusive -90 through 90; longitude is inclusive -180 through 180. The former free-text `location` field is not part of the API.

### Flights

- `POST /api/flights` records a flight with one or more batteries for an assigned manager or `ADMIN`.
- `GET /api/flights` and `GET /api/flights/{id}` read flights. Lists support pilot, model, airfield, battery, date, and pagination filters. Flight responses include `modelImageUrl`, a URL to the model's current custom or default image; image bytes are not embedded in JSON.
- `PUT /api/flights/{id}` corrects a flight for `ADMIN` only and creates a `FLIGHT_CORRECTED` audit entry.

### Batteries and maintenance

- `POST /api/batteries`, `GET /api/batteries`, `GET /api/batteries/{id}`, and `PUT /api/batteries/{id}` manage batteries for assigned managers or `ADMIN`.
- `POST /api/batteries/{id}/charges` records capacity and all pre-charge cell voltages, then increments cycles once.
- `POST /api/batteries/{id}/retire` retires a battery.
- `POST /api/models/{modelId}/maintenance` and `GET /api/models/{modelId}/maintenance` record and list maintenance entries.
- `PUT /api/maintenance/{id}` corrects maintenance for `ADMIN` only and creates a `MAINTENANCE_CORRECTED` audit entry.

### Comments and audit

Nested comment resources support `POST` and paginated `GET` for pilots, models, airfields, flights, batteries, and maintenance entries. Nested audit resources provide paginated `GET` for the same entities.

## 3. Backend Contract Rules

- Controllers validate HTTP and delegate to one service operation for the requested use case; orchestration between services belongs in the service layer.
- Services enforce roles and pilot-manager assignments.
- Repositories use paginated `Page<T>` queries for all collections.
- Corrections and their audit writes occur in one transaction.
- Audit entries are never writable, editable, or deletable by clients.
- Request, response, validation, and security annotations must describe the generated OpenAPI contract completely, including requiredness, nullability, formats, limits, and applicable responses.
- Password API schemas describe the 72 UTF-8 byte limit in prose, not as `maxLength: 72`; registration continues to expose its 8-to-100-character constraint.
- API tests exercise successful and rejected requests through the public HTTP boundary, including the documented validation, authorization, conflict, pagination, and audit behavior for the changed resource. Do not invent error statuses or validation policy beyond this specification.
- From `backend/`, run `./gradlew test` and `./gradlew checkstyleMain` for backend code changes. Run `./gradlew generateOpenApi` when API annotations or schemas change and review the generated contract; the generated contract is ignored and is not committed.
