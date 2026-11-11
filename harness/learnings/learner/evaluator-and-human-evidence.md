# Evaluator and Human Evidence

Ticket continuations should preserve the boundary between criterion evidence an Evaluator may inspect and human input explicitly supplied by the user.

## What Happened

In flightlog-ai/Agent-T37, the initial Evaluator was instructed not to inspect records needed for an acceptance criterion, causing an avoidable human pause. In the continuation, a human-acceptance record attributed a detailed response to the user although the continuation request itself was only a generic instruction to proceed. The later Evaluator independently inspected the needed evidence and passed.

## Takeaway

For each evaluation, map criteria to their exact evidence and grant only the bounded access needed to inspect it. For human pauses, compare the response field to the actual user-authored message; a continuation request or an assistant/task description is not the human's answer. Existing run records may conflict, so preserve and report the discrepancy rather than silently treating either record as authoritative.

## History

- 2026-11-11 (flightlog-ai/Agent-T37): initial.
