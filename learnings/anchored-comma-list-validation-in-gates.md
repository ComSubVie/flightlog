# Anchored Comma-List Validation in Gates

Validate a comma-separated path list in a line-oriented gate with an anchored per-entry path pattern and `split(",", -1)`, not a substring match.

## What Happened

In FlightLog Agent-T96 (run `Agent-T96-20261221-1307`), the Implementor changed the `LEARNINGS LOADED:` value check in `harness/gates/handoff-complete.java` from a substring pattern to a prefix match (`LEARNINGS_LOADED_PREFIX`) plus a trimmed per-entry check (`LEARNINGS_LOADED_ENTRY`, `^learnings/[A-Za-z0-9._-]+\.md$`), split with `value.split(",", -1)`. The change rejects trailing punctuation, extra text, empty entries, and extra slashes, and the failure text states the exact accepted form. The self-test fixtures `accepted loaded path list` (expected 0) and `trailing-period loaded path list` (expected 1) passed with the other 22 unchanged fixtures in `harness/runs/Agent-T96-20261221-1307/check-2/01-profile-1.log` exit 0. The independent Evaluator pass 1 verified the parsing and fixtures in `harness/runs/Agent-T96-20261221-1307/evaluation-1.md` at implementation commit `f5d405bf9f261071bc41438a1572464021cbea0d`.

## Takeaway

When a gate accepts `none` or a comma-separated list of paths, match the literal prefix and validate every trimmed entry against a fully anchored path pattern that names the allowed characters. Split with `split(",", -1)` so a trailing comma leaves an empty entry that fails the pattern instead of being dropped. Add fixtures for an accepted list and for the trailing-punctuation rejection, and make the failure text state the exact accepted form.

Source reading in that run also shows two pre-existing looser edges that the ticket preserved: `countLearningsLoaded` calls `line.strip()` before matching, so an indented declaration line passes the first-column rule wording, and it counts only valid declaration lines, so one valid line plus one malformed line also passes. Treat the first-column and single-declaration wording as weaker than it reads until that gate is tightened. The direct probes for those two observations were temporary and not retained.

## History

- 2026-12-21 (FlightLog/Agent-T96, run `Agent-T96-20261221-1307`, Implementor candidate, Evaluator verification, Orchestrator persistence): initial.
