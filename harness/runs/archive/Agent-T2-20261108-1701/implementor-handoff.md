## What was done

Updated `harness/roles/orchestrator.md` to require accepted ticket archival with preserved contents, a `done` plan row linking to the archived path, inclusion of the move/plan/run artifacts in the separate closeout commit, committed-state verification before success, and failed closeout for missing sources or existing destinations. Nonaccepted runs do not archive tickets. Added only `harness/roles/orchestrator.md` to the declarable paths in `harness/gates/commit-scope.java`. Implementation commit: `bd69630b555cb488c8b047786dcac6aa26d86daa`.

## What was verified

Confirmed `frontend/node_modules/.bin/prettier` is available; ran `make -o install format-markdown FILES="harness/roles/orchestrator.md"` (unchanged) and `git diff --check` (pass). Reviewed the implementation diff; its only paths are the named Orchestrator contract and commit-scope gate. The actual committed-path scope check passed.

Disposable commit-scope fixture results: declared exact role path passed; exact role path undeclared failed; unsupported role allowance failed; unrelated `harness/plan.md` changed path failed; child path under the declared role failed; pre-existing `docs/SPEC.md` allowance passed; built-in `backend/src/example/Example.java` source path passed.

Outside-repository closeout fixture results: accepted closeout passed with source bytes unchanged at the destination, old source absent, plan link/status updated, and destination/plan/run artifact in the same commit with committed state checked. Failed, stopped, and awaiting-human fixtures passed with no archival. Unexpected missing-source and existing-destination fixtures passed the failure-path checks; neither produced a successful move or overwrote the occupied destination.

Application build/tests were not run; the ticket explicitly exempts this harness/docs-only change.

## What's uncertain

No unresolved implementation uncertainty. The pre-existing plan modification and run log/heartbeat were left untouched. The required handoff is in the run folder but not the implementation commit; that commit contains only the two deliverable paths.
