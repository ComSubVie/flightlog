# Recorded Authorization Contradiction Checks

A recorded owner authorization must combine positive approval and contradiction checks across every human-response cell.

## What Happened

In FlightLog ticket Agent-T69 run `Agent-T69-20261214-213025`, the Implementor added the paused-run amendment authorization gate in [run-ticket.mjs](../harness/scripts/run-ticket.mjs). The independent Evaluator pass 1 on an earlier revision found that a short negation blocklist accepted `I don't approve`, a bare `No` decision paired with an approving rationale, and a blocking Part C row. The revised implementation uses clause-aware polarity checks (`decisionTextPolarity`, `assertPositiveApproval`, `assertNoContradiction`, and `rejectBlockingPartC`) and regressions in [run-ticket.node-test.mjs](../harness/scripts/run-ticket.node-test.mjs) named `amendment-authorization-and-binding`.

## Takeaway

For authorization gates that read multiple human-response cells, require a positive approval statement and reject contracted negation, bare refusals, cross-cell contradictions, and blocking feedback. Keep an exact approving record as the positive control, and test negation, refusal, contradiction, and blocking-feedback negatives beside it.

## History

- 2026-12-14 (FlightLog/Agent-T69, run `Agent-T69-20261214-213025`, Implementor and Evaluator pass 1): initial.
