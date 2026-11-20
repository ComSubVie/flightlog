# Dev-T6. Reorganize the ADMIN guide around common workflows

## Intent

Make the ADMIN guide an actionable walkthrough of common FlightLog tasks instead of leading with backup and restore, and show the actual forms users need to complete.

## Scope and contract

- Build on accepted [Dev-T2](./done/Dev-T2.md) and [Dev-T3](./done/Dev-T3.md). Wait until [Feature-T9](./Feature-T9.md), [Feature-T18](./Feature-T18.md), and [Feature-T19](./Feature-T19.md) are accepted so the airfield, flight-overlap, and takeoff/landing-count instructions and captures match the final UI.
- Reorganize `docs/user-guide-content/admin.md` by task and prerequisite. Put everyday flight-log work before flight transfers and put complete JSON backup, merge, and replacement in the final data-transfer section, not at the start. Give each task a clear purpose, prerequisites, UI route/control sequence, and observable successful result; use headings and short numbered steps rather than a feature inventory.
- Include ADMIN-appropriate instructions for the pilot workflows already covered by the PILOT guide: edit a pilot profile; create, edit, and change a model's status; create and charge/retire a battery; record and correct a flight; and record maintenance and comments. Keep the existing ADMIN account-role, manager-assignment, airfield, flight-transfer, and JSON backup/import guidance, but place it in a logical task order. Keep role, authorization, error, and destructive-operation claims grounded in the accepted specifications and current UI.
- Capture each documented create, edit, charge, maintenance, comment, or assignment form while it is actually open and before submitting it; capture the authoritative saved result after the successful UI action and refresh. Capture import previews before commit. Do not use a post-edit record as the only illustration of an Add form. All ADMIN task captures must come from an ADMIN session; do not reuse PILOT management captures. Continue sharing equivalent read-only views only under the Dev-T3 role-reuse rule.
- Add these exact ADMIN-only screenshot basenames to the deterministic inventory and reference each exactly once in the ADMIN guide with useful alternative text:

  | Task | Before-submit capture | Saved/result capture |
  | --- | --- | --- |
  | Edit a pilot profile | `admin-pilot-profile-edit-form` | `admin-pilot-profile-record` |
  | Create/edit a model | `admin-model-create-form`, `admin-model-edit-form` | `admin-model-record` |
  | Create a battery and record a charge | `admin-battery-create-form`, `admin-battery-charge-form` | `admin-battery-record` |
  | Record/correct a flight | `admin-flight-create-form`, `admin-flight-correction-form` | `admin-flight-record` |
  | Record maintenance and add a comment | `admin-maintenance-form`, `admin-comment-form` | `admin-maintenance-record` |
  | Create/edit a shared airfield | `admin-airfield-create-form`, `admin-airfield-edit-form` | Existing `admin-airfields-register-desktop`, `admin-airfield-record-desktop` |
  | Change an account role | `admin-account-role-form` | Existing `admin-users-access-desktop` |
  | Assign a pilot manager | `admin-manager-assignment-form` | Existing `admin-manager-assignments-desktop` |
  | Preview JSON Merge/Replace | `admin-json-merge-preview`, `admin-json-replace-preview` | The preview itself is the pre-commit state |

- Preserve the existing ADMIN screenshot basenames and their verified task meanings. Keep the separate backup-warning capture and flight-history import preview. `frontend/tools/browser-check.mjs` owns the expanded role journey and exact `CAPTURE_INVENTORY`; `frontend/tools/user-guide.node-test.mjs` verifies the updated inventory, role mapping, source references, and useful alt text. The guide generator derives its map from that inventory; do not duplicate or replace its process/browser lifecycle.
- Use only the existing real-browser journey and actual UI actions with synthetic data. For asynchronous selectors, capture or submit only after the control is enabled and exactly one visible option matches the expected human-readable identity/context. On a missing or ambiguous choice, report the actual failed request or prerequisite state; never inject IDs or use an arbitrary delay. Use distinct synthetic records and non-overlapping flight times.
- Keep screenshots within the current Dev-T3 capture/privacy rules: real unmodified application UI, no browser chrome, credentials, configured account details, or non-synthetic data. A capture must show the fields/action described by its alt text and must not imply that an edit form is an Add form.
- Do not edit generated output under `docs/user-guide/`; it remains ignored and untracked. Do not change application behavior, backend/frontend API contracts, permissions, `frontend/SPEC.md`, browser/process lifecycle helpers, dependencies, or the other role-guide sources. No new dependencies are needed.
- Dependencies and intended order: implement this ADMIN slice before [Dev-T7](./Dev-T7.md), which updates the PILOT and VIEWER guides and shares the browser runner and capture inventory. Dev-T6 must follow Feature-T9, Feature-T18, and Feature-T19 as noted above.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths:

- `harness/plan.md`
- `harness/tickets/Dev-T6.md`
- `harness/tickets/done/Dev-T6.md`

Additional Orchestrator-closeout-only paths: None.

Additional implementation paths:

- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`
- `docs/user-guide-content/admin.md`

## Mechanical checks (the Evaluator re-runs)

- `admin-guide-order-and-content`: verify the ADMIN guide starts with common flight-log workflows, not backup/restore; records are introduced before workflows that depend on them; flight transfers follow operational tasks; and JSON backup/download/merge/replace are in the final data-transfer section. Check each task has prerequisites, actual visible controls, and a verifiable success result, with no role-policy claims that contradict the accepted specifications.
- `admin-guide-form-capture-map`: extend `frontend/tools/user-guide.node-test.mjs` to assert every new basename in the table exists exactly once in `CAPTURE_INVENTORY`, maps only to `admin`, and is referenced exactly once with meaningful alt text. Assert the existing capture inventory remains present, and that ADMIN task captures are not substituted by PILOT management captures.
- `admin-guide-real-browser-workflows`: extend `frontend/tools/browser-check.mjs` with named ADMIN journeys for each task in the table. For each form capture, assert the correct ADMIN route and form/control are visible with the expected synthetic human-readable values before the mutation; after submit, require a successful response and refreshed authoritative value before capturing the result. Import previews are captured before commit and do not perform an unnecessary replacement. Include the Feature-T19 count and Feature-T18 overlap behavior in the flight walkthrough.
- `admin-guide-prerequisite-sequence`: prove the browser journey is not circular: begin with the synthetic ADMIN account and pilot profile; create the guide's airfield, model, and battery through the UI before recording a flight; use that saved model for maintenance/comments and an existing UI-created flight for correction. Prepare a synthetic backup file before the JSON preview route. All dependent reads and writes must succeed; report the exact failed request and visible error rather than suppressing it or continuing as success.
- `admin-guide-generated-output`: run `make user-guide` in a clean environment with real Chrome and no prestarted services. Verify all three guides still render, the complete deterministic inventory (the prior inventory plus this ticket's ADMIN captures) is produced exactly, each capture is referenced from the correct guide and shows the claimed pre-submit or saved state, links and alt text resolve, output remains ignored/untracked, and generated text/images contain no credentials or non-synthetic data. Force a journey failure and verify the previous complete output is preserved.
- `admin-guide-human-review`: a reviewer unfamiliar with the application follows the ADMIN guide to add a model and record a flight, confirms the relevant Add forms are shown before submission, and can find backup/restore without encountering it before common workflows. Record wording/usability observations separately from automated results.
- From `frontend/`, run `npm run typecheck`, `npm test`, `npm run build`, and `npm run browser-check`; from the repository root run `make user-guide` with real Chrome. No backend tests, API generation, or application builds are in scope.
- Format the exact changed Markdown paths and run `git diff --check`.

## One-time manual verification

The independent ADMIN guide-following review in `admin-guide-human-review` is human-only. The Implementor and Evaluator use the synthetic UI sequence and real-browser checks above; do not use production accounts, actual backups, or direct API calls to perform documented tasks.

## Acceptance criteria (the Evaluator judges)

1. The ADMIN guide is task-oriented, starts with common operations, covers the documented PILOT workflows using ADMIN-specific screenshots, and places backup/restore after everyday tasks. The human review confirms that a new user can distinguish Add from Edit and follow the common workflows.
2. Every documented ADMIN form-driven task has a real pre-submit capture and a verified post-action result or preview; the deterministic inventory, role mapping, image references, and privacy checks pass.
3. Journeys use only successful authorized ADMIN UI actions and synthetic prerequisites, and accurately reflect Feature-T9, Feature-T18, and Feature-T19 behavior. The named browser and output checks pass without changing app behavior, permissions, APIs, dependencies, or the other role guides.
4. The generated three-role guide package remains complete, ignored, privacy-safe, and atomically preserved on failures; all applicable frontend, browser, formatter, and Markdown checks pass.

## Optional: Specification changes

None. This ticket changes authored user-guide content and its verification journey only; it does not change `frontend/SPEC.md` or application contracts.
