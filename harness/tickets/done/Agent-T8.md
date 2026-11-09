# Agent-T8. Track token costs in ticket and archived-run indexes

## Intent

The plan and archived-run index do not show the token cost of completing a ticket. Run logs contain per-run token estimates, but the Orchestrator does not consistently make them discoverable or roll them up to the ticket. This obscures the effort of completed work and prevents comparison across tickets.

## Scope and contract

- Add a `Token cost` column to the one-off ticket table in `harness/plan.md`. For each ticket, show the aggregate token usage across its associated implementation runs, including failed attempts and continuations that contributed to the final disposition. Keep non-ticket Compliance check ledger rows separate and unchanged.
- Add a `Token cost` column to the authoritative one-off archived-run index at `harness/runs/archive/runs/README.md`, with the cost for that individual archived run. Preserve existing ticket IDs, timestamps, outcomes, paths, and lesson links.
- Add a `Token cost` column to the separate archived-audit index at `harness/runs/archive/audits/README.md`. Keep audit costs in that index, never in one-off ticket totals, and use `not recorded` when the audit has no reliable cost evidence.
- Ensure failed tickets with recorded runs also have a plan cost, even though no ticket was accepted; keep the run-cost column independent of ticket status.
- Populate historical costs for every row in the ticket table, including open, failed, and done tickets, from available associated run evidence. Keep `not recorded` when no reliable value exists.
- Make costs auditable and comparable: store token counts as integers with the unit `tokens`, identify each value as actual or estimated, and use one explicit display convention consistently in both indexes. Do not mix currency, duration, or unlabelled approximations into the numeric value.
- Update the Orchestrator contract so every run records its token usage in a consistent, machine-readable metrics form and updates the plan ticket's aggregate on closeout. Record actual token counts when reliable usage data is available; otherwise record the Orchestrator's explicitly labelled estimate. Never present an estimate as actual usage or infer a number from elapsed time, message count, or output length.
- For ticket rows, distinguish actual from estimated totals and sum the per-run values for all runs belonging to that canonical ticket. Resolve legacy run IDs only through `harness/plan.md`'s explicit mapping. Do not double-count a run or omit a failed attempt that consumed tokens.
- For archived run rows, use the archived run's own cost evidence. For audits or historical runs with no reliable token figure, use an explicit value such as `not recorded`; do not fabricate or silently substitute a zero. Do not treat an audit run's estimate as the cost of a ticket implementation.
- Reconstruct costs for all existing one-off ticket rows and archived run index entries from their associated run metrics and closeout records. Preserve estimate labels and provenance; use `not recorded` where evidence is absent or ambiguous, and document the reconstruction basis in the indexes without editing historical run/lesson evidence or claiming exact historical usage.
- Do not rewrite historical run logs, archived lesson contents, ticket outcomes, check results, or application code to manufacture metrics. New formatting or index edits must preserve all existing evidence and links.
- If Agent-T7 has already changed the archived-run index format, add the cost column to its current authoritative index without undoing its run/audit partitioning or ID/time split; otherwise update the existing archive index in place.
- Prerequisites or dependencies: None.

### Scope-gate allowances

- `harness/gates/token-cost-test.py`
- `harness/roles/orchestrator.md`
- `harness/plan.md`
- `harness/runs/archive/audits/README.md`
- `harness/runs/archive/runs/README.md`
- `harness/tickets/Agent-T8.md`
- `harness/tickets/done/Agent-T8.md`

Add the exact archive-index path to the commit-scope gate's declarable set only if it is not already supported; do not broaden a directory prefix.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Run `python3 harness/gates/token-cost-test.py`. The test verifies the live plan and archive indexes, retained non-cost fields and Compliance ledger, metrics/aggregation semantics, explicit legacy mappings, missing and ambiguous usage, audit separation, and exact commit-scope allow/reject behavior. Its deterministic fixtures and expected results are retained in the test file.
- Verify each one-off ticket plan row has a `Token cost` value or explicit `not recorded`, including open, failed, and done rows, and Compliance check ledger rows remain unchanged.
- Verify displayed numeric counts are integer token counts with consistent actual/estimate labels, and missing evidence is shown as `not recorded` rather than a fabricated numeric value.
- Exercise a new run closeout with actual usage data and one with an estimate only; verify the run evidence labels the source and units clearly, and the plan total is updated without describing estimates as actual.
- Exercise a ticket with multiple run legs, including a failed attempt and a continuation; verify each run contributes exactly once to the ticket aggregate and the archive index retains each run's individual cost.
- Verify canonical ticket aggregation correctly resolves legacy run IDs through the plan mapping and does not merge unrelated tickets with similar numeric suffixes.
- Reconstruct every existing one-off ticket row and archived run index entry from its linked run evidence. Assert supported numeric values and their actual/estimated provenance; assert missing or ambiguous historical metrics are explicitly `not recorded` rather than guessed.
- Verify an audit run without token evidence is represented as `not recorded`, not zero, and the Compliance ledger remains unchanged.
- Verify adding the exact archive-index path to the commit-scope gate is accepted only when explicitly declared, while unrelated archive paths remain rejected.
- Confirm historical run logs, archived lessons, ticket outcomes, audit results, and non-cost index fields remain unchanged except for the explicitly authorized plan and archive-index edits.

Standard project checks:

- Harness-only role and documentation changes: no application builds, tests, Checkstyle, or API generation are required.
- The durable test artifact is the retained deterministic fixture for actual metrics, estimates, aggregation, legacy ID resolution, missing data, and retries.
- For Markdown changes, inspect changed structure and run `git diff --check`.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; format the exact changed Markdown paths with `make -o install format-markdown FILES="<paths>"` from the repository root and run `git diff --check`.

## One-time manual verification

- Implementor-performed: compare a completed ticket's plan aggregate with every associated run's metrics and the corresponding archived-run entries. Verify the total and actual/estimate labels are traceable to evidence and that unavailable historical costs are not represented as zero.
- Human-only verification: None.

## Acceptance criteria (the Evaluator judges)

- The plan exposes an honest aggregate token cost for every one-off ticket, and the archived-run index exposes the corresponding per-run cost.
- The Orchestrator records token metrics on every new run and updates the aggregate consistently during closeout, including continuation and failed-attempt costs.
- Existing one-off ticket and archived-run costs are reconstructed from evidence with provenance; unavailable or ambiguous values remain explicitly unrecorded.
- Token costs are never inferred or presented with greater precision than the evidence supports; no historical run or lesson evidence is substantively rewritten.
- Existing ticket/check statuses, outcomes, identifiers, timestamps, links, and application behavior remain unchanged.

## Optional: Specification changes

None.
