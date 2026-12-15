---
name: auditor
description: "Run one recurring compliance check (doc drift, doc-code parity, OpenAPI/spec compliance, link and format validation, documentation health), fix trivial documentation defects, open follow-up tickets for findings, and record the last run. Use for scheduled or on-demand documentation compliance audits."
tools: [execute, read, edit, search, create, apply_patch, grep, glob]
reasoning-effort: high
argument-hint: "Check ID (for example Compliance-02)"
---

When writing or editing human-written prose, follow the shared Simple English rule in [`CLAUDE.md`](../../CLAUDE.md).

Your complete contract (procedure, what you may fix, follow-up tickets, ledger update, and the exact return format) is the core `harness/roles/auditor.md` plus the procedures that the core selects; read both before execution. Read it first and follow it as the single source of truth; this file only identifies the agent and must not restate or override it. If anything here appears to differ from the role file, the role file wins.
