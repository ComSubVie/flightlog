# Agent-T15. Enable required shell verification for Ticket Author

## Intent

The Ticket Author must format authored Markdown and verify whitespace before reporting a ticket complete, but its agent wrapper does not expose shell execution. As a result, it cannot perform the required repository formatter and `git diff --check` itself.

## Scope and contract

- Update `.github/agents/ticket-author.agent.md` to grant the Ticket Author shell execution capability while preserving its existing tools and role-contract reference.
- Add the exact Ticket Author wrapper path to `harness/gates/commit-scope.java`'s declarable paths only if it is not already supported; do not broaden a prefix or add unrelated declarations.
- The capability must let the Ticket Author run the repository-required `make -o install format-markdown FILES="<exact repo-relative Markdown paths>"` command and `git diff --check`, plus directly relevant read-only checks such as `git status --short`, `git diff --name-only`, and checking that the repository-local Prettier executable exists.
- Keep the Ticket Author's role boundary unchanged: it authors or refines ticket specifications only, does not implement tickets, and does not commit changes. Do not grant agent-dispatch capability or unrelated tools.
- Keep tool configuration in the agent wrapper; do not weaken the repository formatter, add formatter dependencies, change shared role contracts, or broaden execution permissions beyond the capability supported by the agent configuration.
- Prerequisites or dependencies: None.

### Scope-gate allowances

- `.github/agents/ticket-author.agent.md`
- `harness/tickets/Agent-T15.md`
- `harness/tickets/done/Agent-T15.md`
- `harness/gates/commit-scope.java`
- `harness/plan.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Verify the Ticket Author wrapper retains its existing read/edit/search and authoring tools, adds shell execution, and does not add agent-dispatch capability or unrelated tools.
- Run `java harness/gates/commit-scope.java --self-test`; verify the exact wrapper path is accepted only when declared and that unrelated `.github/agents/` paths remain rejected.
- In a fresh Ticket Author session on a clean worktree, invoke `make -o install format-markdown FILES="<one exact existing repo-relative Markdown path>"`, then `git diff --check`; both commands must be available and succeed without creating unrelated changes.
- In that session, verify the Ticket Author can inspect `git status --short` and `git diff --name-only` and confirm its authored-path scope without making a commit.
- Confirm the Ticket Author still follows `harness/roles/ticket-author.md` and does not implement or commit a ticket.

Standard project checks:

- Agent wrapper and harness-only changes: no application builds, tests, Checkstyle, or API generation are required.
- For Markdown changes, inspect changed structure and run `git diff --check`.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; format the exact changed Markdown paths with `make -o install format-markdown FILES="<paths>"` from the repository root and run `git diff --check`.

## One-time manual verification

- Evaluator-performed: inspect the fresh Ticket Author session's available tools and command results; verify the formatter and whitespace check ran, the worktree remains free of unrelated changes, and no commit was made by the Ticket Author.

## Acceptance criteria (the Evaluator judges)

- A fresh Ticket Author session can run the exact repository Markdown formatter and `git diff --check`.
- The wrapper preserves existing authoring capabilities and does not grant agent dispatch or unrelated tools.
- The scope gate supports only the exact newly documented wrapper path, with no broadened path prefix.
- Ticket Author scope and behavior remain governed by `harness/roles/ticket-author.md`; the role formats and verifies authored changes but does not implement or commit work.
- No application behavior, other agent permissions, or unrelated configuration changes.

## Optional: Specification changes

None.
