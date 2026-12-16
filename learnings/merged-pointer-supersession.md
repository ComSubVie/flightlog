# Merged Pointer Ticket Supersession

When a canonical ticket is refined after another ticket merged into it, reconcile the pointer ticket's stale criteria or record explicit owner supersession before accepting or closing it.

## What Happened

In FlightLog Agent-T48 run `Agent-T48-20261216-1616`, Evaluator pass 1 found that `harness/tickets/Agent-T48.md` still described the earlier deferral of Agent-T63 (`:14`, `:54`, `:60`) while the owner-refined `harness/tickets/done/Agent-T63.md` (`:47`, `:51`, `:60`, `:80`, `:82`) replaced that deferral and required a trailing `Tokens` column and manual plan updates. The Evaluator returned `awaiting-human` because the written acceptance criterion 2 and one-time manual verification contradicted the current canonical done ticket. The owner then directed closing Agent-T48 because Agent-T63 is done; the Orchestrator recorded that chat decision in the run's human-acceptance record and closed the merged-pointer ticket without an implementation change. Evidence: `harness/runs/Agent-T48-20261216-1616/evaluation-1.md`, `harness/runs/Agent-T48-20261216-1616/human-acceptance.md`, and the cited ticket lines.

## Takeaway

When a canonical ticket is refined after another ticket was merged into it, reconcile the merged pointer ticket's scope, acceptance criteria, and one-time manual verification with the new owner decision, or record explicit owner supersession, before trying to accept or close the pointer. Do not treat stale pointer criteria as current requirements for an independent implementation.

## History

- 2026-12-16 (FlightLog/Agent-T48, run `Agent-T48-20261216-1616`, Evaluator pass 1 discovery, Orchestrator persistence): initial.
