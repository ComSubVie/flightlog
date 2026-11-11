# Retry entry baseline

System-clock captures: 2026-11-11T15:27:28+0100 and 2026-11-11T15:28:07+0100.

- `git status --short --branch`: clean `ticket/Agent-T38` before run creation.
- `java harness/gates/preflight.java ticket/Agent-T38`: exit 0, `OK: preflight clean; backend and frontend toolchains available`.
- Entry HEAD: `d7031420d4b9c6544518250dd9b7ec9d67653e1e`.
- Original starting main and current main: `45a297ba73622c5cfcac9a8ba2ff31d725fe1fd4`.
- `git merge-base --is-ancestor 45a297ba73622c5cfcac9a8ba2ff31d725fe1fd4 HEAD`: exit 0.
- Fresh `python3 harness/gates/orchestrator-contract-test.py` from repository root: 23 tests, exit 0, OK. No override configuration.
- Repository-local Prettier is available. The Implementor manifest grants edit capability; the coordinator's supported patch tool created this record. The delegated role must verify its own actual editing capability before implementation, rather than retrying nonexistent tool names.
- Previous failed run directory: `harness/runs/Agent-T38-20261111-1522/`; preserve its complete committed tree byte-for-byte against entry HEAD.
- No previous human-acceptance record or Evaluator verdict exists. This retry is not verification-only, and prior baseline test results do not prove the unimplemented change.

Committed blob identities at retry entry:

```text
38851ba3d0200e4c56982c81b3dae5ed2b1c8463 harness/tickets/Agent-T38.md
51d38f8e92e588dc9698f58d4afb70ac644e4b0f harness/roles/orchestrator.md
5edba587d72164ff51304b0c5335414670559bb7 harness/gates/orchestrator-contract-test.py
d4a9acae7eabc86898c61e3ac603321a097f7c13 harness/lessons/lesson-Agent-T37-20261111-1418.md
```

Only Agent-T38's lifecycle status may transition failed to in-progress at dispatch. The source lesson's Proposal 1 remains tracked, not applied until independent passing evaluation. No ticket, source association, prior-run record, unrelated plan row, or gate declarable set requires amendment.
