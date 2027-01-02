# Plan

## Ticket status

- `to-do`: not started.
- `in-progress`: implementation or evaluation is active. A stopped run may leave this status until a continuation or explicit disposition.
- `awaiting-human`: implementation is paused for a named human decision or human-only acceptance check. It is nonterminal and must not hide an actionable defect.
- `done`: accepted by an Evaluator pass, by the responsible agent in the explicit lightweight lane, or by an authorized human. Record any unverified checks in the run.
- `failed`: terminal ticket failure. A later authorized continuation uses a new run and preserves prior history.

Run outcomes (`done`, `failed`, `stopped`, or `awaiting-human`) are distinct from ticket status. A preflight stop leaves the ledger unchanged. See `harness/roles/orchestrator.md` for closeout and continuation rules.

[Execution profiles](README.md) select a conservative lightweight lane or the full workflow. The shared lifecycle tool owns ledger edits for tool-managed runs. The executing agent owns lightweight acceptance. The Orchestrator and Evaluator retain full-lane coordination and independent acceptance. Tickets without profiles keep the existing manual full workflow. [Deferred token-usage improvements](token-usage-backlog.md) record the remaining optimization ideas.

Each ticket is implemented on a branch named exactly for its ticket ID and, after accepted closeout, merged with a merge commit into its starting branch. A blocking ticket runs on its own branch from the safely checkpointed parent ticket branch and is merged back there before the parent resumes. A ticket-branch `done` closeout is not a completed run until its merge succeeds; failed, stopped, and awaiting-human work is not merged.

## Tickets

Ticket specifications are the source of requirements. Create new specifications from [`templates/ticket.md`](templates/ticket.md), save open one-off tickets under `tickets/`, and move an accepted specification to `tickets/done/` only during closeout. This file is the status and navigation index; do not duplicate ticket requirements here. One-off types are `Agent-T<n>` for agent workflow/harness changes, `Feature-T<n>` for new application functionality, `Bug-T<n>` for correcting defective existing behavior or its API contract (including inaccurate generated API documentation), `Dev-T<n>` for development infrastructure/tooling, and `Optimization-T<n>` for improving performance, resource use, or efficiency. Optimization improves performance, resource use, or efficiency; correcting defective existing behavior remains Bug. Classify new tickets by primary deliverable. The completed Dev-T11 and Dev-T13 tickets are owner-approved historical Development classifications. Preserve their existing IDs and types. An audit finding is a separate repair ticket, not a change to the recurring audit. Split independent deliverables rather than misclassifying them. `Compliance-<nn>` definitions in `checks/` are recurring audits with cadence and a most-recent-run ledger; they retain the Auditor lifecycle and are not one-off tickets. Allocate the next unused positive integer independently within each one-off type across open and done specifications; never reuse an ID or overwrite a destination. Feature-T24 is allocated to its completed ticket. Its earlier draft was renamed to Dev-T13. Do not treat Feature-T24 as retired or aliased to Dev-T13. This rule does not permit reuse of any other historical ID. Agent and Compliance identifiers are retained.

The `Done on` column records the accepted closeout's local calendar date as `YYYY-MM-DD`; it is empty for every status other than `done`. Historical dates were backfilled from accepted closeout commits. The Orchestrator or shared lifecycle tool records the date alongside the done status. Successful merge verification remains required before reporting a completed run.

Preserve completed ticket specifications in the tracked `tickets/done/` directory; do not delete or move them elsewhere, since archived run records rely on them. Keep each accepted blocking child ticket in its type's table as `done`, with its specification in `tickets/done/`, after both child and parent closeout. Parent checkpoint preservation must not erase the child's identity.

### Bugs

| Ticket | Status | Specification | Done on | Tokens |
| --- | --- | --- | --- | --- |
| [Bug-T1](tickets/done/Bug-T1.md) | done | Correct the generated flight-list query contract | 2026-11-08 |  |
| [Bug-T2](tickets/done/Bug-T2.md) | done | Represent request validation constraints in OpenAPI | 2026-11-08 |  |
| [Bug-T3](tickets/done/Bug-T3.md) | done | Mark nullable API fields in the generated schema | 2026-11-08 |  |
| [Bug-T4](tickets/done/Bug-T4.md) | done | Document model-image upload limits in OpenAPI | 2026-11-08 |  |
| [Bug-T5](tickets/done/Bug-T5.md) | done | Scope OpenAPI error responses to applicable operations | 2026-11-08 |  |
| [Bug-T6](tickets/done/Bug-T6.md) | done | Reject passwords over the BCrypt byte limit | 2026-11-08 |  |
| [Bug-T7](tickets/done/Bug-T7.md) | done | Mark always-present response fields as required in OpenAPI | 2026-11-09 |  |
| [Bug-T8](tickets/done/Bug-T8.md) | done | Document forbidden responses only for applicable operations | 2026-11-09 |  |
| [Bug-T9](tickets/done/Bug-T9.md) | done | Read battery cycle counts correctly in browser checks | 2026-11-12 |  |
| [Bug-T10](tickets/done/Bug-T10.md) | done | Keep resource dialogs visible above application chrome | 2026-12-01 |  |
| [Bug-T11](tickets/done/Bug-T11.md) | done | Accept null connection mode in the generated backup flight schema | 2026-12-04 |  |
| [Bug-T12](tickets/done/Bug-T12.md) | done | Document only applicable error statuses on authentication operations | 2026-12-06 |  |
| [Bug-T13](tickets/done/Bug-T13.md) | done | Constrain backup import mode to merge or replace in OpenAPI | 2026-12-05 |  |
| [Bug-T14](tickets/done/Bug-T14.md) | done | Mark the flight-import preview scope as nullable in OpenAPI | 2026-12-04 |  |
| [Bug-T15](tickets/done/Bug-T15.md) | done | Use generated API types for remaining hand-written frontend request shapes | 2026-12-05 | 11353495 |
| [Bug-T16](tickets/done/Bug-T16.md) | done | Compare the browser-check backup preview file with its capture-time state | 2026-12-14 |  |
| [Bug-T17](tickets/done/Bug-T17.md) | done | Use consistent select control sizing and styling | 2026-12-16 |  |
| [Bug-T18](tickets/done/Bug-T18.md) | done | Align the Data transfer page with the application visual style | 2026-12-17 | 48410186 |
| [Bug-T19](tickets/done/Bug-T19.md) | done | Move battery pilot overrides into the preview table and style import inputs | 2026-12-19 | 29025965 |
| [Bug-T20](tickets/done/Bug-T20.md) | done | Align the battery health Reset filters button | 2026-12-20 | 11740503 |
| [Bug-T21](tickets/done/Bug-T21.md) | done | Anchor generated username and email schema patterns | 2026-12-21 | 9994592 |
| [Bug-T22](tickets/done/Bug-T22.md) | done | Constrain the flight-import preview mode to merge or replace | 2026-12-21 | 7780730 |
| [Bug-T23](tickets/done/Bug-T23.md) | done | Include the battery-import pilot-ID bounds in OpenAPI | 2026-12-21 | 9220424 |
| [Bug-T24](tickets/done/Bug-T24.md) | done | Use Rotor diameter for helicopter size | 2026-12-23 | 11382374 |
| [Bug-T25](tickets/done/Bug-T25.md) | done | Include model and pilot names in flight-import association errors | 2026-12-24 | 6968184 |
| [Bug-T26](tickets/done/Bug-T26.md) | done | Name the battery and actual pilot in flight-import battery errors | 2026-12-24 | 7093073 |
| [Bug-T27](tickets/done/Bug-T27.md) | done | Report all flight-import association mismatches in one response | 2026-12-24 | 12124211 |
| [Bug-T28](tickets/done/Bug-T28.md) | done | Deduplicate and group flight-import association mismatches in the combined message | 2026-12-24 | 9932899 |
| [Bug-T29](tickets/done/Bug-T29.md) | done | Align chart typography with the surrounding text | 2026-12-25 | 31059230 |
| [Bug-T30](tickets/done/Bug-T30.md) | done | Align model detail activity charts with pilot detail charts | 2026-12-25 | 13747191 |
| [Bug-T31](tickets/done/Bug-T31.md) | done | Let the reverse proxy accept the documented 64 MiB transfer files | 2026-12-29 | 27780123 |
| [Bug-T32](tickets/done/Bug-T32.md) | done | Update the stale battery-import override assertion in the user-guide node test | 2026-12-29 | 21888370 |
| [Bug-T33](tickets/done/Bug-T33.md) | done | Skip weather-backfill flights when provider values fail validation | 2027-01-01 | 9823170 |
| [Bug-T34](tickets/done/Bug-T34.md) | done | Derive battery-health chart series colors from the theme | 2027-01-01 | 28135890 |
| [Bug-T35](tickets/done/Bug-T35.md) | done | Make the calendar browser-check scenarios independent of the host date | 2027-01-01 | 10537552 |

### Development

| Ticket | Status | Specification | Done on | Tokens |
| --- | --- | --- | --- | --- |
| [Dev-T1](tickets/done/Dev-T1.md) | done | Add automated real-browser checks for critical user flows | 2026-11-11 |  |
| [Dev-T2](tickets/done/Dev-T2.md) | done | Generate role-specific user guides from verified browser journeys | 2026-11-12 |  |
| [Dev-T3](tickets/done/Dev-T3.md) | done | Improve user-guide screenshot context and reuse | 2026-11-14 |  |
| [Dev-T4](tickets/done/Dev-T4.md) | done | Add a file-seeded fresh development profile | 2026-11-15 |  |
| [Dev-T5](tickets/done/Dev-T5.md) | done | Isolate development-seed tests from operator data | 2026-11-16 |  |
| [Dev-T6](tickets/done/Dev-T6.md) | done | Reorganize the ADMIN guide around common workflows | 2026-11-23 |  |
| [Dev-T7](tickets/done/Dev-T7.md) | done | Improve PILOT and VIEWER guides with common workflows | 2026-11-23 |  |
| [Dev-T8](tickets/done/Dev-T8.md) | done | Use meaningful example data in the user guides | 2026-11-21 |  |
| [Dev-T9](tickets/done/Dev-T9.md) | done | Share development seed examples with the user guides | 2026-11-21 |  |
| [Dev-T10](tickets/done/Dev-T10.md) | done | Unify browser evidence directory configuration | 2026-11-23 |  |
| [Dev-T11](tickets/done/Dev-T11.md) | done | Fix exact Orchestrator learning closeout allowances | 2026-11-23 |  |
| [Dev-T12](tickets/done/Dev-T12.md) | done | Preserve nonblank validation boundaries | 2026-12-01 |  |
| [Dev-T13](tickets/done/Dev-T13.md) | done | Record optional battery metadata and unknown lifetime cycles | 2026-12-01 |  |
| [Dev-T14](tickets/done/Dev-T14.md) | done | Use Simple English for future harness prose changes | 2026-12-04 |  |
| [Dev-T15](tickets/done/Dev-T15.md) | done | Document FlightLog architecture with C4 views | 2026-12-06 |  |
| [Dev-T16](tickets/done/Dev-T16.md) | done | Add automatic database migrations | 2026-12-06 |  |
| [Dev-T17](tickets/done/Dev-T17.md) | done | Deploy FlightLog with PostgreSQL in Compose | 2026-12-07 |  |
| [Dev-T18](tickets/done/Dev-T18.md) | done | Reconcile developer-guide code-structure rules with the repository layout | 2026-12-06 |  |
| [Dev-T19](tickets/done/Dev-T19.md) | done | Decide and document the airfield-list pilotId filter | 2026-12-06 |  |
| [Dev-T20](tickets/done/Dev-T20.md) | done | Repair Agent-T47's relative specification link | 2026-12-06 |  |
| [Dev-T21](tickets/done/Dev-T21.md) | done | Correct PILOT and VIEWER airfield permission guidance and captures | 2026-12-09 | 86009372 |
| [Dev-T22](tickets/done/Dev-T22.md) | done | Correct the VIEWER guide's battery example and battery-record alt text | 2026-12-09 | 9508963 |
| [Dev-T23](tickets/done/Dev-T23.md) | done | Inspect the whole captured region of safe-scope guide screenshots | 2026-12-07 |  |
| [Dev-T24](tickets/done/Dev-T24.md) | done | Generate guide screenshots with an English browser locale | 2026-12-08 |  |
| [Dev-T25](tickets/done/Dev-T25.md) | done | Frame guide captures so their described content is visible and readable | 2026-12-08 |  |
| [Dev-T26](tickets/done/Dev-T26.md) | done | Add backend and frontend Docker health checks to Compose | 2026-12-09 |  |
| [Dev-T27](tickets/done/Dev-T27.md) | done | Upgrade PostgreSQL, Spring Boot, and Node LTS versions | 2026-12-09 |  |
| [Dev-T28](tickets/done/Dev-T28.md) | done | Add ArchUnit tests for backend layer boundaries | 2026-12-09 | 8492865 |
| [Dev-T29](tickets/done/Dev-T29.md) | done | Enforce acyclic backend service dependencies | 2026-12-09 | 3058244 |
| [Dev-T30](tickets/done/Dev-T30.md) | done | Reject same-class calls to Spring-advised methods | 2026-12-09 | 4043901 |
| [Dev-T31](tickets/done/Dev-T31.md) | done | Add Spring role naming rules to ArchUnit checks | 2026-12-09 | 3246792 |
| [Dev-T32](tickets/done/Dev-T32.md) | done | Move engagement target lookup behind a persistence boundary | 2026-12-09 | 6477621 |
| [Dev-T33](tickets/done/Dev-T33.md) | done | Publish FlightLog images and releases to GHCR | 2026-12-10 |  |
| [Dev-T34](tickets/done/Dev-T34.md) | done | Split backend architecture tests by concern | 2026-12-09 | 4292179 |
| [Dev-T35](tickets/done/Dev-T35.md) | done | Register OpenAPI formats in the frontend schema tests | 2026-12-12 |  |
| [Dev-T36](tickets/done/Dev-T36.md) | done | Replace deprecated RestTemplate usage with Spring client APIs | 2026-12-12 |  |
| [Dev-T37](tickets/done/Dev-T37.md) | done | Remove legacy compatibility code | 2026-12-12 | 60709287 |
| [Dev-T38](tickets/done/Dev-T38.md) | done | Validate the frontend toolchain and update vulnerable dependencies | 2026-12-13 | 6102246 |
| [Dev-T39](tickets/done/Dev-T39.md) | done | Correct stale flight-transfer overview documentation | 2026-12-16 |  |
| [Dev-T40](tickets/done/Dev-T40.md) | done | Base release notes on the previous published release | 2026-12-19 | 47919917 |
| [Dev-T41](tickets/done/Dev-T41.md) | done | Align architecture views with the production PostgreSQL database | 2026-12-20 | 8619427 |
| [Dev-T42](tickets/done/Dev-T42.md) | done | Correct H2-only image storage wording in the backend specification | 2026-12-20 | 9241282 |
| [Dev-T43](tickets/done/Dev-T43.md) | done | Repair stale relative links in completed ticket specifications | 2026-12-20 | 10936987 |
| [Dev-T44](tickets/done/Dev-T44.md) | done | Resolve broken code links in the legacy merge learning topic | 2026-12-20 | 13909554 |
| [Dev-T45](tickets/done/Dev-T45.md) | done | Link orphaned authored documentation from the repository index | 2026-12-20 | 6065158 |
| [Dev-T46](tickets/done/Dev-T46.md) | done | Add navigation structure to dense battery-health requirement blocks | 2026-12-20 | 7642009 |
| [Dev-T47](tickets/done/Dev-T47.md) | done | Convert Markdown flight logs to flight-import CSV and summaries | 2026-12-22 | 19034785 |
| [Dev-T48](tickets/done/Dev-T48.md) | done | Reconcile the frontend feature-layout guidance with the statistics feature | 2026-12-28 | 6638743 |
| [Dev-T49](tickets/done/Dev-T49.md) | done | Move source line numbers out of link destinations in three learning topics | 2026-12-28 | 12207686 |
| [Dev-T50](tickets/done/Dev-T50.md) | done | Link the component README files from the documentation index | 2026-12-28 | 5604391 |
| [Dev-T51](tickets/done/Dev-T51.md) | done | Split dense requirement blocks in specifications for navigation | 2026-12-28 | 14704399 |
| [Dev-T52](tickets/done/Dev-T52.md) | done | Include the synthetic disposable setup account in guide capture account allowlists | 2026-12-28 | 12874138 |
| [Dev-T53](tickets/done/Dev-T53.md) | done | Restore the PILOT maintenance form guide capture identity and viewer comment prerequisite | 2026-12-28 | 20137096 |
| [Dev-T54](tickets/done/Dev-T54.md) | done | Fit the PILOT battery record guide capture within the viewport | 2026-12-28 | 12123206 |
| [Dev-T55](tickets/done/Dev-T55.md) | done | Restore the ADMIN JSON merge preview guide capture identity | 2026-12-28 | 14349569 |
| [Dev-T56](tickets/done/Dev-T56.md) | done | Fit the VIEWER battery record guide capture within the viewport | 2026-12-28 | 10745784 |
| [Dev-T57](tickets/done/Dev-T57.md) | done | Document the English-locale user-guide command and host-locale rendering | 2026-12-29 | 564034 |
| [Dev-T58](tickets/done/Dev-T58.md) | done | Document the flight context properties in the backup field lists | 2026-12-29 | 8439176 |

### Features

| Ticket | Status | Specification | Done on | Tokens |
| --- | --- | --- | --- | --- |
| [Feature-T1](tickets/done/Feature-T1.md) | done | Airfield location as geolocation (GPS) | 2026-10-01 |  |
| [Feature-T2](tickets/done/Feature-T2.md) | done | Add model type and image | 2026-10-01 |  |
| [Feature-T3](tickets/done/Feature-T3.md) | done | Allow models to belong to multiple pilots | 2026-11-15 |  |
| [Feature-T4](tickets/done/Feature-T4.md) | done | Allow flights without assigned batteries | 2026-11-15 |  |
| [Feature-T5](tickets/done/Feature-T5.md) | done | Record optional per-cell resistance with battery charges | 2026-11-15 |  |
| [Feature-T6](tickets/done/Feature-T6.md) | done | Add model battery guides and flight battery combinations | 2026-11-17 |  |
| [Feature-T7](tickets/done/Feature-T7.md) | done | Allow pilot managers to edit their pilots' flights | 2026-11-16 |  |
| [Feature-T8](tickets/done/Feature-T8.md) | done | Import and export complete backups and flight history | 2026-11-20 |  |
| [Feature-T9](tickets/done/Feature-T9.md) | done | Display airfield maps and choose creation coordinates | 2026-11-20 |  |
| [Feature-T10](tickets/done/Feature-T10.md) | done | Establish durable transfer identities | 2026-11-17 |  |
| [Feature-T11](tickets/done/Feature-T11.md) | done | Export complete administrator JSON backups | 2026-11-18 |  |
| [Feature-T12](tickets/done/Feature-T12.md) | done | Merge legacy JSON seed files | 2026-11-18 |  |
| [Feature-T13](tickets/done/Feature-T13.md) | done | Merge complete JSON backups | 2026-11-18 |  |
| [Feature-T14](tickets/done/Feature-T14.md) | done | Replace application data from JSON backups | 2026-11-19 |  |
| [Feature-T15](tickets/done/Feature-T15.md) | done | Export flight history and lookup transfer references | 2026-11-19 |  |
| [Feature-T16](tickets/done/Feature-T16.md) | done | Merge flight history from CSV and XLSX | 2026-11-19 |  |
| [Feature-T17](tickets/done/Feature-T17.md) | done | Replace scoped flight history | 2026-11-19 |  |
| [Feature-T18](tickets/done/Feature-T18.md) | done | Prevent overlapping flights for the same model | 2026-11-21 |  |
| [Feature-T19](tickets/done/Feature-T19.md) | done | Record a shared takeoff and landing count per flight | 2026-11-21 |  |
| [Feature-T20](tickets/done/Feature-T20.md) | done | Add airfield metadata and manual MADB links | 2026-11-24 |  |
| [Feature-T21](tickets/done/Feature-T21.md) | done | Make airfields private or public | 2026-11-24 |  |
| [Feature-T22](tickets/done/Feature-T22.md) | done | Share private airfields with pilots | 2026-11-30 |  |
| [Feature-T23](tickets/done/Feature-T23.md) | done | Synchronize Aeroclub airfields | 2026-12-14 |  |
| [Feature-T24](tickets/done/Feature-T24.md) | done | Show the release version or build timestamp in the UI | 2026-12-12 | 33485256 |
| [Feature-T25](tickets/done/Feature-T25.md) | done | Manage user accounts and email logins | 2026-12-14 |  |
| [Feature-T26](tickets/done/Feature-T26.md) | done | Simplify airfield detail layout and controls | 2026-12-15 | 101669931 |
| [Feature-T27](tickets/done/Feature-T27.md) | done | Open airfield edits in a modal dialog | 2026-12-15 |  |
| [Feature-T28](tickets/done/Feature-T28.md) | done | Simplify pilot, model, battery, and flight detail pages | 2026-12-16 |  |
| [Feature-T29](tickets/done/Feature-T29.md) | done | Move flight transfers to the Data transfer view | 2026-12-16 |  |
| [Feature-T30](tickets/done/Feature-T30.md) | done | Add pilot profile images | 2026-12-17 | 109457376 |
| [Feature-T31](tickets/done/Feature-T31.md) | done | Allow batteries to belong to multiple pilots | 2026-12-17 | 125104976 |
| [Feature-T32](tickets/done/Feature-T32.md) | done | Export battery data as JSON, SQLite, CSV, and XLSX | 2026-12-17 | 57399454 |
| [Feature-T33](tickets/done/Feature-T33.md) | done | Import battery data from JSON and SQLite and convert legacy battery logs | 2026-12-19 | 168440647 |
| [Feature-T34](tickets/done/Feature-T34.md) | done | Show battery health charts for selected batteries | 2026-12-19 | 51918260 |
| [Feature-T35](tickets/done/Feature-T35.md) | done | Calculate battery health scores and show them in the battery list | 2026-12-19 | 82582987 |
| [Feature-T36](tickets/done/Feature-T36.md) | done | Improve battery register search and columns | 2026-12-19 | 50279956 |
| [Feature-T37](tickets/done/Feature-T37.md) | done | Simplify the battery detail summary layout | 2026-12-20 | 41586730 |
| [Feature-T38](tickets/done/Feature-T38.md) | done | Show battery health and per-battery charts on the battery detail page | 2026-12-20 | 66251507 |
| [Feature-T39](tickets/done/Feature-T39.md) | done | Show all-battery health charts in full-width tabs | 2026-12-20 | 31098988 |
| [Feature-T40](tickets/done/Feature-T40.md) | done | Record optional model metadata | 2026-12-22 | 75511190 |
| [Feature-T41](tickets/done/Feature-T41.md) | done | Add a retired model status | 2026-12-23 | 24919137 |
| [Feature-T42](tickets/done/Feature-T42.md) | done | Search and filter the models register | 2026-12-23 | 82104260 |
| [Feature-T43](tickets/done/Feature-T43.md) | done | Show model summary badges in the detail header | 2026-12-23 | 28543847 |
| [Feature-T44](tickets/done/Feature-T44.md) | done | Show flight counts and total flight time for pilots and models | 2026-12-24 | 36300422 |
| [Feature-T45](tickets/done/Feature-T45.md) | done | Add the flight statistics page, API, filters, and dashboard statistics | 2026-12-24 | 69919651 |
| [Feature-T46](tickets/done/Feature-T46.md) | done | Show pilot and model flight statistics and sort pilot and model registers | 2026-12-25 | 219063270 |
| [Feature-T47](tickets/done/Feature-T47.md) | done | Add mouseover information to all charts | 2026-12-27 | 85490875 |
| [Feature-T48](tickets/done/Feature-T48.md) | done | Add page number navigation to paginated lists | 2026-12-27 | 26529393 |
| [Feature-T49](tickets/done/Feature-T49.md) | done | Add sorting to the flights, batteries, and airfields registers | 2026-12-27 | 59748268 |
| [Feature-T50](tickets/done/Feature-T50.md) | done | Show hours in long flight durations | 2026-12-26 | 18567593 |
| [Feature-T51](tickets/done/Feature-T51.md) | done | Add optional flight context fields | 2026-12-29 | 86073596 |
| [Feature-T52](tickets/done/Feature-T52.md) | done | Suggest flight weather and wind from GeoSphere Austria | 2026-12-29 | 51235415 |
| [Feature-T53](tickets/done/Feature-T53.md) | done | Add copy-last-flight and clone-flight actions | 2026-12-30 | 60715919 |
| [Feature-T54](tickets/done/Feature-T54.md) | done | Add a single-flight delete endpoint and control | 2026-12-30 | 57674201 |
| [Feature-T55](tickets/done/Feature-T55.md) | done | Add flight and maintenance attachments | 2026-12-30 | 90207248 |
| [Feature-T56](tickets/done/Feature-T56.md) | done | Add flying-day summaries and a calendar view | 2026-12-30 | 86121974 |
| [Feature-T57](tickets/done/Feature-T57.md) | done | Add text search to pilot, airfield, and flight registers | 2026-12-30 | 119662477 |
| [Feature-T58](tickets/done/Feature-T58.md) | done | Add global search | 2026-12-30 | 75648232 |
| [Feature-T59](tickets/done/Feature-T59.md) | done | Add saved register and statistics views | 2026-12-31 | 109315886 |
| [Feature-T60](tickets/done/Feature-T60.md) | done | Add user theme and timezone preferences | 2026-12-31 | 112566157 |
| [Feature-T61](tickets/done/Feature-T61.md) | done | Use klima-v2-10min weather data and add pressure, humidity, and sun duration | 2026-12-30 | 76341694 |
| [Feature-T62](tickets/done/Feature-T62.md) | done | Fill missing flight weather values from GeoSphere Austria | 2026-12-30 | 46560011 |
| [Feature-T63](tickets/done/Feature-T63.md) | done | Add a SYNOP weather category to flight suggestions | 2026-12-31 | 123599906 |
| [Feature-T64](tickets/done/Feature-T64.md) | done | Show airfield usage metrics in the airfield register | 2027-01-02 | 103737623 |
| [Feature-T65](tickets/done/Feature-T65.md) | done | Show airfield current conditions and a 12-hour forecast | 2027-01-02 | 90974742 |
| [Feature-T66](tickets/Feature-T66.md) | to-do | Track storage charges and remind about full batteries |  |  |
| [Feature-T67](tickets/Feature-T67.md) | to-do | Suggest battery retirement from health score and cycle count |  |  |
| [Feature-T68](tickets/Feature-T68.md) | to-do | Record charger and charge-duration metadata with per-user chargers |  |  |

### Optimizations

| Ticket | Status | Specification | Done on | Tokens |
| --- | --- | --- | --- | --- |
| [Optimization-T1](tickets/done/Optimization-T1.md) | done | Run runner test files in parallel | 2026-12-21 | 18235897 |
| [Optimization-T2](tickets/done/Optimization-T2.md) | done | Cache compiled Java harness gates | 2026-12-21 | 15572364 |
| [Optimization-T3](tickets/done/Optimization-T3.md) | done | Report all out-of-scope paths in one commit-scope gate pass | 2026-12-21 | 18537422 |

### Agents

| Ticket | Status | Specification | Done on | Tokens |
| --- | --- | --- | --- | --- |
| [Agent-T44](tickets/done/Agent-T44.md) | done | Allow verified active-run ledger edits at revision preflight | 2026-11-23 |  |
| [Agent-T45](tickets/done/Agent-T45.md) | done | Resolve references to the undefined Compliance-06 check | 2026-12-16 | 10677932 |
| [Agent-T46](tickets/done/Agent-T46.md) | done | Remove references to the nonexistent root file | 2026-12-03 |  |
| [Agent-T47](tickets/done/Agent-T47.md) | done | Restore traceability for reused Agent ticket identifiers | 2026-12-03 |  |
| [Agent-T48](tickets/done/Agent-T48.md) | done | Merged into deferred Agent-T63 token-usage work | 2026-12-16 |  |
| [Agent-T49](tickets/done/Agent-T49.md) | done | Route draft audit tickets through Ticket Author refinement before dispatch | 2026-12-03 |  |
| [Agent-T50](tickets/done/Agent-T50.md) | done | Assign ownership of Learner dispatch, lesson status, and learner topics | 2026-12-03 |  |
| [Agent-T51](tickets/done/Agent-T51.md) | done | Decide the Auditor's role in audit learning capture | 2026-12-03 |  |
| [Agent-T52](tickets/done/Agent-T52.md) | done | Harden commit-scope path validation and remove stale declarations | 2026-12-03 |  |
| [Agent-T53](tickets/done/Agent-T53.md) | done | Decide which harness files Agent tickets may declare | 2026-12-03 |  |
| [Agent-T54](tickets/done/Agent-T54.md) | done | Align the Compliance-04 exclusion with the tracked archive location | 2026-12-03 | 16978768 |
| [Agent-T55](tickets/done/Agent-T55.md) | done | Define awaiting-human and stopped states for audit runs | 2026-12-03 |  |
| [Agent-T56](tickets/done/Agent-T56.md) | done | Decide how the Auditor's high thinking level is configured | 2026-12-03 |  |
| [Agent-T57](tickets/done/Agent-T57.md) | done | Decide the Feature-T8 title and ownership of plan row titles | 2026-12-03 |  |
| [Agent-T58](tickets/done/Agent-T58.md) | done | Decide the ticket types of Dev-T11 and Dev-T13 | 2026-12-03 |  |
| [Agent-T59](tickets/done/Agent-T59.md) | done | Decide how tracked documents link to untracked archived run evidence | 2026-12-03 |  |
| [Agent-T60](tickets/done/Agent-T60.md) | done | Make the Compliance-04 Prettier check cover Git-ignored tracked Markdown | 2026-12-03 |  |
| [Agent-T61](tickets/done/Agent-T61.md) | done | Decide whether to repair Markdown defects in tracked archived records | 2026-12-03 |  |
| [Agent-T62](tickets/done/Agent-T62.md) | done | Add navigation headings to Evaluator and Ticket Author roles | 2026-12-03 |  |
| [Agent-T63](tickets/done/Agent-T63.md) | done | Record actual ticket token usage with a post-run script | 2026-12-16 |  |
| [Agent-T64](tickets/done/Agent-T64.md) | done | Distinguish active ticket identities from ledger mentions in preflight | 2026-12-03 |  |
| [Agent-T65](tickets/done/Agent-T65.md) | done | Apply approved pending harness lesson proposals | 2026-12-04 |  |
| [Agent-T66](tickets/done/Agent-T66.md) | done | Run compliance audits on a shared branch | 2026-12-14 |  |
| [Agent-T67](tickets/done/Agent-T67.md) | done | Include verified learning topics in lifecycle closeout | 2026-12-09 |  |
| [Agent-T69](tickets/done/Agent-T69.md) | done | Authorize paused-run ticket amendments | 2026-12-14 |  |
| [Agent-T70](tickets/done/Agent-T70.md) | done | Pilot a short Orchestrator core with conditional procedures | 2026-12-14 |  |
| [Agent-T71](tickets/done/Agent-T71.md) | done | Fix stale preflight dispatch-guidance self-test | 2026-12-15 | 10334490 |
| [Agent-T72](tickets/done/Agent-T72.md) | done | Move conditional Orchestrator rules to procedures and apply lesson proposals | 2026-12-15 | 18166511 |
| [Agent-T73](tickets/done/Agent-T73.md) | done | Harden tool-managed run-log and closeout-topic checks | 2026-12-15 | 16507202 |
| [Agent-T74](tickets/done/Agent-T74.md) | done | Split Evaluator contract into core and conditional procedures | 2026-12-15 |  |
| [Agent-T75](tickets/done/Agent-T75.md) | done | Split Implementor contract into core and conditional procedures | 2026-12-15 |  |
| [Agent-T76](tickets/done/Agent-T76.md) | done | Align lightweight handoff with required learning declarations | 2026-12-15 | 7352473 |
| [Agent-T77](tickets/done/Agent-T77.md) | done | Update allocation guidance for the allocated Feature-T24 ID | 2026-12-15 | 6262660 |
| [Agent-T78](tickets/done/Agent-T78.md) | done | Apply contract-split consistency follow-ups | 2026-12-15 | 7483559 |
| [Agent-T79](tickets/done/Agent-T79.md) | done | Apply harness declaration and compliance guidance follow-ups | 2026-12-15 | 5642359 |
| [Agent-T80](tickets/done/Agent-T80.md) | done | Apply Feature lesson proposals to harness role guidance | 2026-12-15 | 7373512 |
| [Agent-T81](tickets/done/Agent-T81.md) | done | Split Ticket Author contract into core and conditional procedures | 2026-12-15 | 34889174 |
| [Agent-T82](tickets/done/Agent-T82.md) | done | Split Auditor contract into core and conditional procedures | 2026-12-15 | 18440728 |
| [Agent-T83](tickets/done/Agent-T83.md) | done | Apply remaining pending harness lesson proposals | 2026-12-15 | 10797568 |
| [Agent-T84](tickets/done/Agent-T84.md) | done | Record explicit run token-usage metadata for token-usage.mjs | 2026-12-16 | 13737717 |
| [Agent-T85](tickets/done/Agent-T85.md) | done | Record explicit token-usage metadata for manual full-lane runs | 2026-12-16 | 14597407 |
| [Agent-T86](tickets/done/Agent-T86.md) | done | Restore bounded multi-pass revision cycles in tool-managed full-lane runs | 2026-12-17 | 44238080 |
| [Agent-T87](tickets/done/Agent-T87.md) | done | Decide who repairs relative links in completed ticket specifications | 2026-12-20 | 20551914 |
| [Agent-T88](tickets/done/Agent-T88.md) | done | Decide the nonexistent rubric-assessment document path in the Auditor contract | 2026-12-20 | 8030971 |
| [Agent-T89](tickets/done/Agent-T89.md) | done | Restore Orchestrator and Implementor cores to their recorded word targets | 2026-12-21 | 36757472 |
| [Agent-T90](tickets/done/Agent-T90.md) | done | Reference retained command evidence across full-lane artifacts | 2026-12-21 | 11486925 |
| [Agent-T91](tickets/done/Agent-T91.md) | done | Restore split role cores to their recorded word targets after Agent-T90 | 2026-12-21 | 14756442 |
| [Agent-T92](tickets/done/Agent-T92.md) | done | Record owner decisions on check reports, learning declarations, and model comparisons | 2026-12-21 | 6546747 |
| [Agent-T93](tickets/done/Agent-T93.md) | done | Update Orchestrator tool-managed run inputs and run-log procedures | 2026-12-21 | 49378362 |
| [Agent-T94](tickets/done/Agent-T94.md) | done | Document manual-run status and learning-topic closeout procedures | 2026-12-21 | 9304103 |
| [Agent-T95](tickets/done/Agent-T95.md) | done | Run declared profile checks before automatic module checks | 2026-12-21 | 8501065 |
| [Agent-T96](tickets/done/Agent-T96.md) | done | Validate learning declarations and tool-managed check evidence | 2026-12-21 | 11796771 |
| [Agent-T97](tickets/done/Agent-T97.md) | done | Clarify split-ticket sizing and diagram-change acceptance rules | 2026-12-21 | 5449840 |
| [Agent-T98](tickets/done/Agent-T98.md) | done | Align formatter verification and merge commit message rules | 2026-12-21 | 11503073 |
| [Agent-T99](tickets/done/Agent-T99.md) | done | Harden bounded audit command evidence and exclusion rules | 2026-12-21 | 10692235 |
| [Agent-T100](tickets/done/Agent-T100.md) | done | Align recurring Compliance check definitions and follow-up repair rules | 2026-12-21 | 23189360 |
| [Agent-T101](tickets/done/Agent-T101.md) | done | Separate declaration-only corrections from technical rejection | 2026-12-22 | 19814809 |
| [Agent-T102](tickets/done/Agent-T102.md) | done | Reconcile role-core word counts with recorded targets and the item 3 measurements | 2026-12-28 | 8074535 |

Use the [Ticket Author role](roles/ticket-author.md) to create or refine one bounded ticket. Use the [Orchestrator role](roles/orchestrator.md) to run implementation and evaluation.

Use the [Archiver role](roles/archiver.md) for explicit archive maintenance of settled lessons and fully learned completed runs, or for specifically owner-requested exceptions with unresolved blockers recorded. Archiving does not apply or resolve proposals or change ticket/check status.

## Compliance checks

Check definitions under `harness/checks/` own their scope and criteria. The ledger records the most recent run; a check is never marked done or failed.

| Check | Cadence | Last run | Result | Run | Description |
| --- | --- | --- | --- | --- | --- |
| [Compliance-01](checks/Compliance-01.md) | Monthly and after SPEC or developer-guide changes | 2026-12-28T22:30:07+0100 | findings: 1 ticketed (Bug-T31) | Compliance-01-20261228-2230 | Specification and guideline consistency |
| [Compliance-02](checks/Compliance-02.md) | After API changes and at least monthly | 2026-12-28T22:41:28+0100 | clean | Compliance-02-20261228-2241 | OpenAPI contract and generated-type compliance |
| [Compliance-03](checks/Compliance-03.md) | After any agent, gate, ticket-template, or plan-workflow change and at least monthly | 2026-12-28T22:48:23+0100 | findings: 1 fixed | Compliance-03-20261228-2248 | Agent role and harness consistency |
| [Compliance-04](checks/Compliance-04.md) | Weekly and after documentation moves or renames | 2026-12-28T22:58:55+0100 | clean | Compliance-04-20261228-2258 | Markdown links and formatting |
| [Compliance-05](checks/Compliance-05.md) | Quarterly and before each planning session | 2026-12-28T23:06:11+0100 | findings: 1 fixed, 1 duplicate (Bug-T31) | Compliance-05-20261228-2306 | Authored documentation health and staleness |
| [Compliance-07](checks/Compliance-07.md) | After Dev-T2 is accepted, after guide-generator changes, and before releases that include guide changes | 2026-12-28T23:15:04+0100 | findings: 2 ticketed (Bug-T32, Dev-T57) | Compliance-07-20261228-2315 | Generated user-guide completeness, accuracy, and privacy |

## Ticket token usage

| Group         | Recorded tickets | Tokens     |
| ------------- | ---------------- | ---------- |
| Bugs          | 19               | 317998162  |
| Development   | 29               | 433698811  |
| Features      | 38               | 2936409055 |
| Optimizations | 3                | 52345683   |
| Agents        | 32               | 499314764  |
| Total         | 121              | 4239766475 |
