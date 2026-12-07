# Isolation for Local Test Runtimes

Local tests need isolation from inherited configuration and paths outside the test copy.

## What Happened

In FlightLog Dev-T1, independent evaluation found that a real-browser runner forwarded `.env` and process environment values to its backend, allowing a datasource override to point tests at persistent storage even though the default database was in-memory. The fix used a narrow runtime environment allowlist, a unique H2 in-memory datasource, and a synthetic override regression. This was evidenced in `harness/runs/Dev-T1-20261111-2241/evaluation-1.md` and its follow-up verification.

In Dev-T17 run `Dev-T17-20261206-2230`, the Evaluator reported that a test copy's dependency directory linked to the checkout. The checkout's ignored Vitest cache changed during the first test run. The Evaluator retained the link and its target, but did not retain a trace that resolved it during the test. The tests passed again after the dependency tree was copied into the test copy. The frontend test command runs Vitest as defined in `frontend/package.json`.

## Takeaway

When a test tool claims to use an isolated service or database, enumerate every inherited configuration channel that can redirect it. Test with synthetic injected overrides and prove that the runtime remains on a per-run ephemeral store; never use real credentials or persistent data as test fixtures.

Before tests run in an isolated copy, check dependency symlink targets and test output paths. A link to the checkout can let tests write outside the copy even when protected inputs are absent.

## History

- 2026-11-14 (FlightLog/Dev-T1): initial
- 2026-12-07 (FlightLog/Dev-T17, run `Dev-T17-20261206-2230`, Evaluator observation): add the test-output boundary.
