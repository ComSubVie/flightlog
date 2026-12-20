# Referring-Ticket Closeout Link Repair

At closeout, a tool-managed runner must resolve each referring ticket's relative link from that referring file's directory and repair only the destination after validating declarations and unrepairable forms.

## What Happened

In FlightLog ticket Agent-T87, run `Agent-T87-20261220-2126`, Implementor pass 1 added `relativeLinkMatches`, `referringLinkState`, `repairReferringLinks`, `closeoutOnlyDeclarations`, and `scanReferringTickets` in [run-ticket.mjs](../harness/scripts/run-ticket.mjs). Closeout reads exact entries under the moving ticket's `Additional Orchestrator-closeout-only paths`, scans `harness/tickets/` and `harness/tickets/done/` for relative links that resolve to the moving ticket's old path, refuses undeclared or unrepairable referring links before any mutation, rewrites only the matching relative destination from each referring file's directory, formats repaired files with Prettier, and adds them to the closeout paths, scope check, and closeout commit. The role contracts in [orchestrator.md](../harness/roles/orchestrator.md), [manual-run.md](../harness/roles/procedures/orchestrator/manual-run.md), [tool-run.md](../harness/roles/procedures/orchestrator/tool-run.md), and [execution-profile-and-paths.md](../harness/roles/procedures/ticket-author/execution-profile-and-paths.md) describe the same scan and closeout-only repair. Evaluator pass 1 verified the implementation with check attempt 2 (96/96 tests in [run-ticket.node-test.mjs](../harness/scripts/run-ticket.node-test.mjs)) and a synthetic scanner probe retained in `harness/runs/Agent-T87-20261220-2126/evidence/link-scanner-probe.txt`; the Orchestrator persisted this topic after verifying the code, tests, and probe. The probe and tests confirmed that relative HTML `href`/`src` and indented links die with the manual full lane message before mutation.

## Takeaway

For cross-file relative link repair at closeout, compute the new destination from each referring file's directory: `done/<ticket-id>.md` from an open ticket under `harness/tickets/` and `<ticket-id>.md` from a completed ticket under `harness/tickets/done/`. Rewrite only the destination, require an exact declaration before repair, and validate declarations and unrepairable forms before any mutation. The current scanner is line-based, so it does not detect multi-line, backslash-escaped, or percent-encoded destinations; Prettier normalization narrows that gap (see [prettier-normalizes-markdown-link-destinations.md](prettier-normalizes-markdown-link-destinations.md)).

## History

- 2026-12-20 (FlightLog/Agent-T87, run `Agent-T87-20261220-2126`, Implementor pass 1 and Evaluator pass 1 verification, Orchestrator persistence): initial.
