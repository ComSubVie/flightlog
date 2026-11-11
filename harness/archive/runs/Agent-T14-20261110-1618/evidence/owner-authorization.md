# Agent-T14 owner authorization

The user stated: “The owner explicitly authorized the six exact target-only repairs in `archive-link-repairs-review.txt` as a T14-specific exception. Document the authorization and exact targets in the active run evidence, preserve all surrounding/historical content, and continue the migration under the ticket scope and all remaining workflow gates. Do not broaden repairs beyond those six. Keep implementation, archive-maintenance, and closeout commits within the required separation. If the role-contract conflict requires a permitted ticket-scoped update to `harness/roles/archiver.md` for durable consistency, make only the narrow documented clarification, independently gate/test it, and include it in evaluation; do not silently proceed without recording the human authorization.”

## Exact authorized relative-link target repairs

Only the following six old-target to new-target substitutions are authorized. Each replacement changes the Markdown href target only; the surrounding archived historical content and anchor text must remain byte-identical. No other ticket link or historical path may be repaired under this authorization.

- `harness/archive/runs/Agent-T28-20261110-1045/run.md`: `../../../../tickets/done/Agent-T28.md` → `../../../tickets/done/Agent-T28.md`
- `harness/archive/runs/Agent-T29-20261110-1059/run.md`: `../../../../tickets/done/Agent-T29.md` → `../../../tickets/done/Agent-T29.md`
- `harness/archive/runs/Agent-T31-20261110-1112/run.md`: `../../../../tickets/done/Agent-T31.md` → `../../../tickets/done/Agent-T31.md`
- `harness/archive/runs/Agent-T7-20261109-1257/log.md`: `../../../../tickets/done/Agent-T7.md` → `../../../tickets/done/Agent-T7.md`
- `harness/archive/runs/Bug-T1-20261108-1808/run-log.md`: `../../../../tickets/done/Bug-T1.md` → `../../../tickets/done/Bug-T1.md`
- `harness/archive/runs/Bug-T2-20261108-1826/run-log.md`: `../../../../tickets/done/Bug-T2.md` → `../../../tickets/done/Bug-T2.md`

Source review: [`../Agent-T14-20261110-1552/evidence/archive-link-repairs-review.txt`](../Agent-T14-20261110-1552/evidence/archive-link-repairs-review.txt), lines 98–103. This is a T14-specific exception, not a general archive policy.
