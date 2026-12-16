# Exclusive Atomic Publish for Manual Lifecycle Records

Harness helpers that create manual-run lifecycle records should reuse the shared metadata validation and publish the record with an exclusive atomic link so existing records are never overwritten.

## What Happened

In FlightLog Agent-T85 run `Agent-T85-20261216-165421`, [run-ticket.mjs](../harness/scripts/run-ticket.mjs) added `manual-token-usage-start` and `manual-token-usage-complete` for manual full-lane runs that have no `state.json`. Both commands call `manualRun`, `parseMetadataOptions`, `tokenUsageRecordFor` and `validateTokenUsageRecord`, `readStartTokenUsageRecord`, and `requireCompletionMatchesStart`. `writeRunJsonRecord` gained an `overwrite: false` mode that writes a temporary sibling (`.token-usage.start.json.tmp` or `.token-usage.json.tmp`) and publishes it with `fs.linkSync` before removing the temporary path, so an existing regular, symlink, or non-regular record fails without overwrite. `requireNewManualRecord` also rejects symlinked paths and existing targets before the write. The tests `manual-run-metadata-record` and `manual-run-metadata-failures` in [run-ticket.node-test.mjs](../harness/scripts/run-ticket.node-test.mjs) prove the record schema, consistency, overwrite guards, and temporary-path cleanup. Evaluator pass 1 verified the change in `harness/runs/Agent-T85-20261216-165421/evaluation-1.md`.

## Takeaway

For a manual harness bookkeeping command that creates a lifecycle record, reuse the existing metadata option parser, record validator, record reader, and JSON writer instead of adding a manual-only schema or weaker validation. Add an exclusive publish path for create-only records: write a temporary file, publish with a hard link so existing regular, symlink, or non-regular targets fail without overwrite, then remove the temporary path. Keep the tool-managed overwrite behavior on its own path.

## History

- 2026-12-16 (FlightLog/Agent-T85, run `Agent-T85-20261216-165421`, Implementor discovery and Evaluator pass 1 verification): initial.
