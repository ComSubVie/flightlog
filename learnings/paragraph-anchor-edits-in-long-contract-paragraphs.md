# Paragraph-Anchor Edits in Long Contract Paragraphs

Split a role-contract rule block by its Markdown paragraph boundaries before inserting a sentence named by a paragraph anchor.

## What Happened

In FlightLog Agent-T80 (run `Agent-T80-20261215-154104`), the ticket required additions to the `harness/roles/ticket-author.md` paragraphs beginning `Preserve the user's intent and any requirements already established in project specifications.` and `For interactive UI behavior, state the success and cancel end states, including refreshed visible data and keyboard focus.`. Those two rules share one blank-line paragraph, so both additions were inserted in place inside that single paragraph without adding breaks or duplicating a sentence. The Implementor recorded the observation and the independent Evaluator pass 1 verified it in `harness/runs/Agent-T80-20261215-154104/evaluation-1.md` at implementation commit `7e05c28d3f5a69402096925281336c558978c2a4`.

## Takeaway

When a ticket names a paragraph by a sentence it begins with, check the actual blank-line paragraph boundaries first. Several named rules can share one paragraph, so insert the new sentence where that rule belongs and keep the paragraph shape instead of treating the anchor sentence as a separate paragraph.

## History

- 2026-12-15 (FlightLog/Agent-T80, run `Agent-T80-20261215-154104`, Implementor discovery and Evaluator verification): initial.
