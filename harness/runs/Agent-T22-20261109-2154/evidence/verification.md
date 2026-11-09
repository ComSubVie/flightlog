# Agent-T22 implementation verification

The assigned Evaluator wrapper, `.github/agents/evaluator.agent.md`, documents `execute`, `read`, and `search`; the role says the Evaluator never edits. The requested checks are feasible without editing repository files or returned evidence: send the exact response draft on stdin to `frontend/node_modules/.bin/prettier --stdin-filepath evaluator-verdict.md`, capture the output, and require byte-for-byte equality with the draft; send the same bytes to `git diff --no-index --check /dev/null /dev/stdin` and require no diagnostics. For a non-empty clean response, Git exits 1 because the input differs from `/dev/null`; whitespace diagnostics make the check fail. The checks use stdin only and do not write or alter a response or historical evidence.

Demonstration: ran the stdin-based formatter and whitespace checks against the complete representative `RESPONSE` fixture in `harness/gates/evaluator-response-format-test.py`. The valid response was unchanged by Prettier and had no whitespace diagnostics. A control with two trailing spaces inside a Markdown paragraph was preserved unchanged by Prettier (a Markdown hard break) and rejected by `git diff --no-index --check` with a trailing-whitespace diagnostic. No actual Evaluator response exists yet in this Implementor run; this demonstration establishes the documented tool capability and method, not runtime compliance by a future Evaluator.

Results:

- `python3 harness/gates/evaluator-response-format-test.py` — PASS; written-guidance and representative-response tests, including negative controls for missing actual-response checking, unavailable-capability disclosure, retention, missing response content, trailing whitespace, hard breaks, and hard-wrapped prose. Output explicitly states that static tests do not prove runtime compliance.
- `frontend/node_modules/.bin/prettier --stdin-filepath evaluator-verdict.md` with the valid full fixture — PASS; output identical to input.
- `git diff --no-index --check /dev/null /dev/stdin` with that valid fixture — PASS; no diagnostics (exit 1 for the non-empty diff).
- The same two checks with the trailing-space hard-break control — Prettier preserved the input unchanged; Git emitted a trailing-whitespace diagnostic (exit 3).
- `make -o install format-markdown FILES="harness/roles/evaluator.md"` — PASS; Prettier reported the changed role file unchanged.
- `git diff --check` — PASS; no implementation whitespace errors.
