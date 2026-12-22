# Declaration-Only Correction Record Boundary

Validate the declaration-correction record boundary with per-artifact hash chains and a guard on tool-bound revise evaluation artifacts, not schema checks alone.

## What Happened

In FlightLog Agent-T101 (run `Agent-T101-20261222-0716`, ticket `harness/tickets/Agent-T101.md`), the Implementor added the declaration-only correction record checks to `harness/scripts/run-ticket.mjs` in commit `72c798c151bf1f1718d1e5a1c95e15200de6eb02`. The validator rejects equal original and corrected hashes, builds the per-artifact hash chain in sequence order so each later `originalArtifactSha256` equals the previous `correctedArtifactSha256`, requires the latest corrected hash to equal the current artifact SHA-256, and rejects a source `evaluation-<pass>.md` whose bytes are already tool-bound for a recorded `revise` verdict so the run stops for owner disposition. The durable tests in `harness/scripts/run-ticket-revision.node-test.mjs` and `harness/scripts/run-ticket.node-test.mjs` cover these rejection cases; the independent Evaluator pass 1 verified them in `harness/runs/Agent-T101-20261222-0716/evaluation-1.md` and in `check-2/04-profile-4.log` and `check-2/05-profile-5.log` (exit 0).

## Takeaway

For a declaration-only correction record, compare the latest corrected hash with the current artifact, chain repeated corrections per artifact, and reject any change to a tool-bound evaluation artifact for a recorded `revise` verdict. These checks keep the record administrative only: missing technical evidence, changed implementation, failed checks, changed requirements, and unknown state remain technical work. This guidance does not change the handoff-completeness or commit-scope gates, the revision budget, or the acceptance policy.

## History

- 2026-12-22 (FlightLog/Agent-T101, run `Agent-T101-20261222-0716`, Implementor pass 1 candidate verified by Evaluator pass 1, Orchestrator persistence): initial.
