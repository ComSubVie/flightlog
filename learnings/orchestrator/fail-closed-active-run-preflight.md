# Fail-Closed Active-Run Preflight

Active preflight must identify ticket rows from the identity cell, validate the full row, and compare only the exact authorized ledger change; it cannot prove who made it.

## What Happened

In FlightLog Agent-T44 run `Agent-T44-20261123-2159`, the Implementor introduced an explicit active dispatch mode in `harness/gates/preflight.java`; its public-command regression groups exercise exact lifecycle transitions, clean checkpoints, and unrelated or staged change denials. The Evaluator independently verified those checks and the ownership-attribution guidance in `harness/roles/orchestrator.md`.

In FlightLog Agent-T64 run `Agent-T64-20261203-1054`, active preflight treated a Compliance-05 findings row's `Agent-T62` mention as a second ticket identity. The Implementor changed `rowsForTicket` to select candidates from the first table cell while retaining complete row validation; the Evaluator verified the duplicate, malformed, misgrouped, and non-identity mention controls. The paired public-command regression compiled the pre-change gate and current gate against the same committed synthetic fixture and status-only edit: the former failed with the reported ambiguity and the latter passed. Evidence: commit `0b98a78e212bbebd88f8f6b1e97de8519cf5a0b4`, `harness/gates/preflight.java:237-268`, and `harness/gates/preflight.java:565-953`.

## Takeaway

Keep clean-tree preflight as the default. Where an established active run needs a narrow ledger exception, compare the ledger against the exact permitted operation and reject unrelated dirty paths; separately establish ownership from run evidence, because the gate cannot prove authorship.

Select candidate ticket rows from the identity cell, then validate each candidate's group, canonical link, title, and full shape; searching arbitrary row content can turn narrative references into false duplicates, while filtering malformed candidates too early can hide invalid identities. For a gate correction, compare the pinned pre-change and current implementations on the same committed synthetic fixture and single change to prove both the original failure and the fix without altering a live parent worktree.

## History

- 2026-11-23 (FlightLog/Agent-T44, run `Agent-T44-20261123-2159`, Implementor discovery and Evaluator verification): initial.
- 2026-12-03 (FlightLog/Agent-T64, run `Agent-T64-20261203-1054`, Implementor and Evaluator discovery/verification): added identity-cell selection and paired baseline-regression evidence.
