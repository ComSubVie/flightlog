# Complete historical link-change verification

## Baseline and comparison method

Compared each of the 535 files in the four moved roots against its exact blob from `HEAD` (`16945afa2cf227553da8f46c0bd720fcadd41fb8`), first requiring its SHA-256 to equal the prior run's `archive-before-inventory.json` and the relocation report's `before` inventory. Applied to each source file only the old/new href substitutions enumerated for that `source_document` in the relocation report, one occurrence at a time, and compared the resulting bytes with the current destination file. All 535 files matched exactly. For every other document listed in the relocation report, compared its `HEAD` bytes with the current document after only its enumerated href substitutions. The two exception reports and Agent-T24 lesson match exactly their authorized target substitutions. The plan matches its four authorized Compliance `Run` href changes plus the separately attributed Agent-T14 `Status` cell transition from `awaiting-human` to `in-progress`. In total, all 538 changed/moved files matched the baseline plus only the listed repairs and single lifecycle-cell change; no other byte or link difference was found.

The first broad comparison attempt omitted the already-recorded Orchestrator-owned Agent-T14 lifecycle cell and consequently rejected the plan file. Reviewing `git diff -- harness/plan.md` showed only that one `Status` cell in addition to the four authorized `Run` href changes. The corrected comparison explicitly allowed that one exact lifecycle-cell transition and passed; the four non-Status cell changes remain exactly ticket-authorized.

## Exact repair-set reconciliation

The relocation report contains 147 distinct repair entries. Independently compared each exceptional repair tuple and occurrence count with its authority:

- 107 ordinary relative-link repairs are stale solely because one of the four ticket-authorized archive roots moved; these are within the ticket's general requirement to update relative links made stale by relocation.
- Six ticket href repairs exactly match the six per-document targets in [`../../Agent-T14-20261110-1618/evidence/owner-authorization.md`](../../Agent-T14-20261110-1618/evidence/owner-authorization.md).
- Four `harness/plan.md` repairs exactly match the four Compliance rows' `Run` targets in [`../Agent-T14-20261110-1641/human-acceptance.md`](../Agent-T14-20261110-1641/human-acceptance.md) and the committed ticket amendment.
- Twenty-eight href occurrences in the two exception reports exactly match the old/new targets and multiplicities in [`../Agent-T14-20261110-1719/evidence/owner-authorized-exception-link-repairs.md`](../Agent-T14-20261110-1719/evidence/owner-authorized-exception-link-repairs.md): 23 in `exception-20261110-0722.md` and 5 in `exception-20261110-1526.md`.
- Two Agent-T24 lesson hrefs exactly match the latest authorization in [`owner-authorized-agent-t24-repairs.md`](owner-authorized-agent-t24-repairs.md): one each for the evaluator-verdict-2 and evaluator-verdict-1 targets.

The category totals are exactly 147 (107 + 6 + 4 + 28 + 2). The complete repair report is [`../../Agent-T14-20261110-1641/evidence/archive-relocation.json`](../../Agent-T14-20261110-1641/evidence/archive-relocation.json); its four move roots and eight exact index paths match the ticket and the prior manifest. No additional unapproved historical change was found.

## Scope and evidence

This verification did not change historical files, indexes, the plan, or the prior runs. It is an Orchestrator-produced independent comparison, not a substitute for the Implementor handoff, the migration tool's report verifier, required fixture/test gates, manual navigation, or independent evaluation.
