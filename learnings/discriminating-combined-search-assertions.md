# Discriminating Combined Collection-Search Assertions

A combined search assertion whose search term matches every fixture row proves nothing when the other filter, sort, page, or role path ignores the search.

## What Happened

In FlightLog Feature-T57 continuation run `Feature-T57-20261230-1539` pass 2 evaluation (finding F2 in `harness/runs/Feature-T57-20261230-1539/evaluation-2.md`), the pilot and flight combined search assertions in [RegisterSearchApiTest.java](../backend/src/test/java/com/flightlog/backend/RegisterSearchApiTest.java) at commit `2a3215998d0ef96e0b8d63d2c3547ed950278e91` sent `search=search`, which matched every fixture record. The filter-combination, sort, pagination, and role-parity assertions therefore equaled the filter-only result and would pass even if the backend ignored `search` whenever a filter, sort, page, or non-ADMIN role path was active (source observation, not a retained run failure).

Pass 3 commit `b64145724bc329d605c15aecb98467dec6e864f6` added an unmatched pilot (`Echo Foxtrot Pilot`) so pilot filtering returns 3 of 4 records, and replaced the flight combinations, sort, pagination, and role-parity checks with narrowing terms (`flight`, `sortie`, `windy`, `second`, `dawn`, `weather marker`) that exclude rows the other condition alone would include, with exact filtered `totalElements` and `totalPages` and narrowed role parity. Evaluator pass 3 verified the assertions discriminate in the passing run `harness/runs/Feature-T57-20261230-1539/evidence/evaluator-3/24-backend-test-rerun.log` (exit 0, 410 tests).

## Takeaway

For a combined collection search test, a search term that matches every fixture row cannot prove the AND combination, filtered totals, or filtered role parity. Pair each combination (each filter, filter AND search, sort, pagination, and each role) with a term that excludes at least one row the other condition alone would include, or add a non-matching fixture record, and assert exact filtered totals against the unfiltered totals. Include a positive and a negative combination so an ignored `search` fails the test.

## History

- 2026-12-30 (FlightLog/Feature-T57, run `Feature-T57-20261230-1539`, Evaluator pass 2 finding F2, Implementor pass 3 fix verified by Evaluator pass 3, Orchestrator persistence): initial.
