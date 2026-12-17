# Multi-pass scenario case matrix

Runner scenarios for pass-array state must exercise every state-bound command on final multi-pass state, keep each named rejection case across test rewrites, and assert the rejection branch that actually fires.

## What Happened

In FlightLog ticket Agent-T86, run `Agent-T86-20261217-091134`, Evaluation pass 1 found that `tool-revision-cycle-binding` in [run-ticket.node-test.mjs](../harness/scripts/run-ticket.node-test.mjs) tested single-pass fixtures only and lacked multi-pass assertions for `check-topics`, `amend`, `human-acceptance-sha-check`, fresh-check binding, and wrong-parent rejection (`evaluation-1.md` Findings 1-2). Pass 2 added those assertions, but its rewrite of `tool-revision-cycle-artifacts` dropped two pass 1 cases: the wrong-numbered evaluation artifact (`evaluation-1.md` renamed to `evaluation-3.md`) and the directory `evaluation-1.md` rejection; it also left the `revise` skipped-pass-number case to `tool-record-check` only (`evaluation-2.md` Findings 2-3). Pass 3 restored those cases, added the `revise` skipped-pass-number rejection, and wrapped read-only rejections in a directory-listing snapshot assertion.

Evaluation pass 3 noted that the restored alternations reach the intended branches: the renamed `evaluation-3.md` triggers `unexpected pass artifact` from `scanPassArtifacts`, and the directory triggers `invalid pass artifact type` from `validatePassArtifactFile`. Evidence: `evaluation-2.md`, `evaluation-3.md`, `check-7/05-profile-1.log`, and the `tool-revision-cycle-*` tests in [run-ticket.node-test.mjs](../harness/scripts/run-ticket.node-test.mjs).

## Takeaway

When a lifecycle runner adds pass-array state, exercise every state-bound command on the final multi-pass state. Map each named scenario rejection case to its own assertion instead of relying on an adjacent representative case. When restructuring an existing scenario test, diff its case list against the previous pass commit so required cases are not dropped. When an assertion matches an alternation of messages, verify which validation branch fires and assert the intended rejection class.

## History

- 2026-12-17 (FlightLog/Agent-T86, run `Agent-T86-20261217-091134`, Evaluator passes 1-3 and Implementor pass 3): initial addition.
