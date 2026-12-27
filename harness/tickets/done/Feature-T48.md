# Feature-T48. Add page number navigation to paginated lists

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "frontend/src/components/PaginationBar.test.ts",
    "frontend/src/components/PaginationBar.vue",
    "frontend/tools/browser-check.mjs"
  ],
  "checks": [
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "browser-check"]
    }
  ]
}
```

## Intent

The shared pager renders `PAGE <n> OF <m> · <count> RECORDS` with only `Previous page` and `Next page` icon buttons. On a long list, such as the flights register with many pages, reaching a distant page needs many repeated clicks. Add bounded page-number navigation with first and last pages and ellipsis indicators to the shared `PaginationBar.vue` component so every paginated surface gets it, while preserving the existing pagination contract and controls.

### Source

Source: owner request: "In the \"flights\" display I only have the option to navigate one page forward/backward. That is bad if it has 39 pages. Please add a page navigation to that site."; baseline revision `6033275cfa5963ae971b5a8b348b351393662ee3` captured immediately before authoring this ticket.

## Scope and contract

- Change only `frontend/src/components/PaginationBar.vue` and add its component test `frontend/src/components/PaginationBar.test.ts`; add real-browser assertions in `frontend/tools/browser-check.mjs`. Do not change the paginated callers `frontend/src/features/resources/ResourceListView.vue`, `frontend/src/features/resources/ResourceDetailView.vue`, `frontend/src/features/maintenance/MaintenanceHistoryItem.vue`, or `frontend/src/features/users/UserManagementView.vue`; all of them receive the new navigation through the shared component. Do not change their page loading handlers, URL query updates, loading, error, retry, empty, or stale-response behavior.
- Preserve the `PaginationBar` prop and event contract exactly: props `page` (zero-based current page), `totalPages`, and `totalElements`; one `change` event whose payload is the zero-based target page. Keep the `.pager` root with `aria-label="Pagination"`, the exact text `PAGE {{ page + 1 }} OF {{ Math.max(totalPages, 1) }}`, the text `· {{ totalElements }} RECORDS`, and the existing `Previous page` and `Next page` `icon-button` controls with their accessible names, click behavior, and disabled states (`page <= 0` and `page + 1 >= totalPages`). Existing browser checks and component tests rely on `.pager`, `button[aria-label="Next page"]`, `button[aria-label="Previous page"]`, and `PAGE <n> OF <m>`, so do not rename, remove, or restructure them.
- When `totalPages > 1`, add numbered page navigation inside `.pager` with a bounded set of numbered page controls. Display page numbers 1 through `totalPages`. If `totalPages <= 7`, render every page number in order. If `totalPages > 7`, render page 1, page `totalPages`, and the contiguous window from `max(1, currentPage - 2)` through `min(totalPages, currentPage + 2)`, where `currentPage = page + 1`; remove duplicates while keeping ascending order. Replace each contiguous skipped range between rendered page numbers with one non-interactive ellipsis indicator (`…`) that is not a button and not focusable. This produces at most 7 numbered page controls and at most 2 ellipsis indicators; do not render one button per page. For 39 pages, page 1 shows `1, 2, 3, …, 39`, page 20 shows `1, …, 18, 19, 20, 21, 22, …, 39`, and page 39 shows `1, …, 37, 38, 39`. Do not render a page number below 1 or above `totalPages`; render no numbered page controls when `totalPages <= 1`.
- Every non-current numbered page control is a native `button` with the visible page number and the clear accessible name `Page <n>` (for example `aria-label="Page 3"` with visible text `3`). It activates by mouse click and by normal keyboard activation (Enter or Space) and emits `change` with the zero-based target page, `n - 1`. Numbered controls are reachable in normal Tab order and have a visible focus state. The current page control shows the current page number, has the accessible name `Page <currentPage>`, is marked with `aria-current="page"`, is visually distinct from the other page controls, and is not actionable: render it as a disabled button or a non-interactive element so activating it emits no `change` event. The pagination controls must never offer an out-of-range page or a no-op page change.
- Keep the pager layout usable at 390x844 and 1280x900 on every surface that uses `PaginationBar`: all pager controls remain visible, inside the viewport, not clipped by an ancestor, and the page has no horizontal overflow (`document.documentElement.scrollWidth` and `document.body.scrollWidth` are at most `innerWidth`). Wrapping the pager onto multiple rows at narrow widths is allowed. Keep the `PAGE` text and record count readable. Keep new page-number and ellipsis styling scoped inside `PaginationBar.vue`; do not change `frontend/src/style.css` or the existing shared `.pager`, `.pager-actions`, and `.icon-button` rules.
- Do not add a page-size selector or a direct page-number input; those are out of scope. Do not change the backend, API, OpenAPI contract, generated frontend types, data, roles, or permissions. No dependency changes.
- `frontend/SPEC.md` does not document the pager presentation at this baseline; no `frontend/SPEC.md` edit is required. Review it for any pager presentation statement and record a stale statement found outside the execution profile as follow-up work instead of editing it in this ticket.
- Prerequisites: None.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T48.md`
- `harness/tickets/done/Feature-T48.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `frontend/tools/browser-check.mjs`

The frontend source and test paths under `frontend/src/components/` are covered by the built-in `frontend/src/` allowance. The listed additional path is a supported exact declaration in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `pagination-bar-component` in the new `frontend/src/components/PaginationBar.test.ts` mounts the shared component and asserts its complete contract. Cover the following cases: `totalPages=39, page=0` renders `PAGE 1 OF 39` and the record count, disables `Previous page`, enables `Next page`, renders the numbered controls `Page 1`, `Page 2`, `Page 3`, and `Page 39` in ascending order with one ellipsis, marks the `Page 1` control with `aria-current="page"` and makes it non-actionable, emits nothing when the current page control is activated, and emits `change` with `2` for `Page 3` and `38` for `Page 39`; `page=19` renders `Page 1`, `Page 18`, `Page 19`, `Page 20`, `Page 21`, `Page 22`, and `Page 39` with two ellipses, marks `Page 20` as current, emits `18` for `Previous page`, `20` for `Next page`, and `n - 1` for each non-current page button; `page=38` renders `Page 1`, `Page 37`, `Page 38`, and `Page 39` with one ellipsis, disables `Next page`, and emits `37` for `Previous page`. Assert every numbered page control has the accessible name `Page <n>` and lies between 1 and `totalPages`, ellipsis indicators are not buttons and emit nothing, no current-page or ellipsis activation emits `change`, and `totalPages=2` renders both page numbers with no ellipsis while `totalPages=1` renders no numbered page controls and disables both arrow buttons. Assert the `Previous page` and `Next page` accessible names, disabled states, and `PAGE <n> OF <m>` text stay present in all cases.
- `pagination-page-numbers-browser` in `frontend/tools/browser-check.mjs`: add a named scenario `pagination-page-numbers` after the existing scenarios so its synthetic records do not change earlier scenarios' expectations. Create a synthetic fixture with at least 8 pages at the 20-record page size (for example at least 141 pilots with unique nonce names created through the public API), open the pilots register at 1280x900, and assert `PAGE 1 OF N` with `N >= 8`, at most 7 numbered page controls, at most 2 ellipsis indicators, the first-page window (for example `Page 1`, `Page 2`, `Page 3`, `Page N`, and one ellipsis), `Page 1` marked `aria-current="page"`, no page control outside 1..N, and no `.sort-controls` regression. Use real browser input (`clickWithBrowserInput`) to click a non-adjacent rendered middle page number such as `Page 3`; wait for the `GET /api/pilots` response with `page=2`; assert the URL query `page` is `2`, the pager text is `PAGE 3 OF N`, `aria-current="page"` moved to `Page 3`, and the rendered rows are the expected fixture records for that server page and differ from the first-page rows. Direct-load `?page=3` and assert the middle-page bounded window and `aria-current="page"` on `Page 4`, then click a rendered middle page number such as `Page 6` and assert the direct jump and query. Click the last page control `Page N` and assert `page=N-1`, `PAGE N OF N`, `Next page` disabled, the expected last-page fixture rows, and the last-page ellipsis window. Use real CDP keyboard input (`focusControlByKeyboard` and `pressBrowserKey`) to focus a rendered non-current page-number control and press Enter; assert the observed `document.activeElement` before Enter is that `Page <n>` control, the page changes with the expected URL query, `aria-current` updates, and the observed focus after the action stays on a pager control rather than being lost to `document.body`. At 390x844 and 1280x900 assert every pager control has non-empty rendered geometry, lies within the viewport horizontally and vertically, is not clipped by an ancestor, and the page has no horizontal overflow; assert the current page control's computed style differs from a non-current page button so the current page is visibly distinct. Keep every existing pagination scenario passing, including `pilot-model-register-sorting`, `flight-editor-permission-and-refresh`, the `findRecordAcrossPages` register flows, battery register paging, and user-management paging, and keep their `PAGE X OF Y`, `Previous page`, and `Next page` assertions working.
- Existing component tests that assert `.pager`, `PAGE X OF Y`, and the `Previous page`/`Next page` controls in `frontend/src/features/resources/ResourceListView.test.ts`, `frontend/src/features/resources/batteryVisit.test.ts`, `frontend/src/features/resources/airfieldCoordinates.test.ts`, and `frontend/src/features/users/UserManagementView.test.ts` must keep passing. Do not weaken their arrow, disabled-state, or page-text coverage.
- `pager-documentation-review`: review `frontend/SPEC.md` for pager presentation statements. It currently states only that every list supports pagination and does not name the pager presentation; confirm no stale pager presentation statement exists. If one exists, record it as follow-up work instead of editing `frontend/SPEC.md` in this ticket. Record the search command and result in the handoff.
- Automated browser geometry and DOM assertions above verify the visual pager layout, current-page distinction, and overflow behavior; retained screenshots are not required because no visual-only state remains.

Standard project checks:

- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- Profile checks: the execution profile lists `npm run browser-check` because the runner adds the automatic frontend typecheck, test, and build checks. Confirm every changed path stays inside the execution profile paths. No backend, API annotation, OpenAPI generation, frontend API type generation, dependency, or role/permission change is part of this ticket; no harness gate self-test is required.
- No implementation Markdown file changes are required. If any Markdown file is changed, run `git diff --check` and inspect the changed text for malformed structure, and before a commit containing Markdown files confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`.

## One-time manual verification

None. The named real-browser scenario verifies pager text, page-number clicks, URL query, rows, keyboard activation, focus, current-page distinction, layout geometry, and overflow at 1280x900 and 390x844. If the browser check cannot run, report the exact command and failure; do not claim visual verification.

## Acceptance criteria

1. `PaginationBar` renders bounded page-number navigation when `totalPages > 1`: all page numbers for at most 7 pages, otherwise first and last pages plus the current page's two-page window, with one non-interactive ellipsis per skipped range and no out-of-range controls. `pagination-bar-component` verifies the 39-page first, middle, and last cases, ellipsis ranges, and small and single-page ranges.
2. Each non-current numbered page control has the accessible name `Page <n>`, is mouse- and keyboard-activatable, and emits `change` with the zero-based target page. The current page control has `aria-current="page"`, is visually distinct, and never emits a no-op change. The existing `Previous page` and `Next page` controls keep their accessible names, disabled states, and behavior, and the `PAGE <n> OF <m> · <count> RECORDS` text is preserved.
3. The pager keeps its layout usable without clipped controls or page-level horizontal overflow at 390x844 and 1280x900 on every paginated surface, and existing callers' pagination, loading, error, URL query, and stale-response behavior remains unchanged. `pagination-page-numbers-browser` and the existing browser scenarios verify this.
4. The component tests, existing register and user-management tests, and `npm run browser-check` pass. No backend, API, OpenAPI, generated type, dependency, or role/permission change is present, and the `frontend/SPEC.md` review records no stale pager statement or records an exact follow-up path.

## Optional: Specification changes

None. `frontend/SPEC.md` does not document the pager presentation at this baseline; update it only if review finds a pager presentation statement, and otherwise record a stale statement as follow-up work outside this execution profile.
