# Entry baseline

System-clock capture: 2026-11-11T15:22:48+0100. Repository-root commands unless stated otherwise.

- `java harness/gates/preflight.java main`: exit 0, `OK: preflight clean; backend and frontend toolchains available`.
- `git status --short --branch`: `## main`, with no changed paths at entry.
- `git rev-parse main`: `45a297ba73622c5cfcac9a8ba2ff31d725fe1fd4`.
- Local and remote canonical-ref checks returned no `ticket/Agent-T38`; `git remote` returned no configured remotes.
- `python3 harness/gates/orchestrator-contract-test.py`: exit 0, 23 tests, `OK`, before implementation or refinement.
- `git switch -c ticket/Agent-T38 45a297ba73622c5cfcac9a8ba2ff31d725fe1fd4`: succeeded; `git branch --show-current` and `git rev-parse HEAD` confirmed the canonical branch and baseline commit; `git status --short` returned no paths.
- `frontend/node_modules/.bin/prettier` exists and is executable.
- Run artifacts are not ignored under the current repository policy. There are no prior Agent-T38 run folders or archived-run index entries. No reuse, retry, or continuation is being performed.

Pre-refinement SHA-256 identities from `shasum -a 256`:

```text
1d7c9d23e86af134b67f051c1b0939fc74e49ca3e5771f488af6238f2a2c7d9f  harness/tickets/Agent-T38.md
f3b0295f5ed770e1c9e22ed64ea60e4319363e24e22616002ad37e05d2de3738  harness/roles/orchestrator.md
c8439016130679e5c4ae2f11046f62fba4fd837549167929b2ce95ee5430fe13  harness/gates/orchestrator-contract-test.py
b0319a1c971191d76c2f48e30581a98e2a3421c662280310644c7908e18f6e7a  harness/lessons/lesson-Agent-T37-20261111-1418.md
```

The only authorized ticket amendment is the addition of the two exact allowance lines named by the owner. The existing lesson allowance is retained; source associations and all other ticket content are unchanged.
