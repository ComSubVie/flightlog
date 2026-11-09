## What was done

Refactored `harness/gates/commit-scope.java` to use full-path patterns for numbered tickets, compliance checks, and lessons while preserving the explicit singleton paths, existing source prefixes, and exact ticket-allowance check. SPEC and `DEV-GUIDELINES.md` files now share the policy of requiring explicit ticket declaration, documented in `harness/roles/orchestrator.md`. Implementation commit: `55bf8633ba24f5704663608ed6f586e99bae5462`.

## What was verified

Ran `java harness/gates/commit-scope.java --self-test` — expected exit 0; actual exit 0, with 94 durable fixtures covering expected accept/reject statuses. The test creates disposable changed-path and allowance files in a temporary directory outside the worktree. Ran the commit-scope CLI against the implementation commit's changed paths and all five exact Agent-T5 scope allowances — expected exit 0; actual exit 0. Confirmed `frontend/node_modules/.bin/prettier` was available, ran `make -o install format-markdown FILES="harness/roles/orchestrator.md"` (success; unchanged), and ran `git diff --check` (success). Independently checked that ticket/check/lesson regexes use full matches and that declarable paths still require an exact ticket allowance.

## What's uncertain

No unresolved implementation uncertainty. Repository history showed the previous always-allowed developer-guide entries but no authoritative rationale for treating them differently from SPEC files, so both now require explicit declaration.
