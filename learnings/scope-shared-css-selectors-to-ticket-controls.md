# Scope Shared CSS Selectors to Ticket Controls

A broad element/class selector added for named controls can restyle unrelated forms and must be scoped or explicitly approved.

## What Happened

In FlightLog Feature-T26 run `Feature-T26-20261215-020034`, Evaluator pass 1 found that a new global `select.form-control` rule in `frontend/src/style.css` also changed selects in `frontend/src/features/resources/ResourceEditor.vue` and `frontend/src/features/resources/ResourceDetailView.vue`, including model, flight, battery, and multi-select controls. The original ticket limited the change to airfield controls. The owner later reviewed the finding and approved leaving the rule unscoped; the ticket amendment in commit `43242085c51dd58905d1f83e187ca5df92491e92` records the surviving global rule as accepted. The Evaluator accepted that amended scope in the continuation run.

## Takeaway

When a ticket asks for presentation changes on named controls in a shared form system, prefer a dedicated class or context selector and verify preserved views. If a global selector is intended or accepted, obtain an explicit owner decision, amend the ticket to record it, and re-evaluate the wider effect instead of hiding it.

## History

- 2026-12-15 (FlightLog/Feature-T26, runs `Feature-T26-20261215-020034` and `Feature-T26-20261215-0807`, Evaluator pass 1 finding F1 and owner disposition): initial.
