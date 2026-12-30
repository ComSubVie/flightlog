# Reuse One Readable-Airfield ID Set for Search

Compute the caller-readable airfield ID set once from the existing visibility query and reuse it for airfield results and flight airfield-name matching.

## What Happened

In FlightLog Feature-T58 run `Feature-T58-20261230-1848`, the new global search endpoint matches flights on the airfield name only when the caller can read that airfield. `SearchService.SearchSource.readableAirfields` ([SearchService.java:195](../backend/src/main/java/com/flightlog/backend/search/SearchService.java)) mirrors the existing airfield-list visibility rules: ADMIN receives every airfield, VIEWER receives public airfields, and PILOT receives public airfields plus those visible through managed profiles. `SearchGroups.flights` ([SearchService.java:91](../backend/src/main/java/com/flightlog/backend/search/SearchService.java)) maps that one list to IDs and passes it into `matchesFlight`, so an unreadable airfield name never matches a flight and no per-row access check or extra query runs. `SearchApiTest` hidden-airfield and per-role visibility assertions passed in `harness/runs/Feature-T58-20261230-1848/check-3/06-backend-test.log` (exit 0), and Evaluator pass 1 verified the design in `harness/runs/Feature-T58-20261230-1848/evaluation-1.md`. The Evaluator confirmed no existing topic covered this reuse pattern.

## Takeaway

When a search or list matches related records through a foreign record the caller may not read, derive the readable ID set once from the same visibility repository query the owning register uses, then filter both the foreign-record group and related-record field matches with that set. This avoids per-row authorization calls, keeps one visibility source of truth, and lets tests prove hidden-record non-leakage by name and identity. Do not re-implement visibility rules inline in the new read path.

## History

- 2026-12-30 (FlightLog/Feature-T58, run `Feature-T58-20261230-1848`, Implementor pass 1 candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
