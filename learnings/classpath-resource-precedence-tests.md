# Classpath Resource Precedence Tests

Tests for competing same-name classpath resources must exercise the lookup order actually used by the application.

## What Happened

In FlightLog Dev-T5, run `Dev-T5-20261116-0820`, the first implementation of `testOwnedDefaultResourceIgnoresLowerPriorityCompetingResource` returned the expected test fixture directly from a custom classloader's `getResource` while separately listing a synthetic competitor in `getResources`. The Evaluator demonstrated that this pinned lookup did not prove precedence (`harness/runs/Dev-T5-20261116-0820/evaluation-3.md`, finding 1). The final test derives `getResource` from the ordered enumeration, verifies the effective `ClassPathResource("dev/seed.json")`, starts the `dev` profile without an explicit selection, and confirms the competitor does not alter the imported pilot inventory. The final implementation and independent verification are in `backend/src/test/java/com/flightlog/backend/DevSeedProfileTest.java`, test `testOwnedDefaultResourceIgnoresLowerPriorityCompetingResource`, commit `cca4dfdc157cf8710ffd164fb097dbca42649c15`; final handoff and verdict: `harness/runs/Dev-T5-20261116-0820/handoff-4.md` and `harness/runs/Dev-T5-20261116-0820/evaluation-4.md`.

## Takeaway

When testing classpath precedence, make actual resource lookup follow the ordered resources (or use a real ordered classpath); do not pin `getResource` to the expected URL while only simulating enumeration order. Assert both the resolved resource and the application behavior with a distinct synthetic competitor, then restore any modified classloader state. This is a test-design safeguard and does not change ordinary runtime resource selection.

## History

- 2026-11-16 (FlightLog/Dev-T5, run `Dev-T5-20261116-0820`, Implementor discovery and Evaluator verification): initial.
