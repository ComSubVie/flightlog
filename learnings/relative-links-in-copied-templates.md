# Relative Links in Copied Templates

A relative link can work in a template and break after the template moves.

## What Happened

In FlightLog Dev-T14 run `Dev-T14-20261204-1539`, Evaluator pass 1 found that `../../CLAUDE.md` in two templates did not resolve from their copied locations. The human-acceptance template is copied to `harness/runs/<run-id>/`, and a ticket can move to `harness/tickets/done/`. From those locations, the old link resolved to the missing `harness/CLAUDE.md`. Implementor pass 2 replaced both links with inline-code references to `CLAUDE.md`. Evaluator pass 2 verified the copied paths and the lesson-template link at its source and output locations. See `harness/templates/human-acceptance.md`, `harness/templates/ticket.md`, `harness/templates/lesson.md`, `harness/roles/orchestrator.md`, `harness/roles/learner.md`, and the accepted ticket `harness/tickets/done/Dev-T14.md`.

## Takeaway

Check a relative link from the template and its exact output path. When no relative link works from both locations, use a plain path reference or create a link for the output location.

## History

- 2026-12-04 (FlightLog/Dev-T14, run `Dev-T14-20261204-1539`, Evaluator pass 1 finding, Implementor pass 2 fix, and Evaluator pass 2 verification): initial.
