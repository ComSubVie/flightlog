# Isolation for Local Test Runtimes

Local test services must defend their isolation boundary against inherited environment and configuration overrides, not only use safe defaults.

## What Happened

In FlightLog Dev-T1, independent evaluation found that a real-browser runner forwarded `.env` and process environment values to its backend, allowing a datasource override to point tests at persistent storage even though the default database was in-memory. The fix used a narrow runtime environment allowlist, a unique H2 in-memory datasource, and a synthetic override regression. This was evidenced in `harness/runs/Dev-T1-20261111-2241/evaluation-1.md` and its follow-up verification.

## Takeaway

When a test tool claims to use an isolated service or database, enumerate every inherited configuration channel that can redirect it. Test with synthetic injected overrides and prove that the runtime remains on a per-run ephemeral store; never use real credentials or persistent data as test fixtures.

## History

- 2026-11-14 (FlightLog/Dev-T1): initial
