# Runner Check Log Names Shift for Uncommitted Markdown Changes

In a tool-managed `run-ticket.mjs check`, an uncommitted changed Markdown path runs `format-markdown` first, so the retained command log filenames depend on whether the Markdown change is committed.

## What Happened

In FlightLog Optimization-T2 (run `Optimization-T2-20261221-1447`), the Implementor and the Evaluator both ran `node harness/scripts/run-ticket.mjs check` on the same change. In [run-ticket.mjs](../harness/scripts/run-ticket.mjs) lines 4429-4485, `markdown` contains changed Markdown paths. When the change is uncommitted (`!committed`), the check runs `format-markdown` with `prettier --write` before the profile commands, so check attempt 1 recorded `harness/runs/Optimization-T2-20261221-1447/check-1/01-format-markdown.log` and `02-profile-1.log`. After the implementation commit, the same check is committed, so attempt 2 ran profile commands first and recorded `check-2/01-profile-1.log` through `03-profile-3.log`, then the read-only `04-format-markdown-check.log`. The Evaluator pass 1 recorded both sets in `harness/runs/Optimization-T2-20261221-1447/evaluation-1.md`, and both check attempts exited 0.

## Takeaway

Cite the actual `check-<attempt>` log filenames from the attempt you ran instead of assuming the profile logs start at `01`. A Markdown-changing check before the implementation commit runs a writable `format-markdown` command first and shifts the later command indexes. A check after the commit runs profile commands first and adds `format-markdown-check` after them. The ordering affects evidence citations in implementation handoffs and evaluation verdicts.

## History

- 2026-12-21 (FlightLog/Optimization-T2, run `Optimization-T2-20261221-1447`, Implementor candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
