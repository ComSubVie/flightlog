# Test Existing-Release Suppression in the Plan

An existing-release check needs a test of the plan decision, not only the release job.

## What Happened

In FlightLog Dev-T33, the workflow's release job already rechecked for an existing release. The Evaluator found that this alone did not prove the plan would suppress both image publishing and release creation. The workflow policy now checks both plan outputs, and a mutation test fails if either output is enabled for an existing release. The test passed in Dev-T33 run `Dev-T33-20261210-1218`; the existing-release rerun skipped publishing and release creation in run `48555115212`.

## Takeaway

When an earlier decision controls later jobs, test that decision and its outputs directly. Keep the downstream recheck as a separate safeguard. A passing downstream job test does not prove that the plan prevented the job from running.

## History

- 2026-12-10 (FlightLog/Dev-T33, run `Dev-T33-20261210-1218`, Evaluator discovery, Implementor correction, Evaluator verification, Orchestrator persistence): initial.
