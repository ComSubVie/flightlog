# Dev-T50. Link the component README files from the documentation index

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": ["README.md"],
  "checks": []
}
```

## Intent

`backend/README.md`, `frontend/README.md`, and `tools/README.md` are tracked authored Markdown documents that give setup, verification, and tool guidance. No repository index links to them. A reader who starts at `README.md` cannot reach these guides. Add discoverable links from the repository index without moving, renaming, deleting, or rewriting the target documents.

### Source

Source: Run `Compliance-05-20261227-2157`, report `## Findings` entry 3, at revision `829183cac72eb224f8a3a73b18b4473b3fc90de5`: `README.md:7` starts the `## Documentation` section, and `README.md:11` through `README.md:14` link only `docs/architecture.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md`. The bounded search `git grep -nF -e 'backend/README' -e 'frontend/README' -e 'tools/README' -- '*.md' ':(exclude)docs/user-guide/**' ':(exclude)harness/runs/**' ':(exclude)harness/lessons/**' ':(exclude)harness/archive/**' ':(exclude)harness/tickets/**' ':(exclude)harness/checks/**'` exits 1 with no matches, so no in-scope authored document outside tickets and checks references the three component README files. The check definition `harness/checks/Compliance-05.md:22` says an orphaned authored Markdown file is a finding when it is "not discoverable from `README.md`, `harness/plan.md`, or an in-scope document that serves as an index".

## Scope and contract

- In `README.md`, append three list items to the existing `## Documentation` list in this exact order: `- [Backend setup](backend/README.md)`, `- [Frontend setup](frontend/README.md)`, and `- [Tools](tools/README.md)`. Each link is an inline relative Markdown link to a tracked file at the repository root.
- Keep every existing `README.md` line, link, section, heading, command, and claim unchanged, including the `## Agent ticket workflows` section and the existing four `## Documentation` links. The `README.md` diff may add only those three list items and no other text or whitespace changes.
- Do not modify `backend/README.md`, `frontend/README.md`, `tools/README.md`, any other document, any code or test file, or any harness file.
- Do not move, rename, delete, archive, or restructure any document. This ticket only makes the three files discoverable.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T50.md`
- `harness/tickets/done/Dev-T50.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `README.md`

`README.md` is an exact declarable path in `harness/gates/commit-scope.java:40`; no gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None; this ticket changes documentation links only and has no application behavior change to test.

Standard project checks:

- Documentation-only change: no backend or frontend application build or test applies.
- Confirm the exact three list items and labels in `README.md`: from the repository root, run `git grep -n -F -e '- [Backend setup](backend/README.md)' -e '- [Frontend setup](frontend/README.md)' -e '- [Tools](tools/README.md)' -- README.md`; it must return exactly one match for each item in the `## Documentation` section. Also run `git grep -n -E '\]\((backend/README|frontend/README|tools/README)\.md\)' -- README.md` and confirm it returns exactly one link for each target. Run `git ls-files --error-unmatch -- 'backend/README.md' 'frontend/README.md' 'tools/README.md'`; it must exit 0.
- Confirm the implementation diff changes only `README.md` and adds only the three list items with no deletions or other edits: `git diff --name-only` must list only `README.md`, and `git diff --numstat -- README.md` must show `3` added lines and `0` deleted lines. Confirm `backend/README.md`, `frontend/README.md`, and `tools/README.md` keep their paths and content.
- Markdown change: confirm the repository-local `frontend/node_modules/.bin/prettier` is available. The tool-managed check formats and checks the changed `README.md` path automatically; require both formatting logs to exit 0. Run `git diff --check` and `git diff --cached --check`; both must pass.

## One-time manual verification

None. The tracked link targets and exact link text are checked against the current repository tree.

## Acceptance criteria

- `README.md` appends `- [Backend setup](backend/README.md)`, `- [Frontend setup](frontend/README.md)`, and `- [Tools](tools/README.md)` to the existing `## Documentation` list in that order, and each target is a tracked file that resolves from the repository root.
- Compared with the implementation baseline, `README.md` keeps every existing line, link, section, command, and claim unchanged, and adds only the three list items.
- The three target documents keep their paths and content.
- Markdown formatting and whitespace checks pass, and the implementation diff changes only `README.md`.
- Behavior outside the declared scope remains unchanged.

## Optional: Specification changes

None.
