## What was done

Added `harness/gates/token-cost-test.py`, declared only that exact test path in the ticket and commit-scope gate, and corrected the Agent-T6 and Agent-T7 plan costs to `not recorded`. Commit: `4a5800c`. The commit changes only `harness/gates/commit-scope.java`, `harness/gates/token-cost-test.py`, `harness/plan.md`, and `harness/tickets/Agent-T8.md`. The exact ticket allowances are `harness/gates/token-cost-test.py`, `harness/roles/orchestrator.md`, `harness/plan.md`, `harness/runs/archive/audits/README.md`, `harness/runs/archive/runs/README.md`, `harness/tickets/Agent-T8.md`, and `harness/tickets/done/Agent-T8.md`.

## What was verified

`python3 harness/gates/token-cost-test.py` passed. It checks all live plan and archive cost rows, archived evidence links and source estimates, exact retained non-cost/Compliance-ledger fingerprints, actual and estimate closeout formats, failed-attempt plus continuation aggregation once, explicit FL alias mapping, missing/ambiguous metrics, audit exclusion, and exact scope-gate allow/reject cases. Its fixture inputs and expected results are retained in the test. `java harness/gates/commit-scope.java --self-test` passed; the exact scope gate passed for commit `4a5800c` and its four paths. Exact-path Markdown formatting left `harness/plan.md` and `harness/tickets/Agent-T8.md` unchanged. `git diff --check` passed.

The associated Agent-T6 run logs record Orchestrator estimates of 10,000, 90,000, and 18,000; the 90,000 figure explicitly excludes unavailable Implementor and actual usage. Agent-T7 run evidence records 8,000, 5,000, 6,000, 13,000, and 12,000 estimates; these are Orchestrator-session figures and do not evidence complete delegated usage. Since no complete reliable total is available for either ticket, both are now `not recorded`. Existing run evidence was not changed; audit costs and Compliance fields remain separate and preserved.

## What's uncertain

Full-run actual or delegated usage for Agent-T6 and Agent-T7 remains unavailable. Their totals intentionally remain `not recorded`; no historical evidence was rewritten.
