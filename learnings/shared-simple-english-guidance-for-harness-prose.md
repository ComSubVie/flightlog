# Shared Simple English Guidance for Harness Prose

Keep one shared prose rule in `CLAUDE.md` and point harness documents to it.

## What Happened

In FlightLog Dev-T14 run `Dev-T14-20261204-1539`, the team added one Simple English rule to `CLAUDE.md`. Eight agent wrappers, eight roles, three templates, and `harness/README.md` point to it. The rule applies only to human-written prose an agent writes or edits and preserves meaning and technical details. The Evaluator verified the shared rule and its exact consumers in `harness/runs/Dev-T14-20261204-1539/evaluation-2.md`. The accepted ticket is `harness/tickets/done/Dev-T14.md`.

## Takeaway

When several harness documents need the same prose rule, keep the full rule in `CLAUDE.md` and point each document to it. Apply it only when writing or editing human-written prose. Preserve technical meaning and syntax.

## History

- 2026-12-04 (FlightLog/Dev-T14, run `Dev-T14-20261204-1539`, Implementor pass 1 and Evaluator pass 2): initial.
