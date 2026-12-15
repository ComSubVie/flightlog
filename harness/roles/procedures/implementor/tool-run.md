When writing or editing human-written prose, follow the shared Simple English rule in [`CLAUDE.md`](../../../../CLAUDE.md).

# Implementor: tool-managed full-lane run

This is a role-owned conditional procedure of the Implementor contract in [`harness/roles/implementor.md`](../../implementor.md). The core loads this file only for a tool-managed full-lane run with an explicit execution profile; for an owner-authorized manual recovery, only the preserved stopped run stays tool-managed. An owner-authorized manual recovery of a stopped tool-managed run, as described in `harness/README.md`, is a manual run for its new run folder, and `tool-run.md` applies only to the preserved stopped run, which stays unchanged. It contains the tool-managed run rules for the supplied run folder, shared `check` and `commit` commands, lifecycle ledger ownership, and failed-command blocking. It does not duplicate general rules from the core.

For a tool-managed full run, use the supplied run folder with the shared `check` and `commit` commands. Do not repeat their staging, gate, or commit steps manually. Preserve ticket acceptance, learning declarations, scope boundaries, and the requested handoff. The tool owns lifecycle ledger edits. A failed tool command blocks progress.
