# Agent-T46. Define the shared bugs-and-ideas rule that role contracts cite

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

Every role contract tells the agent to "Apply the shared `CLAUDE.md` rule for `bugs-and-ideas.md`", but `CLAUDE.md` contains no such rule and never has. Each role restates parts of the exclusion locally, so the cited shared source of truth is missing and the role-local wording can drift.

Source: Compliance-03-20261202-0004, report `## Findings` entry 2, at revision `a13ee79a4eaa490dd984dd29d8e190562cf067e3`: `harness/roles/auditor.md:3`, `harness/roles/orchestrator.md:3`, `harness/roles/implementor.md:3`, `harness/roles/ticket-author.md:3`, `harness/roles/archiver.md:3`, `harness/roles/evaluator.md:5`, and `harness/roles/learner.md:7` each begin "Apply the shared `CLAUDE.md` rule for `bugs-and-ideas.md`"; `grep -c 'bugs-and-ideas' CLAUDE.md` returns `0`, and `git log -S'bugs-and-ideas' -- CLAUDE.md` returns no commit; `CLAUDE.md` is neither built-in nor declarable in `harness/gates/commit-scope.java:12-78`.

## Scope and contract

- Decision needed before implementation; this draft does not prescribe an answer. The Ticket Author records the owner's decision before the ticket is dispatched. Competing states: seven role contracts cite a shared rule in `CLAUDE.md` that does not exist. Options include adding the rule to `CLAUDE.md` (which needs an owner-authorized commit-scope extension; see Agent-T53), naming another existing shared owner, or making each role's local wording self-contained and removing the citation.
- After the decision, every role contract that cites a shared rule cites one that exists, and the effective exclusion for each role (no content read, search, derivation, or edit of the root `bugs-and-ideas.md` except the documented owner-named exception) is unchanged.
- Affected roles: all seven. Prerequisites: owner decision; Agent-T53 if `CLAUDE.md` must become declarable. Coordinate with open Dev-T14.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them.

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
- Any `CLAUDE.md` change requires an owner-authorized exact declarable-path extension before dispatch; the Ticket Author records it here if chosen.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: harness-documentation change with no executable behavior; state that explicitly. The Evaluator verifies the acceptance criteria by reading the exact changed lines.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- For each role contract, follow its shared-rule citation and confirm the cited text exists and matches the role's local wording.

## Acceptance criteria (the Evaluator judges)

- The recorded owner decision is implemented.
- No role contract cites a shared rule that does not exist.
- No role gains or loses permission to read, search, or edit the root `bugs-and-ideas.md`.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
