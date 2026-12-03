# Role Result Provenance After Transport Failure

A commit that appears after a role-dispatch transport failure does not prove that the role completed or supplied its required handoff.

## What Happened

In FlightLog Feature-T6 run `Feature-T6-20261116-1438`, the Implementor dispatch returned a transport/DNS failure with no role result or handoff, while a later check found a new commit on the shared ticket branch. Its Git author identity and trailer could not establish the execution context, handoff, or validation. The Orchestrator preserved it, recorded provenance as unknown, and dispatched a recovery pass to produce a verifiable handoff and independent evaluation.

## Takeaway

After a definitive transport failure, record the exact branch/HEAD and returned artifact state. Do not treat Git identity or a relevant-looking diff as proof of role completion or validation; preserve the commit, mark provenance unknown, and recover the same pass with an explicit handoff before running gates or evaluation.

## History

- 2026-11-17 (FlightLog/Feature-T6, run `Feature-T6-20261116-1438`, discovered by Orchestrator and verified through Implementor recovery and independent Evaluation): initial.
