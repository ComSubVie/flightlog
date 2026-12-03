# Deferred token-usage improvements

The owner requested implementation of the lightweight lane and shared lifecycle automation on 2026-12-03. The remaining ideas below are notes for future work, not authorization to implement them. Preserve protected-input rules, explicit failures, required tests, and truthful acceptance evidence.

| Original item | Deferred change | Acceptance evidence for future work |
| --- | --- | --- |
| 3 | Split the full role contracts into a short core and conditional procedures. | Compare loaded context on equivalent tickets. Make sure that applicable safety and acceptance rules still load. Do not replace these rules with incomplete summaries. |
| 4 | Separate technical rejection from administrative corrections in the full lane. | A metadata-only correction avoids a new implementation cycle. Missing or misleading technical evidence still blocks acceptance. |
| 5 | Reuse verified results across unchanged inputs and review only the revision difference. | A changed source, configuration, toolchain, generated artifact, or relevant input invalidates reuse. The new runner's freshness checks do not authorize cross-run caching or skip independent evaluation. |
| 6 | Use targeted checks during execution and reserve broad audits for scheduled or relevant changes. | Demonstrate that targeted checks catch affected contract violations. Keep explicit ticket-required audits until the owner changes their requirements. |
| 7 | Make learning capture selective and reduce duplicated evidence in the full lane. | Record one canonical command result. Reference it from concise artifacts. Preserve reusable discoveries and unresolved findings without mandatory filler. |
| 8 | Route model capability by risk and uncertainty. | Compare tokens, elapsed time, cost, and defects on equivalent tickets. A cheaper model alone does not demonstrate lower token usage. |

Measure uncached input, cached input, output and reasoning tokens separately. Also record agent launches, elapsed time, and defects found. Do not treat cached tokens as unique context or token counts as money.

[Agent-T1](tickets/Agent-T1.md) already tracks deferred usage collection. [Agent-T48](tickets/Agent-T48.md) merges its collection requirements there. Do not duplicate or dispatch that work from this note. Its existing readiness conditions remain authoritative.
