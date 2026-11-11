# Archive-maintenance handoff — Agent-T14 continuation

## What was done

Stopped the continuation before staging or committing after the historical-link
review found two href changes outside the exact owner-authorized repair set.
The existing migration was not rerun or altered. No run evidence was staged,
and no archive-maintenance commit was made.

The precise finding and command context are recorded in
[`evidence/archive-maintenance-stop.md`](evidence/archive-maintenance-stop.md).
The prior relocation report is
[`../Agent-T14-20261110-1641/evidence/archive-relocation.json`](../Agent-T14-20261110-1641/evidence/archive-relocation.json).

## What was verified

- Current branch is `ticket/Agent-T14`; current HEAD remains
  `16945afa2cf227553da8f46c0bd720fcadd41fb8`, and the starting revision is its
  ancestor.
- The two authorized exception reports match exactly the 23 and 5 authorized
  Markdown href substitutions, respectively, and no other bytes changed.
- `git diff --check` passed.
- `frontend/node_modules/.bin/prettier` is available.
- The relocation report's repair list includes two additional, unauthorized
  historical lesson href substitutions in
  `harness/lessons/archive/lesson-Agent-T24-20261110-0740.md`; their exact
  before/after targets are in the stop evidence. This finding blocks all
  remaining migration checks and commit work under the dispatch instruction.

## What's uncertain

The authorized scope does not permit the two Agent-T24 lesson repairs. No
additional human authorization was supplied for them. The 34-fixture suite,
relocation-report verification, `--check`, token-cost test, exact index-manifest
scope gate, and requested manual navigation were not run in this continuation.
No archive-maintenance commit was made. Orchestrator should resolve the scope
conflict before further work; no Evaluator was dispatched.

SPEC CHANGE: none.
