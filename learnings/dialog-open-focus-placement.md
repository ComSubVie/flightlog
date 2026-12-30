# Move Focus Into Confirmation Dialogs When They Open

A keyboard-accessible confirmation dialog should move focus to its first action when it opens and return focus to the invoking control when cancelled.

## What Happened

In FlightLog Feature-T25 run `Feature-T25-20261214-1731`, the account deletion confirmation opened without moving focus into the dialog, so keyboard traversal from the delete trigger did not reliably reach the dialog controls. Implementor pass 2 changed [UserManagementView.vue](../frontend/src/features/users/UserManagementView.vue) so `confirmDelete` focuses the dialog's Cancel button after rendering, and `cancelDelete` restores focus to the invoking delete button. The browser keyboard scenario verified cancellation without a mutation request, dialog traversal, and focus restoration; Evaluator 2 verified the source and the retained browser evidence.

In FlightLog Feature-T54 run `Feature-T54-20261230-0537`, the confirmed delete action navigates from the flight record to the Flights register and must move focus to the destination page heading. [ResourceDetailView.vue](../frontend/src/features/resources/ResourceDetailView.vue) awaits `router.push({ name: 'flights', query: route.query })`, awaits `nextTick()`, then sets `tabindex="-1"` and focuses the `.page-heading h1` element in a bounded retry loop. `frontend/src/features/resources/flightDeletion.test.ts` asserts the destination focus after navigation with the preserved query, and the real-browser `flight-delete-admin` scenario passed in `harness/runs/Feature-T54-20261230-0537/check-2/03-profile-3.log` (exit 0); Evaluator pass 1 verified both.

## Takeaway

When opening a modal confirmation for keyboard operation, place focus inside the dialog (typically its first action) and restore focus to the invoking control on cancel or close. Test keyboard traversal to both confirm and cancel, and combine focus checks with a request-start observation to prove cancel sends no mutation. Moving focus on open is distinct from returning focus after a list refresh. When the confirmed action navigates to another view instead of staying in place, await the navigation and the next render, then set `tabindex="-1"` and focus the destination page heading; verify the focus target in a component test and in the real browser.

## History

- 2026-12-14 (FlightLog/Feature-T25, run `Feature-T25-20261214-1731`, Implementor pass 2 correction, Evaluator 2 verification): initial.
- 2026-12-30 (FlightLog/Feature-T54, run `Feature-T54-20261230-0537`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): added the destination heading focus after confirmed navigation.
