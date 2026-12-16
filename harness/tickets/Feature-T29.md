# Feature-T29. Move flight transfers to the Data transfer view

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "docs/SPEC.md",
    "docs/user-guide-content/admin.md",
    "docs/user-guide-content/pilot.md",
    "docs/user-guide-content/viewer.md",
    "frontend/SPEC.md",
    "frontend/src/features/dataTransfer/DataTransferView.test.ts",
    "frontend/src/features/dataTransfer/DataTransferView.vue",
    "frontend/src/features/resources/ResourceListView.test.ts",
    "frontend/src/features/resources/ResourceListView.vue",
    "frontend/src/layouts/AppLayout.test.ts",
    "frontend/src/layouts/AppLayout.vue",
    "frontend/src/router/index.ts",
    "frontend/tools/browser-check.mjs",
    "frontend/tools/user-guide.node-test.mjs"
  ],
  "checks": [
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "typecheck"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "test"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "build"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "browser-check"]
    }
  ]
}
```

## Intent

The Flights register currently contains the flight **Export flights** controls, including the export format selector and CSV BOM option, and the **Import flights** controls, including the import format selector, mode, scope, file input, preview, and confirmation. The `/data-transfer` view is currently administrator-only and holds the complete JSON backup download and JSON backup import. The owner wants the flight transfer controls moved to the Administration **Data transfer** view, visible to non-administrator users, while the complete JSON backup remains administrator-only.

## Scope and contract

- This ticket changes only the UI location of the flight transfer controls, navigation and route access, related frontend tests and browser checks, and the affected specifications and user-guide text. Do not change backend endpoints, authorization, validation, transfer formats, stored data, OpenAPI contracts, generated frontend API types, or administrator backup behavior.
- Remove all flight import and export controls from `/flights` for every role. The Flights register keeps its filters, pagination, rows, detail links, and flight creation and correction controls. It must not show an export format selector, CSV BOM option, **Export flights** button, or **Import flights** button or panel.
- Show **Data transfer** in the shared sidebar under the Administration group for every authenticated role (`ADMIN`, `PILOT`, and `VIEWER`), and let every authenticated role open `/data-transfer`. Keep **Users & access** visible only to `ADMIN`. Render the Administration group label for every authenticated role and never show an empty group. Remove the administrator route restriction from `/data-transfer`; unauthenticated access still redirects to login, and `/users` keeps its administrator-only redirect for non-admin users.
- Keep one accessible `/data-transfer` page with the heading `Data transfer`. Show these sections by role:
  - Every authenticated role sees the flight export section.
  - `ADMIN` and `PILOT` see the flight import section. `VIEWER` does not see the **Import flights** button or import panel.
  - Only `ADMIN` sees the complete JSON backup download, its sensitive-file warning, and the JSON backup import section. Do not show those warning or backup controls to `PILOT` or `VIEWER`. Keep the existing backup export and backup import behavior unchanged.
- Move the existing flight export controls to the Data transfer view without filter controls. Keep the accessible format selector with id `flight-export-format`, CSV and XLSX options, CSV as the initial format, the **Include UTF-8 BOM** checkbox shown only for CSV with BOM off by default, and the **Export flights** button with its pending text `Preparing export…`. Keep the existing `.flight-export-controls` class and status and error roles. The export sends no pilot, model, airfield, battery, or date filters and downloads every flight the caller may read across all pages, not just the first page. Keep the existing pending, error, success (`Saved <filename>`), browser download, and stale-response behavior. Keep navigation available while an export is pending, show its loading and error states accessibly, and ignore late completion after route navigation or unmount.
- Move the existing flight import controls to the Data transfer view with their current behavior. Keep the **Import flights** button for `ADMIN` and `PILOT`, the `.flight-import` panel, and the existing control ids and accessible labels (`flight-import-mode`, `flight-import-format`, `flight-import-file`, `flight-replace-from`, and `flight-replace-to`). Selecting **Import flights** opens the panel. The panel keeps Merge as the default, the explicit **Replace scoped history** choice, loading every writable pilot reference page, ambiguous and read-only option states, optional inclusive UTC date bounds, the scoped-history removal warning, the CSV/XLSX format selector, the file input accept rules, exact read-only preview counts, separate destructive confirmation, duplicate request prevention, invalidation on file, format, mode, scope, identity, or route changes, error retention, and stale-response guards. Keep navigation available while an import request is pending. **Cancel** discards the draft, starts no import request, closes the panel, and returns focus to the **Import flights** button. After a successful import, close the panel, report the authoritative server counts while remaining on `/data-transfer`, and return focus to the **Import flights** button. The old flight-register refresh and filter/page preservation requirements for import no longer apply because import no longer runs on `/flights`.
- Keep the existing flight transfer component and browser-check selectors meaningful where possible, including `.flight-export-controls`, `.export-bom`, `.flight-import`, `.pilot-scope`, `.scope-summary`, `.replace-warning`, `.replace-confirm`, and the control ids above. Existing backup selectors must be scoped to the backup sections because flight transfer buttons now share the Data transfer page.
- Keep the existing guide capture names `admin-data-transfer-desktop`, `admin-flight-import-desktop`, `pilot-flight-export-controls`, `pilot-flight-import-desktop`, and `viewer-flight-export-controls` and their role mappings. Update their browser-check routes and targets to `/data-transfer`, and update their guide descriptions to show the Data transfer workspace. Keep capture privacy scopes and synthetic fixtures unchanged.
- Update `frontend/SPEC.md`: the Navigation and Screens bullet beginning `A paginated /flights register with accessible authenticated CSV/XLSX export controls` must no longer assign export controls to `/flights`; the data-transfer view bullet beginning `An administrator-only /data-transfer view` must describe a view available to all authenticated roles with role-appropriate flight transfer sections and the administrator-only complete backup; the Permissions in the UI bullet beginning `Only ADMIN sees the data-transfer navigation and view` must state that all authenticated roles see Data transfer, while Users & access and complete backups remain administrator-only; the Interaction Requirements bullet beginning `**Export flights** is available to every authenticated role` must describe the Data transfer export with no filter controls and all readable flights; the bullet beginning `**Import flights** is available on /flights` must describe import on `/data-transfer` for `ADMIN` and `PILOT`, with no flight-register refresh requirement; the backup bullet beginning `The data-transfer view keeps backup export separate from JSON import` must keep its existing backup rules and state that backup sections are administrator-only.
- Update `docs/SPEC.md` in the paragraph beginning ``GET /api/flight-transfers/references` is authenticated and paginated`: replace the `/flights` export controls statement with the `/data-transfer` flight export controls available to all authenticated roles, downloading every readable flight without filter controls, while keeping backup access administrator-only. Keep the existing API filtering, authorization, format, and limit rules unchanged.
- Update `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` so flight export and import steps use **Data transfer** under Administration instead of **Flights**, describe the complete readable export without Flights filters, keep the role limits (import for ADMIN and PILOT only, backup for ADMIN only), and update the capture alternative text to describe the Data transfer workspace. Each capture reference stays in its owning guide and keeps its capture name.
- Prerequisites: None.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T29.md`
- `harness/tickets/done/Feature-T29.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `docs/SPEC.md`
- `docs/user-guide-content/admin.md`
- `docs/user-guide-content/pilot.md`
- `docs/user-guide-content/viewer.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`

The frontend source and test paths are covered by the built-in `frontend/src/` allowance. The seven listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `data-transfer-role-visibility`: update `frontend/src/features/dataTransfer/DataTransferView.test.ts` and `frontend/src/layouts/AppLayout.test.ts`. Assert `ADMIN` sees the backup download, backup import, flight export, and flight import; `PILOT` sees flight export and flight import but no backup warning, backup download, or backup import controls; `VIEWER` sees flight export but no flight import and no backup controls. Assert the sidebar shows **Data transfer** for every role and shows **Users & access** only to `ADMIN`. Assert the Administration group label is present for every role and the shared build metadata footer behavior remains unchanged.
- `data-transfer-flight-export`: update `frontend/src/features/dataTransfer/DataTransferView.test.ts`. For every authenticated role, assert the export controls are present, CSV is the initial format, the BOM checkbox is shown only for CSV and defaults off, and clicking **Export flights** calls `flightlogApi.flightTransfers.export` with the selected format and BOM and with no pilot, model, airfield, battery, or date filter values. Assert the browser download starts, `Saved <filename>` appears, errors appear accessibly without a download, and a pending response after unmount or route navigation does not create a stale download or success message.
- `data-transfer-flight-import`: move the flight import component regressions from `frontend/src/features/resources/ResourceListView.test.ts` to `frontend/src/features/dataTransfer/DataTransferView.test.ts` and keep their assertions. Cover the `ADMIN` and `PILOT` import button and panel, the default Merge mode, the CSV/XLSX format selector, Replace scoped history, loading every writable pilot page, ambiguous and read-only options without internal keys, inclusive date bounds, exact preview counts with no writes, separate confirmation, preserved choices after errors, duplicate request prevention, preview invalidation on file, format, mode, scope, identity, and route changes, stale responses after away-and-back navigation, keyboard Cancel that starts no request and restores focus to **Import flights**, and successful commit that reports authoritative counts and restores focus to **Import flights**. Assert `VIEWER` sees no **Import flights** button or panel.
- `flights-register-no-transfer-controls`: update `frontend/src/features/resources/ResourceListView.test.ts`. For `ADMIN`, `PILOT`, and `VIEWER`, assert `/flights` renders no **Export flights** button, **Import flights** button, export or import format selector, or CSV BOM control, and that no flight transfer API method is called by the register. Keep the existing register filters, pagination, and battery register checks passing.
- `data-transfer-backup-regression`: keep the existing `frontend/src/features/dataTransfer/DataTransferView.test.ts` backup download, preview, replace, reauthentication, cancel focus, error retention, duplicate prevention, and stale-response tests passing for `ADMIN`, using backup-scoped selectors that do not match the flight transfer controls.
- Browser check updates in `frontend/tools/browser-check.mjs`:
  - Update `assertShell` to require the **Data transfer** navigation link for `ADMIN`, `PILOT`, and `VIEWER`, while keeping **Users & access** administrator-only.
  - Replace the `PILOT` and `VIEWER` `data-transfer controls and route are admin-only` scenarios with role access checks. For every role, open `/data-transfer` directly and assert the Data transfer view renders without redirection. Assert `ADMIN` sees the backup warning and download, `PILOT` sees flight export and import without backup controls, and `VIEWER` sees flight export only without import or backup controls. Keep the direct `/api/data-transfers/backup` `403` assertions for `PILOT` and `VIEWER`; keep `/users` administrator-only shell and route checks.
  - Update the `ADMIN: consistent select controls` scenario to verify the flight export and import selects and the backup mode select on `/data-transfer` with the existing select presentation checks, and assert the flight export and import selects are absent from `/flights`.
  - Update the flight export browser scenarios (`flight-export-admin-saved-files`, `flight-export-pilot-saved-files`, `flight-export-viewer-saved-files`, `flight-export-pending-navigation`, and `flight-export-error-state`) to start on `/data-transfer`, click the flight export control there, and assert no flight filter controls exist on that view. Keep the saved-file byte checks, filename and media/cache checks, CSV BOM variants, XLSX, all-role coverage, stale navigation prevention, and error-state behavior. Compare each saved file with the complete readable flight set across all pages instead of the old filtered page subset; remove the old filter and page retention assertions.
  - Update the flight import browser journeys (`flight-import-admin-roundtrip`, `flight-import-pilot-authorization`, `flight-import-viewer-visibility`, `flight-replace-scoped-ui`, and `flight-import-pending-same-route-revisit`) to open the import flow from `/data-transfer` and keep their existing authorization, roundtrip, counts, scope, confirmation, keyboard cancel and focus, invalid-file retention, duplicate, and away-and-back stale-response assertions. For the away-and-back scenario, navigate away and back to `/data-transfer`. Assert `/flights` has no **Import flights** control for any role. Do not require a flight register reload after import; assert the success summary and restored **Import flights** focus on `/data-transfer`.
  - Update the capture definitions `admin-flight-import-desktop`, `pilot-flight-export-controls`, `pilot-flight-import-desktop`, and `viewer-flight-export-controls` to route `/data-transfer` and retain their names, roles, and targets. Update `frontend/tools/user-guide.node-test.mjs` exact capture inventory routes and any capture-call assertion to match the new locations and labels while keeping all capture names, role mappings, and privacy scopes unchanged.
- `transfer-documentation-review`: review `frontend/SPEC.md`, `docs/SPEC.md`, and `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` against the implemented behavior. Confirm no stale statement places flight import or export on `/flights`, claims `/data-transfer` or its backup sections are hidden from all non-admin users, or claims flight export applies Flights filters. Record the review evidence in the handoff.

Standard project checks:

- From `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. `npm test` includes the Vitest suite plus `tools/browser-check.lifecycle.mjs` and `tools/user-guide.node-test.mjs`. The configured browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes its dependency installation. On a macOS host, keep the host awake for the long browser check with a bounded helper such as `caffeinate`, and report any environment failure exactly without replacing the check with a narrower command.
- No backend, API annotation, OpenAPI generation, or frontend API type generation is required because no API contract changes.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`.
- Audit the final changed-path list. Only the declared implementation paths may change. Confirm no backend, API contract, generated type, dependency, administrator backup behavior, or unrelated view changed.

## One-time manual verification

None. The component tests, guide inventory tests, and configured real-browser check cover role visibility, navigation, download validation, import behavior, focus, and documentation capture mapping. If the required browser check cannot run in the environment, report the exact command and failure; do not claim visual verification.

## Acceptance criteria

1. The `/flights` register shows no flight import or export controls, format selectors, or CSV BOM control for any role, and its filters, pagination, rows, and flight actions remain unchanged. `flights-register-no-transfer-controls` and the browser checks verify this.
2. Every authenticated role sees **Data transfer** under Administration and can open `/data-transfer` without redirection. **Users & access** and `/users` remain administrator-only. `ADMIN` sees the complete backup download and backup import; `PILOT` and `VIEWER` do not see backup warnings or controls, and direct backup API calls remain `403` for non-admin users. `data-transfer-role-visibility`, `data-transfer-backup-regression`, and the browser checks verify this.
3. The Data transfer flight export is visible to `ADMIN`, `PILOT`, and `VIEWER`, offers CSV/XLSX and the CSV-only BOM option, sends no flight filter values, and downloads every flight the caller may read across all pages with the existing pending, error, success, stale-response, and saved-file validation behavior. `data-transfer-flight-export`, the browser checks, and `data-transfer-backup-regression` verify this.
4. The Data transfer flight import is visible only to `ADMIN` and `PILOT`. Merge, Replace scoped history, pilot scope loading, date bounds, preview counts, separate confirmation, duplicate prevention, invalidation, error retention, stale-response guards, keyboard Cancel with focus restoration, and success counts with focus restoration all work from `/data-transfer`. `VIEWER` sees no import controls and cannot import. `data-transfer-flight-import` and the browser checks verify this.
5. The complete JSON backup download and backup import keep their existing administrator-only behavior and remain separate from flight transfers. `data-transfer-backup-regression` and the browser checks verify this.
6. The affected specifications and user guides describe the Data transfer flight transfers and administrator-only backup without stale `/flights` transfer statements. Capture names stay unchanged and their routes and inventory assertions match `/data-transfer`. `transfer-documentation-review`, `npm test` (including `user-guide.node-test.mjs`), typecheck, build, and the browser check pass.

## Optional: Specification changes

`docs/SPEC.md`, `frontend/SPEC.md`, and `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` may change as described above. Keep the remaining product, API, backup, and user-guide rules consistent and do not change backend or shared transfer rules that do not conflict with moving the UI.
