# Feature-T37. Simplify the battery detail summary layout

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "docs/SPEC.md",
    "frontend/SPEC.md",
    "frontend/src/features/resources/ResourceDetailView.vue",
    "frontend/src/features/resources/modelTypeAndImage.test.ts",
    "frontend/src/features/resources/resourceDetailLayout.test.ts",
    "frontend/tools/browser-check.mjs",
    "frontend/tools/user-guide.node-test.mjs"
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

Feature-T26 moved airfield owner, visibility, and record-ID details from large detail cells into compact badges below the airfield name. The owner asked for the same compact summary on the battery detail view: show the Pilots, Cells, Capacity, and Type values as badges below the battery name, combine the three C-rating cells into one C-ratings cell, and move the top-right Active or Retired status badge below the name with the other badges because it does not align vertically next to the edit icon. The battery detail values, permissions, mutations, and behavior must stay the same.

## Scope and contract

- This ticket changes only the `/batteries/:id` detail header and summary layout for `ADMIN`, `PILOT`, and `VIEWER`. Do not change the battery register, the battery Health view, airfield or other resource detail layouts, APIs, backend behavior, authorization, validation, mutations, charge history, related lists, comments, audit history, loading, error, retry, or stale-response behavior.
- Keep the battery detail header structure and existing edit icon. Preserve the `.detail-heading .detail-title h1 + p` subtitle adjacency and the edit icon slot and tooltip behavior introduced by Feature-T28. Add a compact badge container below the battery name and subtitle that wraps like the airfield header metadata and does not cause horizontal page overflow at narrow widths.
- Move these values from the battery detail grid into compact badges in the battery badge container directly below the name. Reuse the existing `.detail-badge` presentation and existing application text and background tokens; each badge shows its value to sighted users and exposes an accessible name containing the field label and value:
  - `Pilots` badge: visible joined associated pilot names in order, or `Unnamed pilot` when none are present; accessible name `Pilots: <value>`.
  - `Cells` badge: visible `<cellCount> cells`; accessible name `Cells: <cellCount>`.
  - `Capacity` badge: visible `<capacity> mAh`; accessible name `Capacity: <capacity> mAh`.
  - `Type` badge: visible battery type text or `Unknown` when it is missing; accessible name `Type: <value>`.
  - `Status` badge: visible humanized status (`Active` or `Retired`); accessible name `Status: <value>`.
- Remove the top-right status chip from the battery detail header only. Show the status as the `Status` badge in the battery badge container instead. Other detail kinds keep their existing top-right status chip and layout. The battery status badge remains visible to every role, including roles with no edit, charge, retire, or association controls.
- Keep the Manufacturer, Lifetime cycles, Recorded charge entries, Weight, and Purchase date detail cells unchanged. Remove the Pilots, Cells, Capacity, and Battery type detail cells because their values are now badges.
- Combine the three C-rating detail cells into one `C-ratings` detail cell. Show all three values in one value string in the existing order continuous discharge, charge, and maximum discharge, separated by `·`, using the exact stored numbers without rounding or other numeric restriction. Use `Continuous discharge: <value> C`, `Charge: <value> C`, and `Maximum discharge: <value> C` for present values, and `Continuous discharge: Unknown`, `Charge: Unknown`, and `Maximum discharge: Unknown` for null values. An unknown value is never shown as zero.
- Keep every other battery detail behavior unchanged: the detail heading, subtitle, edit icon and modal edit flow, management panel and role visibility, active-battery retirement, administrator-only pilot association editor, charge form and charge history, related flights, comments, audit history, loading, error, and retry behavior. Do not change the battery detail record values or add new controls.
- Update `frontend/SPEC.md` for the battery detail badges, combined C-ratings cell, and status badge placement. Update `docs/SPEC.md` only where it states that existing battery detail pages remain unchanged from earlier battery-health work, so it no longer contradicts this layout change. Do not add unrelated detail-layout rules for other resource kinds.
- Update existing tests that assert the replaced battery detail cells or the `admin-battery-record` guide capture crop so they match the new layout. Update `frontend/src/features/resources/modelTypeAndImage.test.ts` to expect the combined `C-ratings` cell instead of the removed C-rating cells, and update the `admin-battery-record` crop expectation in `frontend/tools/user-guide.node-test.mjs` to match the changed crop. Do not change the behavior these tests cover.
- Prerequisites: None.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T37.md`
- `harness/tickets/done/Feature-T37.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `docs/SPEC.md`
- `frontend/SPEC.md`
- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`

The `frontend/src/` paths are covered by the built-in `frontend/src/` allowance. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `battery-detail-summary-badges-component`: in `frontend/src/features/resources/resourceDetailLayout.test.ts`, render `/batteries/:id` for `ADMIN`, `PILOT`, and `VIEWER` with active and retired batteries, multiple associated pilots, present and null C-ratings, present and unknown type, and present capacity. Assert the exact `.battery-header-meta` badge region contains the expected badge visible text and exact accessible names `Pilots: <names>`, `Cells: <count>`, `Capacity: <value> mAh`, `Type: <value>`, and `Status: <value>`. Assert the battery detail grid no longer has Pilots, Cells, Capacity, or Battery type cells, while it still has Manufacturer, Lifetime cycles, Recorded charge entries, Weight, and Purchase date cells. Assert the moved values remain readable and no numeric internal record ID reappears.
- `battery-detail-c-ratings-cell-component`: in `frontend/src/features/resources/resourceDetailLayout.test.ts`, assert there is exactly one detail cell labeled `C-ratings` and no separate Continuous discharge (C), Charge (C), or Maximum discharge (C) detail cells. Assert the value contains exact present values with `C`, `Unknown` for null values, and the `·` separators in continuous discharge, charge, maximum discharge order, including a decimal value and an all-unknown battery. Update existing assertions in `frontend/src/features/resources/modelTypeAndImage.test.ts` that expect the removed three C-rating cells so they expect the combined `C-ratings` cell.
- `battery-detail-status-placement-component`: in `frontend/src/features/resources/resourceDetailLayout.test.ts`, assert the battery detail header does not render the top-right status chip and the badge container renders the exact humanized `Active` or `Retired` status for every role. Assert the edit icon, tooltip trigger, header `h1 + p` adjacency, active retirement action, retired-battery association control, and role visibility remain unchanged. Assert a model detail still renders its top-right status chip and other detail kinds keep their existing summary layouts.
- `battery-detail-layout-browser`: update `frontend/tools/browser-check.mjs` in the named guide scenario `battery charge and retirement` and other battery detail checks that read detail cells. Replace the old per-field detail-cell assertions for Continuous discharge (C), Charge (C), Maximum discharge (C), and Battery type with assertions on the combined `C-ratings` detail cell and the battery badge region. Assert the visible badge values and accessible names, the combined C-ratings value, the absence of the old top-right status chip for the battery, and the presence of the status badge below the name. Assert the badges wrap without overlapping the edit icon and without page-level horizontal overflow at 1280x900 and 390x844. Update the `admin-battery-record` guide capture crop so it includes the battery badge region and detail grid instead of the removed header status chip, keep all capture names and scenario names unchanged, and update the exact `admin-battery-record` crop expectation in `frontend/tools/user-guide.node-test.mjs` to match the changed crop. Keep the existing battery charge, retirement, association, edit, viewer, and pilot scenarios passing.
- `battery-detail-summary-documentation-review`: review `frontend/SPEC.md` and `docs/SPEC.md` against the implemented detail behavior. Confirm no statement requires a battery detail top-right status chip, separate Pilots/Cells/Capacity/Type cells, or three separate C-rating cells, and confirm other resource detail rules remain unchanged. Record the review evidence in the handoff.
- Retain these exact screenshot files under the active run folder's `evidence/` directory (replace `<run-id>` with that folder's actual ID) and cite each literal full path in the handoff; screenshots remain run evidence, not implementation-commit paths: `harness/runs/<run-id>/evidence/battery-detail-summary-desktop-1280x900.png` — ADMIN `/batteries/:id` at 1280x900 for an active battery showing the battery badges below the name, the combined `C-ratings` cell, the status badge, and the edit icon; `harness/runs/<run-id>/evidence/battery-detail-summary-mobile-390x844.png` — the same battery detail at 390x844 showing the wrapped badges and combined C-ratings cell without page-level horizontal overflow.

Standard project checks:

- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- No backend, API annotation, OpenAPI generation, or frontend API type generation is required because no API contract changes.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure. Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available and run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, then run `git diff --check`.
- Documentation review: inspect the two retained screenshots at their listed viewports and states. Confirm that the badges, combined C-ratings cell, status placement, edit-icon clearance, and mobile wrapping match the requirements; record any mismatch with the screenshot path and failing element.

## One-time manual verification

None. The configured real-browser check verifies the badge region, combined cell, header status placement, geometry, and narrow layout. If the browser check cannot run, report the exact command and failure; do not claim visual verification.

## Acceptance criteria

1. Battery detail shows Pilots, Cells, Capacity, Type, and Status as compact badges below the name for every authenticated role, with the exact visible values and accessible names, while the edit icon and `h1 + p` subtitle structure remain unchanged. `battery-detail-summary-badges-component`, `battery-detail-status-placement-component`, and `battery-detail-layout-browser` verify this.
2. The battery detail grids no longer show separate Pilots, Cells, Capacity, or Battery type cells, and the combined `C-ratings` cell shows continuous discharge, charge, and maximum discharge values with `Unknown` for null values and no numeric rounding. `battery-detail-summary-badges-component` and `battery-detail-c-ratings-cell-component` verify this.
3. The battery detail no longer shows the top-right status chip, while other resource detail kinds keep their existing status chip and summaries; retirement, association, edit, charge, and role behavior remain unchanged. `battery-detail-status-placement-component` and existing detail, association, and browser regression scenarios verify this.
4. Badges wrap without page-level horizontal overflow at desktop and 390px mobile widths, and the named screenshots exist and are cited in the handoff. `battery-detail-layout-browser` verifies the layout.
5. The listed specifications match the new battery detail summary with no contradictory statement, and frontend typecheck, tests, production build, and the configured browser check pass.

## Optional: Specification changes

`frontend/SPEC.md` and `docs/SPEC.md` may change as described above. Keep unrelated resource detail rules, battery data rules, and health-view rules consistent with the existing specifications.
