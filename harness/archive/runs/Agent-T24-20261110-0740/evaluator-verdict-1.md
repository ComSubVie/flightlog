# Evaluator verdict

Invocation: **1**. Reviewed diff: parent `c7301289ced07679abc42210e1d52f8c38ac99d1` to commit `2c4cf885591644cbc0c70d869dfc41d1ce96dc42`. Verdict: **revise**.

## Checks and evidence

- `python3 harness/gates/ticket-verification-contract-test.py`: **PASS**, all 12 static tests passed; the output explicitly limits the result to static guidance verification.
- `test -x frontend/node_modules/.bin/prettier` and `make -o install format-markdown FILES="harness/roles/ticket-author.md harness/plan.md harness/tickets/Agent-T24.md"`: **PASS**; Prettier existed and all three files were unchanged.
- `frontend/node_modules/.bin/prettier --check harness/roles/ticket-author.md harness/plan.md harness/tickets/Agent-T24.md`: **PASS**.
- `git diff --check` for the reviewed commit and current worktree: **PASS**, no whitespace diagnostics.
- `java harness/gates/handoff-complete.java harness/runs/Agent-T24-20261110-0740/implementor-handoff.md`: **PASS**.
- The cited [evidence/verification.md](evidence/verification.md) exists and is readable; its described checks are consistent with my reruns. No runtime artifact was cited or used to establish live agent behavior.

## Source and contract review

The commit changes only `harness/roles/ticket-author.md` and `harness/gates/ticket-verification-contract-test.py`, as allowed. The accepted Agent-T23 commit `c7301289ced07679abc42210e1d52f8c38ac99d1` is the reviewed commit's parent. The role diff is an append-only addition, leaving the existing Ticket Author workflow, including Agent-T23 exact lesson/proposal provenance, duplicate-association, and closeout requirements, unchanged.

The added conditional guidance addresses the ticket's scenario requirements as follows:

- Source evidence requires capturing the full `git rev-parse HEAD` output, pairing the full SHA with line-numbered citations in a new ticket's `Source:` note, verifying those citations at that revision, avoiding retrofitting existing tickets, and following `CLAUDE.md` source exclusions.
- API guidance derives routes and authorization from actual sources, grounds errors in triggers and mappings including shared/infrastructure dispatch, separates observed from desired behavior, names allowed/denied callers and no-side-effect checks for cross-cutting authorization, proves generated-model assignability from structures/type checks, and retains reproducible exhaustive-count baselines. Generated JSON/YAML guidance specifies parsed versus textual equality, array order, permitted nondeterministic fields, capture conditions, and bounded preservation when formatting conflicts with protected content.
- UI guidance defines async readiness and missing/ambiguous-option handling, later-page coverage when relevant, reachable manual-route setup with route/navigation/controls/requests/fixtures, recovery for absent prerequisites, and disallows arbitrary delays, internal-value bypasses, and predictably failing unrelated prerequisites.
- Data/fixture/environment guidance requires bounded input feasibility, privacy-safe evidence, diagnostic triggers/stopping conditions, searches of affected assertions and owning guidance for shared fixture changes, and durable tests for supported manual fixture/preview setup. Documentation/tooling/agent/invariant guidance addresses cited test assertions, usage updates, caller/target dispatch permissions, related specifications, applicable create/convert paths and records, cardinality, and focused clarification when policy is unsettled.
- Scope-gate guidance checks allowed and denied examples and requires an exact gate change or bounded alternative if a prohibited path is accepted. Acceptance guidance maps behavior and failure/fallback/boundary/authorization constraints to named durable scenarios, explains manual-only checks, separates setup from acceptance, rejects placeholders/contradictions, and states when no checks apply.

The expanded test has positive assertions for these areas and negative assertions for conditional API/UI applicability, observed-versus-desired behavior, model-name-only assignability claims, and unavailable/unperformed checks being treated as passed. The role and test both limit static evidence: they do not prove live agent compliance. No application, other role, template, or product-policy changes were made. The ticket's one-time source/contract review is therefore performed, but runtime behavior remains unproven as specified.

The current worktree separately has an uncommitted `harness/plan.md` change marking Agent-T24 in progress and an untracked run directory; neither is in the reviewed commit, and both were left untouched. Application builds, project suites, Checkstyle, and API generation are not required by this role-and-test-only ticket.

## Actionable reasons to revise

1. The Ticket Author role does not implement Agent-T24's explicit new-ticket commit safeguard: commit only the new specification and its single plan row together, after checking those paths have no unrelated changes; stage only those exact paths; follow the repository's required commit message and trailer; and leave all other changes untouched. Add the instruction and a durable contract assertion so it cannot regress.
2. The role's final response instruction only asks for the ticket path and a concise scope summary. It does not require reporting captured requirements, clarifications or assumptions, and checks actually performed, or prohibit claiming implementation/project checks that were not run. Add these requirements and corresponding static contract coverage.

These are actionable role-and-test omissions for a fresh Implementor pass, not human-only decisions. No human acceptance blocker is identified. The verdict is therefore **revise**, not awaiting-human.

## Response formatting check

The exact response draft passed repository-local Prettier stdin comparison byte-for-byte and `git diff --no-index --check /dev/null /dev/stdin` with no whitespace diagnostics.
