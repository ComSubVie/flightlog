# Gate Fixture per Rejection Message

When a line-oriented gate has separate failure messages for different declarations, add one rejected-form fixture that reaches each message.

## What Happened

In FlightLog Agent-T83 (run `Agent-T83-20261215-165623`), `harness/gates/handoff-complete.java` gained two new self-test fixtures for the learning-declaration format rules: `inline-code learning declaration` (an inline-code `LEARNINGS:` in `## What was done`, reaching the first failure message) and `bulleted learning declaration` (a bulleted `LEARNINGS LOADED:` in `## What was verified`, reaching the second message). Both fixtures expect exit 1, and existing fixtures and valid-declaration controls stay unchanged. Implementor and independent Evaluator pass 1 verified the fixtures in `harness/runs/Agent-T83-20261215-165623/evaluation-1.md` at implementation commit `238a21412c889c770a54bcd303edfe93ccc73ace`.

## Takeaway

When a gate reports distinct failure messages for separate declaration tokens, add one rejected-form fixture per message so each message is exercised, and keep valid-form controls and existing fixtures next to them. This is bounded to fixtures for ticket-named failure messages.

## History

- 2026-12-15 (FlightLog/Agent-T83, run `Agent-T83-20261215-165623`, Implementor discovery and Evaluator pass 1 verification): initial.
