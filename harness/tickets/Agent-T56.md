# Agent-T56. Decide how the Auditor's high thinking level is configured

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

The Auditor and Orchestrator contracts require every Auditor check to run on Opus at a high thinking level. The other six agent wrappers declare a `reasoning-effort` frontmatter key, but the Auditor wrapper does not. No contract rule requires that key, and whether the host honors it, or how else the Auditor's model and thinking level are set, was not verified. Wrapper metadata is one possible way to meet the requirement. Which mechanism to use is an owner decision.

Source: Compliance-03-20261202-0004, report `## Findings` entry 12, at revision `976b3755650becfe40199a982cf5b9d41ea8440b` (pass-4 correction; pass-2 correction at `72601c2f939a08c1ccee8f833e89f9cc83dd0361`, where the wrapper citation was `.github/agents/auditor.agent.md:1-5`, and first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the same lines hold the same text): `harness/roles/auditor.md:104` and `harness/roles/orchestrator.md:222` state "Run every Auditor check on Opus at a high thinking level."; `.github/agents/auditor.agent.md:1-6` has frontmatter keys `name`, `description`, `tools`, and `argument-hint`, closes the frontmatter on line 6, and has no `reasoning-effort`; the other six wrappers declare `reasoning-effort` (for example `.github/agents/evaluator.agent.md:5` `reasoning-effort: high`); `harness/roles/ticket-author.md:71` links its thinking level to "the agent's high reasoning-effort setting", while `harness/roles/auditor.md:104` names no wrapper setting; declaring `.github/agents/auditor.agent.md` in a commit-scope allowance exits 1 with "FAIL: unsupported ticket-declared allowance".

## Scope and contract

- Decision needed before implementation; this draft does not prescribe an answer. The Ticket Author records the owner's decision before the ticket is dispatched. Competing states: the role text requires a high thinking level, while no rule says how it is configured for the Auditor and the host behavior of wrapper `reasoning-effort` metadata is unverified. Options include adding wrapper metadata, relying on documented dispatch or host configuration, or recording that the current setup already meets the requirement.
- If the decision adds wrapper metadata, it changes only the Auditor wrapper frontmatter and keeps its name, description, tools, argument hint, and role-contract pointer. Prerequisite for that option: Agent-T53 makes `.github/agents/auditor.agent.md` declarable, or this ticket records an owner-authorized exact declarable-path extension before dispatch.
- Prerequisites: owner decision.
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

- `.github/agents/auditor.agent.md` (only if the decision adds wrapper metadata; requires the prerequisite above)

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

- The recorded owner decision is implemented.
- If the wrapper changes, only the decided frontmatter key changes; no other wrapper field or body text changes.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
