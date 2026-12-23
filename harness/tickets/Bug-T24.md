# Bug-T24. Use Rotor diameter for helicopter size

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
    "frontend/src/features/resources/ResourceEditor.vue",
    "frontend/src/features/resources/modelPilotSharing.test.ts",
    "frontend/src/features/resources/modelSizeLabel.ts",
    "frontend/src/features/resources/modelTypeAndImage.test.ts"
  ],
  "checks": []
}
```

## Intent

The model attribute `wingspanMm` stores the size value for every model. The model create form, model edit dialog, and model detail page currently show this value as `Wingspan` even when the model type is `HELICOPTER`. A helicopter size is its rotor diameter, so the UI must show the type-dependent label `Rotor diameter` for `HELICOPTER` models and `Wingspan` for `PLANE`, `DRONE`, and `OTHER` models. Keep the API, persistence, backup format, OpenAPI schemas, and stored attribute name unchanged.

## Scope and contract

- Add a small reusable helper at `frontend/src/features/resources/modelSizeLabel.ts`. Export a function `modelSizeLabel(type: ModelType | '' | null | undefined, options: { includeUnit?: boolean } = {}): string`. It returns `Rotor diameter` for `HELICOPTER` and `Wingspan` for every other value, including `PLANE`, `DRONE`, `OTHER`, an empty value, `null`, and `undefined`. When `includeUnit` is `true`, append ` (mm)`. Do not add a new dependency.
- Use the helper in the model create form in `frontend/src/features/resources/ResourceEditor.vue` for the label of `#model-wingspan`. The label is `Rotor diameter (mm)` when the selected `form.type` is `HELICOPTER` and `Wingspan (mm)` otherwise. Update the label immediately when the type selection changes, without clearing or changing the entered value. Keep the field ID, name, input type, validation, `min="1"`, `max="2147483647"`, `step="1"`, blank-to-null handling, and submitted `wingspanMm` value unchanged.
- Use the same helper in the model edit dialog in `frontend/src/features/resources/ResourceDetailView.vue` for the label of `#edit-model-wingspan`. The label is `Rotor diameter (mm)` when the edit form type is `HELICOPTER` and `Wingspan (mm)` otherwise. Update the label immediately when the edit form type changes, without clearing or changing the draft value. Keep the field ID, name, input type, validation, `min="1"`, `max="2147483647"`, `step="1"`, draft-change detection, blank-to-null handling, and submitted `wingspanMm` value unchanged.
- Use the same helper without the unit in the model detail `detailFields` in `frontend/src/features/resources/ResourceDetailView.vue`. The detail cell label is `Rotor diameter` for a `HELICOPTER` model and `Wingspan` for every other type. Keep the displayed value as `<wingspanMm> mm` or `Not recorded` when `wingspanMm` is null. Keep the label as the cell's readable label text in the existing `.detail-cell` `span` structure.
- Keep `wingspanMm` unchanged in the API, persistence, backup format, generated OpenAPI, and generated frontend API types. This is a presentation correction, so no backend, API, OpenAPI, or generation change is required.
- Keep existing behavior for non-helicopter models, validation, API requests and responses, other metadata, images, pilot associations, status, billing, maintenance, comments, audit history, and all roles unchanged.
- The future Feature-T43 (model header badges) is expected to reuse the same type-dependent wording from the helper. Do not treat Feature-T43 as an existing ticket, and do not implement header badges in this ticket.
- Update `frontend/SPEC.md` and `docs/SPEC.md` so they describe the type-dependent label and do not claim the attribute is only called `Wingspan` in the UI. Check `backend/SPEC.md` for any statement that must change; it only names the `wingspanMm` attribute, so leave it unchanged unless a contradictory product statement is found. Check `docs/user-guide-content/*.md` for relevant `Wingspan` wording; none exists at authoring time, so do not edit the guides. Require a no-contradictory-statement check after the edits.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T24.md`
- `harness/tickets/done/Bug-T24.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `docs/SPEC.md`
- `frontend/SPEC.md`

All other implementation paths are under the built-in `frontend/src/` allowlist. The listed additional paths are supported exact declarations in the current commit-scope gate. No gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- Add direct helper assertions in `frontend/src/features/resources/modelTypeAndImage.test.ts` for `modelSizeLabel` with `HELICOPTER`, `PLANE`, `DRONE`, `OTHER`, an empty value, `null`, and `undefined`, with `includeUnit` omitted and `true`. Assert `Rotor diameter` and `Rotor diameter (mm)` only for `HELICOPTER`, and `Wingspan` and `Wingspan (mm)` for every other input.
- In `frontend/src/features/resources/modelTypeAndImage.test.ts`, add or extend a create-form test so `label[for="model-wingspan"]` is `Wingspan (mm)` for `PLANE`, `DRONE`, and `OTHER`, and `Rotor diameter (mm)` for `HELICOPTER`. Enter a `wingspanMm` value, switch the type selection live between `PLANE`/`OTHER` and `HELICOPTER`, and assert that the label changes immediately, the input value stays unchanged, and the submitted `wingspanMm` value stays unchanged. Assert that the input keeps its existing ID, attributes (`type="number"`, `min="1"`, `max="2147483647"`, `step="1"`), and no new name or validation behavior.
- In `frontend/src/features/resources/modelTypeAndImage.test.ts`, add or extend an edit-dialog test so `label[for="edit-model-wingspan"]` is `Wingspan (mm)` for a `PLANE` model and `Rotor diameter (mm)` for a `HELICOPTER` model. Change `#edit-model-type` live, assert that the label changes immediately, assert that the existing draft value in `#edit-model-wingspan` stays unchanged, and assert that saving still sends the same `wingspanMm` value with the existing field attributes and validation.
- In `frontend/src/features/resources/modelTypeAndImage.test.ts` and `frontend/src/features/resources/modelPilotSharing.test.ts`, assert the model detail cell label is `Rotor diameter` for a `HELICOPTER` model and `Wingspan` for `PLANE`, `DRONE`, and `OTHER` models. Assert the label is readable as the `.detail-cell` `span` text, assert the value is `<wingspanMm> mm`, and assert `Not recorded` when `wingspanMm` is null. In `frontend/src/features/resources/modelPilotSharing.test.ts`, cover `ADMIN`, `PILOT`, and `VIEWER` for the helicopter label and null value.
- Existing assertions that change: in `frontend/src/features/resources/modelTypeAndImage.test.ts`, update the create-form and edit-dialog metadata label tables that currently assert only `['model-wingspan', 'Wingspan (mm)']` and `['edit-model-wingspan', 'Wingspan (mm)']` so they cover both `Wingspan (mm)` for `PLANE`/`DRONE`/`OTHER` and `Rotor diameter (mm)` for `HELICOPTER`. In `frontend/src/features/resources/modelPilotSharing.test.ts`, the existing `metadataModel` uses a `PLANE` fixture, so its `Wingspan` expectations stay `Wingspan`; add a `HELICOPTER` case for `Rotor diameter` instead of claiming the existing test covers it. Other existing `PLANE`-based `Wingspan` detail assertions stay `Wingspan` and do not prove the helicopter label.
- Documentation checks: update `docs/SPEC.md` in the Models metadata paragraph that begins `A model may record optional physical and descriptive metadata:` to state that `wingspanMm` is the unchanged stored, API, and backup attribute and that the UI labels it `Rotor diameter` for `HELICOPTER` models and `Wingspan` otherwise, with the `(mm)` unit in forms. Update the `frontend/SPEC.md` model metadata bullet that begins `Model create and edit forms include six optional metadata fields` and the model detail bullet that begins `Model detail shows` to match the type-dependent form and detail labels, live updates, preserved values, and unchanged IDs and value formatting. Run a search for `Wingspan` and `Rotor diameter` in `frontend/SPEC.md`, `docs/SPEC.md`, and the review-only `backend/SPEC.md`, and review all matches; `backend/SPEC.md` and `docs/user-guide-content/` must stay unchanged and must contain no contradictory statement. Record the exact search command and the review result.

Standard project checks:

- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- No backend build, backend test, Checkstyle, OpenAPI generation, or generated-type command is required because no backend, API, OpenAPI, or generated-type file changes.
- `frontend/tools/browser-check.mjs` has no assertion for the model size field label, so no browser scenario changes and `npm run browser-check` is not required.
- Profile checks: `checks` is empty because the runner adds the automatic frontend checks. Confirm the changed paths stay within the execution profile paths.
- For Markdown changes, confirm `frontend/node_modules/.bin/prettier` is available, run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, run `git diff --check`, and inspect the changed text for malformed structure. The Evaluator reruns Prettier check mode on those exact paths.

## One-time manual verification

None.

## Acceptance criteria

- `frontend/src/features/resources/modelSizeLabel.ts` exports `modelSizeLabel` with the required type and unit behavior, and `ResourceEditor.vue`, the `ResourceDetailView.vue` edit dialog, and the `ResourceDetailView.vue` detail cell all use it without a new dependency.
- The model create form labels `#model-wingspan` as `Rotor diameter (mm)` for `HELICOPTER` and `Wingspan (mm)` for `PLANE`, `DRONE`, and `OTHER`; the label updates immediately when the type changes; and the entered value, field ID, name, validation, `min`/`max`/`step`, and submitted `wingspanMm` stay unchanged.
- The model edit dialog labels `#edit-model-wingspan` as `Rotor diameter (mm)` for `HELICOPTER` and `Wingspan (mm)` otherwise; the label updates immediately when the edit form type changes; and the draft value, field ID, name, validation, `min`/`max`/`step`, and submitted `wingspanMm` stay unchanged.
- The model detail cell label is `Rotor diameter` for `HELICOPTER` and `Wingspan` otherwise, remains readable as the cell label text, and still shows `<wingspanMm> mm` or `Not recorded` when null.
- `wingspanMm` stays unchanged in the API, persistence, backup format, OpenAPI, and generated frontend types; non-helicopter behavior, validation, other metadata, images, associations, status, billing, maintenance, comments, audit history, and all roles stay unchanged.
- The durable component tests cover `PLANE` and `HELICOPTER` in the create form, edit dialog, and detail cell, including live type switching and value preservation, and the existing assertions named above are updated or extended as stated.
- `frontend/SPEC.md` and `docs/SPEC.md` contain no contradictory statement about the type-dependent label; `backend/SPEC.md` and `docs/user-guide-content/` stay unchanged and contain no contradictory statement.
- `npm run typecheck`, `npm test`, `npm run build`, Prettier formatting on the changed Markdown paths, and `git diff --check` pass.

## Optional: Specification changes

`frontend/SPEC.md` and `docs/SPEC.md` may change as described in Scope and contract. Require a consistency review of all affected statements and the no-contradictory-statement check. `backend/SPEC.md` is review-only and must not change. `docs/user-guide-content/*.md` must not change unless a contradictory statement is found; none was found at authoring time.
