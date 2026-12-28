# Dev-T51. Split dense requirement blocks in specifications for navigation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "docs/SPEC.md",
    "backend/SPEC.md",
    "backend/DEV-GUIDELINES.md",
    "frontend/SPEC.md"
  ],
  "checks": []
}
```

## Intent

Several requirement documents keep unrelated rule groups in one very long source line. The repository forbids hard-wrapped prose, so the line length itself is expected. The problem is that a reader must scan thousands of characters to find one rule, and a narrow edit must change one shared line. Split the named blocks into headed subsections, paragraphs, or list items without changing any requirement text.

### Source

Source: Run `Compliance-05-20261227-2157`, report `## Findings` entry 4, at revision `829183cac72eb224f8a3a73b18b4473b3fc90de5`: `awk 'length($0) > 4000 { print FILENAME ":" FNR ":" length($0) }'` reported `frontend/SPEC.md:19` 6,421 characters (starts "A read-only `/statistics` page"), `backend/SPEC.md:39` 6,449 characters (starts "- `POST /api/models`"), `frontend/SPEC.md:15` 4,678 characters, `backend/SPEC.md:40` 4,301 characters, `docs/SPEC.md:82` 4,136 characters, `backend/DEV-GUIDELINES.md:69` 4,070 characters, `frontend/SPEC.md:92` 4,069 characters, `docs/SPEC.md:269` 4,065 characters, and `docs/SPEC.md:271` 4,036 characters. The earlier navigation ticket `harness/tickets/done/Dev-T46.md` split the 9,032-character and 2,993-character battery-health paragraphs in `docs/SPEC.md` and the 6,429-character battery-health list item in `frontend/SPEC.md` with headings and grouped list items.

## Scope and contract

- In `frontend/SPEC.md`, split the three dense list items at lines 15, 19, and 92. Lines 15 and 19 are list items under `## 2. Navigation and Screens` in the `Provide authenticated views for:` list; line 92 is the `/airfields/:id` item under `## 4. Interaction Requirements`. Keep each item in its existing section and list; use nested list items, paragraph breaks, or shorter list items, and do not add a heading that changes the surrounding list or section outline. For line 19, group the existing filter form and route query, loading and error states, seven statistics sections, chart figure and tooltip contracts, keyboard navigation, rankings, battery usage, and year-over-year rules so each group is easy to find.
- In `backend/SPEC.md`, split line 39 (model create, update, and status endpoint contract, battery-compatibility bounds, six metadata properties, response requiredness, flight metric aggregation, and generated schema rules) and line 40 (`GET /api/models` filters and sorting, plus model-pilot association endpoints) into headed subsections, paragraphs, or grouped list items under `### Models and airfields`. Use heading levels below `### Models and airfields`; keep that heading and the other bullets in the section unchanged.
- In `docs/SPEC.md`, split line 82 (pilot and model register columns, duration formatting, sorting, and detail flight statistics) under `### Pilot and model flight statistics`, and lines 269 and 271 (battery export and import API contracts, tables, ordering, formats, limits, and authorization rules) under `## 6. Flight history transfer`. Use heading levels below the existing parent heading, paragraph breaks, or grouped list items; keep the existing parent headings and surrounding paragraphs unchanged.
- In `backend/DEV-GUIDELINES.md`, split line 69 (version-1 backup fields, older-version defaults, import validation, and image arrays) under `### Administrator JSON backup contract` using paragraph breaks, grouped list items, or subheadings below that heading. Keep the existing heading and surrounding paragraphs unchanged.
- Use Markdown headings, paragraph breaks, and list structure only. Do not change or remove any existing heading, paragraph, list item, link, or surrounding content outside the nine target lines. New heading text is navigation only, must not add or change a requirement, and must not use normative requirement wording.
- Treat every existing sentence in the nine target lines as an indivisible unit. Move whole sentences into new paragraphs, list items, or subsections without changing their order or text. Keep every fact, identifier, number, command, quoted string, technical detail, punctuation, and emphasis unchanged. Do not split, merge, reorder, delete, reword, weaken, or broaden a sentence, and do not add a requirement or change product policy.
- Do not modify any other document, code, test, or generated file.
- Prerequisites: None. No owner decision is required because this ticket fixes the allowed editorial structure and preserves all requirement text.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T51.md`
- `harness/tickets/done/Dev-T51.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `docs/SPEC.md`
- `backend/SPEC.md`
- `backend/DEV-GUIDELINES.md`
- `frontend/SPEC.md`

Every path is an exact declarable path in `harness/gates/commit-scope.java` (lines 52, 44, 41, and 61); no gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None. This ticket changes documentation structure only and has no application behavior, so no durable automated test applies. The acceptance criteria are review-only because an automated test cannot judge editorial grouping or confirm that every sentence of a free-form requirement block stayed unchanged.

Standard project checks:

- Documentation-only change: no backend or frontend application build or test applies.
- From the repository root, run `git diff --name-only` and confirm that only `docs/SPEC.md`, `backend/SPEC.md`, `backend/DEV-GUIDELINES.md`, and `frontend/SPEC.md` change.
- Review the complete diff of each of the nine target blocks against the baseline. Confirm every original sentence appears once, in the same order, with unchanged wording, identifiers, numbers, commands, quoted strings, technical details, punctuation, and emphasis, and that the only added or changed Markdown is headings, blank lines, paragraph breaks, list markers, and list indentation. Record the baseline revision and the exact nine reviewed blocks in the handoff and verdict.
- Confirm each of the nine target blocks now has clear headings, paragraphs, or grouped list items that make the rule groups in Scope and contract easy to find, and that no heading, paragraph, list item, link, or surrounding content outside those blocks changes.
- Confirm `docs/SPEC.md` and `frontend/SPEC.md` still agree on every shared statement after the structure change.
- Before committing Markdown, confirm `frontend/node_modules/.bin/prettier` is available. From the repository root, run `make -o install format-markdown FILES="docs/SPEC.md backend/SPEC.md backend/DEV-GUIDELINES.md frontend/SPEC.md"`; review the exact changed-file list. Then run `git diff --check` and `git diff --cached --check`.

## One-time manual verification

None. The structure change is checked by the diff review and Markdown checks in Mechanical checks.

## Acceptance criteria

- All nine named dense blocks in `docs/SPEC.md`, `backend/SPEC.md`, `backend/DEV-GUIDELINES.md`, and `frontend/SPEC.md` have clear headings, paragraphs, or grouped list items so the rule groups described in Scope and contract are easy to find, while their existing parent headings and surrounding outline stay unchanged.
- Every original requirement sentence keeps its exact wording, order, punctuation, and emphasis, and every identifier, number, command, quoted string, and technical detail remains unchanged; no requirement is added, removed, reworded, weakened, or broadened.
- Only the nine named target blocks change. No surrounding section, other file, or product rule changes, and `docs/SPEC.md` and `frontend/SPEC.md` still agree on shared statements.
- The diff review, Markdown formatting, and whitespace checks pass, and only the four named files change.
- Behavior outside the declared scope remains unchanged.

## Optional: Specification changes

`docs/SPEC.md`, `backend/SPEC.md`, `backend/DEV-GUIDELINES.md`, and `frontend/SPEC.md` may change only for navigation headings, paragraph breaks, and list structure in the nine named blocks. Keep all requirement sentences, identifiers, numbers, and technical details unchanged, and review the files so shared statements remain consistent.
