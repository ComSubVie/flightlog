# Frontend Development Guidelines

The frontend is a Vue 3 application using Vite, TypeScript, and Tailwind CSS. Functional behavior is defined in `frontend/SPEC.md`; shared product behavior is defined in `docs/SPEC.md`.

## Structure

Organize code by user-facing feature below `frontend/src/features`: `auth`, `dashboard`, `pilots`, `models`, `airfields`, `flights`, `batteries`, `maintenance`, `comments`, and `audit`.

Keep reusable primitives in `components`, layouts in `layouts`, routes in `router`, application state in `stores`, reusable behavior in `composables`, and HTTP access in `services`. Components must not construct raw endpoint URLs or implement authorization rules.

## API and State

Use the generated OpenAPI contract from `contracts/openapi.yaml` for API types and endpoint details. Centralize authentication, request errors, pagination, and retry behavior in shared services. Keep server state separate from local form state and preserve pagination/filter state during navigation.

The backend is the authority for permissions. The frontend may hide or disable controls based on the current role and managed pilots, but it must handle backend `401` and `403` responses correctly.

## UI and Tailwind

Use semantic HTML, responsive layouts, keyboard-accessible controls, visible focus states, labels, and status indicators that do not rely on color alone. Keep domain feature styles close to their feature and use shared Tailwind tokens/components for repeated patterns.

Every async view must define loading, empty, error, retry, and success states. Forms must display field-level validation and preserve user input after server errors.

## Verification

The frontend build must include TypeScript checking, automated tests for feature behavior, and a production build. Run the commands defined in `frontend/package.json` before integrating frontend changes.
