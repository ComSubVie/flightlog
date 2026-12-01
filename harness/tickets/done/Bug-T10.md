# Bug-T10. Keep resource dialogs visible above application chrome

## Intent

People creating resources can encounter a form whose heading or first field is obscured by the sticky top bar. Sanitized historical observations show this on the Add airfield and Add model forms; the latter's assigned-pilot field was reported reachable by keyboard but not visible. The requested pilot screenshot was unavailable, so it is not evidence of a pilot-form defect. The historical screenshots are ignored local files and are not required to reproduce or evaluate this ticket.

## Scope and contract

- Investigate and fix the actual shared cause of the resource-dialog occlusion rather than treating individual screenshots. `ResourceListView.vue` embeds `ResourceEditor.vue` for pilots, models, airfields, flights, and batteries. `ResourceDetailView.vue` also uses the shared modal styles for model pilot associations and maintenance correction. Verify these surfaces; do not assume defects on the unobserved ones. The sticky top bar, fixed modal backdrop, and the transformed `page-enter` animation in `frontend/src/style.css` are possible stacking or containing-block factors, not a confirmed diagnosis. Record the demonstrated cause and fix in the implementation handoff.
- At desktop, narrow/mobile, short-height, and zoom/reflow sizes, an open resource dialog must render above the top bar and sidebar, with its title, close control, and first field visible at opening. Its content must not be irretrievably clipped or occluded: scrolling and keyboard navigation must make every field and the save and cancel controls visible and reachable, including first and last inputs. A focused control must be visible and unobscured, including when scrolling the dialog. Long forms may scroll; all content need not fit simultaneously. Close and Cancel discard the draft without mutation and return focus to the Add control; a successful save closes the dialog, refreshes the list and returns focus to Add.
- Check the shared model-association and maintenance-correction detail dialogs under the same layout constraints. Preserve association cancellation, including discarded edits and focus return. Preserve the nested airfield map picker's layering and keyboard behavior: applying a candidate closes only the picker, updates both coordinates and returns focus to its trigger without submitting; Cancel, Escape, and Close discard the candidate, preserve the parent draft, leave the parent open, and return focus to the trigger. Keep the picker controls visible and reachable as it scrolls.
- Preserve existing roles, validation, form functionality, and unrelated UX. No backend, API, product-specification, or unrelated all-application modal redesign is in scope. Use the existing isolated real-browser runner and Node built-ins without changing its documented invocation or setup; no new dependencies. Do not copy or commit historical screenshots or private account data. Prerequisites: the documented browser-check environment, including local Chrome and free ports.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T10.md`
- `harness/tickets/done/Bug-T10.md`

Additional Orchestrator-closeout-only paths: None.

Additional implementation paths:

- `frontend/tools/browser-check.mjs`

Frontend source and source tests under `frontend/src/` are built in to the gate. Keep reusable browser scenarios in the named runner and any source tests under that built-in path; per-run evidence stays in the active run directory, not the implementation commit.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- `resource-dialog-viewport`: extend `frontend/tools/browser-check.mjs` using its isolated synthetic setup. Open every create form on `/pilots`, `/models`, `/airfields`, `/flights`, and `/batteries`, including long model and airfield forms and the shorter pilot form. At minimum exercise desktop 1280×900, narrow 390×844, and short 640×360 CSS-pixel viewports, plus 320-CSS-pixel-wide reflow representative of 200% zoom. Exercise each kind at desktop and narrow sizes and long/short representatives at short and reflow sizes. Wait for normal page and dialog animations to settle; do not cancel animations or modify application styles to make the assertions pass. On open assert title, close control and first field, then scroll through every field and save/cancel, including first and last inputs; assert each is fully within the rendered viewport and relevant clipping ancestors and actually unobscured when brought into view, including by sticky headers, the top bar and sidebar. Scrolling back restores access to the first field and title. Report the scenario, viewport, element and measured bounds/occluder on failure.
- `resource-dialog-visibility-controls`: the rendered-visibility assertion must inspect actual geometry, clipping and computed visibility/opacity on the element and ancestors, plus hit-testing at representative interior points for controls and appropriate painted title points, accepting the target or its descendant rather than merely DOM presence. Include a visible positive control and negative controls with layout boxes but hidden CSS (on an element or ancestor) and a synthetic overlay covering an otherwise visible target; the assertion must reject them. Remove test-only controls/overlay before application scenarios. Do not count disabled controls as actionable; wait for prerequisite options to finish loading and supply prerequisite selections where needed.
- `resource-dialog-keyboard-and-actions`: use real browser keyboard input to traverse a long form from its first through last inputs and actions at short/narrow sizes, asserting actual focus and unobscured rendered bounds for each focused control. Exercise normal Close and Cancel without saving, observe no mutation starts, check the discarded draft on reopening and focus on Add after each dismissal; then submit a valid synthetic create through the UI and assert the dialog closes, the refreshed list contains the new record, and focus returns to Add. Run these against the existing isolated browser-check backend; never depend on historical screenshots.
- `resource-detail-dialogs`: as ADMIN, use synthetic model and maintenance records to open model pilot associations and maintenance correction on model detail. Assert the same title, first control, close, scroll, last control and action visibility/hit-testing at desktop and narrow/short sizes. Use actual keyboard input to cancel staged association changes, assert the dialog closes, no association mutation starts, the associations remain unchanged, and focus returns to its invoker; verify normal correction Cancel/Close dismisses without a correction mutation.
- `nested-map-picker`: with synthetic tiles, open the airfield picker from an unsaved draft using browser keyboard input. Assert picker title, controls, actions and focused elements are in the viewport and unobscured above the parent and application chrome at desktop and narrow/short sizes, scrolling as needed. Use actual keyboard input for Escape, Cancel and Close after selecting a candidate, observing focus before each action and verifying the exact parent draft remains, parent stays open, focus returns to the picker trigger, and no create/update request starts. Apply a valid candidate by keyboard and assert both numeric fields update, picker closes, parent stays open, focus returns, and no create/update request starts. Existing picker scenarios may be extended rather than duplicated.
- Where a browser scenario selects asynchronously populated options, wait until the control is enabled and contains exactly one option matching the expected human-readable identity and context; test not-yet-ready and missing/ambiguous options fail rather than choosing an arbitrary value. Diagnose missing options against actual responses and prerequisite records rather than bypassing selectors or adding arbitrary delays.

Standard project checks:

- From `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check` using the documented isolated configuration. Backend checks and API generation are not applicable.
- Before any Markdown commit, confirm `frontend/node_modules/.bin/prettier` is available, run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"`, inspect the changed text and run `git diff --check`.

## One-time manual verification

None. The durable real-browser scenarios cover the observable layout and keyboard behaviors in an isolated synthetic environment.

## Acceptance criteria

1. The demonstrated shared cause is investigated and fixed, and the handoff explains the evidence and cause without assuming the historical images remain available. `resource-dialog-viewport` covers all five resource create forms, with title and first field initially visible and all content reachable without clipping or occlusion over the specified layouts.
2. The real-browser assertions detect rendered occlusion and clipping, not just DOM visibility; their positive, hidden-CSS, and overlay controls pass as specified by `resource-dialog-visibility-controls`. `resource-dialog-keyboard-and-actions` verifies focused controls, normal close/cancel and successful creation with list refresh.
3. `resource-detail-dialogs` verifies both shared detail dialogs and preserves association cancellation and focus; `nested-map-picker` verifies layered visibility, apply, all three cancellation paths, parent draft and focus, and absence of create/update requests.
4. Existing form functionality and roles outside this bounded layout fix remain intact; no backend, API or product-specification change is made. The named automated scenarios and standard frontend and browser checks pass.

## Optional: Specification changes

None.
