# Keep Line Numbers Out of Markdown Link Destinations

A Markdown link destination must name the file only; put a source line number in the link label or adjacent text, because link checkers and renderers treat `:line` as part of the file name.

## What Happened

In FlightLog Compliance-04 run `Compliance-04-20261220-2028`, the bounded link check recorded in `harness/runs/Compliance-04-20261220-2028/report.md` Finding 1 failed on two links in `learnings/css-subgrid-filter-form-control-row-alignment.md:7`: `[BatteryHealthView.vue](../frontend/src/features/batteries/BatteryHealthView.vue:378)` and `[browser-check.mjs](../frontend/tools/browser-check.mjs:11910)`. The checker joined the destination path literally and treated `BatteryHealthView.vue:378` and `browser-check.mjs:11910` as missing files. Both source files exist, and lines 378 and 11910 contain the described code. Commit `54b5604411a5185402b59ffeec6d047824855c30` moved the line numbers into the link labels (`[BatteryHealthView.vue:378](../frontend/src/features/batteries/BatteryHealthView.vue)` and `[browser-check.mjs:11910](../frontend/tools/browser-check.mjs)`), after which both links resolved. The Auditor pass 1 discovered the breakage in `harness/runs/Compliance-04-20261220-2028/report.md`; the Orchestrator independently verified the old and new destinations and the source lines.

## Takeaway

Write a Markdown link destination as an existing repository path only. Add the line number to the link label or nearby text, for example `[File.vue:378](../path/File.vue)`, and keep the line number out of the destination. This applies to relative file links in any tracked Markdown, including learning topics and ticket specifications.

## History

- 2026-12-20 (FlightLog/Compliance-04, run `Compliance-04-20261220-2028`, Auditor pass 1 discovery and Orchestrator verification): initial.
