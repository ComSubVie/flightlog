## What was done

Updated `harness/roles/ticket-author.md` to require checking verification feasibility against the assigned Implementor's documented role and workflow tools, including agent dispatch; to accept direct source/contract review for role-instruction-only changes when dispatch is unavailable while explicitly disclaiming runtime testing; and to preserve behavior-facing tests and explicit unavailable prerequisites or human checks. Committed as `c1c105b07e8cbfd55242edae861702b00499c95f` with the required Co-authored-by trailer. No supporting runtime artifacts were produced.

## What was verified

Confirmed the existing ticket template keeps implementation, automated checks, manual verification, and acceptance criteria distinct. The required two-case manual walkthrough passed: for a role-contract-only change with no dispatch, the final guidance permits direct contract review and requires saying runtime behavior was not tested; for an executable behavior change with tests available, it retains those tests and does not permit substituting an unperformed check. Unavailable tools, environments, or human steps must be explicit. Repository Prettier was available; `make -o install format-markdown FILES="harness/roles/ticket-author.md"` succeeded unchanged; `git diff --check` passed. Harness-only documentation changes require no application builds or tests.

## What's uncertain

No unresolved issue or human decision. Runtime behavior was not tested, consistent with the guidance for this role-contract-only change.
