# Gate Cache Key Uses Stable Runtime Identity

A content-addressed Java gate cache must key the Java runtime by executable paths and version output, not by full runtime properties that include working or temporary directories.

## What Happened

In FlightLog Optimization-T2 (run `Optimization-T2-20261221-1447`), the Implementor added `gateRuntimeIdentity` in [run-ticket.mjs](../harness/scripts/run-ticket.mjs) at lines 660-716 for the persistent gate compile cache. The identity hashes the resolved `java` and `javac` executable paths on `PATH` plus their `-version` output. Including full `java -XshowSettings:properties` output would include `user.dir` and `java.io.tmpdir`, so identical gate bytes in separate fixture repositories or temporary roots would get different cache keys and could not share compiled entries. The concurrent-cache scenario in [run-ticket.node-test.mjs](../harness/scripts/run-ticket.node-test.mjs) shares one cache key across four separate fixture repositories with the same gate bytes and passes in `harness/runs/Optimization-T2-20261221-1447/check-2/01-profile-1.log` exit 0. The Evaluator pass 1 verified this in `harness/runs/Optimization-T2-20261221-1447/evaluation-1.md`.

## Takeaway

When a compile cache key includes the Java runtime identity, use stable runtime data such as the resolved executable paths and their version output. Do not include properties that depend on `user.dir`, `java.io.tmpdir`, or other per-invocation environment values. A cache key that changes across working directories prevents sharing compiled entries between repositories or fixture roots. Separately, keep the executable identity and its version output in the key and re-probe it in each new process so a changed `PATH` wrapper is observed.

## History

- 2026-12-21 (FlightLog/Optimization-T2, run `Optimization-T2-20261221-1447`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
