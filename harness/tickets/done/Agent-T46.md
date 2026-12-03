# Agent-T46. Remove references to the nonexistent root file

Draft from Compliance-03-20261202-0004; refined to incorporate the owner's decision.

## Intent

The seven role contracts and multiple open ticket specifications refer to a root-level `bugs-and-ideas.md` that does not exist and must not exist. These references add a nonexistent-file exclusion and, in the role contracts, falsely cite a shared `CLAUDE.md` rule. Remove the dead references without creating the file, adding a shared rule, or replacing them with another file-specific policy.

Source: Compliance-03-20261202-0004, report `## Findings` entry 2, at revision `a13ee79a4eaa490dd984dd29d8e190562cf067e3`: `harness/roles/auditor.md:3`, `harness/roles/orchestrator.md:3`, `harness/roles/implementor.md:3`, `harness/roles/ticket-author.md:3`, `harness/roles/archiver.md:3`, `harness/roles/evaluator.md:5`, and `harness/roles/learner.md:7` each begin "Apply the shared `CLAUDE.md` rule for `bugs-and-ideas.md`"; `grep -c 'bugs-and-ideas' CLAUDE.md` returns `0`, and `git log -S'bugs-and-ideas' -- CLAUDE.md` returns no commit; `CLAUDE.md` is neither built-in nor declarable in `harness/gates/commit-scope.java:12-78`.

## Scope and contract

- Owner decision recorded for this ticket: the root-level `bugs-and-ideas.md` does not exist and must not exist. Do not create, restore, rename, or introduce a placeholder for it; do not add a shared `CLAUDE.md` rule, an alternate file-specific rule, an exception, or a permission boundary for it.
- Remove references to that nonexistent file and the supposed shared rule from all seven current role contracts: `harness/roles/auditor.md`, `harness/roles/orchestrator.md`, `harness/roles/implementor.md`, `harness/roles/ticket-author.md`, `harness/roles/archiver.md`, `harness/roles/evaluator.md`, and `harness/roles/learner.md`. In the Auditor contract, preserve the independent Compliance-07 `docs/user-guide/` exception and the remaining audit-scope requirements.
- Remove the same nonexistent-file exclusion from every other open ticket specification that currently contains it: `harness/tickets/Agent-T45.md`, `harness/tickets/Agent-T47.md` through `harness/tickets/Agent-T61.md`, `harness/tickets/Dev-T18.md`, `harness/tickets/Dev-T19.md`, and `harness/tickets/Dev-T21.md` through `harness/tickets/Dev-T25.md`. Preserve each ticket's other scope boundaries and requirements; adjust sentence grammar only as needed.
- Remove the two filename-specific protections from `harness/scripts/run-ticket.mjs`. Keep its other protected-path and fingerprinting rules. Add a regression test that uses a synthetic file in a temporary repository.
- At closeout, update the Agent-T46 row title in `harness/plan.md` to match this ticket title. The plan row must not retain the old file reference.
- Do not alter completed ticket specifications, historical run/lesson/archive evidence, or Compliance-03's source report. These records are preserved as history, not current role or ticket instructions. Do not inspect or change `docs/user-guide/`.
- No other prerequisites or dependencies.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T46.md`
- `harness/tickets/done/Agent-T46.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/roles/auditor.md`
- `harness/roles/orchestrator.md`
- `harness/roles/implementor.md`
- `harness/roles/ticket-author.md`
- `harness/roles/archiver.md`
- `harness/roles/evaluator.md`
- `harness/roles/learner.md`
- `harness/scripts/run-ticket.mjs`
- `harness/scripts/run-ticket.node-test.mjs`
- `harness/tickets/Agent-T45.md`
- `harness/tickets/Agent-T47.md`
- `harness/tickets/Agent-T48.md`
- `harness/tickets/Agent-T49.md`
- `harness/tickets/Agent-T50.md`
- `harness/tickets/Agent-T51.md`
- `harness/tickets/Agent-T52.md`
- `harness/tickets/Agent-T53.md`
- `harness/tickets/Agent-T54.md`
- `harness/tickets/Agent-T55.md`
- `harness/tickets/Agent-T56.md`
- `harness/tickets/Agent-T57.md`
- `harness/tickets/Agent-T58.md`
- `harness/tickets/Agent-T59.md`
- `harness/tickets/Agent-T60.md`
- `harness/tickets/Agent-T61.md`
- `harness/tickets/Dev-T18.md`
- `harness/tickets/Dev-T19.md`
- `harness/tickets/Dev-T21.md`
- `harness/tickets/Dev-T22.md`
- `harness/tickets/Dev-T23.md`
- `harness/tickets/Dev-T24.md`
- `harness/tickets/Dev-T25.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- `node --test harness/scripts/run-ticket.node-test.mjs`: the synthetic filename is accepted as an implementation path and its content changes invalidate a prior check. Existing protected-path tests continue to pass.

Standard project checks (retain only those that apply):

- Run backend and frontend project checks after changing the lifecycle script.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown` from the repository root with `FILES` set to exactly the repo-relative Markdown paths in that commit, review the changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts; this ticket changes none.

## One-time manual verification

- Confirm `test ! -e bugs-and-ideas.md && test ! -L bugs-and-ideas.md` succeeds and `git ls-files --error-unmatch -- bugs-and-ideas.md` fails because the root file is not tracked.
- Search current tracked files with `git grep -n -e 'bugs-and-ideas' -- . ':(exclude)bugs-and-ideas.md' ':(exclude)harness/plan.md' ':(exclude,glob)harness/archive/**' ':(exclude,glob)harness/runs/**' ':(exclude,glob)harness/lessons/**' ':(exclude,glob)harness/tickets/done/**' ':(exclude)harness/tickets/Agent-T46.md' ':(exclude)harness/scripts/run-ticket.node-test.mjs' ':(exclude,glob)docs/user-guide/**'`; it must return no matches. The test file is excluded because it names the synthetic regression fixture.
- At Orchestrator closeout, confirm the updated Agent-T46 row in `harness/plan.md` no longer mentions the nonexistent file. Do not include the plan in the pre-closeout search because its row is Orchestrator-owned.
- Review the changed Auditor text to confirm the `docs/user-guide/` exception remains intact and review each edited ticket to confirm only its nonexistent-file exclusion was removed.

## Acceptance criteria (the Evaluator judges)

- The root-level `bugs-and-ideas.md` remains absent and no shared or substitute file-specific rule is introduced.
- None of the seven role contracts, other open ticket specifications listed in Scope and contract, or the Agent-T46 plan-row title references the nonexistent file or the supposed shared rule.
- The Auditor's independent Compliance-07 `docs/user-guide/` exception and every edited ticket's unrelated scope requirements remain unchanged.
- The lifecycle script treats the synthetic filename like any other ordinary path while retaining its other protections.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
