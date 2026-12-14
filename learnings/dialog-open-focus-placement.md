# Move Focus Into Confirmation Dialogs When They Open

A keyboard-accessible confirmation dialog should move focus to its first action when it opens and return focus to the invoking control when cancelled.

## What Happened

In FlightLog Feature-T25 run `Feature-T25-20261214-1731`, the account deletion confirmation opened without moving focus into the dialog, so keyboard traversal from the delete trigger did not reliably reach the dialog controls. Implementor pass 2 changed [UserManagementView.vue](../frontend/src/features/users/UserManagementView.vue) so `confirmDelete` focuses the dialog's Cancel button after rendering, and `cancelDelete` restores focus to the invoking delete button. The browser keyboard scenario verified cancellation without a mutation request, dialog traversal, and focus restoration; Evaluator 2 verified the source and the retained browser evidence.

## Takeaway

When opening a modal confirmation for keyboard operation, place focus inside the dialog (typically its first action) and restore focus to the invoking control on cancel or close. Test keyboard traversal to both confirm and cancel, and combine focus checks with a request-start observation to prove cancel sends no mutation. Moving focus on open is distinct from returning focus after a list refresh.

## History

- 2026-12-14 (FlightLog/Feature-T25, run `Feature-T25-20261214-1731`, Implementor pass 2 correction, Evaluator 2 verification): initial.
