## What was done

Updated `harness/roles/evaluator.md` to require checking the exact complete response draft with local Prettier and whitespace checks over stdin, returning the identical checked draft, and reporting unavailable capability without claiming success. Extended `harness/gates/evaluator-response-format-test.py` with positive and negative guidance checks while retaining the existing response-format and failure checks. The assigned `.github/agents/evaluator.agent.md` documents `execute`, `read`, and `search`; the read-only stdin method was demonstrated without changing response or historical evidence. Committed only these implementation deliverables as `c902b538d098a5e732e44afd88c79f6e576c04c`. Verification details and the representative valid/hard-break comparison are in [evidence/verification.md](evidence/verification.md).

## What was verified

`python3 harness/gates/evaluator-response-format-test.py` passed, including negative controls for omitted actual-response checking and unavailable-capability disclosure. The complete representative response was unchanged by Prettier and clean under `git diff --no-index --check`; a trailing-space hard-break control was preserved by Prettier and rejected by the whitespace check. `make -o install format-markdown FILES="harness/roles/evaluator.md"` left the role unchanged; Prettier check and `git diff --check HEAD^ HEAD` passed. Commit-scope validation and its self-tests passed. No application checks apply to this harness-only ticket.

## What's uncertain

No Evaluator response has been returned in this Implementor run, so runtime compliance is not established; the response-format regression explicitly states this limitation. The Evaluator now has a documented read-only way to check its actual response before return, so no capability conflict or human decision remains. The Orchestrator's pre-existing `harness/plan.md` edit and all run records remain uncommitted.
