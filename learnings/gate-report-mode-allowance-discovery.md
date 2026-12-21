# Gate Report Mode for Allowance Discovery

A machine-readable multi-line report mode lets a runner declare all gate-reported allowances in one confirmation call, but the runner must validate the whole report before writing any allowance.

## What Happened

In FlightLog Optimization-T3 run `Optimization-T3-20261221-1508`, [run-ticket.mjs](../harness/scripts/run-ticket.mjs) `gateScope` replaced its `N + 1` discovery loop with one `--report-out-of-scope` call to [commit-scope.java](../harness/gates/commit-scope.java) and at most one default two-argument confirmation call. The gate validates allowances first, rejects the first invalid changed path with no out-of-scope lines, emits one `FAIL: out-of-scope path: <path>` line per distinct undeclared path in first-occurrence changed-path order, and shares all policy predicates with default mode. The runner checks the exact line terminator, fixed prefix, nonempty raw suffix, no duplicate, requested-only paths, and first-occurrence order before it writes the allowance file, and it fails closed without confirmation on any other result. Tests in [run-ticket.node-test.mjs](../harness/scripts/run-ticket.node-test.mjs) count gate executions from a fixture gate derived from the real gate source that logs each `main` run, so counts do not depend on a compile cache or elapsed time; per-test `TMPDIR` isolation follows [cache-test-tmpdir-isolation.md](cache-test-tmpdir-isolation.md). Evidence: `harness/runs/Optimization-T3-20261221-1508/check-1/01-profile-1.log` lines 111-115 exit 0 and `check-1/02-profile-2.log` exit 0; Evaluator pass 1 verified the protocol in `evaluation-1.md`.

## Takeaway

Keep the gate as the only source of out-of-scope paths: report all distinct paths in changed-path order, validate the entire report in the runner, and write allowances only after validation succeeds. Keep the default invocation byte-compatible for every existing caller and delete no policy predicate when adding a report mode. Count gate executions by logging gate `main` executions in a fixture gate, not by timing or compile counts, so the test holds with or without a compiled-gate cache.

## History

- 2026-12-21 (FlightLog/Optimization-T3, run `Optimization-T3-20261221-1508`, Implementor pass 1 candidate, verified by Evaluator pass 1): initial addition.
