# Agent-T87. Decide who repairs relative links in completed ticket specifications

Draft from Compliance-03-20261220-1956: needs Ticket Author refinement before implementation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Intent

Moving a ticket specification to `harness/tickets/done/` can make relative links in already completed ticket specifications stale, and no role or command currently owns repairing those inbound links. This is a policy and ownership decision, not an implementation prescription. This draft has no execution profile until the owner's decision fixes the scope; the Ticket Author adds the exact profile and paths during refinement.

### Source

Source: Run `Compliance-03-20261220-1956`, report `## Findings` entry 3, at revision `8a5ba80514296a2311a574cb16be35b0089fe5ac`: `harness/roles/orchestrator.md:109` states "Rewrite the moved ticket's relative links so they resolve from `harness/tickets/done/`, in that same commit." and "Also repair the current run log's ticket link and other retained run artifact links that point to the moved specification"; `harness/roles/procedures/ticket-author/execution-profile-and-paths.md:29` states "Before finalizing or refining a ticket, scan open files in `harness/tickets/` for relative links to `<ticket-id>.md`. List each exact referring path under `Additional Orchestrator-closeout-only paths` as a relative-link-only repair." and "This check only lists exact known paths in the current open set; it does not edit those tickets, grant implementation permission, or search historical and archived records."; `harness/scripts/run-ticket.mjs:5119-5137` scans only entries under `harness/tickets/` and fails with "open ticket ... links to ...; its link repair is not automated. Use the manual full lane." No scan covers `harness/tickets/done/`. Observed result: links in completed specifications such as `harness/tickets/done/Agent-T47.md:9` (`[Agent-T1](../Agent-T63.md)`), `harness/tickets/done/Agent-T70.md:56` (four `../Agent-*.md` links), `harness/tickets/done/Bug-T16.md:28`, `:38`, and `:86` (`[Feature-T23](../Feature-T23.md)`) became stale when the target specifications moved to `harness/tickets/done/`. The owner decisions in `harness/tickets/done/Agent-T59.md` and `harness/tickets/done/Agent-T50.md` call for removal of links to ignored archive evidence, and `harness/tickets/Dev-T43.md` records a later documentation repair of the currently broken links. The competing statements leave the ownership of inbound relative-link maintenance in completed ticket specifications unresolved.

## Scope and contract

- Decision needed: state the competing statements exactly. `harness/roles/orchestrator.md:109` requires closeout to rewrite the moved ticket's own relative links and the current run log's links to the moved specification. `harness/roles/procedures/ticket-author/execution-profile-and-paths.md:29` limits the referring-link scan to open files in `harness/tickets/` and explicitly excludes historical records. `harness/scripts/run-ticket.mjs:5119-5137` checks open tickets only. Completed ticket specifications under `harness/tickets/done/` are therefore not scanned or repaired when a later ticket moves, and no role owns that state.
- Do not choose an answer in this ticket. The owner must decide whether relative links in completed ticket specifications are maintained when a referenced ticket moves, and if so, which role and trigger own that repair. The alternative of keeping completed specifications frozen and using separate documentation tickets, such as `harness/tickets/Dev-T43.md`, for observed link repairs is also open to the owner. If the decision assigns a new owner or workflow state, the ticket scope and acceptance criteria must identify the owning contract, the trigger, and the required evidence.
- Do not edit role contracts, runner behavior, completed ticket specifications, or `harness/archive/` contents in this decision ticket until the owner answers and the Ticket Author refines the scope.
- Prerequisites: The owner decision on inbound relative-link maintenance in completed ticket specifications.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T87.md`
- `harness/tickets/done/Agent-T87.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. The owner's decision and Ticket Author refinement determine any later implementation paths.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None yet. This is a decision-needed ticket; the Ticket Author defines the exact checks after the owner's decision fixes the scope.

Standard project checks:

- None yet. This decision ticket changes no code or documentation before the owner's decision and Ticket Author refinement.

## One-time manual verification

None.

## Acceptance criteria

- The owner records a decision on who owns relative-link maintenance in completed ticket specifications when a referenced ticket moves.
- The decision states the owning role or policy, the trigger, and the evidence expected for a repair, or explicitly keeps completed specifications frozen and names the repair path for later findings.
- No workflow state that can leave a completed specification with a stale relative link remains without an accountable owner or explicit policy.

## Optional: Specification changes

None.
