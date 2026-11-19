# Feature-T15. Export flight history and lookup transfer references

## Intent

Let authenticated readers download filtered flight history as CSV or `.xlsx` and discover durable reference keys, independently of flight import.

## Scope and contract

- Prerequisite: accepted Feature-T10 stable identities. This ticket can proceed independently of all JSON backup/import tickets. Feature-T7's actual-pilot authorization remains unchanged.
- Add authenticated `GET /api/flight-transfers/export` with required `format=csv|xlsx`, existing pilot/model/airfield/battery/date filters and CSV-only `bom` default false. ADMIN, PILOT and VIEWER can export all flights readable under current policy, including every page, with existing UTC date semantics and valid header-only exports. Use safe attachments, `Cache-Control: no-store`, exact `text/csv; charset=UTF-8` or XLSX media type and format-aware `Accept` negotiation.
- Add authenticated paginated `GET /api/flight-transfers/references` with required resource kind `pilot|model|airfield|battery`, standard page/size and stable key/name/non-secret context. Pilot write eligibility must require both current ADMIN/PILOT role and current management permission; a manager demoted to VIEWER is not eligible. No credential fields or hidden internal identifiers are needed to author files.
- Define and document the exact ordered shared tabular headers, including `key`, `pilotKey`, `airfieldKey`, `modelKey`, `batteryKeys` as a JSON string array, `takeoffAt` UTC ISO instant, positive integer `durationSeconds`, `event`, `eventIsNull`, and already-implemented connection mode; display names are context, never identity. Null and empty events remain distinct. Document deterministic reversible apostrophe escaping for literal leading apostrophes and `=`, `+`, `-`, `@`, tab and carriage-return prefixes.
- CSV is UTF-8 with exactly the requested optional BOM and RFC 4180-style quoting, Unicode and multiline text. XLSX is a valid macro-free Office Open XML workbook with a `Flights` worksheet, text keys/timestamps/events, numeric duration and boolean null flag; formula-like values are string cells. Use only standard JDK ZIP/XML APIs and existing dependencies. Limit files to 64 MiB, expanded workbook bytes to 128 MiB, entries to 256 and worksheet rows to 1,048,576 including header, all inclusive; enforce actual streamed counts and fail instead of truncating.
- Add accessible `Export flights` to `/flights` for all authenticated roles, a format choice and CSV BOM checkbox. Preserve filters/page on download and surface errors/loading without blocking navigation; no Import control is required until Feature-T16. Document the schema and user-visible export in SPECs, README/backend guidelines and all three role guides.
- The unmerged `Feature-T8` branch has relevant flight export/reference code in `3cccbe0dc32938eff14720498dcd539041760a4f`, fixes in `be55821a3ae9318cfa3def657d9ca788a1ca72f8` and CSV primitives in `a4d4de3052d1368dffa598cdfab0f8848857e8fc`. Selectively adapt after review; the first commit also contains identity work and must not be blindly cherry-picked. Its existing tests do not establish this ticket's full acceptance.

### Lesson provenance

None. Source: owner-requested split; original Feature-T8 flight export, tabular schema and permissions at Git revision `85b0b3a1dde2c4ce1baeafc8fac63f18bec34231`, path `harness/tickets/Feature-T8.md`.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths: `harness/plan.md`, `harness/tickets/Feature-T15.md`, `harness/tickets/done/Feature-T15.md`. Additional Orchestrator-closeout-only paths: None. Additional implementation paths: `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `README.md`, `backend/DEV-GUIDELINES.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, `docs/user-guide-content/viewer.md`, `frontend/tools/browser-check.mjs`.

## Mechanical checks (the Evaluator re-runs)

- `flight-export-scope-pages`: use a synthetic dataset exceeding one maximum-sized page, duplicate names and later-page records; assert exact filtered key/row inventories for ADMIN/PILOT/VIEWER, every filter, UTC date boundaries, malformed filters and empty export. Verify paginated reference data and later-page writable pilots, including a demoted manager.
- `flight-export-csv-xlsx`: independently inspect complete ordered headers, each record's fields, null/empty events, Unicode/multiline/quotes, multiple/empty batteries, literal apostrophes, every formula prefix and exact BOM variants. Inspect XLSX ZIP content types/relationships, worksheet and cell types independently of the exporter; assert formula-like strings are not formulas. Test inclusive and exceeded byte, expanded-byte, entry and row limits and explicit failure.
- `flight-export-http-ui`: verify permitted/denied/unauthenticated callers, exact Accept/media, cross-format mismatches, filename and no-store headers, annotated parameters and generated types. Through real Chrome activate and save both CSV variants and XLSX, inspect saved files, maintain filters/page, and exercise pending navigation/error behavior. Extend `make user-guide` with synthetic fixtures.
- From `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, `./gradlew generateOpenApi` and review ignored OpenAPI. From `frontend/`, generate/review tracked types, run `npm run typecheck`, `npm test`, `npm run build`, and the configured root browser journey. Format exactly changed Markdown and run `git diff --check`.

## One-time manual verification

Use the isolated synthetic ADMIN/PILOT/VIEWER browser fixtures. On `/flights`, retain a filter and save CSV without/with BOM and XLSX using the export controls; inspect saved artifacts and verify role access. If Excel/LibreOffice is installed, open the workbook without repair; otherwise report that limitation and rely on independent ZIP/XML checks. Report failed prerequisites rather than bypassing the UI.

## Acceptance criteria (the Evaluator judges)

1. Authenticated readers can export every matching readable flight and lookup usable stable references, verified by `flight-export-scope-pages` and `flight-export-http-ui`.
2. CSV and XLSX are complete, safe, documented and correctly bounded; UI/API contracts remain role-correct, verified by `flight-export-csv-xlsx`, `flight-export-http-ui` and standard checks.
