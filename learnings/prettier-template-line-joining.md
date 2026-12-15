# Prettier Joins Adjacent Lines in Fenced Markdown Templates

Prettier formats Markdown inside fenced Markdown templates, so adjacent source lines become one paragraph unless a blank line separates them.

## What Happened

In FlightLog ticket Agent-T76 run `Agent-T76-20261215-1430`, `harness/roles/lightweight.md` gained line-oriented handoff markers (`LEARNINGS: candidates`, `LEARNINGS LOADED: <paths>`, and `Acceptance criteria reviewed: yes`) inside its handoff template code block. Running `make -o install format-markdown FILES="harness/roles/lightweight.md"` joined `Acceptance criteria reviewed: yes` with `LEARNINGS LOADED: <paths>` and joined the description with `LEARNINGS: candidates`. The markers must stay standalone because `harness/gates/handoff-complete.java` and the lightweight closeout check match them at line start. Adding blank lines around each marker made Prettier keep each marker on its own line (commit `d7fa2ac67c33029fb0e553efe53761aa2c418226`).

## Takeaway

When a role contract or template inside a Markdown code fence shows line-oriented markers that a gate matches from the start of a line, put blank lines between each marker and adjacent prose, then run the repository formatter and inspect the rendered template text. Do not assume fenced template lines keep their original line breaks.

## History

- 2026-12-15 (FlightLog/Agent-T76, run `Agent-T76-20261215-1430`, Implementor discovery and Evaluator verification): initial.
