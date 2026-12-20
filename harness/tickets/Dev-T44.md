# Dev-T44. Resolve broken code links in the legacy merge learning topic

Draft from Compliance-04-20261220-2028; refined with the owner's decision.

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Intent

`learnings/legacy-merge-nullable-destinations.md` links two removed backend files: `LegacyMergeComparison.java` and `LegacyBackupImportApiTest.java`. The current repository tree has no file at either path, and no tracked replacement file with either name exists, so the two Markdown links do not resolve. The topic still describes the historical verification correctly. The owner decided to convert the two links to plain-text file references so the historical record stays readable and no broken link remains.

### Source

Source: Run `Compliance-04-20261220-2028`, report `## Findings` entry 2, at revision `54b5604411a5185402b59ffeec6d047824855c30`: `learnings/legacy-merge-nullable-destinations.md:7` contains `[LegacyMergeComparison.java](../backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeComparison.java)` and `[LegacyBackupImportApiTest.java](../backend/src/test/java/com/flightlog/backend/LegacyBackupImportApiTest.java)`. Neither target exists in the current tracked tree; `harness/tickets/done/Dev-T37.md` records removal of `LegacyBackupImportApiTest` and its fixtures. The check definition `harness/checks/Compliance-04.md` states "Relative Markdown links and images resolve to the intended targets" and "A formatter mismatch, manually hard-wrapped prose, broken in-scope link, or objectively malformed Markdown is a finding." The fixes procedure permits direct repair of a broken relative link only when the target exists under a different name or location you can verify, so this decision is recorded for follow-up instead of silently deleting the links.

## Scope and contract

- Owner decision recorded for this ticket: convert the two broken Markdown links to plain-text path references. Owner statement: "Convert to plain-text path references (recommended)." The selected option replaces both links with plain-text names or paths, keeps the historical sentence, the `What Happened` facts, and the `History` entry unchanged, and leaves no Markdown link to a removed file. The competing statements remain `harness/checks/Compliance-04.md`, which requires relative Markdown links to resolve and treats a broken in-scope link as a finding, and the Auditor fixes procedure, which limits a direct broken-link repair to a target that exists under a different name or location; both targets were removed from the tracked tree by the legacy compatibility removal recorded in `harness/tickets/done/Dev-T37.md`.
- Change only `learnings/legacy-merge-nullable-destinations.md`. In the paragraph beginning "In FlightLog Dev-T13, Evaluator 1 identified that a legacy Merge comparison could call `compareTo` with a null stored battery C-rating.", replace `[LegacyMergeComparison.java](../backend/src/main/java/com/flightlog/backend/datatransfer/LegacyMergeComparison.java)` with the plain-text file name `LegacyMergeComparison.java` in inline code, and replace `[LegacyBackupImportApiTest.java](../backend/src/test/java/com/flightlog/backend/LegacyBackupImportApiTest.java)` with the plain-text file name `LegacyBackupImportApiTest.java` in inline code. Keep the rest of the sentence, the `What Happened` facts, the `Takeaway` section, and the `History` entry unchanged.
- Use only plain text or inline code for the two references. Do not leave Markdown link syntax, an HTML link, or any clickable link to either removed path. Do not add a replacement target, restore the removed files, add a link to `harness/tickets/done/Dev-T37.md`, or edit any other learning topic.
- This update is Orchestrator closeout work, not an Implementor deliverable. Tracked learning topics are curated and committed by the Orchestrator at closeout. Implementors and Evaluators must not edit `learnings/legacy-merge-nullable-destinations.md`; the Orchestrator applies the edit, runs the checks below, formats the file, and includes it in the standard verified closeout commit. The ticket has no implementation paths and no execution profile, so it uses the manual full workflow.
- Do not edit application code, tests, specifications, role contracts, role procedures, check definitions, tickets, `harness/archive/` content, or any other learning topic. No open or completed ticket specification has a relative link to `Dev-T44.md`.
- Prerequisites: None. The owner decision is recorded above.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T44.md`
- `harness/tickets/done/Dev-T44.md`

Additional Orchestrator-closeout-only paths:

- `learnings/legacy-merge-nullable-destinations.md`

Additional implementation paths:

- None.

`learnings/legacy-merge-nullable-destinations.md` is a built-in permitted flat learning-topic path in `harness/gates/commit-scope.java` and is the Orchestrator's standard verified learning-topic closeout output. It is not an implementation path or an execution-profile path. No scope-gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable implementation checks. This ticket has no implementation paths, so the checks below apply to the Orchestrator's closeout edit, and the Orchestrator records their exact command output in the closeout log.

Durable automated tests:

- None; this ticket changes one learning-topic Markdown file and has no application behavior change.
- Bounded link validation over `learnings/legacy-merge-nullable-destinations.md`: `grep -nE '\]\(' learnings/legacy-merge-nullable-destinations.md` returns no match, and `grep -n -F -e 'LegacyMergeComparison.java' -e 'LegacyBackupImportApiTest.java' learnings/legacy-merge-nullable-destinations.md` shows both names as plain text. Record the exact commands and output in the closeout log.

Standard project checks:

- Documentation-only change to a learning topic: no backend or frontend application build or test checks apply; state that explicitly.
- Markdown change: run `git diff --check` and inspect the changed text for malformed structure. Before committing Markdown, confirm `frontend/node_modules/.bin/prettier` is available, run `make -o install format-markdown FILES="learnings/legacy-merge-nullable-destinations.md"` from the repository root, review the exact changed file, and run `git diff --check`.
- Inspect the changed paragraph beginning "In FlightLog Dev-T13, Evaluator 1 identified that a legacy Merge comparison could call `compareTo` with a null stored battery C-rating." against the run baseline file and confirm that only the two link references changed.

## One-time manual verification

None.

## Acceptance criteria

- `learnings/legacy-merge-nullable-destinations.md` contains no Markdown link, HTML link, or clickable link to `LegacyMergeComparison.java` or `LegacyBackupImportApiTest.java`; the paragraph beginning "In FlightLog Dev-T13, Evaluator 1 identified that a legacy Merge comparison could call `compareTo` with a null stored battery C-rating." refers to both files as plain-text inline-code file names.
- Compared with `learnings/legacy-merge-nullable-destinations.md` at the run baseline revision, holding the headings, the summary paragraph beginning "Legacy inputs with required values can be valid even when their matching destination fields have since become nullable.", the `Takeaway` section, and the `History` entry constant, only the two link references in the paragraph beginning "In FlightLog Dev-T13, Evaluator 1 identified that a legacy Merge comparison could call `compareTo` with a null stored battery C-rating." change; that paragraph still reports the Implementor guard on the destination comparison and the continuation Evaluator verification of the public preview/import regression, including preservation of metadata and history and rejection of null legacy input.
- Bounded link validation over `learnings/legacy-merge-nullable-destinations.md` reports no unresolved Markdown link.
- Markdown formatting and bounded whitespace checks pass. The closeout commit changes only the reserved closeout paths and the declared `learnings/legacy-merge-nullable-destinations.md` learning-topic closeout path; no code, test, specification, role contract, role procedure, check definition, archive content, or other learning topic changes.
- The topic update is applied and committed by the Orchestrator in the standard verified closeout commit, and no implementation paths are declared.

## Optional: Specification changes

None.
