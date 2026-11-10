# Agent-T14 token-cost reconciliation

The canonical Agent-T14 row's aggregate Token cost is `not recorded` because every associated implementation run has unavailable token usage, including stopped and awaiting-human attempts. The original source row already showed `not recorded`; no estimate or partial sum is introduced.

| Run ID | Run-log footer source | Count | Provenance |
| --- | --- | --- | --- |
| Agent-T14-20261110-1544 | `harness/runs/Agent-T14-20261110-1544/run.log` | null | not recorded |
| Agent-T14-20261110-1552 | `harness/runs/Agent-T14-20261110-1552/run.log` | null | not recorded |
| Agent-T14-20261110-1618 | `harness/runs/Agent-T14-20261110-1618/run.log` | null | not recorded |
| Agent-T14-20261110-1641 | `harness/runs/Agent-T14-20261110-1641/run.log` | null | not recorded |
| Agent-T14-20261110-1719 | `harness/runs/Agent-T14-20261110-1719/run.log` | null | not recorded |
| Agent-T14-20261110-1726 | `harness/runs/Agent-T14-20261110-1726/run.log` | null | not recorded |
| Agent-T14-20261110-1805 | `harness/runs/Agent-T14-20261110-1805/run.log` | null | not recorded |

Each prior footer was parsed directly and had the required `unit: "tokens"` and `provenance: "not recorded"` fields. The current run will end with the same canonical JSON footer because no reliable run-wide token telemetry or defensible estimate is available. The archived one-off runs index contains no Agent-T14 entry, so no archived-index cost row requires updating.
