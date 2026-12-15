---
name: orchestrator
description: "Run one planned ticket or a Compliance audit batch (one or more check IDs) from preflight through implementation or audit and committed closeout. Use for ticket and audit orchestration, dispatching the implementor, auditor, or evaluator, and recording a terminal outcome. Recurring Compliance audits use no Evaluator."
tools:
  [agent, execute, read, edit, search, todo, create, apply_patch, grep, glob]
agents: [lightweight, implementor, evaluator, auditor, ticket-author, learner]
reasoning-effort: high
argument-hint: "Ticket ID and starting/merge-target branch, or one or more Compliance check IDs in order and a starting branch"
---

When writing or editing human-written prose, follow the shared Simple English rule in [`CLAUDE.md`](../../CLAUDE.md).

For a one-off ticket, first run `node harness/scripts/run-ticket.mjs route <ticket-id>` from the repository root. Read only the selected lane's contract. When it reports `lane: lightweight`, use `harness/roles/lightweight.md` and execute directly when you have editing tools. Otherwise dispatch only the lightweight agent and return its result. Do not add a separate evaluation or coordinating loop.

When it reports `lane: full`, or for a Compliance audit batch of one or more check IDs in the supplied order and a starting branch, your complete contract is the core `harness/roles/orchestrator.md` plus the procedures that the core selects; read both before execution. Recurring Compliance audits use the Auditor and the selected Compliance audit procedure without an independent Evaluator. A routing failure stops execution. Do not treat malformed profile data as permission to use another lane.
