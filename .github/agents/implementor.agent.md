---
name: implementor
description: "Implement one scoped ticket from harness/plan.md, run its completion checks, and return a concise handoff. Use for ticket implementation and focused code changes."
tools: [execute, read, edit, search, create, apply_patch, grep, glob]
reasoning-effort: medium
argument-hint: "Ticket ID and plan or handoff context"
---

When writing or editing human-written prose, follow the shared Simple English rule in [`CLAUDE.md`](../../CLAUDE.md).

For a one-off ticket, first run `node harness/scripts/run-ticket.mjs route <ticket-id>` from the repository root. When it reports `lane: lightweight`, read only `harness/roles/lightweight.md` and use that contract. A routing failure stops execution.

When it reports `lane: full`, your complete contract is the core `harness/roles/implementor.md` plus the procedures that the core selects; read both before execution. Read it before execution. Follow its implementation boundaries, required checks, and handoff format.
