# OpenAPI Required Array Membership Assertions

A substring check over a serialized OpenAPI `required` array does not prove exact property membership.

## What Happened

In FlightLog Feature-T30 run `Feature-T30-20261217-1643`, Evaluator pass 1 finding R2 found that `backend/src/test/java/com/flightlog/backend/OpenApiResponseRequirednessTest.java` checked `backupDocument.path("required").toString().contains("pilotImages")`. That substring can pass from another node or wrong type. Pass 2 checks that `required` is an array, every entry is a text node, and the collected exact member list contains `pilotImages`. The regenerated contract lists `pilotImages` in `BackupDocument.required`, and Evaluator pass 2 verified the structural assertion.

## Takeaway

For generated OpenAPI schema assertions, assert the JSON node type, collect exact array text values, and compare exact membership or set equality. Avoid substring checks on serialized arrays. See `learnings/combined-openapi-schema-semantics.md` for related combined-schema constraint validation.

## History

- 2026-12-17 (FlightLog/Feature-T30, run `Feature-T30-20261217-1643`, Evaluator pass 1 finding R2, Implementor pass 2, Evaluator pass 2 verification): initial.
