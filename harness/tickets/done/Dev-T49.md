# Dev-T49. Move source line numbers out of link destinations in three learning topics

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Intent

Three learning topics link repository files with a source line number inside the Markdown link destination. The target files exist, but the `:line` suffix is part of the destination, so the seven links do not resolve. The topics are `learnings/checkstyle-fanout-query-binding-dto.md`, `learnings/query-string-decimal-parse-overflow.md`, and `learnings/springdoc-string-bound-decimal-query-schema.md`. The existing topic `learnings/markdown-link-line-numbers-outside-destination.md` says to keep line numbers out of the destination. The Auditor may not edit tracked learning topics, so this ticket records the repair as Orchestrator closeout work.

### Source

Source: Run `Compliance-04-20261227-2149`, report `harness/runs/Compliance-04-20261227-2149/report.md` `## Findings` entry 1, at revision `7d6976fbb2e0020662b02feb11d12a9534d66ddf`: `learnings/checkstyle-fanout-query-binding-dto.md:7` contains `[checkstyle.xml:39](../checkstyle.xml:39)` and `[ModelQueryController.java:40](../backend/src/main/java/com/flightlog/backend/model/ModelQueryController.java:40)`; `learnings/checkstyle-fanout-query-binding-dto.md:9` contains `[BatteryController.java:52](../backend/src/main/java/com/flightlog/backend/battery/BatteryController.java:52)` and `[AirfieldController.java:52](../backend/src/main/java/com/flightlog/backend/airfield/AirfieldController.java:52)`; `learnings/query-string-decimal-parse-overflow.md:7` contains `[ModelService.java:244](../backend/src/main/java/com/flightlog/backend/model/ModelService.java:244)` and `[ModelFilterApiTest.java:208](../backend/src/test/java/com/flightlog/backend/ModelFilterApiTest.java:208)`; `learnings/springdoc-string-bound-decimal-query-schema.md:7` contains `[ModelQueryController.java:75](../backend/src/main/java/com/flightlog/backend/model/ModelQueryController.java:75)`. The bounded link check in `harness/runs/Compliance-04-20261227-2149/link-results.txt` reports all seven destinations as missing because the checker treats the `:line` suffix as part of the file name; each target file exists at the same path without the suffix. The check definition `harness/checks/Compliance-04.md` states "Relative Markdown links and images resolve to the intended targets" and "A formatter mismatch, manually hard-wrapped prose, broken in-scope link, or objectively malformed Markdown is a finding." `learnings/markdown-link-line-numbers-outside-destination.md:11` states "Write a Markdown link destination as an existing repository path only. Add the line number to the link label or nearby text, for example `[File.vue:378](../path/File.vue)`, and keep the line number out of the destination."

## Scope and contract

- In `learnings/checkstyle-fanout-query-binding-dto.md`, change the four line-suffixed link destinations to their existing file paths and keep the line numbers in the labels: `[checkstyle.xml:39](../checkstyle.xml)`, `[ModelQueryController.java:40](../backend/src/main/java/com/flightlog/backend/model/ModelQueryController.java)`, `[BatteryController.java:52](../backend/src/main/java/com/flightlog/backend/battery/BatteryController.java)`, and `[AirfieldController.java:52](../backend/src/main/java/com/flightlog/backend/airfield/AirfieldController.java)`.
- In `learnings/query-string-decimal-parse-overflow.md`, change `[ModelService.java:244](../backend/src/main/java/com/flightlog/backend/model/ModelService.java:244)` to `[ModelService.java](../backend/src/main/java/com/flightlog/backend/model/ModelService.java)` and `[ModelFilterApiTest.java:208](../backend/src/test/java/com/flightlog/backend/ModelFilterApiTest.java:208)` to `[ModelFilterApiTest.java:208](../backend/src/test/java/com/flightlog/backend/ModelFilterApiTest.java)`. The observed `ModelService.java:244` line contains `case "BUILDING", "READY", "MAINTENANCE_NEEDED", "CRASHED", "RETIRED" -> raw;` in `parseStatus`, not `parseWeightGrams`; at the Source revision and current tree, `parseWeightGrams` starts at line 280 and `new BigDecimal(trimmed)` is at line 290. Omit the stale line number from the `ModelService.java` label so the historical sentence stays true, and record the observed lines 280 and 290 in the closeout evidence.
- In `learnings/springdoc-string-bound-decimal-query-schema.md`, change `[ModelQueryController.java:75](../backend/src/main/java/com/flightlog/backend/model/ModelQueryController.java:75)` to `[ModelQueryController.java:75](../backend/src/main/java/com/flightlog/backend/model/ModelQueryController.java)`.
- Change only the three named learning topics. Keep the factual sentences, the `## Takeaway` section, and the `## History` entries unchanged, except for the seven link destination repairs and the `ModelService.java` label omission described above.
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

- Before the commit, confirm `frontend/node_modules/.bin/prettier` exists, run `make -o install format-markdown FILES="learnings/checkstyle-fanout-query-binding-dto.md learnings/query-string-decimal-parse-overflow.md learnings/springdoc-string-bound-decimal-query-schema.md"` from the repository root, and run `git diff --check` and `git diff --cached --check`.
- From `frontend/`, run `./node_modules/.bin/prettier --check ../learnings/checkstyle-fanout-query-binding-dto.md ../learnings/query-string-decimal-parse-overflow.md ../learnings/springdoc-string-bound-decimal-query-schema.md`; it must exit 0.
- Run `git grep -n -E '\]\([^)]*:[0-9]+\)' -- learnings/checkstyle-fanout-query-binding-dto.md learnings/query-string-decimal-parse-overflow.md learnings/springdoc-string-bound-decimal-query-schema.md` from the repository root; it must find no matches. Confirm the seven repaired links use the exact labels and destinations listed in Scope and contract.
- Confirm all six unique destination files exist as tracked files with `git ls-files --error-unmatch -- checkstyle.xml backend/src/main/java/com/flightlog/backend/model/ModelQueryController.java backend/src/main/java/com/flightlog/backend/battery/BatteryController.java backend/src/main/java/com/flightlog/backend/airfield/AirfieldController.java backend/src/main/java/com/flightlog/backend/model/ModelService.java backend/src/test/java/com/flightlog/backend/ModelFilterApiTest.java`.
- Durable automated tests: None. This is a documentation-only link repair, and the check definition forbids adding a Markdown linter or another formatter.

## One-time manual verification

Open the three learning topics and confirm each of the seven links uses the exact destination and label specified in Scope and contract, resolves to its existing target file, and preserves all other prose, headings, and history entries. Confirm the closeout evidence records that line 244 contains the `parseStatus` case while `parseWeightGrams` is at line 280 and `new BigDecimal(trimmed)` is at line 290.

## Acceptance criteria

- The three named learning topics contain no Markdown link destination with a `:line` suffix, and all seven links resolve to the existing repository files they named.
- The six line-suffixed links keep their `:line` labels and use the file path as the destination; the `ModelService.java` link drops the stale line number from its label, and the closeout evidence records lines 280 and 290 from the cited revision.
- The change touches only the three named learning topics. It does not edit `harness/lessons/` files, application code, tests, specifications, role contracts, check definitions, or other learning topics.
- `make -o install format-markdown FILES="learnings/checkstyle-fanout-query-binding-dto.md learnings/query-string-decimal-parse-overflow.md learnings/springdoc-string-bound-decimal-query-schema.md"`, Prettier check mode on the exact three paths, `git diff --check`, and `git diff --cached --check` succeed, and the resulting Markdown is Prettier-clean.
- Behavior outside the declared scope remains unchanged.

## Optional: Specification changes

None.
