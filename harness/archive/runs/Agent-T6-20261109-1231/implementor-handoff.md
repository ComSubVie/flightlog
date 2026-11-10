## What was done

Committed `c87deb3b4c8b30994d769507fa41f208c927e53b`, updating `harness/roles/learner.md` and `harness/roles/ticket-author.md`. The Learner contract now prescribes per-proposal ticket authoring, plan/status reconciliation, safe resumption, no-proposal handling, and explicit unresolved reporting. The Ticket Author contract now covers lesson-proposal refinement, canonical allocation across open and completed specifications, collision handling, and a valid plan row.

## What was verified

Direct role-contract review passed: the Learner contract calls for one bounded ticket per actionable proposal, preserves the no-proposal disposition, requires a truthful status/link after each ticket or unresolved failure, distinguishes tracking from verified application, and forbids dispatching another agent. The Ticket Author contract preserves proposal evidence, owner and limits; requires canonical classification and allocation across open and completed specifications; handles collisions without overwriting; and requires the specification and valid `to-do` plan row. The committed diff contains only those two role files; no application code, past evidence, archived lessons, or completed tickets changed, and the protected prior runs remain unchanged. `frontend/node_modules/.bin/prettier` was available; `make -o install format-markdown FILES="harness/roles/learner.md harness/roles/ticket-author.md"` succeeded with both files unchanged, and `git diff --check` passed.

## What's uncertain

No Learner, Ticket Author, or other agent was dispatched, and no runtime workflow test was performed, as required by the ticket. Role behavior is therefore assessed from the updated instructions and direct contract review only. No necessary out-of-scope issue was identified.
