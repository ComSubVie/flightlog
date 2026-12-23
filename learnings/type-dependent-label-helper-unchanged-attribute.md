# Type-Dependent Label Helper for an Unchanged Stored Attribute

When one stored attribute needs different UI labels by record type, derive every label from one shared helper and keep the API, persistence, and backup attribute name unchanged.

## What Happened

In FlightLog Bug-T24 run `Bug-T24-20261223-1344`, the model attribute `wingspanMm` stores the size for every model type. The UI must label it `Rotor diameter` for `HELICOPTER` models and `Wingspan` for `PLANE`, `DRONE`, `OTHER`, empty, null, and undefined values. The Implementor added [modelSizeLabel.ts](../frontend/src/features/resources/modelSizeLabel.ts) with `modelSizeLabel(type, { includeUnit })` and used it in the create form in [ResourceEditor.vue](../frontend/src/features/resources/ResourceEditor.vue), the edit dialog, and the detail cell in [ResourceDetailView.vue](../frontend/src/features/resources/ResourceDetailView.vue). Tests at `frontend/src/features/resources/modelTypeAndImage.test.ts` and `frontend/src/features/resources/modelPilotSharing.test.ts` cover the helper, live type switching with preserved values, and the detail cell for every role. Evaluator pass 1 verified the candidate in `harness/runs/Bug-T24-20261223-1344/evaluation-1.md`.

## Takeaway

Keep the stored, API, and backup attribute name unchanged when only the presentation wording depends on a record type. Put the type-to-label rule in one small helper that every create, edit, and detail surface calls, including an `includeUnit` option when forms show the unit and detail cells do not. A missing or unknown type falls back to the default label. This keeps live type changes and detail labels from diverging and avoids an API or migration change. It does not apply when the stored attribute itself must differ by type.

## History

- 2026-12-23 (FlightLog/Bug-T24, run `Bug-T24-20261223-1344`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
