# Agent-T19 implementation review

## Contract scenarios reviewed

Manual review of `harness/roles/evaluator.md` against the ticket: for two successive dispatches assigned run-local invocation numbers 1 and 2, each complete response must state its own assigned number and the reviewed commit or exact diff, including when those reviewed changes differ. If either dispatch omits the assigned invocation number, the Evaluator must ask the Orchestrator for clarification rather than guessing or presenting a complete response.

The edit only adds the invocation identity requirement to the existing complete-response paragraph. Its independent evaluation, verdict/check reporting, failure handling, and verbatim-retention language remain in place. No historical run, lesson, or verdict record was edited. This is a contract review, not an executable test; the ticket prohibits adding durable tests or scripts.

## Commands and results

- `make -o install format-markdown FILES="harness/roles/evaluator.md"` — passed; Prettier reported the file unchanged.
- `git diff --check` — passed.
