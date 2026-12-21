# Paragraph-Anchor Edits in Long Contract Paragraphs

Split a role-contract rule block by its Markdown paragraph boundaries before inserting a sentence named by a paragraph anchor.

## What Happened

In FlightLog Agent-T80 (run `Agent-T80-20261215-154104`), the ticket required additions to the `harness/roles/ticket-author.md` paragraphs beginning `Preserve the user's intent and any requirements already established in project specifications.` and `For interactive UI behavior, state the success and cancel end states, including refreshed visible data and keyboard focus.`. Those two rules share one blank-line paragraph, so both additions were inserted in place inside that single paragraph without adding breaks or duplicating a sentence. The Implementor recorded the observation and the independent Evaluator pass 1 verified it in `harness/runs/Agent-T80-20261215-154104/evaluation-1.md` at implementation commit `7e05c28d3f5a69402096925281336c558978c2a4`.

In FlightLog Agent-T93 (run `Agent-T93-20261221-1603`), the Implementor rewrote the opening of the ticket-named `Before you dispatch anyone, run preflight.` paragraph in `harness/roles/orchestrator.md` and the opening of the ticket-link scan paragraph in `harness/roles/procedures/orchestrator/tool-run.md` while tightening wording to a word target. Independent Evaluator pass 1 finding F7 in `harness/runs/Agent-T93-20261221-1603/evaluation-1.md` at commit `dfb27bc700911697ec5c74e3d46df212a6a3924c` required the original openings back, because the ticket names and places paragraphs by those sentences. Pass 2 commit `4a1716ae92ff423ebc4ef8021170fa5ad8d31e3c` restored them, and Evaluator pass 2 verified the fix in `harness/runs/Agent-T93-20261221-1603/evaluation-2.md`.

## Takeaway

When a ticket names a paragraph by a sentence it begins with, check the actual blank-line paragraph boundaries first. Several named rules can share one paragraph, so insert the new sentence where that rule belongs and keep the paragraph shape instead of treating the anchor sentence as a separate paragraph.

Keep the opening sentence of every paragraph that a ticket or another document names by that sentence. When you tighten or reword prose, do not replace an anchor opening. If a change is unavoidable, update every reference in the same change.

Distinguish an anchor that quotes an older, pre-merge opening from an anchor that paraphrases current wording. Restore the quoted opening when the ticket names the paragraph by the older sentence. When the quote differs only in punctuation and the intended paragraph is unambiguous, keep the existing opening and record the mismatch in the handoff and evaluation.

## History

- 2026-12-15 (FlightLog/Agent-T80, run `Agent-T80-20261215-154104`, Implementor discovery and Evaluator verification): initial.
- 2026-12-21 (FlightLog/Agent-T93, run `Agent-T93-20261221-1603`, Evaluator pass 1 finding F7, Implementor pass 2, Evaluator pass 2 verification, Orchestrator persistence): added anchor-opening preservation guidance.
- 2026-12-21 (FlightLog/Agent-T98, run `Agent-T98-20261221-1640`, Implementor pass 1 and Evaluator pass 1 candidates, Evaluator pass 1 verification and persistence): added the distinction between stale-opening restoration and a punctuation-only anchor paraphrase.
