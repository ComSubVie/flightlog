## What was done

Updated `harness/roles/evaluator.md` to require each complete response to use repository-compatible Markdown before return, with no trailing whitespace, hard breaks, or hard-wrapped prose, and explicitly prohibit reformatting returned responses or historical evidence. Committed as `9dabcae` (`Require whitespace-safe Evaluator responses`). The representative response fixture is [evidence/representative-evaluator-response.md](evidence/representative-evaluator-response.md); command details, fixture hash, whitespace-check interpretation, and the corrected initial formatting warning are recorded in [evidence/verification.md](evidence/verification.md).

## What was verified

`make -o install format-markdown FILES="harness/roles/evaluator.md"` passed and Prettier left the contract unchanged. Repository-local Prettier `--check` passed for both the contract and the representative fixture; the fixture SHA-256 was identical before and after the check. `git diff --check` passed, and `git diff --no-index --check /dev/null evidence/representative-evaluator-response.md` found no whitespace errors (exit 1 is expected for a non-empty no-index diff). Manual review confirmed the independence, complete-response, invocation evidence, verbatim retention, and incomplete-response/failure requirements remain. No application checks were required for this harness-only change.

## What's uncertain

Nothing remains uncertain. The initial fixture formatting warning was corrected before the final unchanged Prettier and whitespace checks.
