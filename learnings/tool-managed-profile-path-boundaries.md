# Tool-managed profile path boundaries

The lifecycle runner restricts implementation changes to exact profile paths even when the scope gate permits a broader directory.

## What Happened

During Feature-T24 run `Feature-T24-20261212-193244`, the Implementor changed `frontend/src/style.css`, which is covered by the scope gate's `frontend/src/` allowance. The runner's `check` rejected that path because the ticket's execution profile did not list it. The implementation then kept its styling within the declared component path. The Evaluator verified the runner's profile check and the recorded failure.

In FlightLog Feature-T30 run `Feature-T30-20261217-151451`, the execution profile listed 17 backend production paths under `backend/src/main/java/com/flightlog/backend/dataTransfer/`, while the tracked package directory is lowercase `backend/src/main/java/com/flightlog/backend/datatransfer/`. On a case-insensitive macOS checkout, startup profile validation passed, then `run-ticket.mjs check` rejected every changed lowercase path with `changes outside the profile paths`. The owner-corrected profile in commit `a5c56266cea650f2f2cac326d97c4cd2bfde411e` fixed the casing and added two omitted backend paths; continuation run `Feature-T30-20261217-1643` verified the corrected profile and implementation.

In FlightLog Feature-T32 run `Feature-T32-20261217-2253`, adding the required authenticated `GET /api/battery-transfers/export` route also changed two hardcoded complete-inventory OpenAPI expectation sets in `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java` (`generatedOpenApiDocumentsOnlyApplicableProtectedOperationErrors` and `everyProtectedOperationDocumentsForbiddenOnlyForConcreteAuthorizationRules`). Stopped run `Feature-T32-20261217-215900` failed only in those two tests because the execution profile omitted that existing test path. The owner-authorized ticket amendment `48e8a36` added the path, commit `e8bb6eb` added the new route and protected operation to the expected sets, and the 282-test backend suite passed.

In FlightLog Feature-T37 run `Feature-T37-20261220-0853`, the execution profile omitted two existing test paths whose assertions the required UI layout change updated: `frontend/src/features/resources/modelTypeAndImage.test.ts`, which is covered by the built-in `frontend/src/` allowance but not by the profile paths, and `frontend/tools/user-guide.node-test.mjs`, whose exact `admin-battery-record` crop expectation changes when the ticket-required guide capture crop changes. Both `run-ticket.mjs check` attempts failed at profile-path validation before any check command ran. The refined ticket commit `1528e45373e8c198eb250223f90d3a09ba398f1a` added both exact paths to the execution profile, WIP checkpoint `b01d964e5b108b056e55a8cab4ec72288b894c85` preserved the implementation, and continuation run `Feature-T37-20261220-0946` passed all checks and its Evaluator pass 1.

In FlightLog Feature-T45 continuation run `Feature-T45-20261224-2133`, pass 3 added the new test file `frontend/src/features/statistics/StatisticsLayout.test.ts`. It passed the commit-scope gate through the built-in `frontend/src/` allowance, but the cumulative implementation manifest had 50 paths against the ticket's 49 `Execution profile.paths`. The manual-run Evaluator confirmed profile parity under `harness/roles/evaluator.md:40`, reported finding F5, and pass 4 commit `309c372908bd3954a8cb4685454816020715a6f5` moved the two layout regression tests into the profiled `frontend/src/features/statistics/StatisticsView.test.ts` and deleted the unprofiled file. Parity then held at 49 paths (`harness/runs/Feature-T45-20261224-2133/evidence/cmd4-path-parity.log`, exit 0), and the pre-fix regression proof was re-run at the moved test location (`cmd4-regression-pre-fix-layout-test.log`, exit 1).

## Takeaway

For tool-managed work, check the exact execution profile as well as the scope gate before editing. A gate allowance does not expand the runner's profile paths. Validate each profile path against exact `git ls-tree` casing before starting a run: profile matching is case-sensitive even on a case-insensitive filesystem, so a wrong-case entry can pass initial validation and fail only at `check`.

Before starting a tool-managed ticket that adds or renames an authenticated API route, check complete-inventory OpenAPI tests such as `FlightLogApiIntegrationTest` for hardcoded route or protected-operation sets and include their paths in the execution profile. A profile that omits such an existing test lets implementation finish but blocks the check.

When a UI change alters existing component or browser assertions or a guide capture crop expectation, find every existing test file whose assertions must change and include those exact paths in the execution profile, even when the path is under a built-in scope allowance such as `frontend/src/`. Guide capture crop changes can also require the exact crop inventory expectation in `frontend/tools/user-guide.node-test.mjs` to change.

For a manual full-lane continuation of a ticket with an execution profile, the Evaluator also confirms every implementation path in the cumulative changed-path list is listed in `Execution profile.paths`, so a scope-gate allowance alone does not expand the profile. Put a new regression into an already-profiled test file when one exists, and re-run the pre-fix regression proof at the moved test location if a later pass moves it.

## History

- 2026-12-12 (Feature-T24, run `Feature-T24-20261212-193244`, Implementor and Evaluator pass 1): initial addition.
- 2026-12-17 (FlightLog/Feature-T30, runs `Feature-T30-20261217-151451` and `Feature-T30-20261217-1643`, Implementor and Evaluator verification): added case-insensitive filesystem casing failure detail.
- 2026-12-17 (FlightLog/Feature-T32, run `Feature-T32-20261217-2253`, Implementor and Evaluator): added complete-inventory OpenAPI test profile-path guidance.
- 2026-12-20 (FlightLog/Feature-T37, runs `Feature-T37-20261220-0853` and `Feature-T37-20261220-0946`, Implementor candidate verified by continuation Evaluator pass 1): added UI assertion and guide capture crop existing-test profile-path guidance.
- 2026-12-24 (FlightLog/Feature-T45, run `Feature-T45-20261224-2133`, Evaluator pass 3 finding F5, Implementor pass 4, Evaluator pass 4): added manual-run profile-parity check and profiled receiving-file guidance.
