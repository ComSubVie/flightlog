# Dev-T15. Document FlightLog architecture with C4 views

## Intent

Developers need a clear view of how FlightLog parts connect. Add a Markdown page under `docs` with C4 views and enough plain text for readers who cannot see the diagrams.

## Scope and contract

- Add `docs/architecture.md`. Explain the system boundary, running parts, and main internal parts in Simple English. A system-context view shows users and outside services. A container view shows running parts. A component view shows main parts inside one running part.
- Include four Mermaid `flowchart` diagrams in fenced Markdown blocks: system context, containers, frontend components, and backend components. Mark people, the FlightLog system boundary, running containers, internal components, data stores, and external services with clear labels. Label every connection with the call or data it represents. Use normal Mermaid flowchart syntax, not PlantUML or custom syntax. Keep each diagram's source in the Markdown page. Do not add generated images, duplicate diagram files, renderer packages, services, or build steps.
- The context view and its text must identify `ADMIN`, `PILOT`, and `VIEWER` as the current user roles, the FlightLog system boundary, the user's browser, and the confirmed external services. Show that the browser's map code requests visible OpenStreetMap tiles directly and that the frontend stylesheet loads Google Fonts. Do not show the backend as a tile or font proxy. Check source and runtime configuration for any other current external services; do not invent services.
- The container view must show the Vue 3 frontend, Spring Boot REST backend, and H2 in-memory database. Explain that Docker Compose uses Nginx to serve the frontend and proxy `/api` requests, while local development uses Vite for the frontend and its API proxy. Show that H2 is part of the backend runtime, not a separate Compose service. Show the browser's direct requests to OpenStreetMap and Google Fonts.
- Explain that airfield website URLs and MA-DB references are user-initiated browser links, not server-side integrations. FlightLog does not fetch MA-DB data.
- The frontend component view must reflect the actual router, layouts, feature views, authentication store, API service/client, and their connections. The backend component view must reflect the actual security/authentication code, feature controllers, services, repositories, and data store. Group feature areas where useful; do not try to list every class, endpoint, or feature.
- Add short text for each view. Explain its actors or parts, their responsibilities, and the important connections. The text must remain useful if the diagrams do not render. Link source files near the claims they support, using relative Markdown links in the new page. Check claims against source code and runtime configuration, not only against existing specifications.
- Use the current sources, including `docs/SPEC.md`, `backend/DEV-GUIDELINES.md`, `backend/src/main/resources/application.yml`, `backend/src/main/java/com/flightlog/backend/user/UserRole.java`, `backend/src/main/java/com/flightlog/backend/security/`, `compose.yaml`, both container Dockerfiles, `frontend/nginx.conf`, `frontend/vite.config.ts`, `frontend/src/router/index.ts`, `frontend/src/stores/auth.ts`, `frontend/src/services/flightlogApi.ts`, `frontend/src/api/client.ts`, `frontend/src/style.css`, `frontend/src/features/resources/airfieldMapGeometry.ts`, `frontend/src/features/resources/ResourceListView.vue`, and `frontend/src/features/resources/ResourceDetailView.vue`. Check other relevant source files as needed.
- The repository has no PlantUML renderer or documentation build. Mermaid flowcharts render in GitHub Markdown without a project dependency. Verify the page in the repository's normal rendered Markdown view; do not use an external rendering service.
- The current scope gate rejects new documentation paths. Add only the exact declarable path `docs/architecture.md` to `harness/gates/commit-scope.java` and add positive and negative self-tests for that path. Do not add a directory, prefix, wildcard, or any other new path.
- Do not change existing specifications, guides, or other documentation. Do not edit generated documentation under `docs/user-guide/`, application source, API contracts, or runtime behavior.
- Prerequisite: [Dev-T14](Dev-T14.md) must be accepted before this ticket starts. Both tickets change `harness/gates/commit-scope.java`, and Dev-T14 requires its own exact set of new declarations. Preserve all gate behavior and declarations established by Dev-T14.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T15.md`
- `harness/tickets/done/Dev-T15.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `docs/architecture.md`
- `harness/gates/commit-scope.java`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- `architecture-doc-exact-scope` in `java harness/gates/commit-scope.java --self-test`: `docs/architecture.md` passes only when that exact path is declared; it fails when undeclared. A neighboring path such as `docs/architecture-extra.md` remains rejected even when the new page is declared. Directory and wildcard declarations such as `docs/` and `docs/*.md` remain rejected. All existing scope-gate tests, including Dev-T14's exact declarations, pass.

Manual checks:

- `architecture-content-and-source-review`: compare each view and its text with the listed source files. Confirm the three roles, system boundary, frontend and backend runtime parts, H2 data store, direct browser requests to OpenStreetMap and Google Fonts, and the difference between those services and user-initiated airfield website or MA-DB links. Confirm that FlightLog does not fetch MA-DB data, each main claim has a working source link, and the text explains the architecture without relying on diagrams. This review is manual because semantic accuracy cannot be checked by a Markdown formatter.
- `architecture-render-and-link-review`: open `docs/architecture.md` in the repository's normal rendered Markdown view. Confirm all four Mermaid diagrams render, the text is readable, and each relative source link opens the intended file. Do not use a third-party renderer. This check is manual because the repository has no Mermaid validator or documentation build.
- `implementation-boundary-review`: inspect the changed-file list. Confirm that only `docs/architecture.md` and `harness/gates/commit-scope.java` changed for implementation, and that no application code, generated documentation, existing specification, guide, or runtime behavior changed.

Standard project checks:

- This documentation and harness change does not need an application build or application tests.
- Run `java harness/gates/commit-scope.java --self-test` from the repository root.
- Check relative links and Markdown structure using the process in `harness/checks/Compliance-04.md`. Confirm `frontend/node_modules/.bin/prettier` is available, then run `frontend/node_modules/.bin/prettier --check docs/architecture.md`.
- Before committing, run `make -o install format-markdown FILES="docs/architecture.md"` from the repository root, then run `git diff --check`.

## One-time manual verification

- Open `docs/architecture.md` in the repository's normal rendered Markdown view. Check that the four diagrams render as diagrams, not as code, and that the source links open the intended files.
- Review every diagram and its nearby text against the linked source files. Confirm the system boundary, three user roles, Vue frontend, Spring Boot backend, H2 in-memory store, Nginx and Vite modes, and direct browser requests to OpenStreetMap tiles and Google Fonts. Confirm that airfield website URLs and MA-DB references are user-initiated links and that FlightLog does not fetch MA-DB data. Record any other external service only when source and runtime configuration confirm it.

## Acceptance criteria

- `docs/architecture.md` contains one system-context view, one container view, one frontend component view, and one backend component view. Each view and its text show the required actors or parts, boundaries, connections, data store, and confirmed external services, including browser requests to OpenStreetMap and Google Fonts.
- The diagrams and the text agree with current source code and runtime configuration. The page links to sources for its main claims, and its text explains the architecture without requiring the diagrams. The manual `architecture-content-and-source-review` confirms these points.
- All four Mermaid diagrams render in the repository's normal Markdown view, and every relative source link resolves to the intended file. The manual `architecture-render-and-link-review` confirms these points.
- The scope gate accepts only the new exact `docs/architecture.md` declaration and rejects undeclared, neighboring, directory, and wildcard paths. The `architecture-doc-exact-scope` self-test and all existing scope-gate self-tests pass.
- The change stays within the two implementation paths listed in `Scope-gate allowances`. No existing documentation or specification, generated documentation, application code, API contract, or runtime behavior changes. Markdown checks pass. No application build or application tests are required.

## Optional: Specification changes

None.
