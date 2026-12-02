# Agent-T56. Decide how the Auditor's high thinking level is configured

## Intent

The Auditor and Orchestrator contracts require high-capability model selection and high reasoning effort for every Auditor check, but name a specific model provider. The Auditor wrapper also lacks the `reasoning-effort` metadata used by the other six agent wrappers. Use provider-neutral model-tier wording and the existing high-effort wrapper convention so these requirements remain clear across providers.

Source: Compliance-03-20261202-0004, report `## Findings` entry 12, at revision `976b3755650becfe40199a982cf5b9d41ea8440b` (pass-4 correction; pass-2 correction at `72601c2f939a08c1ccee8f833e89f9cc83dd0361`, where the wrapper citation was `.github/agents/auditor.agent.md:1-5`, and first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the same lines hold the same text): `harness/roles/auditor.md:104` and `harness/roles/orchestrator.md:222` prescribe a named model and high thinking level; `.github/agents/auditor.agent.md:1-6` has frontmatter keys `name`, `description`, `tools`, and `argument-hint`, closes the frontmatter on line 6, and has no `reasoning-effort`; the other six wrappers declare `reasoning-effort` (for example `.github/agents/evaluator.agent.md:5` declares `high`); `harness/roles/ticket-author.md:71` links its thinking level to the agent's high reasoning-effort setting, while the Auditor contract names no wrapper setting; declaring `.github/agents/auditor.agent.md` in a commit-scope allowance was rejected as unsupported.

## Scope and contract

- Replace provider-specific model names in the Auditor and Orchestrator role contracts with the existing provider-neutral requirement to use the most-capable model tier at a high thinking level for every Auditor check. Preserve the Orchestrator's instruction that the Evaluator's tier is unchanged.
- Add `reasoning-effort: high` to the Auditor wrapper frontmatter, matching the existing wrapper convention. Keep its `name`, `description`, `tools`, `argument-hint`, and role-contract pointer unchanged.
- Prerequisite: [Agent-T53](./Agent-T53.md) must complete its exact-path allowance for `.github/agents/auditor.agent.md` before this ticket is dispatched. Consume that allowance without changing or broadening the gate.
- Preserve all other role, wrapper, and dispatch behavior. Out of scope: adding provider-specific model names or changing the Evaluator's model tier.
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

- `.github/agents/auditor.agent.md`
- `harness/roles/auditor.md`
- `harness/roles/orchestrator.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: role and wrapper metadata have no executable test harness. The Evaluator verifies the exact changed fields and role statements in the manual checks below; no application build or test checks apply.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Compare the Auditor and Orchestrator role statements and confirm both require the most-capable model tier and high thinking level for Auditor checks without naming a provider. Confirm the Orchestrator still leaves the Evaluator's tier unchanged.
- Read `.github/agents/auditor.agent.md` frontmatter and confirm `reasoning-effort: high` is present and the wrapper's other frontmatter fields and body are unchanged.
- Confirm `.github/agents/auditor.agent.md` is accepted only through the exact Agent-T53 allowance and no broader path or gate change is introduced.

## Acceptance criteria (the Evaluator judges)

- The Auditor and Orchestrator role contracts consistently require every Auditor check to use the most-capable model tier at a high thinking level, without provider-specific model names; the Evaluator's tier remains unchanged.
- The Auditor wrapper declares `reasoning-effort: high`; all other frontmatter fields and body text remain unchanged.
- The wrapper path is enabled only by the exact Agent-T53 allowance; gate behavior and other wrapper permissions remain unchanged.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
