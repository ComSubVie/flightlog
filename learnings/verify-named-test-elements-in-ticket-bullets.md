# Verify Named Test Elements Exist at the Baseline

A ticket durable-test bullet can name a test element that does not exist in the named test, so check the baseline source before implementing or requiring that element.

## What Happened

In FlightLog Feature-T64 continuation run `Feature-T64-20270102-0909`, the `airfield-flight-summary-inventories` bullet of `harness/tickets/Feature-T64.md` required extending "the `airfieldMetadataOpenApiSchemasMatchPublicRequestAndResponse` example". At the baseline commit `0ad6c36348482adb45d54ebb490939c71f105efd` and at implementation commit `b7ced9c99530edf493c151d39f789771bdb65d13`, `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java` has that test method but no example map. The Implementor extended the real exact property-set and nullable-map inventory assertions instead, and Evaluator pass 1 verified the baseline source and accepted this as a ticket wording mismatch, not a missing deliverable (`harness/runs/Feature-T64-20270102-0909/evaluation-1.md`). The Orchestrator independently checked the baseline source with `git show 0ad6c36348482adb45d54ebb490939c71f105efd:backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java` before persisting this topic.

## Takeaway

Before implementing or authoring a ticket bullet that names a test element, verify that the element exists in the named test at the baseline commit. When it does not exist, do not invent the element or demand an impossible edit; implement the stronger existing inventory assertion and record the wording mismatch in the handoff and verdict. When authoring or refining a ticket, name the real test method or assertion from the baseline source.

## History

- 2027-01-02 (FlightLog/Feature-T64, run `Feature-T64-20270102-0909`, Evaluator pass 1 discovery, Orchestrator independent baseline verification and persistence): initial.
