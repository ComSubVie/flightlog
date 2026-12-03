# User Guide Capture Inventory Tests

Browser-generated role-guide journeys have an explicit test-owned capture inventory in addition to the runtime inventory and role mapping.

## What Happened

In FlightLog Feature-T16 run `Feature-T16-20261119-1326`, Implementor pass 1 identified that adding the flight-import guide journey requires synchronizing `frontend/tools/browser-check.mjs#CAPTURE_INVENTORY`, its derived `GUIDE_CAPTURE_MAP`, authored role-guide references, and the explicit inventory assertions in `frontend/tools/user-guide.node-test.mjs#capture inventory is deterministic and equivalent read-only views map to the less-privileged role`. The Orchestrator independently ran `cd frontend && node --test tools/user-guide.node-test.mjs` and all 20 tests passed. The ticket had not declared the test path, so the implementation was not committed or accepted.

In FlightLog Dev-T7 run `Dev-T7-20261123-0850`, Implementor 1 observed that an unrelated ADMIN journey fell through to a VIEWER export capture. Evaluators verified the explicit PILOT/VIEWER branches in `frontend/tools/browser-check.mjs` and their role-mapping regression in `frontend/tools/user-guide.node-test.mjs`.

## Takeaway

When adding a capture to a generated role-guide journey, check the runtime inventory, role mapping, authored guide reference, and exact-inventory tests together. Scope the test-file path explicitly when it is outside the built-in source/test prefixes; a passing generator run does not replace the inventory assertions.

Branch explicitly on the intended roles when a shared journey requests role-specific captures; test that unrelated roles cannot fall through to a capture owned by another role.

## History

- 2026-11-19 (FlightLog/Feature-T16, run `Feature-T16-20261119-1326`, Implementor pass 1 and Orchestrator verification): initial.
- 2026-11-23 (FlightLog/Dev-T7, run `Dev-T7-20261123-0850`, Implementor 1 and Evaluators): added explicit capture-role branching.
