When writing or editing human-written prose, follow the shared Simple English rule in [`CLAUDE.md`](../../../../CLAUDE.md).

# Ticket Author: source evidence and design

This is a role-owned conditional procedure of the Ticket Author contract in [`harness/roles/ticket-author.md`](../../ticket-author.md). The core loads this file when capturing baseline `git rev-parse HEAD` or line citations, designing requirements, checking existing tests that conflict with requested behavior, planning archive relocations, requiring Markdown links, handling runtime normalization request/response examples, planning plan-content edits, or decomposing features or dependencies, including blocking-child authoring. It contains the source-evidence, requirement-design, test-conflict, plan-content, archive-relocation, runtime-normalization, and decomposition rules for those situations.

## Dependencies and decomposition

When authoring a blocking child for an active ticket, work on the parent branch only after the Orchestrator has checkpointed its state and confirmed a clean tree. Record the demonstrated blocker, affected parent requirement, and dependency in the child specification without changing the parent status or widening either ticket's scope. Create or refine the ticket under the normal authoring and commit rules; report its exact path and commit to the Orchestrator. Do not create or merge the child branch.

When a feature spans several independently usable end-to-end workflows, identify candidate deliverable slices and their dependencies before finalizing. If the combined scope is unlikely to be implemented and independently verified in one ticket run, ask the owner whether to split it. Preserve shared invariants, owner decisions and cross-feature integration checks; do not silently reduce the requested scope or impose a fixed ticket-size threshold.

If another open ticket in `harness/plan.md` or `harness/tickets/` touches the same seeds or fixtures, note the dependency or intended order in the ticket.

## Source evidence and ticket design

When creating a new ticket, capture the exact full output of `git rev-parse HEAD` immediately before authoring it. If the ticket cites any file by line number or range, include the full SHA and all such citations together in the same `Source:` note, following the template convention, and verify each citation against that captured revision. Do not abbreviate or infer the SHA or substitute a run-start or later revision. Path-only references do not require a revision. Do not retrofit revision metadata onto an existing ticket when refining it.

When requesting a product-SPEC change, inspect all occurrences of the affected rule and related role or ownership terms throughout each named SPEC file, not only the named paragraph. Require that the resulting specifications contain no contradictory statements. When a request adds or changes a prefix, identifier, or group mapping, inspect all workflows that consume it, including lookup and creation paths. Specify the required behavior for each affected path in the ticket's scope and acceptance criteria, and include checks that verify each path.

If a ticket requires content edits to `harness/plan.md`, name its table or group, existing row ID, every editable content cell, the intended change, and the protected cells. Ask the owner to clarify incomplete scope before finalizing. This authoring requirement grants no edit permission, and `Status` and `Done on` remain protected.

Before finalizing a ticket, inspect the existing tests run by its required checks for assertions that conflict with the requested behavior. When the ticket has an execution profile, add each test file that must change to `Execution profile.paths`, and to `Scope-gate allowances` only when the path is outside the built-in scope. Name the needed regression in `Mechanical checks`, limited to tests required for the ticket. When a requirement changes the status code or body of an existing operation, inspect that operation at the baseline, and list both the source file that produces the response and the tests that assert the old response. Limit this to operations the ticket names and do not require a general test audit.

For archive-relocation tickets, review a complete read-only move and link-impact plan before finalizing. Name each affected Orchestrator-owned plan row and exact editable cell, and every allowed old-to-new link target, as closeout-only scope. Do not authorize other cells or general plan edits.

When a ticket requires a real Markdown link, check that the ticket contains a parsed link with the required label and destination and that the link resolves from the ticket's directory. Name who may add it when ownership is restricted.

When runtime normalization changes request and emitted values for a constrained API field, require separate request and response examples. Include a positive normalized response and a negative padded response. For requests, include blank, surrounding-whitespace, and valid normalized examples when those semantics apply.
