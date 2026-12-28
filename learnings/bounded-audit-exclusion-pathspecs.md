# Bounded Audit Exclusion Pathspecs

Name the exact exclusion pathspec spelling for each audit command form, and build the bounded in-scope path list before any discovery or content command.

## What Happened

In FlightLog Agent-T99 (run `Agent-T99-20261221-1701`, ticket `harness/tickets/Agent-T99.md`), the Implementor added forbidden unbounded discovery examples and the excluded-path-list rule to `harness/roles/procedures/auditor/exclusions-and-scope.md`, the branch-and-HEAD-only pre-work check and bounded status forms to `harness/roles/procedures/auditor/orchestrated-run.md`, the bounded boundary-inventory and clean-tree commands to `harness/roles/procedures/orchestrator/audit.md`, and the path-list-first step to `harness/checks/Compliance-04.md` in commit `f7279c16e1bea8fa70caf4fbf8d95fa034feafc5`. The change implements Compliance-01 Proposal 3, Compliance-02 Proposals 2 and 3 narrowed by Compliance-03 Proposal 1, and Compliance-04 Proposal 3. The independent Evaluator pass 1 verified the current owning documents in `harness/runs/Agent-T99-20261221-1701/evaluation-1.md` and accepted the change.

## Takeaway

For Compliance-01 through Compliance-05, use `:(exclude)docs/user-guide` in the forbidden unbounded discovery rule and in the concrete bounded status and diff commands, such as `git status --porcelain -- . ':(exclude)docs/user-guide'` and `git diff --name-only <base-sha> <commit-sha> -- . ':(exclude)docs/user-guide'`. Name the excluded subtree inside that required exclusion pathspec, but do not put it in a path list to include, read, or inspect; under `## Scope inspected`, say the subtree was excluded by the pathspec instead of claiming no command named it. Do not append a whole-worktree status part to the branch-and-HEAD-only orchestrated pre-work check. Build and save the bounded in-scope path list in the run folder before any discovery, grep, log, status, or content command, and take every later command's paths from that list. `learnings/ancestor-path-enumeration-breaks-exclusion-boundaries.md` covers the exclusion-before-traversal rationale; this topic records the exact command spellings and path-list ordering.

## History

- 2026-12-21 (FlightLog/Agent-T99, run `Agent-T99-20261221-1701`, Implementor pass 1 candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
- 2026-12-28 (FlightLog/Compliance-01, run `Compliance-01-20261227-2111`, owner-directed proposal application): updated the exclusion pathspec spelling and allowed the required exclusion pathspec in the path-list rule.
