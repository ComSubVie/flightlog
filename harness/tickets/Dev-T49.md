# Dev-T49. Move source line numbers out of link destinations in three learning topics

Draft from Compliance-04-20261227-2149: needs Ticket Author refinement before implementation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Intent

Three learning topics link repository files with a source line number inside the Markdown link destination. The target files exist, but the `:line` suffix is part of the destination, so the seven links do not resolve. The topics are `learnings/checkstyle-fanout-query-binding-dto.md`, `learnings/query-string-decimal-parse-overflow.md`, and `learnings/springdoc-string-bound-decimal-query-schema.md`. The existing topic `learnings/markdown-link-line-numbers-outside-destination.md` says to keep line numbers out of the destination. The Auditor may not edit tracked learning topics, so this ticket records the repair as Orchestrator closeout work.

### Source

Source: Run `Compliance-04-20261227-2149`, report `harness/runs/Compliance-04-20261227-2149/report.md` `## Findings` entry 1, at revision `7d6976fbb2e0020662b02feb11d12a9534d66ddf`: `learnings/checkstyle-fanout-query-binding-dto.md:7` contains `[checkstyle.xml:39](../checkstyle.xml:39)` and `[ModelQueryController.java:40](../backend/src/main/java/com/flightlog/backend/model/ModelQueryController.java:40)`; `learnings/checkstyle-fanout-query-binding-dto.md:9` contains `[BatteryController.java:52](../backend/src/main/java/com/flightlog/backend/battery/BatteryController.java:52)` and `[AirfieldController.java:52](../backend/src/main/java/com/flightlog/backend/airfield/AirfieldController.java:52)`; `learnings/query-string-decimal-parse-overflow.md:7` contains `[ModelService.java:244](../backend/src/main/java/com/flightlog/backend/model/ModelService.java:244)` and `[ModelFilterApiTest.java:208](../backend/src/test/java/com/flightlog/backend/ModelFilterApiTest.java:208)`; `learnings/springdoc-string-bound-decimal-query-schema.md:7` contains `[ModelQueryController.java:75](../backend/src/main/java/com/flightlog/backend/model/ModelQueryController.java:75)`. The bounded link check in `harness/runs/Compliance-04-20261227-2149/link-results.txt` reports all seven destinations as missing because the checker treats the `:line` suffix as part of the file name; each target file exists at the same path without the suffix. The check definition `harness/checks/Compliance-04.md` states "Relative Markdown links and images resolve to the intended targets" and "A formatter mismatch, manually hard-wrapped prose, broken in-scope link, or objectively malformed Markdown is a finding." `learnings/markdown-link-line-numbers-outside-destination.md:11` states "Write a Markdown link destination as an existing repository path only. Add the line number to the link label or nearby text, for example `[File.vue:378](../path/File.vue)`, and keep the line number out of the destination."

## Scope and contract

- Move each `:line` suffix from the seven Markdown link destinations into the link label, for example `[checkstyle.xml:39](../checkstyle.xml)`. Keep the same target file and the same link text.
- Change only the three named learning topics. Keep the factual sentences, the `## Takeaway` section, and the `## History` entries unchanged, except that the line number moves from the destination into the label.
- Before you keep a line number in a label, verify that the cited source line still contains the described code. At revision `7d6976fbb2e0020662b02feb11d12a9534d66ddf`, the cited line 244 of `backend/src/main/java/com/flightlog/backend/model/ModelService.java` contains a different statement, and `parseWeightGrams` and `new BigDecimal(trimmed)` appear later in the file. When the cited line does not match, use the file name without a line number in the label so the historical sentence stays true, and record the observed line in the ticket closeout.
- Do not retarget any link to a different file, restore removed files, or add new links.
- This update is Orchestrator closeout work, not an Implementor deliverable. Tracked learning topics are curated and committed by the Orchestrator at closeout. Implementors and Evaluators must not edit any learning topic. The ticket has no implementation paths and no execution profile, so it uses the manual full workflow.
- Do not edit application code, tests, specifications, role contracts, role procedures, check definitions, or other learning topics.
- Do not add a Markdown linter, formatter, or link-check script to the repository.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T49.md`
- `harness/tickets/done/Dev-T49.md`

Additional Orchestrator-closeout-only paths:

- `learnings/checkstyle-fanout-query-binding-dto.md`
- `learnings/query-string-decimal-parse-overflow.md`
- `learnings/springdoc-string-bound-decimal-query-schema.md`

Additional implementation paths:

- None.

## Mechanical checks

Documentation-only change: no application build or test checks are required.

- Before the commit, confirm `frontend/node_modules/.bin/prettier` exists, run `make -o install format-markdown FILES="learnings/checkstyle-fanout-query-binding-dto.md learnings/query-string-decimal-parse-overflow.md learnings/springdoc-string-bound-decimal-query-schema.md"` from the repository root, and run `git diff --check`.
- From `frontend/`, run `./node_modules/.bin/prettier --check ../learnings/checkstyle-fanout-query-binding-dto.md ../learnings/query-string-decimal-parse-overflow.md ../learnings/springdoc-string-bound-decimal-query-schema.md`; it must exit 0.
- Confirm each of the seven link destinations without the `:line` suffix exists as a repository file, and that no link destination in the three files contains a `:line` suffix.
- Durable automated tests: None. This is a documentation-only link repair, and the check definition forbids adding a Markdown linter or another formatter.

## One-time manual verification

- Open the three learning topics and confirm each of the seven links resolves to its existing target file and keeps the same link label with the line number moved out of the destination, or the file name only when the cited line does not match.

## Acceptance criteria

- The three named learning topics contain no Markdown link destination with a `:line` suffix, and all seven links resolve to the existing repository files they named.
- Each repaired link keeps its target file and its `:line` label only when the cited source line matches the described code; otherwise the label is the file name.
- The change touches only the three named learning topics. It does not edit `harness/lessons/` files, application code, tests, specifications, role contracts, check definitions, or other learning topics.
- `make -o install format-markdown FILES="learnings/checkstyle-fanout-query-binding-dto.md learnings/query-string-decimal-parse-overflow.md learnings/springdoc-string-bound-decimal-query-schema.md"`, Prettier check mode on the exact three paths, and `git diff --check` succeed, and the resulting Markdown is Prettier-clean.
- Behavior outside the declared scope remains unchanged.

## Optional: Specification changes

None.
