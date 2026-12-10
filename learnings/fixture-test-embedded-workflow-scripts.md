# Fixture-Test Embedded Workflow Scripts

Embedded workflow scripts should run against synthetic inputs in a regression test.

## What Happened

In FlightLog Dev-T33, a Compose assertion script embedded in `.github/workflows/release.yml` was missing an `os` import. The workflow test now extracts and runs it against synthetic Compose configuration. The owner commit `1cda1690201db8fbbfb15f4cd8be2a89c33d82e9` added the fix and test; the current-SHA GitHub validation also passed.

## Takeaway

For executable scripts embedded in workflow YAML, test the script with synthetic inputs and the imports it needs. Keep that test separate from policy checks over the workflow source. A fixture test does not replace a real workflow run.

## History

- 2026-12-10 (FlightLog/Dev-T33, run `Dev-T33-20261210-1444`, Evaluator discovery, owner correction, Evaluator verification, Orchestrator persistence): initial.
