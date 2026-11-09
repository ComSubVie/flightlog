# Agent-T16. Isolate ticket implementation on dedicated branches

## Intent

The Orchestrator currently starts ticket work on the checked-out branch, so implementation and closeout changes are not isolated and there is no defined path to retry failed work safely. Give each one-off ticket a dedicated branch and merge accepted work to `main`.

## Scope and contract

- Update `harness/roles/orchestrator.md` and `.github/agents/orchestrator.agent.md` to establish the ticket-branch lifecycle. Before starting a new one-off ticket, verify a clean `main` checkout with the existing preflight, record the starting commit, and create a branch named `ticket/<canonical-ticket-id>` from that exact `main` commit before changing the ticket status or dispatching roles. Resolve legacy IDs only through the explicit mapping in `harness/plan.md`; branch names always use canonical IDs.
- Run all implementation, evaluation, and ticket closeout commits on that ticket branch. A passing ticket is merged back to `main` only after accepted closeout has committed the archived specification, final plan row, and run evidence on the ticket branch. Use a documented non-destructive merge procedure, verify the merged `main` state and clean worktree, and preserve the ticket branch unless safe cleanup is explicitly part of the documented workflow.
- If branch creation finds an existing local or remote `ticket/<canonical-ticket-id>` branch, or preflight/branch creation fails, stop without overwriting, deleting, or silently reusing the branch. Record the branch and repository state and request an explicit continuation/disposition.
- For an authorized retry of a failed ticket, retain and reuse that ticket's original branch; do not create a second branch or reset, rebase destructively, or discard prior commits/evidence. Verify the branch is clean and its history descends from the recorded starting commit, create a fresh run ID, transition the canonical ticket row from `failed` to `in-progress` on the branch, and rerun required gates and evaluation. Merge to `main` only when a retry passes and closes out.
- If the ticket cannot meet its acceptance criteria without a separate follow-up ticket, preserve the current ticket branch and evidence and do not merge incomplete work to `main`. Record the blocking dependency and link the follow-up specification. The follow-up ticket gets its own canonical branch from current clean `main` and its own lifecycle. After it is accepted and merged to `main`, resume the original ticket on its retained branch, merge the updated `main` into that branch without discarding either history, resolve any conflicts explicitly, restore the original ticket's active status, and rerun its required checks and evaluation before its own closeout and merge to `main`.
- If an actionable finding does not block the current ticket's acceptance, disposition it through an existing/new follow-up ticket without delaying an otherwise passing ticket. Keep failed, stopped, awaiting-human, or dependency-blocked work off `main`; do not change ticket outcomes to make a merge appear successful.
- Ensure run logs record canonical ticket ID, branch name, starting `main` commit, every branch switch/create/reuse, merge commit(s), retry/dependency links, and truthful terminal outcome. Preserve the existing one-off token-metrics and exactly-once aggregate rules across retries and continuations. Compliance runs remain outside this branch workflow unless separately specified.
- Add a durable, standard-library test at `harness/gates/orchestrator-branch-test.py` using disposable Git repositories. It must exercise new-branch creation, accepted merge to `main`, failed attempt retained and retried on the same branch, blocking follow-up implemented on its own branch and merged before resuming the original branch, existing-branch collision, dirty/wrong-branch stop, and merge-conflict handling. Verify failure cases preserve commits and records and never merge incomplete implementation to `main`.
- Add only the exact new test path to the commit-scope gate's declarable set if required; do not add a directory prefix or broad branch-related path allowance.
- Prerequisites or dependencies: None.

### Scope-gate allowances

- `.github/agents/orchestrator.agent.md`
- `harness/gates/commit-scope.java`
- `harness/gates/orchestrator-branch-test.py`
- `harness/plan.md`
- `harness/roles/orchestrator.md`
- `harness/tickets/Agent-T16.md`
- `harness/tickets/done/Agent-T16.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Run `python3 harness/gates/orchestrator-branch-test.py`; assert a new canonical ticket creates exactly `ticket/<canonical-ticket-id>` from the recorded clean `main` commit, and a passing closeout is merged to `main` with the final ticket row and specification path intact.
- Assert a failed attempt leaves `main` unchanged and retains its dedicated branch; an authorized retry creates a new run on that same branch without dropping earlier commits or evidence, and a later pass merges the complete accepted result.
- Assert a blocking follow-up ticket gets a distinct branch from clean `main`; after it passes and merges, the original branch resumes with both histories intact and cannot close until its own acceptance checks pass.
- Assert dirty/wrong-branch preflight, branch-name collision, and unresolved merge conflicts stop without deleting, overwriting, resetting, or merging incomplete work. Check branch pointers, tree contents, and commit ancestry in every failure fixture.
- Assert ordinary non-blocking follow-ups do not prevent an otherwise accepted ticket from merging, while Compliance runs and their ledger retain the existing workflow.
- Run `java harness/gates/commit-scope.java --self-test` and the exact changed-path scope gate; verify only declared paths pass and unrelated paths remain rejected.

Standard project checks:

- Harness-only Orchestrator and Git-workflow changes: no application builds, tests, Checkstyle, or API generation are required.
- For Markdown changes, inspect changed structure and run `git diff --check`.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; format the exact changed Markdown paths with `make -o install format-markdown FILES="<paths>"` from the repository root and run `git diff --check`.

## One-time manual verification

- Evaluator-performed: inspect a completed disposable-repository run and verify the ticket branch was created from `main`, all accepted implementation and closeout commits are present on `main`, and no incomplete branch was merged.

## Acceptance criteria (the Evaluator judges)

- Every new one-off ticket starts on its own canonical `ticket/<ticket-id>` branch from clean `main`, and accepted closeout is merged back to `main`.
- Failed tickets can be explicitly continued on their preserved original branch without losing work or evidence.
- A blocking follow-up can be implemented and merged on its own branch before the original ticket resumes on its retained branch; non-blocking findings do not unnecessarily block acceptance.
- Collision, dirty-state, wrong-branch, and merge-conflict paths fail safely without destructive recovery or incomplete merges.
- Branch and merge state is auditable from committed run evidence; existing ticket, audit, token-cost, scope-gate, and application behavior remains correct.

## Optional: Specification changes

None.
