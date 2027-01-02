# Browser-Check Shared Sign-In Session Race

The shared browser-check `signIn` helper must clear the session without mounting the authenticated dashboard and must always load a clean `/login` URL.

## What Happened

In FlightLog Feature-T65 run `Feature-T65-20270102-1000`, check attempt 2 failed `ADMIN: maintenance-attachments-admin` with `401 /api/models`, `/api/batteries`, `/api/pilots`, `/api/airfields`, and `/api/flights` because `signIn` visited the root dashboard with a live session and removed the session before the dashboard loaded (`harness/runs/Feature-T65-20270102-1000/check-2/04-profile-3.log:103`). Skipping the root visit then failed `ADMIN: complete JSON backup export` because the re-login kept a redirect query (`harness/runs/Feature-T65-20270102-1000/check-3/04-profile-3.log:38`). The final `signIn` in [browser-check.mjs](../frontend/tools/browser-check.mjs:8444) removes `flightlog.session` on the current same-origin page and always visits `${url}/login`. Check attempt 4 and Evaluator check attempt 5 passed all 98 browser scenarios (`harness/runs/Feature-T65-20270102-1000/check-4/04-profile-3.log`, `harness/runs/Feature-T65-20270102-1000/check-5/03-profile-3.log`, both exit 0). Evaluator pass 1 verified it in `harness/runs/Feature-T65-20270102-1000/evaluation-1.md`.

## Takeaway

In a browser-check `signIn` helper, do not navigate to the authenticated root page just to clear the stored session. Clear the stored session on the current same-origin page and then load a clean `/login` URL so a stale authenticated mount cannot fire 401 requests and a redirect query cannot survive into the next sign-in.

## History

- 2027-01-02 (FlightLog/Feature-T65, run `Feature-T65-20270102-1000`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
