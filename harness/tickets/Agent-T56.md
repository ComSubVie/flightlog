# Agent-T56. Declare high reasoning effort in the Auditor wrapper

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

Every role whose contract sets a thinking level has a matching `reasoning-effort` in its wrapper except the Auditor, whose contract requires a high thinking level.

Source: Compliance-03-20261202-0004, report `## Findings` entry 12, at revision `a13ee79a4eaa490dd984dd29d8e190562cf067e3`: `harness/roles/auditor.md:104` and `harness/roles/orchestrator.md:222` state "Run every Auditor check on Opus at a high thinking level."; `.github/agents/auditor.agent.md:1-5` has frontmatter keys `name`, `description`, `tools`, and `argument-hint` and no `reasoning-effort`; the other six wrappers declare `reasoning-effort` (for example `.github/agents/evaluator.agent.md:5` `reasoning-effort: high`); declaring `.github/agents/auditor.agent.md` in a commit-scope allowance exits 1 with "FAIL: unsupported ticket-declared allowance".

## Scope and contract

- Add `reasoning-effort: high` to the Auditor wrapper frontmatter without changing its name, description, tools, argument hint, or role-contract pointer.
- Prerequisite: Agent-T53 makes `.github/agents/auditor.agent.md` declarable, or this ticket records an owner-authorized exact declarable-path extension before dispatch.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T56.md`
- `harness/tickets/done/Agent-T56.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `.github/agents/auditor.agent.md` (requires the prerequisite above)

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: harness-documentation change with no executable behavior; state that explicitly. The Evaluator verifies the acceptance criteria by reading the exact changed lines.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Read `.github/agents/auditor.agent.md` frontmatter and compare it with `harness/roles/auditor.md:104`.

## Acceptance criteria (the Evaluator judges)

- The Auditor wrapper declares `reasoning-effort: high`.
- No other wrapper field or body text changes.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
