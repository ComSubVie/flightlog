# Core Placement After a Ticket Removes a Legacy Sentence

When a lesson proposal names a sentence that an earlier contract split removed, apply the underlying rule in the always-loaded core and verify the removed wording stays absent.

## What Happened

In FlightLog Agent-T80 (run `Agent-T80-20261215-154104`), a pending lesson proposal referred to the old opening sentence `Tickets without execution profiles retain the manual procedure below.` in `harness/roles/evaluator.md`. An earlier split ticket had removed that sentence. The implementation added the manual full-run check rule to the always-loaded Evaluator core under `## Verification and evidence`, kept the removed sentence absent at both baseline and implementation, and left `harness/roles/procedures/evaluator/tool-run.md` unchanged. The independent Evaluator pass 1 confirmed the placement, the absent sentence, and the unchanged procedure in `harness/runs/Agent-T80-20261215-154104/evaluation-1.md` at implementation commit `7e05c28d3f5a69402096925281336c558978c2a4`.

## Takeaway

Before applying a lesson proposal that quotes an anchor sentence, confirm the sentence still exists. If a split removed it, place the underlying rule where every applicable lane loads it, usually the role core, and add the removed wording to the preservation check so it does not return.

## History

- 2026-12-15 (FlightLog/Agent-T80, run `Agent-T80-20261215-154104`, Implementor decision and Evaluator verification): initial.
