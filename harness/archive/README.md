# Archived runs and audits

Resolve an original run-folder basename through the appropriate partition index; historical IDs, timestamps, outcomes, evidence, and exact lesson associations are retained.

- [One-off ticket runs](runs/README.md) — 128 runs.
- [Compliance audits](audits/README.md) — 8 audits.
- [Archived lessons](lessons/README.md) — 64 lesson files.

Counts reflect records currently present on disk; existing historical index entries remain preserved.

## Historical retention and follow-up dispositions

The latest maintenance archived the complete Dev-T2 0728 -> 0817 -> 2133 run chain after the owner explicitly accepted the historical implementation and classified screenshot-framing feedback as nonblocking. The latest run now has a dated acceptance reconciliation, verified historical closeout and merge evidence, and terminal done metrics. Earlier observations, verdicts and pause/failure history remain preserved; no Evaluator pass was invented or acceptance backdated. See the [run dispositions](runs/README.md#dev-t2-acceptance-reconciliation-and-archival-2026-11-16) and [lesson linkage](lessons/README.md#dev-t2-acceptance-reconciliation-and-archival-2026-11-16).

The 2026-11-20 maintenance reviewed all active lesson and run candidates, archived 12 settled lessons, and archived the eligible Feature-T13, Feature-T14, Feature-T16, and Feature-T17 runs. The complete Feature-T15 1000 -> 1239 -> 1250 history remains active because `Feature-T15-20261119-1239` has no required role-authored `handoff-1.md`; its diagnostic return is not a handoff, so the linked chain has an incomplete artifact set despite the later done run. The Feature-T8 1057 -> 0921 history remains active because the latest log records out-of-order and unbulleted operational events; its appended integrity notes disclose but do not resolve the historical chronology ambiguity. Both Feature-T8 lessons are settled and archived, but the run chain is retained intact. See the [run dispositions](runs/README.md#repository-wide-ticket-run-archival-2026-11-20) and [lesson dispositions](lessons/README.md#repository-wide-harness-lesson-archival-2026-11-20).

Follow-up review of the original Feature-T8 logs found that their integrity notes preserve the exact event timestamps, results, and commit SHAs and explicitly identify the out-of-order textual entries. The timestamped chronology is therefore recoverable without changing any historical event or outcome; only a relative ticket-link target was repaired for the archive move. The complete 1057 -> 0921 chain is archived together. The Feature-T15 chain remains active: its 1239 leg explicitly records that the requested role-authored handoff and evaluation were not produced, and the diagnostic return does not replace them. The 1250 evaluation validates the cumulative deliverable but does not backfill the missing historical handoff. See the [follow-up run disposition](runs/README.md#feature-t8-linked-chain-archival-follow-up-2026-11-20).

The previously listed `Bug-T9-provisional-evidence-20261112-1039` folder is absent from the current active inventory. It was not moved, deleted, or recreated by this maintenance.

The Feature-T15 retention statement above is superseded by a later 2026-11-20 follow-up. Its 1000 -> 1239 -> 1250 chain is now archived under the documented failed-dispatch exception: the missing 1239 handoff and evaluation remain explicitly absent, the diagnostic return is preserved as such, and the later 1250 Evaluator independently passed the cumulative deliverable and closed the ticket `done`. No run outcome or historical event was rewritten. See the [Feature-T15 follow-up run disposition](runs/README.md#feature-t15-linked-chain-archival-follow-up-2026-11-20).

The 2026-11-18 maintenance archived the standalone [Feature-T12 run](runs/README.md#feature-t12-archival-2026-11-18) and its settled [lesson](lessons/README.md#feature-t12-lesson-archival-2026-11-18). The final evaluation passed, closeout and merge evidence are complete, the ticket is indexed done and stored under `harness/tickets/done/`, and all three lesson proposals were verified against their current owners.

The 2026-11-21 review archived the three settled Feature-T9, Feature-T18, and Feature-T19 lessons and the eligible standalone Feature-T9 and Feature-T19 runs. The [Feature-T18 run](runs/Feature-T18-20261121-1026/run.log) remained active at that review: its log records a commit missing the required repository co-author trailer but no owner disposition before the done closeout. See the [lesson dispositions](lessons/README.md#feature-t9-feature-t18-and-feature-t19-lesson-archival-2026-11-21) and [run index](runs/README.md#feature-t9-and-feature-t19-standalone-run-archival-2026-11-21).

Later on 2026-11-21, the owner accepted the historical missing-trailer omission without rewriting Git history, and the Feature-T18 run was archived. See the [follow-up disposition](runs/README.md#feature-t18-standalone-run-archival-follow-up-2026-11-21).

The 2026-11-23 review archived all ten settled active lessons and all ten eligible active ticket runs. Complete Dev-T6 (2232 -> 0833 -> 0844), Dev-T9 (1925 -> 2230), and Dev-T10 (1450 -> 1601) histories are preserved; the linked blocking Dev-T11 child run is archived separately with the Dev-T10 history. The Dev-T6 and Dev-T7 terminal records preserve explicit human acceptance with specified observations unverified; no Evaluator pass was inferred. The Dev-T9 owner disposition and Dev-T10 gate repair are recorded without changing historical outcomes. See the [run dispositions](runs/README.md#repository-wide-active-run-archival-2026-11-23) and [lesson dispositions](lessons/README.md#repository-wide-active-lesson-archival-2026-11-23).
