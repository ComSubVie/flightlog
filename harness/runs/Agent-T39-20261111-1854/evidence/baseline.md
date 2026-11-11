# Agent-T39 baseline (run Agent-T39-20261111-1854)

Captured 2026-11-11T18:55:14+0100 on clean `main` before branch creation, from the repository root.

- Starting main commit (`git rev-parse main`): 897ca3e28c225cc033995a1b5ee09934d427ed29
- `git status --porcelain --untracked-files=all`: only this run's own untracked records (`harness/runs/Agent-T39-20261111-1854/heartbeat`, `harness/runs/Agent-T39-20261111-1854/run.log`); no tracked changes.
- Baseline static suite: `python3 harness/gates/orchestrator-contract-test.py` → `Ran 24 tests in 0.259s` / `OK` (exit 0).

Baseline SHA-256 byte snapshots:

```text
f9fc749655b442d837721e63c5416506bbb2d83c0892c0c30ae1cc3e69133ccb  harness/roles/orchestrator.md
af1d8c35ed3fecbe6d0aa04eca7a0356e5df14338342fb7a450c6290c3ab80b9  harness/gates/orchestrator-contract-test.py
cb26186bfba8a855a27fc497412a46e7e065ebe137abc14946ab3b554f3d16d8  harness/lessons/lesson-Agent-T37-20261111-1418.md
caa408fcbee799fee26004d21dc34fe868c3df810fe591dbb2d226234f58351d  harness/tickets/Agent-T39.md
49829f970cb00b9ecd026a5419d451a5b9d0a74f749003251cb08b1a076ac805  harness/plan.md
1fb896d36f53d70557c85794098bce952c30ff27bc68b4027e3ada3380a3a559  harness/runs/Agent-T39-20261111-1548/run.log
d7f2c60ef38007dd883d5ef70b6ad6438de89aac822776b2f8f7b54452601c57  harness/runs/Agent-T39-20261111-1548/heartbeat
```

Baseline plan row (line 57): `| [Agent-T39](tickets/Agent-T39.md) | to-do | Preserve human-response provenance during continuation | not recorded |`

Baseline lesson Proposal 2 status line: `9:## Proposal 2: Preserve human-response provenance 18:- Proposal 2: tracked, not applied; [Agent-T39](../tickets/Agent-T39.md) (open specification).`
