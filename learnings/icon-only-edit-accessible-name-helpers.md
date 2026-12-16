# Icon-Only Header Actions Need Accessible-Name Interaction Helpers

Browser automation that matches controls by rendered text must use accessible names for icon-only buttons.

## What Happened

In FlightLog Feature-T28 run `Feature-T28-20261216-072655`, the detail header edit control changed from a text button to an icon-only button with accessible name `Edit details`. The browser checker in `frontend/tools/browser-check.mjs` now recognizes it by `aria-label` in the focus observation (`isEditDetails` at line 4357 and `isEditDetailsFocus` at lines 4373-4377) and selects `button[aria-label="Edit details"]` in the detail scenarios. Implementor candidates from the stopped run were verified by its Evaluator in `harness/runs/Feature-T28-20261216-072655/evaluation-1.md`; the replacement run `Feature-T28-20261216-0911` re-verified the same behavior and its passing browser check.

## Takeaway

For icon-only actions, assert and focus the control through its accessible name or `aria-label`, not `innerText`, because the rendered text is empty. Keep tooltip text distinct from the accessible name assertion when observing focus.

## History

- 2026-12-16 (FlightLog/Feature-T28, runs `Feature-T28-20261216-072655` and `Feature-T28-20261216-0911`, Implementor candidate verified by Evaluators): initial.
