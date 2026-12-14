# Baseline Build Seeded Legacy State

An earlier build can create realistic legacy records through its public API before a new build tests preservation.

## What Happened

In FlightLog Feature-T23 run `Feature-T23-20261214-1040`, Evaluator 2 used the earlier build at `cd3f10daa786bbe78202e0b819206f0f8f43bc1a` to create airfields with IP websites through the public API. The evaluator then opened the same test database with the new build and verified reads, exports, edits, and backup handling. The retained probe is `harness/runs/Feature-T23-20261214-1040/evidence/eval-2/probe_diff.py`. The current public regression tests are in [AirfieldWebsiteDomainApiTest.java](../backend/src/test/java/com/flightlog/backend/AirfieldWebsiteDomainApiTest.java).

## Takeaway

When a new write rule must preserve older records, create representative records through the earlier public write path when practical. Open the same isolated test database with the new build and verify the promised read, edit, and export behavior. Direct database fixtures can supplement this evidence, but they do not prove that the earlier API could create the fixture.

## History

- 2026-12-14 (FlightLog/Feature-T23, run `Feature-T23-20261214-1040`, Evaluator 2): initial.
