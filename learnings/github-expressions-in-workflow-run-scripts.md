# GitHub Evaluates Expressions Inside Workflow Run Scripts

GitHub evaluates `${{ ... }}` in workflow strings, including script text inside `run`.

## What Happened

In FlightLog Dev-T33, GitHub rejected a workflow because a Ruby string inside a `run` script contained `${{`. The script intended to build that text at runtime, but GitHub parsed it first. The workflow was fixed by building the literal in parts, and `WorkflowExpressionTests` now covers the rule. The failure and correction are recorded in run `48501297545` and Dev-T33 run `Dev-T33-20261210-0916`.

## Takeaway

Keep GitHub expression syntax out of script literals unless GitHub should evaluate it. When a script needs the literal `${{`, construct it from separate pieces or move it to a script file. Validate the workflow with an expression-aware check or a real GitHub run; parsing YAML alone is not enough.

## History

- 2026-12-10 (FlightLog/Dev-T33, run `Dev-T33-20261210-0916`, Evaluator discovery and Orchestrator persistence): initial.
