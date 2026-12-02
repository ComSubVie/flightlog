# Document Comparison Claims Need Explicit Boundaries

A claim that a section is unchanged should state its exact boundary and distinguish adjacent-section changes.

## What Happened

In FlightLog Compliance-07 run `Compliance-07-20261202-0338`, the Orchestrator's first G3 comparison extended from `## Findings` through `## Fixes applied`, which included the intervening `## Checked with no discrepancy` section. A Topic 7 sentence in that adjacent section had changed, while the heading-delimited `## Findings` block itself was byte-identical. The Orchestrator initially attributed the adjacent change to the wrong comparison scope. `coordinator-gates.md` records the corrected comparison; Evaluator 2 independently verified the exact boundaries and result in `evaluation-2.md`, "Independent judgment of the G3 section-boundary correction".

## Takeaway

For review claims about unchanged text, compare between explicit, stable delimiters such as adjacent headings. Report changes in neighboring sections separately, and do not infer a whole-document result from a section-only comparison.

## History

- 2026-12-02 (FlightLog/Compliance-07, run `Compliance-07-20261202-0338`, Orchestrator discovery, Evaluator 2 verification, Orchestrator persistence): initial.
