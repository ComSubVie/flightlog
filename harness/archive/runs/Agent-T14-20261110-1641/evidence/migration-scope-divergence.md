# Agent-T14 migration scope divergence

## Finding

The already-executed relocation worktree changes two historical archive exception records that are outside the four authorized move roots. The records are `harness/runs/archive/exception-20261110-0722.md` and `harness/runs/archive/exception-20261110-1526.md`. Comparing each working-tree Markdown link target with `HEAD` showed 23 changed href occurrences in the first record and 5 in the second, 28 total. None is one of the six owner-authorized ticket-link href repairs or the four authorized Compliance `Run` cell href repairs. The changes are historical archive-record edits beyond the explicit owner limit, so implementation and archive-maintenance work stopped here. No attempt was made to restore, reset, clean, or otherwise alter the migration state.

## Exact changed targets

The 23 href occurrences in `harness/runs/archive/exception-20261110-0722.md` change:

- `../../lessons/archive/lesson-Agent-T10-20261109-2035.md` to `../../archive/lessons/lesson-Agent-T10-20261109-2035.md`
- `../../lessons/archive/lesson-Agent-T10-20261109-2053.md` to `../../archive/lessons/lesson-Agent-T10-20261109-2053.md`
- `../../lessons/archive/lesson-Agent-T11-20261109-2202.md` to `../../archive/lessons/lesson-Agent-T11-20261109-2202.md`
- `../../lessons/archive/lesson-Agent-T11-20261109-2207.md` to `../../archive/lessons/lesson-Agent-T11-20261109-2207.md`
- `../../lessons/archive/lesson-Agent-T12-20261109-1731.md` to `../../archive/lessons/lesson-Agent-T12-20261109-1731.md`
- `../../lessons/archive/lesson-Agent-T13-20261109-2030.md` to `../../archive/lessons/lesson-Agent-T13-20261109-2030.md`
- `../../lessons/archive/lesson-Agent-T17-20261109-1646.md` to `../../archive/lessons/lesson-Agent-T17-20261109-1646.md`
- `../../lessons/archive/lesson-Agent-T17-20261109-1721.md` to `../../archive/lessons/lesson-Agent-T17-20261109-1721.md`
- `../../lessons/archive/lesson-Agent-T18-20261109-1631.md` to `../../archive/lessons/lesson-Agent-T18-20261109-1631.md`
- `../../lessons/archive/lesson-Agent-T19-20261109-2124.md` to `../../archive/lessons/lesson-Agent-T19-20261109-2124.md`
- `../../lessons/archive/lesson-Agent-T19-20261109-2129.md` to `../../archive/lessons/lesson-Agent-T19-20261109-2129.md`
- `../../lessons/archive/lesson-Agent-T19-20261109-2137.md` to `../../archive/lessons/lesson-Agent-T19-20261109-2137.md`
- `../../lessons/archive/lesson-Agent-T19-20261109-2145.md` to `../../archive/lessons/lesson-Agent-T19-20261109-2145.md`
- `../../lessons/archive/lesson-Agent-T20-20261109-2106.md` to `../../archive/lessons/lesson-Agent-T20-20261109-2106.md`
- `../../lessons/archive/lesson-Agent-T20-20261109-2113.md` to `../../archive/lessons/lesson-Agent-T20-20261109-2113.md`
- `../../lessons/archive/lesson-Agent-T21-20261109-2120.md` to `../../archive/lessons/lesson-Agent-T21-20261109-2120.md`
- `../../lessons/archive/lesson-Agent-T22-20261109-2154.md` to `../../archive/lessons/lesson-Agent-T22-20261109-2154.md`
- `../../lessons/archive/lesson-Agent-T6-20261109-1231.md` to `../../archive/lessons/lesson-Agent-T6-20261109-1231.md`
- `../../lessons/archive/lesson-Agent-T7-20261109-1408.md` to `../../archive/lessons/lesson-Agent-T7-20261109-1408.md`
- `../../lessons/archive/lesson-Agent-T9-20261109-1743.md` to `../../archive/lessons/lesson-Agent-T9-20261109-1743.md`
- `../../lessons/archive/lesson-Agent-T9-20261109-1748.md` to `../../archive/lessons/lesson-Agent-T9-20261109-1748.md`
- `../../lessons/archive/lesson-Bug-T7-20261109-0931.md` to `../../archive/lessons/lesson-Bug-T7-20261109-0931.md`
- `../../lessons/archive/lesson-Bug-T8-20261109-0958.md` to `../../archive/lessons/lesson-Bug-T8-20261109-0958.md`

In `harness/runs/archive/exception-20261110-1526.md`, the 5 href occurrences change:

- `../../lessons/archive/lesson-Agent-T25-20261110-0938.md` to `../../archive/lessons/lesson-Agent-T25-20261110-0938.md` (2 occurrences)
- `../../lessons/archive/lesson-Agent-T30-20261110-1320.md` to `../../archive/lessons/lesson-Agent-T30-20261110-1320.md` (2 occurrences)
- `runs/Agent-T30-20261110-1320/human-acceptance.md` to `../../archive/runs/Agent-T30-20261110-1320/human-acceptance.md` (1 occurrence)

## Verification provenance and boundary

The comparison used a read-only Python Markdown-link-target extraction against `git show HEAD:<path>` and each worktree file. It reported 23/23 changed link targets for `exception-20261110-0722.md` and 5/5 for `exception-20261110-1526.md`; both files retain the same number of links. The relocation report `evidence/archive-relocation.json` records 147 total planned repairs, and the pre-relocation review is `evidence/archive-relocation-review.txt`. Those records do not authorize exceeding the owner restriction on edits to historical archive records.

The worktree remains uncommitted at `16945afa2cf227553da8f46c0bd720fcadd41fb8` on `ticket/Agent-T14`; no archive-maintenance or new implementation commit was made. No manual landing-page navigation was performed and no Evaluator was dispatched. Earlier run `Agent-T14-20261110-1618` and the already-recorded stopped state were not altered.
