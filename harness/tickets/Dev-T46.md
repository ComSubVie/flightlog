# Dev-T46. Add navigation structure to dense battery-health requirement blocks

Draft from Compliance-05-20261220-2045: needs Ticket Author refinement before implementation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": ["docs/SPEC.md", "frontend/SPEC.md"],
  "checks": []
}
```

## Intent

Important battery-health requirements sit inside very long unbroken blocks in the product and frontend specifications. In `docs/SPEC.md`, the read model, chart definitions, filters, tab behavior, accessibility rules, and battery-detail requirements are all in one 9,036-character paragraph at line 57, and the scoring rules are in another long paragraph at line 59. In `frontend/SPEC.md`, the battery workspace, health filters, chart tabs, accessibility, and detail chart requirements sit in one 6,429-character list item at line 21. Readers cannot locate a single rule, such as the health status bands or the Reset filters behavior, without scanning a large block, and maintainers risk editing a large shared line for a narrow change. Add navigation structure without changing any requirement.

### Source

Source: Run `Compliance-05-20261220-2045`, report `## Findings` entry 4, at revision `b71baf5b3e4133a352ff3f50e080b682bcc62bd1`: `docs/SPEC.md:57` is a 9,036-character paragraph beginning "Battery health is a read-only analytical read model of the complete stored battery and charge inventory."; `docs/SPEC.md:59` is a 2,993-character paragraph beginning "Battery health scoring is stored for each charge and each battery."; `frontend/SPEC.md:21` is a 6,429-character list item beginning "- The `/batteries` workspace has a keyboard-accessible `List` and `Health` view control". Measurements: `awk 'NR==57{print length($0)}' docs/SPEC.md` returns `9036`; `awk 'NR==59{print length($0)}' docs/SPEC.md` returns `2993`; `awk 'NR==21{print length($0)}' frontend/SPEC.md` returns `6429`.

## Scope and contract

- In `frontend/SPEC.md:21`, split the long battery-workspace list item into clearly headed subsections or shorter list items that group the existing rules, for example the battery list view, the Health view filters, the tabbed all-battery charts, the chart contract, and the battery detail health section.
- In `docs/SPEC.md:57` and `docs/SPEC.md:59`, split the battery-health read model and scoring paragraphs into clearly headed subsections or shorter paragraphs that group the existing rules, for example the read model and metrics, the API and ordering rules, the chart and navigation behavior, the health summary and register columns, and the scoring and backfill rules.
- Add Markdown headings, paragraph breaks, and list structure only. Preserve every existing requirement, fact, identifier, command, number, and technical detail; do not delete, weaken, broaden, reorder in a way that changes meaning, or rewrite requirement wording. Do not add new requirements or change product policy.
- Do not modify any other document, code, test, or generated file.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T46.md`
- `harness/tickets/done/Dev-T46.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `docs/SPEC.md`
- `frontend/SPEC.md`

Both paths are exact declarable paths in the current `harness/gates/commit-scope.java`; no gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None; this ticket changes documentation structure only and has no application behavior change.

Standard project checks:

- Documentation-only change: no backend or frontend application builds or tests apply.
- Review the complete diff of `docs/SPEC.md` and `frontend/SPEC.md`. Confirm every original battery-health requirement sentence, identifier, number, and technical detail remains present and unchanged in meaning, and that the only changes are headings, paragraph breaks, list structure, and necessary whitespace.
- Confirm both documents still render a clear navigation outline for the battery-health rules and no other section changes.
- Before committing Markdown, run `make -o install format-markdown FILES="docs/SPEC.md frontend/SPEC.md"` from the repository root, review the changed files, and run `git diff --check` and `git diff --cached --check`.

## One-time manual verification

None. The structure change is checked from the diff against the current text.

## Acceptance criteria

- `docs/SPEC.md` and `frontend/SPEC.md` give the battery-health requirements clear headings and maintainable paragraph or list structure so each rule group is easy to find.
- Every existing battery-health requirement, identifier, number, and technical detail remains present with unchanged meaning; no requirement is added, removed, weakened, or broadened.
- No section outside the battery-health requirement blocks changes, and no other file changes.
- Markdown formatting and whitespace checks pass.

## Optional: Specification changes

`docs/SPEC.md` and `frontend/SPEC.md` may change only for navigation headings, paragraph breaks, and list structure in the battery-health sections named in Scope and contract. The requirement text and meaning must stay unchanged, and the two documents must remain consistent.
