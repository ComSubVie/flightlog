# Feature-T16. Merge flight history from CSV and XLSX

## Intent

Allow ADMIN and authorized PILOT users to preview and merge human-authored or exported CSV/XLSX flight history, without introducing deletion or destructive replacement yet.

## Scope and contract

- Prerequisite: accepted Feature-T15 flight export/reference lookup and Feature-T7 manager-correction behavior. The JSON backup tickets are not prerequisites. Implement only Merge here; selected-scope Replace and deletion are Feature-T17.
- Add `POST /api/flight-transfers/preview` and `/import`, multipart `file`, required `format=csv|xlsx`, `mode` default `merge`, and required preview token on import. Reject unsupported modes including `replace` until Feature-T17. ADMIN may import across pilots; PILOT must currently manage every affected actual pilot, including both the existing and requested actual pilots on reassignment; VIEWER is forbidden. A creator's identity or shared model ownership alone never grants rights.
- Consume the exact schema and ordered headers documented by Feature-T15. References resolve only by existing stable keys; never create/update users, pilots, models, batteries or airfields. Import creates missing flight keys and updates matching ones while preserving public IDs, comments and audit history. Complete battery arrays replace prior associations. Validate new or changed associations against current flight rules; unchanged historical associations can round-trip even after a battery retired or model/pilot disassociation. Preserve cycle totals and unrelated resources, and add local audit evidence only for actual flight changes with the authenticated actor.
- CSV accepts UTF-8 with no BOM or exactly one leading BOM, LF/CRLF, quoted commas, doubled quotes, Unicode and quoted multiline fields. Preserve embedded BOM characters. Reverse the documented apostrophe protection without losing literal text and distinguish null from empty events. Reject malformed UTF-8, quoting, headers and row shapes.
- Import only the documented `Flights` XLSX worksheet, supporting standard shared and inline strings, numeric duration and boolean flags. Preserve whitespace/line breaks and require explicit ISO instant text, not Excel date serials. Ignore wholly empty rows but count them toward limits; reject populated invalid rows, formulas even with cached values, corrupt/missing workbook relationships, duplicate headers/keys, unsupported required cell types, macros/OLE, invalid schemas and external entities. Do not execute formulas/links or extract archive paths; reject duplicate, traversal and absolute ZIP names. Use only standard JDK ZIP/XML APIs and disable DTD/external entity resolution.
- Enforce inclusive data-file 64 MiB, expanded XLSX 128 MiB, 256 ZIP entries and 1,048,576 worksheet rows including header using actual streamed counts. Reject violations before mutation and preserve the existing 5 MiB model-image limit and its diagnostics. Preview makes no data/audit writes and binds identity, file bytes, format, mode and affected state. At commit recheck authorization and full proposed state in one transaction; mixed valid/invalid or permitted/denied rows are never partially applied or silently skipped.
- Use `ApiErrorResponse`: invalid file/format/encoding/schema/value/limits `400`, missing authentication `401`, insufficient role or pilot authority `403`, stale preview or identity conflict `409`. Annotate and regenerate contracts/types, including parameter defaults and key/date constraints.
- Add `Import flights` for ADMIN/PILOT on `/flights`; VIEWER sees export only. Merge defaults, show exact preview counts, prevent duplicate submissions, invalidate preview on file/format/identity change, ignore stale responses/navigation, preserve valid choices on error, close/refresh authoritative list/filter metadata on success while preserving usable filters/page, and restore invoker focus. Do not offer Replace until Feature-T17. Document supported schema, permissions and merge-only behavior in SPECs, README, backend guidelines and role guides.
- The prior unmerged `Feature-T8` branch's CSV codec in `a4d4de3052d1368dffa598cdfab0f8848857e8fc` may be selectively adapted, but its parser had no production import caller and its tests did not establish the full required scenario. Do not cherry-pick blindly or merge failed closeout state.

### Lesson provenance

None. Source: owner-requested split; original Feature-T8 flight import, CSV/XLSX and preview rules at Git revision `85b0b3a1dde2c4ce1baeafc8fac63f18bec34231`, path `harness/tickets/Feature-T8.md`.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths: `harness/plan.md`, `harness/tickets/Feature-T16.md`, `harness/tickets/done/Feature-T16.md`. Additional Orchestrator-closeout-only paths: None. Additional implementation paths: `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `README.md`, `backend/DEV-GUIDELINES.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, `docs/user-guide-content/viewer.md`, `frontend/tools/browser-check.mjs`, `frontend/tools/user-guide.node-test.mjs`.

## Mechanical checks (the Evaluator re-runs)

- `flight-merge-format-roundtrip`: export and import both CSV BOM variants and independently constructed shared/inline-string XLSX plus exported workbook across more than one maximum-sized page. Assert exact header/rows/keys/references, UTC timestamps, duration, mode, empty/multiple batteries, null/empty/Unicode/quoted multiline events, embedded BOM, literal apostrophes and all formula-sensitive prefixes; IDs, histories and cycles remain unchanged on no-op.
- `flight-merge-write-matrix`: ADMIN creates/updates across pilots; a PILOT updates a managed pilot's flight created by someone else. Deny VIEWER, unauthenticated callers and a PILOT touching unmanaged old/new pilots or relying on shared-model ownership. Cover reassignment, mixed permitted/denied files and revoked management between preview and commit, with exact no-partial-state/audit/cycle assertions.
- `flight-merge-validation-preview-limits`: independently authored malformed CSV/workbook fixtures cover invalid UTF-8/quoting/schema/values/keys, wrong-owner batteries, invalid model association, formulas with cached values, missing relationships, macros/OLE, XXE, duplicate/traversal ZIP entries and unsupported cells. Test inclusive and exceeded streamed file/expanded/entry/row limits, real-server multipart failures, valid-then-invalid atomicity, changed file/state/stale tokens, no preview writes and unchanged image limits.
- `flight-merge-ui`: browser and component scenarios cover ADMIN/PILOT allowed, VIEWER import absent, default Merge, counts, errors, preserved choices, stale/pending navigation and same-record revisit, successful list/filter refresh and focus. Use actual browser keyboard input to cancel after reads settle and assert no request starts across Cancel. Extend the synthetic `make user-guide` journey.
- From `backend/`, run `./gradlew test`, `./gradlew checkstyleMain`, `./gradlew generateOpenApi` and review ignored OpenAPI. From `frontend/`, generate/review tracked API types, run `npm run typecheck`, `npm test`, `npm run build`, and the configured root browser journey. Format exactly changed Markdown and run `git diff --check`.

## One-time manual verification

With synthetic ADMIN/PILOT/VIEWER fixtures, export both CSV BOM variants and XLSX from `/flights`, preview and merge each, then verify records and unchanged battery cycles. As PILOT update a managed actual pilot's flight and confirm a foreign-pilot file is denied atomically; as VIEWER verify import is absent. Exercise keyboard Cancel and failure handling. Report actual failed requests or missing prerequisites instead of using internal IDs or arbitrary delays.

## Acceptance criteria (the Evaluator judges)

1. CSV and XLSX merge round trips are faithful, safe, independently interoperable and bounded, verified by `flight-merge-format-roundtrip` and `flight-merge-validation-preview-limits`.
2. Actual-pilot authorization, preview binding, atomicity and untouched unrelated resources are enforced, verified by `flight-merge-write-matrix` and `flight-merge-validation-preview-limits`.
3. Role-correct UI, contract, documentation, refresh and keyboard/pending behavior pass `flight-merge-ui` and standard checks.
