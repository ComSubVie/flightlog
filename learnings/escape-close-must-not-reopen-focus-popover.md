# Escape Close Must Not Reopen Focus-Opened Popovers

Returning focus to a trigger that opens on focus can immediately reopen the popover that Escape just closed.

## What Happened

In FlightLog Feature-T26 run `Feature-T26-20261215-0807`, closing a hover-only Aeroclub popover on Escape moved focus to the trigger, and that focus event would have reopened the popover through the focus-open handler. `frontend/src/features/resources/ResourceDetailView.vue` suppresses the focus-open path while returning focus and adds a document-level Escape listener so Escape works when focus is outside the wrapper. `frontend/src/features/resources/airfieldAeroclub.test.ts` and the real-browser `ADMIN: linked aeroclub info control` scenario verify focus return without reopening and hover-only Escape. The Evaluator verified the behavior in pass 1.

## Takeaway

When an Escape action returns focus to a trigger that opens on focus, suppress the focus-open path during the focus move. Listen for Escape outside the wrapper while a hover-only overlay is open, and test focus return without reopening.

## History

- 2026-12-15 (FlightLog/Feature-T26, run `Feature-T26-20261215-0807`, Implementor and Evaluator pass 1): initial.
