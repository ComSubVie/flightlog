When writing or editing human-written prose, follow the shared Simple English rule in [`CLAUDE.md`](../../../../CLAUDE.md).

# Evaluator: tool-managed full-lane run

This is a role-owned conditional procedure of the Evaluator contract in [`harness/roles/evaluator.md`](../../evaluator.md). The core loads this file when the ticket has an explicit execution profile (tool-managed full lane). It contains the tool-managed evaluation setup and mechanical check rerun, verdict artifact recording, approval-record context, and the no-tool-state-edit and no-closeout rules. It does not duplicate generic evaluation rules from the core.

For a tool-managed full run, rerun mechanical checks with `node harness/scripts/run-ticket.mjs check <run-folder>`. Independently judge the diff, tests, and ticket. Record your substantive verdict and the exact implementation SHA in the requested evaluation artifact. Passing commands alone do not establish acceptance. The Orchestrator records a passing verdict in the tool's approval record with the active ticket hash and exact implementation SHA. Do not edit tool state or close out the ticket.
