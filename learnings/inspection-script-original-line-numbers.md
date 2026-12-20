# Keep Original File Line Numbers in Markdown Inspection Output

An inspection script that strips, joins, or filters Markdown text must report the original file line number of every diagnostic.

## What Happened

In FlightLog Compliance-03 run `Compliance-03-20261220-1956`, the Auditor pass 1 link check `harness/runs/Compliance-03-20261220-1956/link-check.py` called `strip_code` to remove fenced code blocks and then enumerated the stripped text with `enumerate(text.splitlines(), 1)`. The reported line numbers were therefore stripped-text lines, not original file lines. The Auditor wrote `harness/runs/Compliance-03-20261220-1956/link-check-v2.py`, whose `code_mask` generator yields the original line number for each line and marks fenced lines instead of removing them, and replaced the citations in Finding 2. `harness/runs/Compliance-03-20261220-1956/commands.md:138` records the limitation, and `harness/runs/Compliance-03-20261220-1956/report.md` Finding 2 uses the original line numbers.

## Takeaway

When an inspection script removes or transforms lines before matching, carry the original file line number through to the output, for example with a line-number-aware generator that marks skipped regions instead of deleting them. Use only line numbers that survived a check against the unmodified file for report or ticket citations.

## History

- 2026-12-20 (FlightLog/Compliance-03, run `Compliance-03-20261220-1956`, Auditor pass 1 discovery and Orchestrator verification): initial.
