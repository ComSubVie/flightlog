# Replicate Safeguards on Every Endpoint That Can Change a Guarded Field

When a guarded field becomes editable through a second endpoint, the new path must enforce the same safeguard as the original path.

## What Happened

In FlightLog Feature-T25 run `Feature-T25-20261214-1731`, `PATCH /api/users/{id}/role` rejected last-administrator self-demotion, but the new `PUT /api/users/{id}` edit path accepted a role change without that check. Evaluator 1 found the bypass (F5). Implementor pass 2 added `requireNotLastAdministratorDemotion` to [UserAccountUpdater.java](../backend/src/main/java/com/flightlog/backend/user/UserAccountUpdater.java), returning 409 before any mutation when the acting administrator edits their own account, changes away from ADMIN, and is the only administrator. [AccountAdminOperationsApiTest.java](../backend/src/test/java/com/flightlog/backend/AccountAdminOperationsApiTest.java) adds the rejection regression and a positive control where a second administrator allows self-demotion. Evaluator 2 verified the fix.

## Takeaway

When a new endpoint can change a guarded field, route the change through the same invariant check as the existing path and add rejection plus positive-control tests on each path. Keeping the old endpoint's test does not prove the new endpoint is safe. Check every write path, including combined edit forms that include the guarded field.

## History

- 2026-12-14 (FlightLog/Feature-T25, run `Feature-T25-20261214-1731`, Evaluator 1 finding F5, Implementor pass 2 correction, Evaluator 2 verification): initial.
