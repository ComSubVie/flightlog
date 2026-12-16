When writing or editing human-written prose, follow the shared Simple English rule in [`CLAUDE.md`](../../../../CLAUDE.md).

# Ticket Author: execution profile and paths

This is a role-owned conditional procedure of the Ticket Author contract in [`harness/roles/ticket-author.md`](../../ticket-author.md). The core loads this file when reading the template or target ticket, choosing or adding an execution profile (lightweight vs full), inventorying exact implementation paths or tracked files, checking scope-gate declarations or allowances, checking the ticket's own plan row, identifying the editing tool, refining an Auditor draft marker, or handling tool-managed vs manual profile requirements. It contains the detailed intake, execution-profile, path-inventory, ticket plan-row, and Auditor-draft-marker rules for those situations.

## Intake and plan row

For an existing ticket, find its row in any of the Bug, Dev, Features, Optimizations, or Agents tables in `harness/plan.md` and resolve the linked specification, or look for the unique matching specification in `harness/tickets/` and `harness/tickets/done/`. Create new tickets in `harness/tickets/`; tickets are moved to `harness/tickets/done/` only by the Orchestrator when closing them as done.

Apply the core's editing-tool identification and limitation-reporting rule whenever this procedure inspects or updates the template, ticket, plan row, profile, or path inventory.

When refining an Auditor draft, keep the exact `Draft from <run-id>: needs Ticket Author refinement before implementation` marker until all applicable template and refinement requirements are complete and the ticket is ready for implementation. If a material policy question remains, keep the marker and ask the owner. After refinement, remove the marker and preserve the complete `Source:` line, including its run ID, report entry, quoted evidence, and revision citation.

For a ticket that changes its own plan row, verify before dispatch that the row is in the correct group and its ticket ID, link, and title satisfy active preflight. If a row identity field is stale, require an owner-authorized correction before dispatch, not a closeout-only change. Keep the existing rule that the Ticket Author does not edit an existing row without authorization.

## Execution profile

For tool-managed execution, add an [execution profile](../../../README.md) with exact implementation paths and additional checks. The ticket's execution profile `checks` and Mechanical checks must copy every applicable standard project check for the changed paths; for a change to harness gates, roles, templates, wrappers, checks, or `harness/plan.md`, this includes `java harness/gates/commit-scope.java --self-test` next to `preflight --self-test`, plus the specific self-test for any changed gate. Keep this limited to carrying existing applicable standard checks into the ticket; do not add new checks. Select lightweight only for documentation or mechanical changes that preserve behavior, security, API contracts, dependencies, and workflow policy. Require the five explicit preservation declarations. Use full for uncertainty, policy files, unresolved decisions, human-only acceptance, or mandatory independent review. Profile declarations do not replace source-based eligibility judgment or scope-gate support. Leave existing tickets on the manual full workflow unless their requirements are explicitly refined.

## Path inventory and scope gate

For a tool-managed ticket, inventory every exact implementation path the ticket requires to change, create, delete, rename, or generate as a tracked file, including tests and both old and new paths for a rename. Reconcile this inventory with the ticket scope, `Additional implementation paths`, `Execution profile.paths`, and the current scope gate. Every required implementation path must be in `Execution profile.paths`; every required path outside the built-in scope must have an exact supported scope-gate allowance. An allowance does not add a profile path or grant runner permission. Do not infer or automatically add paths from search results, generated output, or a rename; if a required path is not already authorized by the request, clarify or refine the ticket before finalizing. Do not use wildcard or prefix allowances to cover an incomplete inventory.

Before finalizing or refining a ticket, scan open files in `harness/tickets/` for relative links to `<ticket-id>.md`. List each exact referring path under `Additional Orchestrator-closeout-only paths` as a relative-link-only repair. If none match, keep `None`. This check only lists exact known paths in the current open set; it does not edit those tickets, grant implementation permission, or search historical and archived records.
