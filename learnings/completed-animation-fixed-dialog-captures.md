# Completed Animation and Fixed Dialog Captures

A completed page-entry animation can retain a transform that displaces fixed UI during screenshot capture.

## What Happened

In FlightLog Dev-T6 run `Dev-T6-20261121-2232`, the Implementor's ADMIN model journey waited for the page-entry animation to finish, cancelled it, and checked the form fields against viewport bounds before capture in `frontend/tools/browser-check.mjs`. Evaluators verified the code and generated form capture, including in continuation `Dev-T6-20261123-0833`. The existing `spa-transition-visibility-readiness.md` covers visibility readiness, not this completed fill-transform case.

## Takeaway

When a fixed dialog is displaced after an entrance animation, inspect completed animation fill transforms and the actual field bounds; waiting for visible opacity alone may not establish correct geometry. Cancel the completed animation only where the observed capture requires it, and verify the resulting form capture.

## History

- 2026-11-23 (FlightLog/Dev-T6, run `Dev-T6-20261121-2232`, Implementor and Evaluators): initial.
