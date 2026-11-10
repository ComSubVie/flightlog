## What was done

Added the durable standard-library regression at `harness/gates/evaluator-invocation-contract-test.py` for written Evaluator guidance, successive distinct invocations, and missing-identity clarification, with negative controls and an explicit static-test limitation. Declared only that exact test path in `harness/gates/commit-scope.java` and added declared, undeclared, and neighboring-path fixtures. Included the owner-amended `harness/tickets/Agent-T19.md` in commit `cf2167a344ee3074aba6639143cdd046eed4e96c` (`Add Evaluator invocation identity regression`). Supporting command output and review context are retained in [evidence/verification.md](evidence/verification.md).

## What was verified

`python3 harness/gates/evaluator-invocation-contract-test.py` passed all three tests and printed its runtime-compliance limitation. `java harness/gates/commit-scope.java --self-test` passed 143 commit-scope fixtures and 17 existing wrapper fixtures, including rejection of undeclared and neighboring paths; the exact commit path manifest gate passed. Prettier was available and `make -o install format-markdown FILES="harness/tickets/Agent-T19.md"` left the ticket unchanged. `git diff --check` passed, including on the committed diff. Manual contract review confirmed successive responses retain their own invocation number, reviewed change, verdict, and checks, while missing identity requires clarification. No application checks were required for this harness-only ticket.

## What's uncertain

The test verifies written guidance and representative response cases; it cannot prove an Evaluator will comply at runtime. The prior Evaluator verdict, human-acceptance record, and historical T18 records were left unchanged. The pre-existing Orchestrator edit to `harness/plan.md` and this run's artifacts were excluded from the implementation commit.
