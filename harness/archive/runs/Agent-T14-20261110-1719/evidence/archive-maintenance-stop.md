# Archive-maintenance continuation stop

## Boundary finding

Stopped before staging or committing after the authorized-link inspection found
two additional changed historical hrefs outside the explicitly authorized set.
The prior relocation report is
`harness/runs/Agent-T14-20261110-1641/evidence/archive-relocation.json`; its
`repairs` list contains 147 entries. The two unapproved entries are in the
archived lesson:

- `harness/lessons/archive/lesson-Agent-T24-20261110-0740.md`:
  `../../runs/archive/runs/Agent-T24-20261110-0740/evaluator-verdict-2.md`
  → `../runs/Agent-T24-20261110-0740/evaluator-verdict-2.md`
- `harness/lessons/archive/lesson-Agent-T24-20261110-0740.md`:
  `../../runs/archive/runs/Agent-T24-20261110-0740/evaluator-verdict-1.md`
  → `../runs/Agent-T24-20261110-0740/evaluator-verdict-1.md`

These are historic lesson href changes. Neither target appears in the supplied
authorization, which permits exactly 23 href substitutions in
`harness/runs/archive/exception-20261110-0722.md` and 5 in
`harness/runs/archive/exception-20261110-1526.md`. The relocation report also
contains the separately authorized six ticket-reference repairs and the four
Compliance `Run`-cell repairs. No authority was identified for the two
Agent-T24 lesson repairs. No content was restored or otherwise changed.

## Checks performed before stopping

- Branch is `ticket/Agent-T14`; starting/current HEAD is
  `16945afa2cf227553da8f46c0bd720fcadd41fb8`; ancestry check from that starting
  revision succeeded.
- Independently compared the two authorized exception reports with `HEAD`,
  transforming Markdown href destinations only. They match exactly 23/23 and
  5/5 specified substitutions, with all other bytes unchanged.
- `git diff --check` passed.
- Confirmed `frontend/node_modules/.bin/prettier` is available.
- Existing dirty state included archive move paths, the Agent-T14 plan lifecycle
  update and Compliance `Run`-cell changes, current run files, and pre-existing
  prior-run evidence. No files were staged.

## Not performed

Stopped immediately after identifying the unapproved historic lesson changes.
Did not run the requested relocation/token-cost gates, exact index-manifest
scope gate, manual landing-page navigation, formatting, staging, or a commit.
The existing migration was not rerun or altered, and no active run evidence was
staged.
