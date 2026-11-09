## What was done

Updated `harness/templates/ticket.md` to require caller identities that distinguish allowed and denied API authorization behavior, including a successful authenticated non-admin for authentication-only access and relevant allowed/denied callers for role or resource rules. Committed as `ea4ec75baaeb2f8204d7df51f300065ca7ea04bf`.

## What was verified

Confirmed `frontend/node_modules/.bin/prettier` was available, ran `make -o install format-markdown FILES="harness/templates/ticket.md"` (unchanged), inspected the changed structure, and passed `git diff --check` and the committed-diff whitespace check. Manually reviewed the authentication-only `GET /api/pilots` and role-restricted `GET /api/users` scenarios against the backend specification; review results and context are recorded in [evidence/authorization-template-review.md](evidence/authorization-template-review.md). No application builds or tests were required for this harness-only change.

## What's uncertain

No unresolved uncertainty or blocker; the Orchestrator-owned plan change and run records were intentionally excluded from the implementation commit.
