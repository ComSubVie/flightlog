# Dev-T7. Improve PILOT and VIEWER guides with common workflows

## Intent

Make the PILOT and VIEWER guides practical task walkthroughs and show users the real forms and controls they need before they act, while keeping role permissions and the verified guide-generation workflow accurate.

## Scope and contract

- Build on accepted Dev-T2 and Dev-T3 and implement after Dev-T6 and Features T9, T18, and T19 are accepted. Dev-T6 updates the ADMIN guide and shares the browser runner and capture inventory, so complete that slice first.
- Reorganize `docs/user-guide-content/pilot.md` around the work a pilot manager commonly performs: edit a managed pilot profile, create and manage a model, add and charge a battery, record and correct a flight, record maintenance and comments, browse shared airfields, and transfer flight history. Introduce prerequisites before dependent tasks, put transfers after daily operations, and provide purpose, visible UI controls, and an observable successful result for each flow.
- Reorganize `docs/user-guide-content/viewer.md` around browsing permitted records and related history, returning to registers, exporting flight history, and adding a supported comment. Explain that viewers cannot create or edit managed records, change model status, or import flight history; keep permitted comments distinct from management actions.
- Include documented PILOT forms in the screenshot inventory while they are open and before submission; show the authoritative refreshed result after successful saves. Add the VIEWER comment form before submission and its saved comment after reload. Capture flight-export filters and format controls before export; the existing browser download assertions verify the exported files. Retain the current flight-import preview capture as a preview, not a committed replacement.
- Add these exact role-specific basenames, reference each exactly once in its owning guide with useful alternative text, and retain every existing capture and verified role mapping:

  | Role/task | Before-submit or control capture | Saved/result capture |
  | --- | --- | --- |
  | PILOT edits a managed profile | `pilot-profile-edit-form` | Existing `pilot-profile-record-desktop` |
  | PILOT creates and edits a model | `pilot-model-create-form`, `pilot-model-edit-form` | Existing `pilot-model-record-desktop` |
  | PILOT creates a battery and records a charge | `pilot-battery-create-form`, `pilot-battery-charge-form` | Existing `pilot-battery-record-desktop` |
  | PILOT records and corrects a flight | `pilot-flight-create-form`, `pilot-flight-correction-form` | `pilot-flight-record-desktop` |
  | PILOT records maintenance, a comment, and a maintenance note | `pilot-maintenance-form`, `pilot-comment-form`, `pilot-maintenance-note-form` | Existing `pilot-maintenance-record-desktop` |
  | PILOT exports flight history | `pilot-flight-export-controls` | Verified downloaded file; no post-download screenshot required |
  | VIEWER exports flight history | `viewer-flight-export-controls` | Verified downloaded file; no post-download screenshot required |
  | VIEWER adds a supported comment | `viewer-comment-form` | `viewer-comment-record` |

- Keep PILOT management captures separate from ADMIN captures. Continue sharing only equivalent read-only views under the Dev-T3 rule; the existing VIEWER-captured airfields register remains shared with the PILOT guide. Keep the existing record/register captures and their task meanings.
- Document the accepted Feature-T18 and Feature-T19 behavior accurately: one model cannot have overlapping flight intervals across pilots or airfields, endpoint-adjacent intervals are valid, and the UI retains the draft when the server rejects an overlap. A flight's shared positive-integer takeoff/landing count defaults to 1 and appears in create and correction flows. Explain that CSV/XLSX exports include the count, older 14-column flight histories and empty count cells default to 1 on import, and Viewer flight details display the count without allowing viewers to change it. Special landings such as crashes are described in the flight comments/event, not a separate count.
- Keep transfer instructions aligned with accepted Features T18 and T19: describe the shared count and compatible history defaults, and note that same-model overlap rules apply to imported flights as well as UI-created or corrected flights. Preserve the existing Merge/Replace scope, authorization, preview, confirmation, and cancellation claims.
- Extend `frontend/tools/browser-check.mjs` journeys with actual UI captures and actions using the matching PILOT or VIEWER session and existing synthetic setup. Reuse the Dev-T2 isolated fixture setup: a PILOT manages a synthetic pilot profile, the shared synthetic airfield and an active flight battery are available, and the PILOT journeys create their model, battery, charge, flight, correction, and maintenance records through the UI in prerequisite order. Exercise `/pilots/:id`, `/models`, `/models/:id`, `/batteries`, `/batteries/:id`, `/flights`, and `/flights/:id` only after their required records exist. Run VIEWER browse/comment journeys only after those records and histories have been created; use `/models/:id` for the supported comment and `/flights` for export. Before each captured form, verify the expected route, visible form/control, and synthetic human-readable values. After each documented mutation, verify the successful response and refreshed authoritative value before capturing the result. For the flight-create capture verify the default count is 1; correct the created guide flight to a count greater than one and verify the saved count after reload. For comment captures, verify the posted comment after reload. For export-control captures, keep the same role, filters, and format across capture and existing download verification; do not substitute direct API calls for documented UI actions.
- For asynchronously populated selectors used by these journeys, select only after the control is enabled and exactly one option matches the expected human-readable identity and context. Missing or ambiguous options must fail with the actual response or prerequisite state; do not inject IDs or use arbitrary delays. Keep the prior real-browser process lifecycle, synthetic-only setup, privacy checks, atomic output preservation, and failure reporting unchanged.
- `frontend/tools/user-guide.node-test.mjs` must assert the new exact basenames, owning role and guide, unique references, useful alt text, and preservation of the existing inventory and role mappings. It must also check that the role guides describe the specified count and overlap behavior without implying that VIEWER can manage flights or import history.
- Do not edit generated output under `docs/user-guide/`; it remains ignored and untracked. Do not change application behavior, permissions, API contracts, generated API types, dependencies, other guide sources, `frontend/SPEC.md`, browser/process lifecycle helpers, or the user's documented cancellation behavior.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths:

- `harness/plan.md`
- `harness/tickets/Dev-T7.md`
- `harness/tickets/done/Dev-T7.md`

Additional Orchestrator-closeout-only paths: None.

Additional implementation paths:

- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`
- `docs/user-guide-content/pilot.md`
- `docs/user-guide-content/viewer.md`

## Mechanical checks (the Evaluator re-runs)

- `pilot-viewer-guide-order-and-content`: assert the PILOT guide is organized in prerequisite order with daily workflows before transfers, and the VIEWER guide leads with browsing and read-only tasks before export and comments. Check each task provides its actual route/control and verifiable result; check role, overlap, count, legacy-default, and transfer claims match the accepted specifications. Assert PILOT transfer guidance documents the count in CSV/XLSX and the old-schema/empty-value import default; assert VIEWER guidance says flight details and exported CSV/XLSX show the count without implying Viewer import access.
- `pilot-viewer-form-capture-map`: assert every new basename in the table exists exactly once in `CAPTURE_INVENTORY`, maps to the stated role, route, task, and guide, and is referenced exactly once with useful alternative text. Assert all pre-existing capture names and mappings remain, only the equivalent read-only airfields view is shared, and there are no missing, extra, or unreferenced generated captures.
- `pilot-common-workflows-browser`: named PILOT journeys capture the actual profile, model, battery, charge, flight, correction, maintenance, comment, and maintenance-note controls before submission; verify successful UI responses and refreshed values before their result captures. Verify the flight create form displays the default count 1, the correction saves a count greater than one, and the refreshed record displays it. Verify the captured PILOT export controls are the ones exercised by existing `flight-export-pilot-saved-files`; existing `flight-model-overlap-ui` coverage verifies overlap rejection and draft retention. Assert the guide states that behavior and endpoint-adjacent flights remain valid.
- `viewer-common-workflows-browser`: named VIEWER journeys capture flight-export controls before downloading and the supported comment form before submitting; verify downloaded files through existing `flight-export-viewer-saved-files` assertions, then reload the commented record and capture the persisted comment. Verify VIEWER record captures expose no create, edit, status, or import controls; comment remains supported and append-only.
- `guide-generation-preservation`: run `make user-guide` with real Chrome, no prestarted services, and the accepted ADMIN slice present. Verify all three guides render with the exact expanded deterministic inventory, references and alt text resolve, screenshots match their role and pre-submit/saved state, generated output stays ignored and untracked, and generated text/images contain no credentials or non-synthetic data. Force a journey failure and verify the last complete output is preserved. Keep all existing Dev-T2/Dev-T3 failure, privacy, and cleanup regressions passing.
- From `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`; from the repository root run `make user-guide` with real Chrome. Documentation/tooling-only change; no backend tests, API generation, or application builds are in scope.
- Format the exact changed Markdown paths and run `git diff --check`.

## One-time manual verification

- Human-only: have a reviewer unfamiliar with FlightLog follow the PILOT guide to add a model and record/correct a flight, and the VIEWER guide to browse a flight and add a supported comment. Confirm the form screenshots show the real pre-submit controls, the task sequence is understandable, and role limitations are clear. Record wording/usability observations separately from automated results.
- Implementor-performed: in the Dev-T2 isolated synthetic setup, ensure the managed synthetic pilot, shared airfield, and active flight battery are available; the named PILOT journeys create the model and guide records through the UI before opening their detail routes. Run Viewer journeys only after the pilot-created flight, charge, maintenance entry, and comments are saved. Exercise `/flights` export and `/models/:id` comment with the Viewer session. Run the real-browser journeys and `make user-guide`; for each failed UI request, report its method/path and visible error, without bypassing it with direct API calls or fabricated captures.

## Acceptance criteria (the Evaluator judges)

1. The PILOT and VIEWER guides present common workflows in task and prerequisite order, with actual UI steps and observable outcomes; VIEWER permissions and supported comments are accurately distinguished. The named content checks and human review verify this.
2. Every form-driven PILOT workflow and the VIEWER comment workflow has a role-correct pre-submit capture and verified saved result; export controls are captured before action and download verification remains real. The inventory, role mapping, references, alt text, and named browser checks pass.
3. PILOT and VIEWER flight guidance accurately reflects the shared count, its default and legacy behavior, same-model overlap rules, and the VIEWER's read-only boundary. Named guide-content assertions and the existing Feature-T18 overlap regression verify these claims.
4. All three generated guides remain complete, deterministic, privacy-safe, ignored, and atomically preserved on failure; existing process lifecycle and role behavior remain unchanged. The named generation checks and applicable frontend commands pass.

## Optional: Specification changes

None. This ticket changes the PILOT and VIEWER guide content and its verification journey only; it does not change application behavior or specifications.
