# Closeout Link Repair Test Fixtures

Full-lane closeout link tests seed open and completed referring ticket files before `start`, assert both relative destination forms, and assert unchanged HEAD and files on refusal.

## What Happened

In FlightLog ticket Agent-T87, run `Agent-T87-20261220-2126`, Implementor pass 1 added three tests to [run-ticket.node-test.mjs](../harness/scripts/run-ticket.node-test.mjs): `closeout repairs declared open and completed referring ticket links`, `closeout refuses undeclared completed ticket links before mutation`, and `closeout refuses unrepairable declared referring links before mutation`. The fixtures seed an open referring ticket and a committed completed referring ticket before `start`, then assert the rewritten destinations (`done/<ticket-id>.md` from the open ticket and `<ticket-id>.md` from the completed ticket), preserved link text, inline code spans, fenced blocks, other links, and unrelated content, the manifest and closeout commit path sets, and unchanged HEAD, state, and ticket file bytes on refusal. Evaluator pass 1 verified the tests in check attempt 2 with 96/96 tests passing; the Orchestrator persisted this topic after verifying the test definitions. Existing topics [multi-pass-runner-test-fixtures.md](multi-pass-runner-test-fixtures.md) and [formatter-stub-side-effect-markers-in-runner-tests.md](formatter-stub-side-effect-markers-in-runner-tests.md) cover pass-artifact seeding and formatter stubs, not referring-ticket seeding for closeout link repair.

## Takeaway

For full-lane closeout link tests, seed the referring ticket specifications before `start` so refusal cases can compare unchanged HEAD and file contents. Assert both relative destination forms because the correct destination differs by referring directory. Assert that the closeout manifest and commit contain the repaired paths, and assert that preserved link text, code spans, fenced blocks, and unrelated content stay unchanged.

## History

- 2026-12-20 (FlightLog/Agent-T87, run `Agent-T87-20261220-2126`, Implementor pass 1 and Evaluator pass 1 verification, Orchestrator persistence): initial.
