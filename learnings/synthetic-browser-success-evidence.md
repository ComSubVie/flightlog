# Synthetic Browser Success Evidence

A test success message does not prove that a real browser ran.

## What Happened

In FlightLog Dev-T38 run `Dev-T38-20261213-091612`, an npm test printed a real-browser success message through a Node test. Evaluation found that the test supplied synthetic browser and service adapters. The ticket only required the Node test to run, so the message was not treated as live-browser evidence. The relevant paths are `frontend/tools/user-guide.mjs:216-230`, `frontend/tools/user-guide.node-test.mjs:5306-5331`, and `harness/runs/Dev-T38-20261213-091612/evidence/dependency-assessment.md`.

## Takeaway

Trace any browser success message to the runner and adapters behind it. Treat injected synthetic adapters as unit or node-test evidence, not live-browser evidence. Require a configured browser check or retained browser capture when the ticket requires a real-browser result.

## History

- 2026-12-13 (FlightLog/Dev-T38, run `Dev-T38-20261213-091612`, Evaluator): initial.
