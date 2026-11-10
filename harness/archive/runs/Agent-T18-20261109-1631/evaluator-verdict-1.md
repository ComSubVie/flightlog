# Evaluator verdict — Agent-T18

**Verdict: REVISE**

Reviewed commit: `6e84791dea0b4f738d5e1bd1b83b92ca13a25210` (`Preserve evidence for Evaluator invocations`). The commit changes six paths, all exactly matching `implementation-changed-paths-1.txt`. The retained ticket allowances include those paths.

The role-contract changes establish distinct, numbered full-response records, links in run logs, and handling for incomplete evaluations. Learner and Archiver instructions address missing evidence and preserving unresolved records. The scope-gate additions are exact-path declarations. However, the regression fixtures do not yet adequately prove several required traceability and closeout cases.

## Checks run

- `python3 harness/gates/evaluator-evidence-test.py` — **PASS**, all 5 tests.
- `java harness/gates/handoff-complete.java harness/runs/Agent-T18-20261109-1631/handoff-1.md` — **PASS**.
- `java harness/gates/commit-scope.java --self-test` — **PASS** (exit 0; includes exact-path and neighboring-path rejection fixtures).
- `java harness/gates/commit-scope.java harness/runs/Agent-T18-20261109-1631/implementation-changed-paths-1.txt harness/runs/Agent-T18-20261109-1631/ticket-allowances-1.txt` — **PASS**.
- Independently compared the retained changed-path manifest with the commit: **exact match, 6 paths**.
- Required Markdown formatting command completed with all four changed role documents **unchanged**.
- `git diff --check` on the reviewed commit — **PASS**.
- `python3 harness/gates/token-cost-test.py` — **FAIL**, at the known unrelated pre-existing plan-row-count assertion (`expected ticket header, divider, and 25 ticket rows`). This is not a T18 regression.

The worktree still shows the pre-existing `harness/plan.md` modification and the run folder as untracked; I made no edits or commits.

## Required revisions

1. **Test links from both dispatch and outcome entries.** The contract requires each invocation’s record to be linked from both. But `DISPATCH` only captures a reviewed change, and `log_for()` emits dispatch lines without record links. The current validator can therefore pass while the required dispatch link is missing. Update the fixture grammar and assertions to require each dispatch and outcome to link to the same correct, existing invocation record.

2. **Make continuation-preservation coverage substantive.** The continuation test only checks that a link string appears. Its hash check snapshots `files` and compares it with the same in-memory dictionary without any continuation operation, so it does not prove that earlier records remain unchanged or that the link resolves. Add a fixture that resolves the earlier run’s linked record and verifies its content remains unchanged while the continuation has its own numbered record.

3. **Add stop/paused-closeout coverage.** The partial/unavailable-response test checks an invocation-level failure, but does not exercise a stopped or awaiting-human run closeout or guard against treating it as successful. Add a representative stop/awaiting-human fixture that verifies failure evidence is linked and no successful evaluation or closeout is claimed.

4. **Cover the archived owner-exception evidence explicitly.** The archive test checks missing verdict files in the cited T8/T15 run folders, but does not verify the owner-exception report, its discoverable index note, or the unresolved continuation blockers. Add assertions using the existing archived exception artifacts so an owner-authorized archive cannot be mistaken for a pass or settled closeout.

The existing fixtures do meaningfully cover generated revise/pass/post-pass records and missing, duplicate, mismatched, overwritten, and partial/unavailable cases. These remaining gaps prevent a full pass against the ticket’s traceability, continuation, stop-handling, and unresolved-archive acceptance requirements.
