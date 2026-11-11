# Preflight and scope resolution

Recorded at 2026-11-11T09:22:00+0100: from the repository root, `java harness/gates/preflight.java main` returned exit code 0 and `OK: preflight clean; backend and frontend toolchains available`. The exact command execution time was not captured; the recorded time is not presented as the execution timestamp. The checkout was clean on `main`.

The unique Agent-T34 row links to `harness/tickets/Agent-T34.md`; the ticket explicitly identifies the lesson association as `harness/lessons/lesson-Agent-T14-20261110-1805.md`, Proposal 1. The source lesson's Application Status names Agent-T34 and remains `tracked, not applied`.

The ticket's exact Scope-gate allowances are `harness/gates/orchestrator-contract-test.py`, `harness/lessons/lesson-Agent-T14-20261110-1805.md`, `harness/plan.md`, `harness/roles/orchestrator.md`, `harness/tickets/Agent-T34.md`, and `harness/tickets/done/Agent-T34.md`. Each required path is either a gate built-in or an exact ticket declaration; no scope refinement or temporary allowance is required.

The ticket has no pre-implementation behavior baseline or manual verification requirement. Its prescribed durable regression and mechanical checks will be run by the Implementor and independently rerun by the Evaluator.
