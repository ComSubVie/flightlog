# Agent-T20 implementation verification

The durable regression test `python3 harness/gates/evaluator-response-format-test.py` passed both written-contract and representative-response tests. Its negative controls rejected removed formatting and retention requirements, an incomplete response, trailing whitespace/Markdown hard breaks, a hard-wrapped paragraph, and a backslash hard break. The test output explicitly states that static checks do not prove agent runtime compliance.

`java harness/gates/commit-scope.java --self-test` passed 133 fixtures, including acceptance of the exact declared test path, rejection when undeclared, and rejection of the neighboring path both when only the intended test is declared and when the neighbor itself is declared.

`make -o install format-markdown FILES="harness/tickets/Agent-T20.md"` completed with the ticket unchanged. `frontend/node_modules/.bin/prettier --check harness/runs/Agent-T20-20261109-2113/evidence/representative-evaluator-response.md` passed. The representative complete response is [representative-evaluator-response.md](representative-evaluator-response.md); it contains a verdict, reviewed change, check results, and findings, with separate paragraphs and list items and no hard-wrapped prose.

`git diff --check` passed. `git diff --no-index --check /dev/null harness/runs/Agent-T20-20261109-2113/evidence/representative-evaluator-response.md` emitted no whitespace diagnostics; its expected exit status is 1 because the non-empty fixture differs from `/dev/null`.

The first run of the regression test exposed a faulty trailing-whitespace negative-control mutation: it inserted spaces within a sentence rather than at line end. The control was corrected to add spaces at the line ending, and the complete test then passed. No historical evidence or human-acceptance record was modified.
