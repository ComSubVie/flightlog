# Dev-T45. Link orphaned authored documentation from the repository index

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

`docs/architecture.md` and the three authored guide sources `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` are tracked Markdown documents, but no repository index document links to them. A reader who starts at `README.md` cannot reach the architecture overview or the role guide sources. Add discoverable links from the repository index without moving, renaming, deleting, or rewriting those documents.

### Source

Source: Run `Compliance-05-20261220-2045`, report `## Findings` entry 3, at revision `b71baf5b3e4133a352ff3f50e080b682bcc62bd1`: `git grep -n -F 'docs/architecture.md' -- '*.md' ':!harness/runs/*' ':!harness/archive/*' ':!docs/user-guide/*'` returns only `harness/checks/Compliance-01.md`, `harness/templates/ticket.md`, `harness/tickets/Dev-T41.md`, and completed ticket specifications, not an index document; `git grep -n -F 'docs/user-guide-content' -- '*.md' ':!harness/runs/*' ':!harness/archive/*' ':!docs/user-guide/*'` returns only completed ticket specifications; `grep -n 'docs/architecture.md\|user-guide-content' README.md harness/plan.md docs/SPEC.md docs/architecture.md CLAUDE.md` returns no match. The repository index `README.md` links `harness/README.md` and `harness/token-usage-backlog.md` but not these authored documents.

## Scope and contract

- Add inline relative Markdown links in `README.md` to `docs/architecture.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md`, so a reader can reach each document from the repository entry page. Use a short documentation index section with clear labels, for example `Architecture`, `Administrator guide`, `Pilot guide`, and `Viewer guide`, using link syntax such as `[Architecture](docs/architecture.md)`.
- Keep existing `README.md` sections, commands, and claims unchanged. The `README.md` diff may add only the documentation index section, its links, and required blank lines.
- Do not modify the target documents, `harness/plan.md`, the user-guide generator, or any code or test file.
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
- Confirm `README.md` contains one inline relative Markdown link for each of `docs/architecture.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` and that each target is a tracked file. From the repository root, run `git grep -n -E '\]\((docs/architecture\.md|docs/user-guide-content/(admin|pilot|viewer)\.md)\)' -- README.md` and `git ls-files --error-unmatch -- docs/architecture.md docs/user-guide-content/admin.md docs/user-guide-content/pilot.md docs/user-guide-content/viewer.md`; the first command must show one link for each target and the second must exit 0. Record both commands and their output in the handoff.
- Confirm the implementation diff against the implementation baseline changes only `README.md`, and confirm `docs/architecture.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md` keep their paths and content from that baseline.
- Confirm the `README.md` diff contains only the added documentation index section and links, with every existing section, command, and claim from the implementation baseline unchanged.
- Before committing Markdown, run `make -o install format-markdown FILES="README.md"` from the repository root, review the changed file, and run `git diff --check` and `git diff --cached --check`.

## One-time manual verification

None. Link targets are checked against the current repository tree.

## Acceptance criteria

- `README.md` contains inline relative Markdown links to `docs/architecture.md`, `docs/user-guide-content/admin.md`, `docs/user-guide-content/pilot.md`, and `docs/user-guide-content/viewer.md`, and each target is a tracked file that resolves from the repository root.
- The four target documents keep their paths and content from the implementation baseline commit.
- Compared with `README.md` at the implementation baseline commit, every existing section, command, and claim is unchanged; the diff adds only the documentation index section or links and required whitespace.
- The added link labels use concise Simple English consistent with the surrounding README style.
- Markdown formatting and whitespace checks pass, and the implementation diff changes only `README.md`.

## Optional: Specification changes

None.
