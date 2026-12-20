# Prettier Normalizes Markdown Link Destinations

Prettier normalizes multi-line and backslash-escaped Markdown link destinations to a single line but keeps percent-encoded destinations unchanged.

## What Happened

In FlightLog ticket Agent-T87, run `Agent-T87-20261220-2126`, Evaluator pass 1 found that the new line-based referring-link scanner in [run-ticket.mjs](../harness/scripts/run-ticket.mjs) does not detect multi-line, backslash-escaped, or percent-encoded link destinations. The Evaluator probed repository Prettier with `--stdin-filepath harness/tickets/done/X.md` and retained the evidence in `harness/runs/Agent-T87-20261220-2126/evidence/link-scanner-probe.txt`. The Orchestrator independently reproduced the result with the repository Prettier from `frontend/`: `[a](\nDev-T1.md\n)` and `[b](Dev-T1\.md)` became `[a](Dev-T1.md)` and `[b](Dev-T1.md)`, while `[c](Dev%20T1.md)` stayed unchanged.

## Takeaway

When reviewing a line-based Markdown link scanner that runs before Prettier formatting, probe multi-line and escaped destinations, but treat them as low risk when the tracked Markdown corpus is Prettier-clean. Still probe percent-encoded destinations because Prettier preserves them. This observation used the repository Prettier configuration from `frontend/`; another formatter setup can behave differently.

## History

- 2026-12-20 (FlightLog/Agent-T87, run `Agent-T87-20261220-2126`, Evaluator pass 1 discovery and Orchestrator independent verification and persistence): initial.
