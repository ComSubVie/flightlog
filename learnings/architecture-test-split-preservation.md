# Architecture Test Split Preservation

Split architecture tests by concern while comparing the original and split JUnit method results.

## What Happened

Dev-T34 replaced `BackendArchitectureTest` with four concern-specific ArchUnit test classes and shared test support. The original 13 test methods and fixture inventory were preserved across layer, service-cycle, proxy, and naming tests.

FlightLog run `Dev-T34-20261209-213804`, discovering role Implementor, compared clean baseline and wildcard XML results by unqualified method name. The independent Evaluator verified every original method, rule, fixture, allowed control, and fixture exclusion.

## Takeaway

When splitting a monolithic test class, keep a combined fixture inventory for production-exclusion assertions and preserve exact test method names for result comparison. Compare unqualified JUnit method-name multisets across clean focused runs when the class names change.

Keep each concern class focused, but use shared support only for repeated imports and assertions. Do not change architecture rules during the split.

## History

- 2026-12-09 (Dev-T34, run Dev-T34-20261209-213804, discovering role Implementor): split the architecture test class while preserving 13 test methods and fixture coverage.
