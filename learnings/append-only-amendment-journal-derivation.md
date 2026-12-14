# Append-Only Amendment Journal Derivation

Derive an active lifecycle hash from a fully re-validated append-only journal instead of replacing the recorded start hash.

## What Happened

In FlightLog ticket Agent-T69 run `Agent-T69-20261214-213025`, the Implementor added the paused-run amendment chain in [run-ticket.mjs](../harness/scripts/run-ticket.mjs). The start-time `ticket.snapshot.md` bytes and original `state.ticketHash` stay immutable. Later commands validate the ordered `ticket-amendments.jsonl` links, authorization record bytes, actual Git diffs, ticket blobs, and protected boundaries before deriving the active ticket hash. The scenarios `authorized-amendment-chain`, `amendment-authorization-and-binding`, `amendment-boundaries`, and `amendment-evidence-freshness` in [run-ticket.node-test.mjs](../harness/scripts/run-ticket.node-test.mjs) cover the accepted chain and altered, missing, reordered, and replayed chain evidence. Evaluator pass 1 verified the pattern.

## Takeaway

For auditable owner-approved lifecycle changes, preserve original evidence and append exact chain entries instead of overwriting the bound hash. Re-validate every chain link on later commands, make duplicate exact registration idempotent, and reject altered, reordered, or replayed evidence.

## History

- 2026-12-14 (FlightLog/Agent-T69, run `Agent-T69-20261214-213025`, Implementor and Evaluator pass 1): initial.
