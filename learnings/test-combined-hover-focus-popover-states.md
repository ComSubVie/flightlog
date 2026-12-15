# Test Combined Hover, Focus, and Pin Popover States

A popover that opens on hover and focus and pins on click needs combined-state tests, not only separate leave and blur tests.

## What Happened

In FlightLog Feature-T26 run `Feature-T26-20261215-020034`, `frontend/src/features/resources/ResourceDetailView.vue` closed the Aeroclub popover whenever pointer or focus left the control, even when the other modality or a click pin was still inside. The separate mouseleave and focusout tests in `frontend/src/features/resources/airfieldAeroclub.test.ts` passed while those combined states were broken. Continuation run `Feature-T26-20261215-0807` changed the control to track pointer-inside and focus-inside state together and added component and real-browser coverage for focus plus pointer leave, pointer-inside plus focus leave, click pin plus second toggle, and hover-only Escape.

## Takeaway

For controls that open on hover and focus and pin on click, test combined transitions: focus plus pointer leave, pointer inside plus focus leave, a pinned open state followed by other input, and Escape from a hover-only state. Separate mouseleave and blur tests do not prove the combined stay-open contract.

## History

- 2026-12-15 (FlightLog/Feature-T26, runs `Feature-T26-20261215-020034` and `Feature-T26-20261215-0807`, Evaluator pass 1 finding F4, Implementor, and Evaluator): initial.
