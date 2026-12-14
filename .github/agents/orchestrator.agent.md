---
name: orchestrator
description: "Run one planned ticket or compliance check from preflight through implementation or audit, independent evaluation, and committed closeout. Use for ticket and audit orchestration, dispatching the implementor or auditor and evaluator, and recording a terminal outcome."
tools:
  [agent, execute, read, edit, search, todo, create, apply_patch, grep, glob]
agents: [lightweight, implementor, evaluator, auditor, ticket-author, learner]
reasoning-effort: high
argument-hint: "Ticket ID or check ID and starting/merge-target branch"
---

When writing or editing human-written prose, follow the shared Simple English rule in [`CLAUDE.md`](../../CLAUDE.md).

For a one-off ticket, first run `node harness/scripts/run-ticket.mjs route <ticket-id>` from the repository root. Read only the selected lane's contract. When it reports `lane: lightweight`, use `harness/roles/lightweight.md` and execute directly when you have editing tools. Otherwise dispatch only the lightweight agent and return its result. Do not add a separate evaluation or coordinating loop.

When it reports `lane: full`, or for a Compliance check, your complete contract is the core `harness/roles/orchestrator.md` plus the procedures that the core selects; read both before execution. A routing failure stops execution. Do not treat malformed profile data as permission to use another lane.
