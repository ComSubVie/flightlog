# Markdown closeout formatting

Before closeout formatting, the local formatter was confirmed available at `frontend/node_modules/.bin/prettier`, version 3.9.10.

Command: `make -o install format-markdown FILES="harness/plan.md harness/tickets/Agent-T34.md harness/lessons/lesson-Agent-T14-20261110-1805.md harness/runs/Agent-T34-20261111-0921/implementor-handoff.md harness/runs/Agent-T34-20261111-0921/evidence/preflight-and-scope.md harness/runs/Agent-T34-20261111-0921/evidence/implementor-verification.md harness/runs/Agent-T34-20261111-0921/evidence/orchestrator-gate-results.md"`.

The command passed from the repository root with `-o install`. The ticket, lesson, handoff, and all listed evidence files were unchanged. Prettier collapsed existing unrelated category rows in `harness/plan.md`; those historical rows were restored exactly, leaving only the Agent-T34 row change. The ticket was moved back to `harness/tickets/done/Agent-T34.md` and verified byte-identical to its original committed source afterward.

The Evaluator response was not rewritten or passed to the formatter; the Evaluator independently checked its exact response with local Prettier and whitespace validation. The Markdown-formatted `run.log` initially failed a read-only explicit-parser check because the JSON footer lacked its Markdown code fence. After adding the `json` fence, `frontend/node_modules/.bin/prettier --parser markdown --check harness/runs/Agent-T34-20261111-0921/run.log` passed at 2026-11-11T09:36:00+0100; `git diff --check` also passed.
