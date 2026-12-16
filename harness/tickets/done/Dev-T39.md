# Dev-T39. Correct stale flight-transfer overview documentation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": ["README.md", "docs/architecture.md"],
  "checks": []
}
```

## Intent

Feature-T29 moved flight export and import controls from the Flights register to the Data transfer view under Administration. The Data transfer route and navigation are now available to every authenticated role, complete JSON backup access remains administrator-only, and flight export now downloads every readable flight across all pages without Flights filter controls. `README.md` and `docs/architecture.md` still describe the old location, filter/page retention, and administrator-only data-transfer access. Correct only those stale overview documentation statements so they match the accepted Feature-T29 behavior and the current specifications. Do not change application behavior, permissions, APIs, specifications, user guides, or tests.

### Source

Source: Run `Feature-T29-20261216-113802`, `harness/runs/Feature-T29-20261216-113802/evaluation-1.md:30` report entry "Advisory out-of-scope note": "`README.md:85`, `README.md:91`, `README.md:104`, and `docs/architecture.md:72` still contain stale `/flights` transfer or administrator-only `/data-transfer` statements." At revision `68c05c8e6eaf92819c75acee36def3064ac166ca`: `README.md:85` says export is "On **Flights**" and matches the current pilot, model, airfield, battery, and UTC date filters and retains active filters/page; `README.md:91` says import is "On **Flights**"; `README.md:104` says "In **Flights**, select **Import flights**"; `docs/architecture.md:72` says the router "restricts the user-management and data-transfer routes to `ADMIN`"; `docs/architecture.md:83` labels `AdminViews` as "User management and data transfer"; and `docs/architecture.md:104` labels that flow "shows ADMIN-only routes".

## Scope and contract

- Update only the stale flight-transfer statements in `README.md` sections "Flight history exports", "Flight-history import", and "Minimal authoring example". Keep unrelated README content and the administrator-only complete JSON backup statements unchanged.
- In "Flight history exports", place **Export flights** on **Data transfer** under **Administration** and state that every authenticated role (`ADMIN`, `PILOT`, and `VIEWER`) can use it. State that export downloads the complete readable flight set across all pages without Flights filter controls. Remove the claims that export matches the current pilot, model, airfield, battery, and UTC date filters and that active filters and page remain selected. Preserve the correct details that are not tied to those stale claims: CSV and XLSX choice, optional UTF-8 BOM, hidden-airfield rows with empty `airfieldKey` and `airfieldName`, re-import authorization, stable keys as identity and names as context, private no-store attachments, and the `GET /api/flight-transfers/references?kind=pilot|model|airfield|battery` statement. The API-level statement that an inaccessible airfield filter returns the same empty result as an unknown ID remains accurate to `docs/SPEC.md`; preserve it without presenting it as a Flights UI filter.
- In "Flight-history import", place **Import flights** on **Data transfer** under **Administration** for `ADMIN` and `PILOT`, not on **Flights**. State that `VIEWER` can export but cannot import. Preserve the authorization, preview, replacement, confirmation, atomicity, history-retention, format, and limit details that remain true; remove or correct only statements made stale by the move or by the removal of the Flights filter and register refresh behavior.
- In "Minimal authoring example", change the instruction to select **Import flights** in **Data transfer** under **Administration**, not in **Flights**. Keep the CSV row, API equivalent, and count-conversion text unchanged.
- In `docs/architecture.md` section "Frontend components", replace the router statement that restricts the user-management and data-transfer routes to `ADMIN` with an accurate statement that `/data-transfer` is available to every authenticated role, while `/users` and complete JSON backup access remain administrator-only. Keep the rest of the narrative unchanged.
- In the `docs/architecture.md` frontend component diagram, the `AdminViews` node combines user management and data transfer and its incoming edge is labeled `shows ADMIN-only routes`. Because `/data-transfer` is no longer administrator-only, update only that diagram wording so the diagram no longer claims data transfer is administrator-only while user management remains administrator-only. Keep all diagram nodes, edges, and unrelated labels unchanged; do not restructure the diagram.
- The authoritative behavior for this correction is the accepted Feature-T29 specification `harness/tickets/done/Feature-T29.md` plus current `frontend/SPEC.md` and current `docs/SPEC.md`. Treat those files as read-only and do not edit them.
- Do not make blanket documentation edits or change words unrelated to the stale transfer location, filter/page retention, or data-transfer role access. Out of scope: application code, tests, API contracts, generated files, dependencies, `frontend/SPEC.md`, `docs/SPEC.md`, user-guide content, harness policy, and any other documentation file.
- Prerequisites: None.

### Lesson provenance

None. This ticket is a follow-up to the Feature-T29 evaluation advisory, not an unapplied lesson proposal. Do not edit lesson files.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T39.md`
- `harness/tickets/done/Dev-T39.md`

Additional Orchestrator-closeout-only paths: None.

Additional implementation paths:

- `README.md`
- `docs/architecture.md`

Both additional implementation paths are supported exact declarations in the current `harness/gates/commit-scope.java`; no gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None. This is a documentation-only correction with no behavior change. Do not add tests.

Standard project checks:

- Documentation-only change: no backend or frontend application builds or tests are required; no build or test checks apply.
- `documentation-review`: review both changed files against `harness/tickets/done/Feature-T29.md`, current read-only `frontend/SPEC.md`, and current read-only `docs/SPEC.md`. Confirm every remaining flight-transfer statement in `README.md` and every data-transfer access statement in `docs/architecture.md` matches the accepted behavior. Record the review evidence in the handoff.
- `stale-statement-search`: search the changed sections for stale patterns: `On **Flights**`, `In **Flights**` in flight transfer context, export matching current Flights filters, active filters/page remaining selected, `restricts the user-management and data-transfer routes to ADMIN`, and any diagram flow claiming data transfer is ADMIN-only. Exclude `harness/tickets/` and `harness/tickets/done/` from the search, including `harness/tickets/Dev-T39.md` and its future `harness/tickets/done/Dev-T39.md`, so quoted stale patterns in this specification do not match. Confirm none remain.
- `changed-path-scope`: confirm only `README.md` and `docs/architecture.md` change; no code, specification, test, or other file changes.
- `relative-link-check`: confirm every relative Markdown link in `README.md` and `docs/architecture.md` still resolves from each file's own directory.
- `markdown-format-and-diff-check`: confirm `frontend/node_modules/.bin/prettier` is available from the repository root; run `make -o install format-markdown FILES="README.md docs/architecture.md"`; review the exact changed-file list; run `git diff --check` and `git diff --cached --check`.

## One-time manual verification

None requiring a human; the document review is agent-performed and Evaluator-checked.

## Acceptance criteria

- `README.md` places flight export and import on **Data transfer** under **Administration**, states export is available to all authenticated roles and downloads the complete readable flight set without Flights filters or filter/page retention, states import is for `ADMIN` and `PILOT` and unavailable to `VIEWER` on Data transfer, and updates the minimal authoring example to select **Import flights** in Data transfer.
- `docs/architecture.md` states that `/data-transfer` is available to every authenticated role while `/users` and complete JSON backup access remain administrator-only, and the diagram no longer claims data transfer is an administrator-only route.
- Flight-transfer and data-transfer access statements match the accepted Feature-T29 behavior and read-only current `frontend/SPEC.md` and `docs/SPEC.md`; no unrelated or blanket documentation edits occur. `documentation-review` and `stale-statement-search` verify this.
- Only `README.md` and `docs/architecture.md` change; no application behavior, permissions, API contract, specification, user-guide, test, dependency, or policy changes. `changed-path-scope` verifies this.
- Markdown is Prettier-formatted, relative links resolve, and `git diff --check` and `git diff --cached --check` pass. Documentation-only work requires no backend or frontend builds or tests. `relative-link-check` and `markdown-format-and-diff-check` verify this.

## Optional: Specification changes

None.
