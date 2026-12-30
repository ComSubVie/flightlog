# Unordered-Set Association Search Test Coverage

A search that must match any member of an unordered association needs a multi-member fixture queried by every distinct member name, and single-match helpers must assert exact group sizes.

## What Happened

In FlightLog Feature-T58 run `Feature-T58-20261230-1848`, the ticket requires a flight search to match "the name of any associated battery", and `Flight.batteries` is an unordered `HashSet` ([Flight.java:44](../backend/src/main/java/com/flightlog/backend/flight/Flight.java)). Evaluator pass 1 finding F2 (`harness/runs/Feature-T58-20261230-1848/evaluation-1.md`) showed `SearchApiTest` had only zero- or one-battery flights, so a first-member-only implementation would pass, and the shared `assertResult` helper did not assert group size, so duplicated rows in a single-match group would pass. Pass 2 commit `157211b13994442eb242250a8ac697a3ccd0c79d` added a flight with two batteries with distinct names, queried each battery name in a separate test query, and made `assertResult` assert `isArray()` and `assertEquals(index + 1, group.size())` ([SearchApiTest.java:183](../backend/src/test/java/com/flightlog/backend/SearchApiTest.java), [SearchApiTest.java:558](../backend/src/test/java/com/flightlog/backend/SearchApiTest.java)). Evaluator pass 2 verified the fix and the passing suite in `harness/runs/Feature-T58-20261230-1848/check-4/05-backend-test.log` (exit 0, 413 tests). The related topic [discriminating-combined-search-assertions.md](discriminating-combined-search-assertions.md) covers search terms and filtered totals, not unordered-set membership or result multiplicity.

## Takeaway

For a search that matches any member of a set association, create one fixture with at least two distinctly named members and query each member name separately, because set iteration order is not a reliable first-member assumption. Make the single-match result assertion check the exact group size so a duplicated row fails. A first-member-only match or duplicated join row otherwise passes a one-match fixture.

## History

- 2026-12-30 (FlightLog/Feature-T58, run `Feature-T58-20261230-1848`, Evaluator pass 1 finding F2, Implementor pass 2 fix verified by Evaluator pass 2, Orchestrator persistence): initial.
