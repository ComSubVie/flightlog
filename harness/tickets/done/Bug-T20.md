# Bug-T20. Align the battery health Reset filters button

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "frontend/src/features/batteries/BatteryHealthView.vue",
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

In the Batteries Health view, the `Reset filters` button is vertically misaligned with the other input fields in the filter row. The filter grid aligns its items at the start, so the button can sit against the top of the row instead of lining up with the input and select boxes below the field labels. The owner reported this misalignment and asked for the button to line up with the other filter fields.

## Scope and contract

- This ticket fixes only the filter-row vertical alignment of the `Reset filters` button inside the `.battery-health-filters` form in `frontend/src/features/batteries/BatteryHealthView.vue`. Do not change filter behavior, labels, input and select IDs, accessible names, validation messages, reset behavior, chart or chart-tab behavior, tab keyboard behavior, loading, error, no-match, or invalid states. Do not change the `Reset filters` button outside the form in the no-match state. Do not change other views, shared styles, APIs, roles, or data. Keep every wrapper or class change scoped to this filter form.
- When the filter-form `Reset filters` button shares a filter row with filter fields, align the button's rendered box with the input and select boxes of those fields, not with the field labels above them. At a desktop viewport where the five filter controls and the button share one row, such as 1600x1000, the top and bottom edges of the button must align with the top and bottom edges of every filter input and select control in that row within 0.5 CSS pixels. The button keeps its existing shared button height, font, label, and styling.
- When a per-field capacity validation message is visible below a filter control, such as `#battery-health-min-capacity-error` below `#battery-health-min-capacity` after entering `abc`, the button must stay aligned with the input and select boxes within 0.5 CSS pixels instead of shifting down with the error text. Returning to a valid filter state with the filter form's `Reset filters` button keeps the same alignment.
- At narrower widths where the filter grid wraps, the button remains visible and inside the viewport, is not overlapped by a filter control, and does not cause page-level horizontal overflow at 1280x900 and 390x844. Page-level horizontal overflow means `document.documentElement.scrollWidth` or `document.body.scrollWidth` is greater than `innerWidth` at that viewport. The filter row keeps its current wrapping and responsive behavior.
- Keep the filter form's existing structure and accessible names. A layout-only wrapper or class change inside the form is allowed, but do not rename or remove existing field labels, control IDs, button text, or validation messages. Keep the existing shared `.filter-input`, `.filter-select`, `.button`, and `.field-label` styling and height unchanged.
- Prerequisites: None. Feature-T36, Feature-T37, Feature-T38, and Feature-T39 are implemented, so this fix applies to the current battery health view with its tab list and browser scenarios.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T20.md`
- `harness/tickets/done/Bug-T20.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `frontend/tools/browser-check.mjs`

The frontend source path is covered by the built-in `frontend/src/` allowance. The listed additional path is a supported exact declaration in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `battery-health-reset-alignment-browser`: update `verifyBatteryHealthRole` in `frontend/tools/browser-check.mjs`, which runs in the named scenarios `battery-health-admin`, `battery-health-pilot`, and `battery-health-viewer`. After the Health view loads and its existing summary, default tab, and initial chart checks pass, and before the existing tab keyboard and filter checks, set the viewport to 1600x1000. Wait for the browser to report 1600x1000 and for the rendered layout, sidebar, and page-entry animations to settle before measuring geometry or capturing screenshots. Bring the filter form into view if needed, then assert the filter-form `Reset filters` button and the five filter controls `#battery-health-status`, `#battery-health-cell-count`, `#battery-health-min-capacity`, `#battery-health-max-capacity`, and `#battery-health-name` are visible in the viewport. Assert the button and each control share one row and that the button's top and bottom bounding-box edges match each control's top and bottom edges within 0.5 CSS pixels, so the button aligns to the input boxes and not the labels. Enter a non-numeric capacity value, for example `abc` in `#battery-health-min-capacity`, so the per-field validation message `#battery-health-min-capacity-error` is visible below that input; assert the button remains aligned with the input and select boxes within 0.5 CSS pixels rather than moving down with the error text. Use the filter form's `Reset filters` button to return to the valid state; assert the field error is gone and the alignment remains. At 1280x900 and 390x844 assert the filter button stays visible and inside the viewport, does not overlap a filter control, and the Health view has no page-level horizontal overflow. Then restore the viewport to 1280x900, wait for the browser to report it and for the rendered layout to settle, and continue the remaining existing Health view checks. Keep the existing filter, validation, reset, chart, tab, keyboard, and List toggle assertions in those scenarios passing.
- No component test is added for the alignment because jsdom does not compute rendered geometry; the real-browser scenario above is the durable geometry check. Existing component tests in `frontend/src/features/batteries/BatteryHealthView.test.ts` and `frontend/src/features/resources/ResourceListView.test.ts` must continue to pass unchanged for filter behavior, accessible controls, and tab behavior.
- Retain these exact screenshot files under the active run folder's `evidence/` directory (replace `<run-id>` with that folder's actual ID) and cite each literal full path in the handoff; screenshots remain run evidence, not implementation-commit paths. Capture them in the ADMIN run with the existing `captureTicketEvidence(cdp, evidenceDir, ...)` helper while `FLIGHTLOG_BROWSER_EVIDENCE_DIR` points to that `evidence/` directory; the helper appends the `-<width>x<height>` suffix: `harness/runs/<run-id>/evidence/battery-health-reset-alignment-1600x1000.png` — ADMIN `/batteries` Health view at 1600x1000 showing the filter row with the `Reset filters` button aligned to the input and select boxes; `harness/runs/<run-id>/evidence/battery-health-reset-alignment-error-1600x1000.png` — the same view with the per-field capacity validation message `#battery-health-min-capacity-error` visible below the minimum capacity input and the button still aligned to the input boxes; `harness/runs/<run-id>/evidence/battery-health-reset-alignment-mobile-390x844.png` — the Health view at 390x844 showing the wrapped filter controls and visible button without page-level horizontal overflow.

Standard project checks:

- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`. The browser check uses the documented local environment and Chrome and does not install packages; do not use the container target unless the owner authorizes that dependency installation. Report any environment failure exactly and do not replace the check with a narrower command.
- No backend, API annotation, OpenAPI generation, frontend API type generation, or Markdown documentation change is required.
- Documentation review: inspect the three retained screenshots at their listed viewports and states. Confirm that the button aligns with the filter boxes in the normal and per-field error states and remains usable at the narrow width; record any mismatch with the screenshot path and failing element.

## One-time manual verification

None. The configured real-browser check verifies the alignment geometry, per-field error-state alignment, wrapped 1280x900 and 390x844 layout, and no page-level horizontal overflow. If the browser check cannot run, report the exact command and failure; do not claim visual verification.

## Acceptance criteria

1. At 1600x1000 the filter-form `Reset filters` button shares the filter row and its top and bottom edges align within 0.5 CSS pixels with every filter input and select box in that row. `battery-health-reset-alignment-browser` verifies this.
2. With a per-field capacity validation message visible below a filter control, the button remains aligned with the input and select boxes rather than the error text, and it returns to the same alignment after the filter form's reset. `battery-health-reset-alignment-browser` verifies this.
3. At 1280x900 and 390x844 the button stays visible, is not overlapped, and the Health view has no page-level horizontal overflow. `battery-health-reset-alignment-browser` verifies this.
4. Filter behavior, labels, control IDs, accessible names, validation text, reset behavior, chart and chart-tab behavior, tab keyboard behavior, and other views remain unchanged. Existing frontend tests and browser scenarios pass.
5. The three named screenshot files exist and are cited in the handoff, and frontend typecheck, tests, production build, and the configured browser check pass.

## Optional: Specification changes

None. This bug fix does not change documented product behavior.
