# Dev-T46. Add navigation structure to dense battery-health requirement blocks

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

Important battery-health requirements sit inside very long unbroken blocks in the product and frontend specifications. In `docs/SPEC.md`, the read model, metrics, chart definitions, filters, tab behavior, accessibility rules, and battery-detail requirements are all in one 9,032-character (9,036-byte) paragraph at line 57, and the scoring, register, and score-chart rules are in another long paragraph at line 59. In `frontend/SPEC.md`, the battery workspace, health filters, chart tabs, chart contract, accessibility rules, and battery-detail change limits sit in one 6,429-character list item at line 21. Readers cannot locate a single rule, such as the health status bands or the `Reset filters` behavior, without scanning a large block, and maintainers risk editing a large shared line for a narrow change. Add navigation structure without changing any requirement.

### Source

Source: Run `Compliance-05-20261220-2045`, report `## Findings` entry 4, at revision `b71baf5b3e4133a352ff3f50e080b682bcc62bd1`: `docs/SPEC.md:57` is a 9,032-character (9,036-byte) paragraph beginning "Battery health is a read-only analytical read model of the complete stored battery and charge inventory."; `docs/SPEC.md:59` is a 2,993-character paragraph beginning "Battery health scoring is stored for each charge and each battery."; `frontend/SPEC.md:21` is a 6,429-character list item beginning "- The `/batteries` workspace has a keyboard-accessible `List` and `Health` view control". Measurements: `awk 'NR==57{print length($0)}' docs/SPEC.md` returns `9036`; `awk 'NR==59{print length($0)}' docs/SPEC.md` returns `2993`; `awk 'NR==21{print length($0)}' frontend/SPEC.md` returns `6429`.

## Scope and contract

- In `docs/SPEC.md`, split the paragraph at line 57 beginning "Battery health is a read-only analytical read model of the complete stored battery and charge inventory." and the paragraph at line 59 beginning "Battery health scoring is stored for each charge and each battery." into clearly headed subsections or shorter paragraphs that group the existing rules, for example the read model and metrics, the API and ordering rules, the chart and navigation behavior, the health summary and register columns, and the scoring and backfill rules.
- In `frontend/SPEC.md`, split the list item at line 21 beginning "- The `/batteries` workspace has a keyboard-accessible `List` and `Health` view control" into clearly headed subsections, nested list items, or shorter list items that group the existing rules, for example the battery list view, the Health view filters, the tabbed all-battery charts, the chart contract, and the battery detail health section.
- Use Markdown headings, paragraph breaks, and list structure only. Keep the existing document outline and surrounding content unchanged. In `docs/SPEC.md`, use heading levels that fit under `### Batteries and charges`. In `frontend/SPEC.md`, keep the battery-workspace content in the authenticated views list and do not add a heading that changes the surrounding list or section outline. Heading text is navigation only and must not add or change a requirement.
- Preserve every existing requirement sentence in its original wording and order, and keep every fact, identifier, number, command, quoted string, and technical detail unchanged. Do not split or merge sentences, reorder sentences, delete, reword, weaken, or broaden any requirement, and do not add a requirement or change product policy.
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

Both paths are required exact execution profile paths and exact declarable paths in the current `harness/gates/commit-scope.java`; no gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None. This ticket changes documentation structure only and has no application behavior, so no durable automated test applies. The acceptance criteria are review-only: the Implementor and Evaluator check them from the complete diff because an automated test cannot judge editorial grouping or confirm that every sentence of a free-form requirement block stayed unchanged.

Standard project checks:

- Documentation-only change: no backend or frontend application builds or tests apply.
- From the repository root, run `git diff --name-only` and confirm that only `docs/SPEC.md` and `frontend/SPEC.md` change.
- Review the complete diff of `docs/SPEC.md` and `frontend/SPEC.md` against the current baseline. For each target block, confirm every original sentence appears once, in the same order, with unchanged wording, identifiers, numbers, commands, quoted strings, and technical details, and that the only added or changed Markdown is headings, blank lines, paragraph breaks, list markers, and list indentation.
- Confirm the changed battery-health blocks now have clear headings or grouped list items that cover the example rule groups in Scope and contract, and that no heading, paragraph, or list item outside the three target blocks changes.
- Confirm `docs/SPEC.md` and `frontend/SPEC.md` still agree on every shared battery-health statement after the structure change.
- Before committing Markdown, confirm `frontend/node_modules/.bin/prettier` is available. From the repository root, run `make -o install format-markdown FILES="docs/SPEC.md frontend/SPEC.md"`; the `-o install` flag skips the `install` prerequisite, so the command does not install dependencies. Review the exact changed-file list; both files already pass Prettier at the baseline. Then run `git diff --check` and `git diff --cached --check`.

## One-time manual verification

None. The structure change is checked by the diff review and Markdown checks in Mechanical checks; no separate manual verification or runtime check applies.

## Acceptance criteria

- `docs/SPEC.md` and `frontend/SPEC.md` give the battery-health requirements clear headings or grouped list items and maintainable paragraph or list structure so the rule groups described in Scope and contract are easy to find.
- Every original battery-health requirement sentence keeps its exact wording and order, and every identifier, number, command, quoted string, and technical detail remains unchanged; no requirement is added, removed, reworded, weakened, or broadened.
- Only the three target battery-health blocks (two in `docs/SPEC.md`, one in `frontend/SPEC.md`) change. No surrounding section, other file, or product rule changes, and `docs/SPEC.md` and `frontend/SPEC.md` still agree on shared battery-health statements.
- The diff review, Markdown formatting, and whitespace checks in Mechanical checks pass, and only `docs/SPEC.md` and `frontend/SPEC.md` change.

## Optional: Specification changes

`docs/SPEC.md` and `frontend/SPEC.md` may change only for navigation headings, paragraph breaks, and list structure in the battery-health blocks named in Scope and contract. Keep all requirement sentences, identifiers, numbers, and technical details unchanged, and review both files so shared battery-health statements remain consistent. No other specification file may change.
