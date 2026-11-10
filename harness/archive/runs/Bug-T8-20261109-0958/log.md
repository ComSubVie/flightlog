# Bug-T8 run log

- 2026-11-09 09:58 +01:00: Preflight `java harness/gates/preflight.java main` passed; initial commit `0e889419e87de8f81773add7e84fcf2c5dde123f`, branch `main`, clean tree.
- Resolved canonical plan row and `harness/tickets/Bug-T8.md`; scope-gate allowances: None.
- Run ID minted from the system clock after preflight.
- 2026-11-09T09:59:08+0100: Dispatched Implementor for canonical Bug-T8; implementation commit must exclude the live ledger and run artifacts.
- 2026-11-09T10:04:40+0100: Implementor returned commit `f53fb19f2933a44802ab88c79cb7bcd38e23f372` and `handoff-1.md`; initial wrong-directory commands failed, and reruns passed. Handoff-completeness gate passed.
- 2026-11-09T10:04:45+0100: Commit-scope gate passed using `changed-paths-1.txt` and empty `allowances.txt`.
- 2026-11-09T10:04:45+0100: Dispatched independent Evaluator for implementation commit and `handoff-1.md`.
- 2026-11-09T10:08:46+0100: Evaluator verdict 1: revise; two missing durable assertions (frontend operation types and successful non-admin pilot-list access). See `verdict-1.md`; all project checks passed.
- 2026-11-09T10:08:46+0100: Dispatched fresh Implementor for revise cycle 1.
- 2026-11-09T10:11:36+0100: Fresh Implementor returned commit `1c2e305bd8c916c6e06ac906c203f84fc7580f16` and `handoff-2.md`. Initial wrong-directory backend command and typecheck key mismatch were corrected and reruns passed. Handoff-completeness gate passed.
- 2026-11-09T10:11:39+0100: Commit-scope gate 2 passed using `changed-paths-2.txt` and empty `allowances.txt`.
- 2026-11-09T10:11:39+0100: Dispatched fresh independent Evaluator for the cumulative implementation and both handoffs.
- 2026-11-09T10:15:52+0100: Evaluator verdict 2: pass on cumulative implementation; all ticket checks independently passed, with recovered wrong-directory invocations and optional audit probe detailed in `verdict-2.md`. No actionable out-of-scope findings or unresolved decisions.
- 2026-11-09T10:16:07+0100: Accepted closeout prepared: ticket moved without overwrite to `harness/tickets/done/Bug-T8.md` with unchanged SHA-256 `40cd6309c47e6fcada08a7ed352ccda19607104acc2fc23c33361c0fe3cb0271`; canonical plan row set to `done`. Archive commit will be separate from both implementation commits and verified from committed state.

- 2026-11-09T10:16:33+0100: Archive commit `99594bf6941d1cbd2cb261703c3b525aa9773388` verified from committed state: destination exists, source is absent, ticket bytes equal the parent source blob, the unique canonical plan row links to the destination with status `done`, branch is `main`, and the tree was clean. Commit trailers are `Ticket: Bug-T8` and `Run: Bug-T8-20261109-0958`. A separate evidence commit records this verification.

## Metrics

- Implementor dispatches: 2; Evaluator dispatches: 2; revise cycles: 1; handoff gates passed: 2; scope gates passed: 2.
- Elapsed at closeout preparation: 17.2 minutes.
- Estimated tokens: approximately 30,000 (Orchestrator estimate only; actual per-model usage is available in launcher output after process exit).
