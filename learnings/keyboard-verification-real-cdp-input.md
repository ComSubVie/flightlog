# Keyboard Verification Needs Real CDP Input

A browser scenario that must verify keyboard input has to drive controls and dialogs with real Chrome DevTools Protocol key events, not `element.click()` or direct `element.value` assignment.

## What Happened

In FlightLog Feature-T25 run `Feature-T25-20261214-1731`, Evaluator 1 found that the new `ADMIN: edit and delete account` scenario in [browser-check.mjs](../frontend/tools/browser-check.mjs) used synthetic `element.click()` calls, `clickText`, and `typeInto` value assignment even though the ticket required browser tests to use keyboard input for confirmation and focus. Implementor pass 2 drove the edit control, fields, Save/Cancel, delete confirmation, and delete cancel paths with real CDP `Input.dispatchKeyEvent` helpers (`focusControlByKeyboard`, `typeTextWithBrowserKeyboard`, and Enter activation), while keeping the request-start observation that proves Cancel sends no mutation. The retained record in `harness/runs/Feature-T25-20261214-1731/evidence/browser-check-3/feature-t7-flight-editor-browser.json` contains the scenario result, keyboard sequences, Cancel request observation, and focus restoration; Evaluator 2 verified the source and fresh rerun.

## Takeaway

When a ticket requires keyboard verification, use real browser keyboard input for navigation, activation, confirmation, and cancellation, and assert the observed focus and selection. Synthetic DOM events prove component handlers only, not browser keyboard accessibility. Also retain a scenario-scoped evidence record registered in the browser evidence output, and keep request-start checks for Cancel paths so "no mutation" has direct evidence.

## History

- 2026-12-14 (FlightLog/Feature-T25, run `Feature-T25-20261214-1731`, Evaluator 1 finding F1/F2, Implementor pass 2 correction, Evaluator 2 verification): initial.
