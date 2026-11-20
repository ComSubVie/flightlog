# Frontend Development Guidelines

The frontend is a Vue 3 application using Vite, TypeScript, and Tailwind CSS. Functional behavior is defined in `frontend/SPEC.md`; shared product behavior is defined in `docs/SPEC.md`.

## Structure

Organize code by user-facing feature below `frontend/src/features`: `auth`, `dashboard`, `pilots`, `models`, `airfields`, `flights`, `batteries`, `maintenance`, `comments`, and `audit`.

Keep reusable primitives in `components`, layouts in `layouts`, routes in `router`, application state in `stores`, reusable behavior in `composables`, and HTTP access in `services`. Components must not construct raw endpoint URLs or implement authorization rules.

## API and State

Use the generated OpenAPI contract from `contracts/openapi.yaml` for API types and endpoint details. The OpenAPI document is generated from backend annotations and ignored by Git; do not hand-edit or commit it. The generated declarations at `src/api/schema.d.ts` are tracked. After a backend API change, first run `./gradlew generateOpenApi` from `backend/`, review the generated contract, then run `npm run api:types` from `frontend/` and review the type diff. Centralize authentication, request errors, pagination, and retry behavior in shared services. Keep server state separate from local form state and preserve pagination/filter state during navigation.

The backend is the authority for permissions. The frontend may hide or disable controls based on the current role and managed pilots, but it must handle backend `401` and `403` responses correctly.

## Airfield maps and external imagery

The shared native-browser map component owns viewport projection, tile visibility, pan/zoom, lifecycle cleanup, and marker geometry for airfield overview, detail, and coordinate selection. Keep the existing paginated register and numeric coordinate inputs as independent paths. Map read access does not imply write authorization, and valid coordinates outside Web Mercator coverage must remain exact and usable.

Request only visible raster tiles from `https://tile.openstreetmap.org/{z}/{x}/{y}.png`; retain normal browser caching, a valid origin/referrer, origin-only cross-origin referrer policy, and visible linked `OpenStreetMap contributors` attribution on every map. Follow the [OSMF tile usage policy](https://operations.osmfoundation.org/policies/tiles/). Do not proxy, prefetch, bundle, or cache-bust imagery, send application credentials or point/name data to the provider, request device location, or geocode. Explain that the external provider learns the viewed map area. Loading, blocked, failed, and retry states must not block lists or manual coordinate entry. Deterministic browser checks should use synthetic tile responses; they do not prove live OSM availability.

## UI and Tailwind

Use semantic HTML, responsive layouts, keyboard-accessible controls, visible focus states, labels, and status indicators that do not rely on color alone. Keep domain feature styles close to their feature and use shared Tailwind tokens/components for repeated patterns.

Every async view must define loading, empty, error, retry, and success states. Forms must display field-level validation and preserve user input after server errors.

## Verification

Run the configured scripts from `frontend/` after frontend code changes:

- `npm run typecheck`
- `npm test`
- `npm run build`

These are the scripts defined in `frontend/package.json`; do not substitute a build-only check for the test suite or typecheck. After API type generation, inspect the diff for `src/api/schema.d.ts` and run the applicable checks above. Documentation-only or harness-only changes do not require frontend builds unless they change frontend tooling or scripts.

## Markdown

Markdown prose and list-item text must not be hard-wrapped across source lines. Use the repository Prettier configuration (`proseWrap: "never"`) and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths>"` from the repository root before committing Markdown; then run `git diff --check`.
