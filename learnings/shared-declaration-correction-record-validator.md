# Shared Declaration-Correction Record Validator

Put the declaration-correction record checks in one read-only helper that both tool and manual record checks call, and return before any other work when no record exists.

## What Happened

In FlightLog Agent-T101 (run `Agent-T101-20261222-0716`, ticket `harness/tickets/Agent-T101.md`), the Implementor added `validateDeclarationCorrectionRecords` to `harness/scripts/run-ticket.mjs` and called it from both `toolRecordCheck` and `manualRecordCheck` in commit `72c798c151bf1f1718d1e5a1c95e15200de6eb02`. The helper takes the parsed run-log events, resolves the tool-managed implementation SHA from `state.passes` and the manual implementation SHA from the `Implementor returned pass <N> commit <SHA>` bullet, and returns before any other work when no `declaration-correction-*` file exists. The independent Evaluator pass 1 verified the shared path and the preserved no-record behavior in `harness/runs/Agent-T101-20261222-0716/evaluation-1.md`; the durable tests `tool declaration-only correction record validates and rejects technical gaps` in `harness/scripts/run-ticket-revision.node-test.mjs` and `manual declaration-only correction record validates and rejects technical gaps` in `harness/scripts/run-ticket.node-test.mjs` pass in `harness/runs/Agent-T101-20261222-0716/check-2/04-profile-4.log` and `check-2/05-profile-5.log` (exit 0).

## Takeaway

When one record validator serves both tool-managed and manual record checks, pass the parsed run-log events explicitly, resolve the implementation SHA per lane from its recorded source, and return early when the new record type does not exist so existing record-check behavior stays identical. Keep the validator read-only: it must not change state, records, Git, or run counts. This guidance covers record validation only; it does not replace the role contracts or gates.

## History

- 2026-12-22 (FlightLog/Agent-T101, run `Agent-T101-20261222-0716`, Implementor pass 1 candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
