# Topic-Only Closeout Fingerprint Binding

A tool-managed topic-only check can bind non-topic inputs by comparing a topic-substituted repository fingerprint with the committed implementation fingerprint.

## What Happened

In FlightLog ticket Agent-T73 run `Agent-T73-20261215-112115`, `checkTopics` in [run-ticket.mjs](../harness/scripts/run-ticket.mjs) added the `check-topics <run-folder>` path for closeout when only learning topic files changed after a successful committed check. The path validates exact `learnings/<kebab-case>.md` paths and bytes, Prettier formatting, and the unchanged `approval.json` binding. It compares `implementationFingerprintForTopics` with `s.implementation.fingerprint`, so every non-topic input must match the implementation commit while the new topic bytes are recorded in `check-N/learning-topics.json` without rerunning automatic or profile checks. The test `check-topics records exact topic evidence without rerunning profile checks` in [run-ticket.node-test.mjs](../harness/scripts/run-ticket.node-test.mjs) proves the profile side-effect marker stays absent and closeout succeeds with unchanged approval. Evaluator pass 1 accepted the implementation in `harness/runs/Agent-T73-20261215-112115/evaluation-1.md`.

## Takeaway

For a tool-managed topic-only refresh path, compare a topic-substituted repository fingerprint against the committed implementation fingerprint, validate exact topic paths, bytes, formatting, and approval binding, and record topic evidence without trusting a changed working-tree fingerprint alone.

## History

- 2026-12-15 (FlightLog/Agent-T73, run `Agent-T73-20261215-112115`, Implementor and Evaluator pass 1): initial.
