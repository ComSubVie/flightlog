# FlightLog - Frontend Specification

This document defines the Vue application behavior. Shared product behavior lives in `docs/SPEC.md`; API details and the generated contract live in `backend/SPEC.md` and `contracts/openapi.yaml`.

## 1. Application

The frontend is a Vue 3 application using Vite, TypeScript, and Tailwind CSS. It communicates with the backend through `/api` and must not duplicate backend authorization decisions.

## 2. Navigation and Screens

Provide authenticated views for:

- Dashboard with flight, model, and battery summaries.
- Paginated pilots and pilot detail views, including assigned managers.
- Paginated models with status, flight history, and maintenance history.
- Paginated airfields and flight history.
- Paginated flights with filters for pilot, model, airfield, battery, and date range.
- Paginated batteries with cycle count, flight usage, and charge history.
- Charge-entry form with charged capacity and one voltage input per battery cell.
- Maintenance-entry and administrator correction views.
- Audit history views for visible entities.
- Comment lists and append-only comment forms on supported entities.
- Administrator views for users, roles, and pilot-manager assignments.

Authentication provides registration, login, JWT handling, logout, and session-expiry behavior.

## 3. Permissions in the UI

- `ADMIN` sees all management and correction actions.
- `PILOT` sees all data but only edit/create controls for pilots they manage and related records.
- `VIEWER` sees read-only data and comment controls.
- Hidden controls must not be treated as security; the backend remains authoritative.

## 4. Interaction Requirements

Every list supports pagination and clearly exposes loading, empty, error, and retry states. Forms show field-level validation and server errors without losing valid user input.

The UI must make the following behavior clear:

- A flight can select one or more batteries.
- Flight recording does not increase battery cycles.
- A charge records capacity and a voltage for every cell and increases cycles once.
- Retired batteries cannot be selected for flights or charges.
- Model status can be changed to any status.
- Flight and maintenance corrections are available only to administrators.

Use the generated OpenAPI contract for API types and endpoint details. Do not hard-code duplicated request or response models when generated types are available.

## 5. UX Quality

Use responsive layouts for desktop and mobile, keyboard-accessible controls, visible focus states, semantic labels, and non-color-only status indicators. Confirm destructive or irreversible actions such as retiring a battery. Preserve list filters and pagination when navigating to a detail view and back.
