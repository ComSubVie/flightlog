# Association Editor Focus After Save

Restore keyboard focus to the invoking control after a shared detail mutation reloads authoritative state, not only on cancel.

## What Happened

In FlightLog Feature-T31 run `Feature-T31-20261217-2100`, Implementor pass 1 found that the shared model association editor restored focus to its trigger only on cancel. `frontend/src/features/resources/ResourceDetailView.vue` now closes the editor, awaits the `load()` refresh, checks the stale-operation guard, and then refocuses the `Edit pilot associations` trigger in `saveAssociations()`. `frontend/src/features/resources/modelPilotSharing.test.ts` covers focus after save, remove, cancel, and error recovery, and `frontend/tools/browser-check.mjs` checks save focus in real Chrome. Evaluator pass 2 verified the behavior.

## Takeaway

When a shared modal mutation closes and reloads the selected record, restore focus to the invoking control after the reload and the current-operation check, not before it. Test save, remove, cancel, and post-error recovery as separate focus cases. See `learnings/empty-state-create-focus-return.md` and `learnings/dialog-open-focus-placement.md` for the related list-refresh and dialog-open focus rules.

## History

- 2026-12-17 (FlightLog/Feature-T31, run `Feature-T31-20261217-2100`, Implementor pass 1 discovery, Implementor pass 2 verification, Evaluator pass 2 verification): initial.
