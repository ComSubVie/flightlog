# Temporary Path Collision for Write-Failure Tests

To force and verify a CLI atomic writer's failure cleanup, pre-create the temporary sibling path as a directory and assert that neither a final record nor a temporary path remains.

## What Happened

In FlightLog Agent-T85 run `Agent-T85-20261216-165421`, Evaluator pass 1 identified the technique in `manual-run-metadata-failures` in [run-ticket.node-test.mjs](../harness/scripts/run-ticket.node-test.mjs): the test pre-creates `.token-usage.start.json.tmp` and `.token-usage.json.tmp` as directories under the synthetic manual run folder so the write fails, then asserts that no final record exists and that the temporary path is gone. The scenario passed in `check-2/06-profile-2.log`, and Evaluator pass 1 accepted it in `harness/runs/Agent-T85-20261216-165421/evaluation-1.md`.

## Takeaway

Test a failed-write cleanup path with a deterministic filesystem collision, such as a pre-existing temporary directory, instead of permission bits that can behave differently by user or platform. Assert both the absence of the final record and the absence of the leftover temporary path after the failure.

## History

- 2026-12-16 (FlightLog/Agent-T85, run `Agent-T85-20261216-165421`, Evaluator pass 1 discovery): initial.
