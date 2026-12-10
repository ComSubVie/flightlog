# Exclude a Workflow Policy Step From Its Own Scan

An embedded policy check can match the workflow source code that implements the check.

## What Happened

In FlightLog Dev-T33, the policy step contains literals for actions and commands that its policy checks. The workflow excludes that exact step from the broad text scan and checks secret expressions structurally. The policy tests and GitHub workflow runs passed. The Implementor raised this point in Dev-T33 run `Dev-T33-20261209-2215`; Evaluators confirmed it in later runs.

## Takeaway

When a policy step scans its workflow, avoid scanning the step's own source as ordinary workflow configuration. Exclude the exact step or parse the configuration structure. Keep separate assertions for the policy step itself.

## History

- 2026-12-10 (FlightLog/Dev-T33, run `Dev-T33-20261209-2215`, Implementor discovery, Evaluator verification, Orchestrator persistence): initial.
