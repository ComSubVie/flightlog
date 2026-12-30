# Serialize Gradle Invocations Sharing a Module Build Directory

Parallel Gradle invocations that share one module build directory delete each other's compiled classes, so run them sequentially and rebuild with `--rerun-tasks` after a collision.

## What Happened

In FlightLog Feature-T45 continuation run `Feature-T45-20261224-2133` pass 4, running `./gradlew generateOpenApi` and `./gradlew test --rerun-tasks` concurrently in `backend/` failed (`harness/runs/Feature-T45-20261224-2133/evidence/cmd4-generate-openapi-attempt-parallel.log` and `cmd4-backend-test-rerun-attempt-parallel.log`, exit 1). A later `UP-TO-DATE` compile then left `:bootJar` without the main class (`cmd4-generate-openapi-attempt-stale-classes.log`, exit 1). Sequential reruns with `--rerun-tasks` passed (`evaluator4-backend-test.log`, `evaluator4-generate-openapi.log`, exit 0).

## Takeaway

Run Gradle commands that share a module build directory one at a time. After a parallel or aborted Gradle attempt, rerun the needed command with `--rerun-tasks` before trusting its output. An Evaluator rerun of `./gradlew test` immediately after the Implementor's run on the same commit can report `> Task :test UP-TO-DATE`; keep that log as observed and rerun with `./gradlew test --rerun-tasks` before quoting test totals as independent evidence.

## History

- 2026-12-24 (FlightLog/Feature-T45, run `Feature-T45-20261224-2133`, Evaluator pass 4 discovery verified against retained parallel and sequential logs, persisted by Orchestrator closeout): initial.
- 2026-12-30 (FlightLog/Feature-T57, run `Feature-T57-20261230-1539`, Evaluator pass 3 discovery verified against retained logs, Orchestrator persistence): added the normal Evaluator `UP-TO-DATE` rerun case (`harness/runs/Feature-T57-20261230-1539/evidence/evaluator-3/21-backend-test.log`, exit 0, UP-TO-DATE; `24-backend-test-rerun.log`, exit 0, 410 tests).
