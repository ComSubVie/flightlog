# Failed closeout verification

2026-11-11T11:04:43+0100 — Repository-root `java harness/gates/commit-scope.java harness/runs/Agent-T36-20261111-1103/closeout-paths.txt harness/runs/Agent-T36-20261111-1103/evidence/ticket-allowances.txt` exited 0: `OK: commit scope clean`. This checks the sole ticket-scoped failed-closeout path, `harness/plan.md`; run-local records are normal Orchestrator evidence, not implementation allowances.

2026-11-11T11:04:43+0100 — Confirmed repository-local Prettier exists. Repository-root `make -o install format-markdown FILES="harness/plan.md harness/tickets/Agent-T36.md harness/roles/archiver.md"` exited 0. The ticket and archiver role were unchanged. Prettier collapsed pre-existing unrelated plan rows into one paragraph; the coordinator restored those exact rows to their committed baseline rather than including unrelated changes. The only intended tracked delta is Agent-T36 `to-do` → `failed`.

No application checks are required for the proposed harness-only surface. The archive fixture and scope self-test were not run because implementation never began. No handoff gate, implementation scope gate, independent evaluation, acceptance, ticket archive, or merge is claimed.
