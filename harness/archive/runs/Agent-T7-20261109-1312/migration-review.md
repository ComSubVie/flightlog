# Agent-T7 migration review

## Selection and eligibility

Only the 17 entries in the starting mixed archive index are selected: 13 one-off runs and four audits. Each complete folder retains its basename and all evidence filenames. Existing archived eligibility is preserved, not inferred from a new heartbeat or a later audit. No continuation leg is unresolved in this selected archived set; earlier revise cycles are evidence files within their complete folders, not separate omitted continuation runs. Active Agent-T6 continuations and all prior Agent-T7 attempts remain untouched.

| Selected basename | Reviewed closure and lesson basis |
| --- | --- |
| Agent-T1-20261108-1653 | Done log, passing evaluator and handoff, metrics; matching no-proposals lesson. |
| Agent-T2-20261108-1701 | Complete log/metrics, second passing evaluator after recovery-guidance revise, both handoffs; matching no-proposals lesson. |
| Agent-T3-20261108-1729 | Done run record with independent PASS and metrics, handoff; matching no-proposals lesson. |
| Agent-T4-20261108-2125 | Done log/metrics, second passing evaluator after link/citation revise, handoffs; handoff-heading proposal verified in current Implementor contract. |
| Agent-T5-20261109-1045 | Done run/metrics, passing evaluator and handoff; matching no-proposals lesson. |
| Bug-T1-20261108-1808 | Done log/metrics, second passing evaluator and handoffs; parameter-shape proposal verified in ticket template. |
| Bug-T2-20261108-1826 | Done log/metrics, passing evaluator and handoff; disposition proposal verified in Orchestrator contract, password decision resolved by accepted Bug-T6 policy/run. |
| Bug-T3-20261108-1902 | Done log/metrics including committed-state closeout verification, passing evaluator and handoff; matching no-proposals lesson. |
| Bug-T4-20261108-1933 | Done log/metrics, passing evaluator and handoff; disposition proposal verified in Orchestrator contract, password decision resolved by accepted Bug-T6 policy/run. |
| Bug-T5-20261108-1946 | Done log/metrics, second passing evaluator and handoffs; per-operation source-inventory proposal verified in ticket template. |
| Bug-T6-20261108-2154 | Done log/metrics, second passing evaluator and handoffs; validation-bypass proposal verified in ticket template. |
| Compliance-01-20261108-1625 | Complete clean report; matching settled no-proposals lesson. |
| Compliance-02-20261108-1628 | Complete findings report with five routed tickets; matching settled no-proposals lesson, not a rewritten audit result. |
| Compliance-03-20261108-1641 | Complete findings report routing wrapper drift to accepted Agent-T1; matching settled no-proposals lesson. |
| Compliance-04-20261108-1647 | Complete clean report, scoped newline fixes verified; matching settled no-proposals lesson. |
| FL-T1-20261001-1411 | Done log/metrics and evaluator result in log, handoff; explicit Feature-T1 legacy mapping. Generated-artifact policy and narrow gate-correction guidance verified in current owners. |
| FL-T2-20261001-1513 | Done log/metrics and evaluator pass after revise in log, handoff; explicit Feature-T2 legacy mapping. Existing-record/public-API guidance verified in template and done Feature-T2; exact scope policy remains present. |

Canonical one-off specifications are indexed done and present under `harness/tickets/done/`; audit definitions/cadence remain active. Current owners inspected: `harness/roles/implementor.md` (copyable headings and self-gate), `harness/roles/orchestrator.md` (accepted finding disposition, generated-file/gate correction and committed-state verification), `harness/templates/ticket.md` (parameter fields, operation-specific error inventories, legacy persisted reads, bypass tests), `.gitignore` and `harness/checks/Compliance-02.md` (generated artifact policy), and done Feature-T2/Bug-T6. Historical lessons' Application Status text is not rewritten, including contemporaneous pending password-policy statements subsequently dispositioned by Bug-T6.

## Exact moves and preservation

For each selected basename above, source is `harness/runs/archive/<basename>/`. Destination is `harness/runs/archive/runs/<basename>/` for one-offs and `harness/runs/archive/audits/<basename>/` for Compliance. The generated `migration.json` records every exact source/destination, original index association/outcome, recursive inventory, before/after SHA-256, lesson hash, and repaired target occurrence. No active run or lesson is moved. Every source file must be tracked and each recursive destination must pass real `git check-ignore --no-index`; no force-add or ignore-policy edit is permitted.

Only two historical run-log targets require exact byte-level repair:

- `harness/runs/archive/runs/Bug-T1-20261108-1808/run-log.md`: `../../../tickets/done/Bug-T1.md` → `../../../../tickets/done/Bug-T1.md`.
- `harness/runs/archive/runs/Bug-T2-20261108-1826/run-log.md`: `../../../tickets/Bug-T2.md` → `../../../../tickets/done/Bug-T2.md`. The plan explicitly indexes the same canonical Bug-T2 specification as done; no status or ticket content changes.

The lesson index needs 19 target-occurrence repairs: each of the 17 prompting-run targets plus the two Bug-T6 disposition links gains the correct `runs/` or `audits/` partition. No lesson body target changes are needed. New partition indexes retain every original location, outcome verbatim, evidence filename and exact lesson association. Root navigation links both partitions and archived lessons. The active plan has no links to the moved older reports; its current audit ledger is unchanged.

## Verification procedure

Before migration: run `archive_tool.py --self-test` and the commit-scope self-tests, inspect the no-write `--plan`, commit implementation and fixture artifacts, and append the required guard evidence immediately before `--migrate`. Any guard or missing/collision/ignore/unresolved-link failure stops the migration.

After migration: run `--check` and `--verify-report harness/runs/Agent-T7-20261109-1312/migration.json`; independently compare starting-commit blobs with destinations after only the two enumerated target substitutions, compare all lesson bytes, verify every original index entry exactly once, inspect representative evidence/lesson paths in both partitions, format only authored non-historical Markdown with local Prettier, inspect paths and run `git diff --check`. Commit only moves/indexes/repairs in the separate archive-maintenance commit with `Archive-Maintenance: Agent-T7`, then verify committed destinations and final tree state. Application builds/tests/API generation are not required for this harness-only ticket.
