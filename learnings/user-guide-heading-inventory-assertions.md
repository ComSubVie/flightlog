# User-Guide Heading Inventory Assertions

`frontend/tools/user-guide.node-test.mjs` pins the exact ordered `##` heading list for the pilot and viewer guides, so new guide content needs `###` subsections or a deliberate inventory update.

## What Happened

In FlightLog Feature-T45 prior run `Feature-T45-20261224-1958`, Implementor pass 1 added Statistics guidance to `docs/user-guide-content/pilot.md` and `docs/user-guide-content/viewer.md`. `frontend/tools/user-guide.node-test.mjs:2444-2466` asserts the exact `##` heading order for the pilot guide (`pilotOrder`) and the viewer guide (`viewerOrder`), so a new `## Statistics` section would fail that test. The Implementor used `### Statistics` subsections inside existing sections in the two role guides and appended a sentence naming `**Statistics**` to the existing viewer sidebar paragraph; `docs/user-guide-content/admin.md` uses `## Statistics` because the exact-list test covers only pilot and viewer. The local observation was not retained as a command log; the test source verifies the heading inventory pinning.

## Takeaway

Before adding guide sections to `pilot.md` or `viewer.md`, check the exact `##` heading order in `frontend/tools/user-guide.node-test.mjs`. Add `###` subsections inside existing sections when the heading inventory must stay unchanged; if a new `##` section is required, add the test path to the execution profile and update the inventory.

## History

- 2026-12-24 (FlightLog/Feature-T45, runs `Feature-T45-20261224-1958` and `Feature-T45-20261224-2133`, prior-run Implementor candidate independently checked against `frontend/tools/user-guide.node-test.mjs` and persisted by Orchestrator closeout): initial.
