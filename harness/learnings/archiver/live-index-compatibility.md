# Live Archive Index Compatibility

A passing archive fixture suite does not guarantee that the current live indexes and a heterogeneous archive batch are supported.

## What Happened

For flightlog-ai/Archive-Agent-T25-T33, the archive fixture suite passed 23/23, but the live `--check` stopped at pre-existing owner-exception rows whose `Learner lesson` value is `not recorded`; the strict association check rejected those rows. The live run index also had 29 rows concatenated on one line, which caused the strict parser to report a malformed table width. A no-write `prepare()` for nine runs exposed a second issue: its multi-candidate index generation reused the last candidate's token cost, so the verified Agent-T32 cost of `36,000 tokens (estimated)` had to be restored in the index.

## Takeaway

Before archiving live records, test the full batch with different cost values, inspect all planned writes including unselected partitions, and run the live checker independently from fixtures. When existing exception rows block the tool, use the documented exact-path manual fallback, preserve prior index cells and unrelated partitions, and independently verify recursive inventories, hashes, tracking, ignore status, links, and cost provenance. Do not weaken the archive policy or checker as part of the archive move.

## History

- 2026-11-10 (flightlog-ai/Archive-Agent-T25-T33): initial.
