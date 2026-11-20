# Direct Role Mutation Denial Tests

Read-only controls and navigation do not prove that prohibited direct mutations are rejected or leave persisted state unchanged.

## What Happened

In FlightLog Feature-T9 run `Feature-T9-20261120-1359`, Evaluator 2 noted that hidden controls and map navigation did not exercise the ticket's direct non-admin create rejection. Implementor pass 3 added authenticated PILOT and VIEWER POST attempts to `frontend/tools/browser-check.mjs`; the fresh Chrome evidence records 403 responses and zero matching records in the complete collection before and after each request. Evaluator 3 independently verified both outcomes.

## Takeaway

For role-protected mutations, exercise the authenticated prohibited request and independently reload relevant state to prove no write occurred. Keep that check alongside read-only UI assertions; one does not substitute for the other.

## History

- 2026-11-20 (FlightLog/Feature-T9, run `Feature-T9-20261120-1359`, identified by Evaluator 2, implemented by Implementor pass 3, independently verified by Evaluator 3): initial.
