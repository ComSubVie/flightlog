# Exact Source Fixtures

When a harness change parses named historical records, positive fixtures should preserve the complete relevant source form rather than approximate it.

## What Happened

In flightlog-ai/Agent-T36, the first accepted-batch fixture used synthetic Agent-T34 outcome wording, and the next revision still truncated the actual closeout line. Independent evaluation caught both mismatches; the final implementation seeded the full line from the real Agent-T34 run log and added fail-closed variants. See `harness/runs/Agent-T36-20261111-1220/evaluator-verdict-1.md`, `evaluator-verdict-2.md`, and `evaluator-verdict-3.md`.

## Takeaway

For parser or archive fixtures tied to named records, copy the complete relevant source record into a disposable fixture or run the parser against a fixture copied from that source. Add negatives for truncated, missing, conflicting, and wrong-record evidence where applicable; a green synthetic fixture is not proof the named record is accepted.

## History

- 2026-11-11 (flightlog-ai/Agent-T36): initial.
