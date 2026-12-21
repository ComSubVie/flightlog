# Shared Canonical Command Evidence Convention

Keep one canonical command-evidence convention in `harness/README.md` and point every full-lane role core and selected procedure to it.

## What Happened

In FlightLog Agent-T90 (run `Agent-T90-20261221-0929`, ticket `harness/tickets/done/Agent-T90.md`), the Implementor added the `### Canonical command evidence` section with anchor `#canonical-command-evidence` to `harness/README.md` in commit `c22d5d132e984ec2acd1ea2fdc7e641a64d13af8`. The section defines the run folder's retained command result as the single canonical command evidence: the runner's `check-<attempt>` directory log file at `<run-folder>/check-<attempt>/<command-log-file>` for tool-managed runs, or a named run-local retained artifact for manual runs. It names the Implementor handoff `## What was verified`, the Evaluator evaluation artifact, and the Orchestrator run log and closeout or merge notes as consumers, requires exact retained path and exit status references instead of copied command output, and adds provenance, unchanged-retained-file, and no-command-log fallback rules.

The Implementor core and `harness/roles/procedures/implementor/tool-run.md`, the Evaluator core and `harness/roles/procedures/evaluator/tool-run.md` plus `harness/roles/procedures/evaluator/continuations-and-amendments.md`, and the Orchestrator core and `harness/roles/procedures/orchestrator/tool-run.md` plus `harness/roles/procedures/orchestrator/manual-run.md` each point to that convention and keep their existing declarations, record validations, and evidence-retention rules. Evaluator pass 1 verified the change in `harness/runs/Agent-T90-20261221-0929/evaluation-1.md`.

## Takeaway

When several full-lane artifacts must cite the same command result, document the convention once in `harness/README.md` under a stable heading anchor and have each consumer role core and selected procedure reference it rather than repeating or paraphrasing it. Name the exact retained log path and exit status, keep retained files unchanged, and use the named-artifact or concise-observation fallback with provenance only when no retained command log exists. Do not use copied or condensed output in place of a required retained log, and do not make learning declarations or record validations optional while adding the convention. This extends the shared-rule-and-pointers pattern in [shared-simple-english-guidance-for-harness-prose.md](shared-simple-english-guidance-for-harness-prose.md) and the split-contract update rule in [split-contract-procedure-staleness.md](split-contract-procedure-staleness.md).

## History

- 2026-12-21 (FlightLog/Agent-T90, run `Agent-T90-20261221-0929`, Implementor pass 1 candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
