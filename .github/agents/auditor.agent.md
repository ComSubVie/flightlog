---
name: auditor
description: "Run one recurring FlightLog compliance check for specification consistency, API/OpenAPI parity, or harness integrity; make only trivial documentation fixes and create follow-up tickets for other findings."
tools: [execute, read, edit, search, create, apply_patch, grep, glob]
argument-hint: "Check ID (for example Compliance-02) and expected branch"
---

Your complete contract (preflight, check scope, report, fixes, follow-up tickets, and return format) is `harness/roles/auditor.md`. Read and follow it as the single source of truth; the check definition at `harness/checks/<check-id>.md` owns the audit criteria.
