# Verify Git Revision-Range Syntax Before Using History as Boundary Evidence

Successful history enumeration is not evidence that a command used the intended bounded revision range; validate its syntax and returned commits.

## What Happened

In FlightLog Compliance-05 run `Compliance-05-20261202-0255`, the Orchestrator initially ran `git rev-list --reverse <baseline> <endpoint>` without `..`. It exited successfully but enumerated endpoint-reachable history rather than establishing the intended bounded range. Evaluator 1 identified the evidence-validity pitfall; the Orchestrator corrected the command to `git rev-list --reverse <baseline>..<terminal>`, which returned exactly `c757842d7193e9f27557e67913602c8f2cae99d0` and `4f8675c96436fb3d67a6390ba2ebd949b7578a7f`. Evaluator 2 independently verified the corrected range. Evidence: `harness/runs/Compliance-05-20261202-0255/coordinator-gates.md` (“G2 invocation correction” and “G2 pass-2 results”), `evaluation-1.md`, and `evaluation-2.md`.

## Takeaway

For commits reachable from `B` but not `A`, use the explicit two-dot range `A..B`; a command listing `A` and `B` as separate revisions is not a range expression. Check the literal endpoints and complete output before relying on a history walk as boundary evidence. A successful exit status alone does not establish that the intended commits were enumerated.

## History

- 2026-12-02 (FlightLog/Compliance-05, run `Compliance-05-20261202-0255`, command error by the Orchestrator, candidate identified by Evaluator 1, independently verified by Evaluator 2, persisted by the Orchestrator): initial.
