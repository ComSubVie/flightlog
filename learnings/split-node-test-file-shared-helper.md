# Split Node Test Files Share One Fixture Helper

Moving scenarios from one `node:test` file into per-concern files needs the temporary base directory and cleanup in one shared ESM helper because Node runs each test file in its own process.

## What Happened

In FlightLog Optimization-T1 (run `Optimization-T1-20261221-1354`), the Implementor split the 97 top-level scenarios in [run-ticket.node-test.mjs](../harness/scripts/run-ticket.node-test.mjs) into eight test files plus the shared helper [run-ticket-test-helpers.mjs](../harness/scripts/run-ticket-test-helpers.mjs) in implementation commit `23a3307c69af2e186778f5e5d1557203608ecd91`. The helper exports `BASE` from `fs.mkdtempSync(path.join(os.tmpdir(), "flightlog-run-ticket-test-"))`, registers `after(() => fs.rmSync(BASE, { recursive: true, force: true }))`, and creates each fixture with `fs.mkdtempSync(path.join(BASE, "fx-"))`. Node's default test isolation runs each test file in its own child process, so each file loads its own helper instance with its own `BASE` and cleanup. The fresh check log `harness/runs/Optimization-T1-20261221-1354/check-2/01-profile-1.log` exit 0 reported 97 passing tests, 7 concurrent temporary base directories during the run, and a return to the initial 5 base directories after the run. The Evaluator pass 1 verified this in `harness/runs/Optimization-T1-20261221-1354/evaluation-1.md`.

## Takeaway

When you split one `node:test` file into several files, move the shared temporary base directory and its `after` cleanup into the shared helper module instead of copying them. Node's default process isolation gives each test file its own helper instance, so the shared module creates no shared mutable state and needs no lock or extra launcher. Each scenario still creates its own isolated fixture. Confirm after a run that no per-file temporary base directory remains, and pass a boundary to `--test-concurrency` only when you must cap file-level processes.

## History

- 2026-12-21 (FlightLog/Optimization-T1, run `Optimization-T1-20261221-1354`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
