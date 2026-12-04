# Dev-T14. Use Simple English for future harness prose changes

## Intent

Give agents one shared rule for writing and editing human-written prose in harness files. Do not rewrite existing documents to apply the rule.

## Scope and contract

- Add the shared Simple English rule to `CLAUDE.md`. Tell agents to use plain words, short active sentences, and clear explanations for needed jargon. Require them to preserve meaning, facts, and technical details.
- Update the agent wrappers, harness roles, templates, and harness README listed under `Additional implementation paths`. Make them follow or point to the same rule. Do not add conflicting style rules.
- Apply the rule only to human-written prose that an agent writes or edits. Preserve code, identifiers, commands, paths, quoted text, machine-readable content, and technical meaning.
- Make only the prose changes needed to add or align the guidance. Do not rewrite other content or convert existing documents to Simple English.
- Do not change application code or behavior, tests, generated files, or documents outside the declared paths. Do not add files.
- Prerequisites or dependencies: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T14.md`
- `harness/tickets/done/Dev-T14.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `CLAUDE.md`
- `.github/agents/archiver.agent.md`
- `.github/agents/auditor.agent.md`
- `.github/agents/evaluator.agent.md`
- `.github/agents/implementor.agent.md`
- `.github/agents/learner.agent.md`
- `.github/agents/lightweight.agent.md`
- `.github/agents/orchestrator.agent.md`
- `.github/agents/ticket-author.agent.md`
- `harness/README.md`
- `harness/roles/archiver.md`
- `harness/roles/auditor.md`
- `harness/roles/evaluator.md`
- `harness/roles/implementor.md`
- `harness/roles/learner.md`
- `harness/roles/lightweight.md`
- `harness/roles/orchestrator.md`
- `harness/roles/ticket-author.md`
- `harness/templates/human-acceptance.md`
- `harness/templates/lesson.md`
- `harness/templates/ticket.md`

## Mechanical checks

- No application build or application test is required. The ticket changes harness instructions only.
- Review every declared file and confirm that the Simple English guidance is consistent and applies only when an agent writes or edits human-written prose.
- Confirm that no other content was rewritten and that no paths outside the declaration changed.
- Run `git diff --check`. Before commit, use the repository Markdown formatting check for only the exact changed Markdown paths.

## Acceptance criteria

- `CLAUDE.md`, the declared agent wrappers and roles, the declared templates, and the harness README give consistent guidance to use Simple English for new or edited human-written prose.
- The guidance requires plain words, short active sentences, clear explanations for needed jargon, and preservation of meaning and technical detail.
- No existing document is converted or rewritten beyond the prose edits needed to add or align the guidance.
- No application behavior or file outside the declared scope changes. Applicable checks pass.

## Optional: Specification changes

None.
