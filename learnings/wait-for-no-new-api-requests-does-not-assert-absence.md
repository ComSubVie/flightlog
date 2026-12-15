# waitForNoNewApiRequests Does Not Assert Request Absence

A quiet-window API helper returns normally after one completed request, so it does not prove that an interaction sent no request.

## What Happened

In FlightLog Feature-T26 run `Feature-T26-20261215-0807`, Evaluator pass 1 found that `waitForNoNewApiRequests` in `frontend/tools/browser-check.mjs` waits for a quiet window and throws only when requests keep arriving until the deadline. The new `ADMIN: linked aeroclub info control` scenario called that helper without filtering `browser.apiEvents` for request events after `interactionStart`, and wrote `noExtraRequests.apiRequestsAfterOpen: 0` from a literal. The pass 2 fix explicitly filters `browser.apiEvents` for request events after `interactionStart`, throws when any exist, records the observed count, and the Evaluator verified the regenerated evidence and fresh browser check. The same candidate was independently identified by Evaluator pass 1 and Implementor pass 2.

## Takeaway

After calling a quiet-wait helper, explicitly filter `browser.apiEvents` for request events after the interaction's start sequence and fail when any exist. Derive evidence counts from observed events instead of literals, and assert absence again after later interaction phases.

## History

- 2026-12-15 (FlightLog/Feature-T26, run `Feature-T26-20261215-0807`, Evaluator pass 1 finding R1, Implementor pass 2, and Evaluator pass 2): initial.
