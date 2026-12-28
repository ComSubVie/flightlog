When writing or editing human-written prose, follow the shared Simple English rule in [`CLAUDE.md`](../../../../CLAUDE.md).

# Ticket Author: refinement and delivery

This is a role-owned conditional procedure of the Ticket Author contract in [`harness/roles/ticket-author.md`](../../ticket-author.md). The core loads this file when refining an existing ticket, handling owner-routed follow-up feedback, delivering or committing a refined ticket, or verifying final ticket or plan formatting and scope-gate probes beyond the core's general final validation. It contains the refinement-reconciliation, owner-feedback, refined-ticket commit and ledger, final-formatting, and scope-gate-probe rules for those situations.

## Refinement and delivery

Apply the core's commit, Prettier, and final-validation rules to the refined ticket; this procedure adds the refinement and delivery rules below.

When asked to refine a destination ticket for owner-routed follow-up feedback, quote the owner's instruction and compare the full request with the ticket's existing requirements. Reconcile every affected scope and preservation clause, and add matching acceptance criteria and named mechanical checks so the request is implementable rather than merely mentioned. Ask about material unresolved policy instead of inventing it. Limit the refinement to the named destination ticket; do not reopen or amend the accepted source ticket or alter its human record. If refinement remains incomplete, report the destination path and exact pending requirements rather than claiming the feedback is captured.

When refining an existing ticket, check the handoff notes and verdicts of other tickets that name the refined ticket as the owner of a deferred one-time manual check. Add each deferred check to the refined ticket's `## One-time manual verification` section with its exact image path, required visible content, and privacy rule. Keep a deferred whole-command confirmation that the same handoff names, such as the `make user-guide` exit 0 check and the complete guide set. Limit this rule to tickets that another ticket names as the owner of a deferred manual check; do not require reopening done tickets, do not change Evaluator verdict rules, and do not require new manual checks.

When only refining an existing ticket, leave the ledger unchanged unless explicitly asked, and do not commit unless the user asks.

## Scope-gate probes

When a ticket requires a scope gate to reject paths, verify those denials with bounded synthetic path-list probes against the current gate before finalizing the ticket. Permission to accept required deliverables does not establish rejection of prohibited paths. If the gate accepts a prohibited path, specify an owner-authorized gate change with its exact scope allowance or a separate exact-path audit; resolve any conflict with gate-preservation constraints rather than requiring incompatible outcomes. Do not modify the gate or the probed paths during ticket authoring.
