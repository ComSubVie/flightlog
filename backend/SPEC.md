# FlightLog - Backend Specification

This document defines the backend behavior and API contract. Shared business behavior belongs in `docs/SPEC.md`; frontend behavior belongs in `frontend/SPEC.md`.

## 1. API Boundary

All endpoints use the `/api/` prefix and JSON request/response bodies. The canonical API contract is generated from backend annotations into `contracts/openapi.yaml` by the Gradle task `generateOpenApi`. The generated file must not be edited manually.

Every collection endpoint is paginated. Responses contain `content`, `page`, `size`, `totalElements`, and `totalPages`. `page` is zero-based, the default size is 20, and the maximum size is 100.

Use standard statuses: `200` for successful reads or body-returning mutations, `201` for creation, `204` for bodyless mutations, `400` for invalid input, `401` for missing or invalid credentials, `403` for insufficient authorization, `404` for missing resources, and `409` for conflicts.

## 2. Endpoints

### Authentication and users

- `POST /api/auth/register` registers a user as `PILOT`; a supplied role is ignored.
- `POST /api/auth/login` returns a JWT.
- `GET /api/users` returns a paginated user list for `ADMIN`.
- `PATCH /api/users/{id}/role` changes a role for `ADMIN`. The last administrator cannot demote themselves.

### Pilots and managers

- `POST /api/pilots` creates a profile. A `PILOT` becomes its initial manager.
- `GET /api/pilots` and `GET /api/pilots/{id}` read profiles.
- `PUT /api/pilots/{id}` updates a profile for an assigned manager or `ADMIN`.
- `POST /api/pilots/{id}/managers` and `DELETE /api/pilots/{id}/managers/{userId}` manage assignments for `ADMIN`.

### Models and airfields

- `POST /api/models`, `GET /api/models`, `GET /api/models/{id}`, `PUT /api/models/{id}`, and `PATCH /api/models/{id}/status` manage models for assigned managers or `ADMIN`.
- `POST /api/airfields`, `GET /api/airfields`, `GET /api/airfields/{id}`, and `PUT /api/airfields/{id}` manage shared airfields; mutations are `ADMIN`-only.

### Flights

- `POST /api/flights` records a flight with one or more batteries for an assigned manager or `ADMIN`.
- `GET /api/flights` and `GET /api/flights/{id}` read flights. Lists support pilot, model, airfield, battery, date, and pagination filters.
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

- Controllers validate HTTP and delegate to exactly one service method.
- Services enforce roles and pilot-manager assignments.
- Repositories use paginated `Page<T>` queries for all collections.
- Corrections and their audit writes occur in one transaction.
- Audit entries are never writable, editable, or deletable by clients.
- Request, response, validation, and security annotations must describe the generated OpenAPI contract completely.
