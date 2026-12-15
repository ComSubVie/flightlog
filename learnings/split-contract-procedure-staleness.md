# Split Contract Procedure Staleness

A later change to a split role contract must update every selected procedure path and stale fixture, because a core precedence clause does not remove contradictory procedure text.

## What Happened

In FlightLog ticket Agent-T66 run `Agent-T66-20261214-2205`, pass 1 updated the Orchestrator core and related role contracts for shared compliance-branch audit batches. Agent-T70 had already split the Orchestrator contract into a core and conditional procedures, and `harness/roles/procedures/orchestrator/audit.md` still instructed the Orchestrator to dispatch an Evaluator and run audit evaluation. The independent Evaluator pass 1 returned `awaiting-human` with Finding 1 because the core precedence clause did not satisfy document agreement. The owner-directed ticket refinement commit `16c2d7d` added the audit procedure path, and pass 2 commit `b0c3d3b` aligned the procedure with the core. Evaluator pass 2 verified the agreement.

In FlightLog ticket Agent-T71 run `Agent-T71-20261215-1018`, the preflight `dispatch-guidance` self-test fixture still read `harness/roles/orchestrator.md` for four phrases that the Agent-T70 split had moved to `harness/roles/procedures/orchestrator/gate-exceptions.md` and `harness/roles/procedures/orchestrator/blocking-child.md`. `java harness/gates/preflight.java --self-test` failed with four missing-phrase assertions. Implementor pass 1 commit `f0c9a07ed8a0453fb2ee5eac7a70889d3773ef4a` changed `harness/gates/PreflightTest.java` so each phrase is checked in its owning document, and the independent Evaluator pass 1 accepted it in `harness/runs/Agent-T71-20261215-1018/evaluation-1.md`.

In FlightLog ticket Agent-T72 (run `Agent-T72-20261215-103010`), moving amendment and SHA-gate rules into `harness/roles/procedures/orchestrator/human-acceptance.md` required updating the core selector row and paragraph, the procedure's own load statement, and every core pointer. The independent Evaluator pass 1 verified the load matrix S1 through S9 and accepted the change in `harness/runs/Agent-T72-20261215-103010/evaluation-1.md`.

In FlightLog Compliance-03 run `Compliance-03-20261215-1334`, the Auditor found wrapper prose that still named the pre-split core: `.github/agents/orchestrator.agent.md` said "the core's Compliance audit batch rules" after Agent-T72 moved those rules to `harness/roles/procedures/orchestrator/audit.md`, and the Agent-T75 Implementor split left the duplicated sentence "Read it before execution." in `.github/agents/implementor.agent.md`. Auditor fix commit `dd79278b81456b126935774db4f47a78587ad360` corrected both wrappers.

## Takeaway

When a ticket changes a role contract that a split created, inspect every selected procedure path for stale rules and include required procedure paths in the ticket's scope allowances. Also recheck wrapper prose that names the core or duplicates pre-split wording, not only core and procedure links and tests. Do not rely on a core precedence clause to fix contradictory procedure instructions; update the procedure text and test document agreement. Also inspect tests and fixtures that read the old core document, and require each phrase to be checked in its owning document after a split moves the text. When rules move to a conditional procedure, update the selector trigger and summary, the procedure's load statement, and all core pointers, then verify each trigger with an explicit load matrix.

## History

- 2026-12-14 (FlightLog/Agent-T66, run `Agent-T66-20261214-2205`, Implementor pass 2 and Evaluator pass 2): initial.
- 2026-12-15 (FlightLog/Agent-T71, run `Agent-T71-20261215-1018`, Evaluator pass 1 candidate, Implementor and Evaluator verification): added stale self-test fixture guidance.
- 2026-12-15 (FlightLog/Agent-T72, run `Agent-T72-20261215-103010`, Implementor and Evaluator pass 1): added selector trigger and load-matrix guidance.
- 2026-12-15 (FlightLog/Compliance-03, run `Compliance-03-20261215-1334`, Auditor discovery and Orchestrator verification): added wrapper prose staleness evidence and guidance.
