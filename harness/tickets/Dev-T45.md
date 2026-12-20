# Dev-T45. Link orphaned authored documentation from the repository index

Draft from Compliance-05-20261220-2045: needs Ticket Author refinement before implementation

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

`docs/architecture.md` and the three authored guide sources `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` are tracked Markdown documents, but no repository index document links to them. A reader who starts at `README.md` cannot find the architecture overview or the guide source content. Add discoverable links from the repository index without moving, renaming, deleting, or rewriting those documents.

### Source

Source: Run `Compliance-05-20261220-2045`, report `## Findings` entry 3, at revision `b71baf5b3e4133a352ff3f50e080b682bcc62bd1`: `git grep -n -F 'docs/architecture.md' -- '*.md' ':!harness/runs/*' ':!harness/archive/*' ':!docs/user-guide/*'` returns only `harness/checks/Compliance-01.md`, `harness/templates/ticket.md`, `harness/tickets/Dev-T41.md`, and completed ticket specifications, not an index document; `git grep -n -F 'docs/user-guide-content' -- '*.md' ':!harness/runs/*' ':!harness/archive/*' ':!docs/user-guide/*'` returns only completed ticket specifications; `grep -n 'docs/architecture.md\|user-guide-content' README.md harness/plan.md docs/SPEC.md CLAUDE.md` returns no match. The repository index `README.md` links `harness/README.md` and `harness/token-usage-backlog.md` but not these authored documents.

## Scope and contract

- Add a small documentation index area or links in `README.md` so a reader can reach `docs/architecture.md` and `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` from the repository entry page.
- Use correct relative Markdown links from `README.md` and keep existing README sections, commands, and claims unchanged. Do not modify the target documents, `harness/plan.md`, the generator, or any code or test file.
- Do not move, rename, delete, archive, or restructure `docs/architecture.md` or the `docs/user-guide-content/` files. This ticket only makes them discoverable.
- Keep the wording concise and in Simple English, consistent with the surrounding README style.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T45.md`
- `harness/tickets/done/Dev-T45.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `README.md`

`README.md` is an exact declarable path in the current `harness/gates/commit-scope.java`; no gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None; this ticket changes documentation links only and has no application behavior change.

Standard project checks:

- Documentation-only change: no backend or frontend application builds or tests apply.
- Run a bounded link check over `README.md` and confirm every added relative link resolves to an existing tracked document from `README.md`'s directory. Record the exact command and output in the handoff.
- Confirm `docs/architecture.md` and the three `docs/user-guide-content/*.md` files are unchanged.
- Before committing Markdown, run `make -o install format-markdown FILES="README.md"` from the repository root, review the changed file, and run `git diff --check` and `git diff --cached --check`.

## One-time manual verification

None. Link targets are checked against the current repository tree.

## Acceptance criteria

- `README.md` links to `docs/architecture.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md`.
- Every added relative link resolves from `README.md`, and the linked documents keep their current paths and content.
- Existing README content, commands, and claims remain unchanged except for the added navigation links or a short index section.
- Markdown formatting and whitespace checks pass, and only `README.md` changes.

## Optional: Specification changes

None.
