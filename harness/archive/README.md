# Archived runs and audits

Resolve an original run-folder basename through the appropriate partition index; historical IDs, timestamps, outcomes, evidence, and exact lesson associations are retained.

- [One-off ticket runs](runs/README.md) — 78 runs.
- [Compliance audits](audits/README.md) — 8 audits.
- [Archived lessons](lessons/README.md) — 25 lesson files.

Counts reflect records currently present on disk; existing historical index entries remain preserved.

## Retained active records

The latest maintenance archived 11 settled lessons and seven eligible runs. The following 14 run/evidence folders remain active under the Archiver eligibility rules; a completed ticket does not supply missing learning coverage or reconcile historical acceptance records.

| Retained records | Reason |
| --- | --- |
| [Bug-T9-20261112-0926](../runs/Bug-T9-20261112-0926/), [Bug-T9-20261112-1039](../runs/Bug-T9-20261112-1039/), [Bug-T9-20261112-1059](../runs/Bug-T9-20261112-1059/) | The settled [Bug-T9 lesson](lessons/lesson-Bug-T9-20261112-1059.md) explicitly analyzes 1039 and 1059, but does not establish Learner coverage of 0926. Keep the complete chain together. |
| [Bug-T9-provisional-evidence-20261112-1039](../runs/Bug-T9-provisional-evidence-20261112-1039/) | Provisional evidence has no run log, metrics, or independently established run closeout; its relationship to the retained Bug-T9 chain is not sufficient to establish archive eligibility. |
| [Dev-T1-20261111-2218](../runs/Dev-T1-20261111-2218/), [Dev-T1-20261111-2221](../runs/Dev-T1-20261111-2221/), [Dev-T1-20261111-2241](../runs/Dev-T1-20261111-2241/) | The settled [Dev-T1 lesson](lessons/lesson-Dev-T1-20261111-2241.md) cites only the final run; explicit analysis of 2218 and 2221 is not established. Keep the complete chain together. |
| [Dev-T2-20261112-0728](../runs/Dev-T2-20261112-0728/), [Dev-T2-20261112-0817](../runs/Dev-T2-20261112-0817/), [Dev-T2-20261112-2133](../runs/Dev-T2-20261112-2133/) | The latest run remains `awaiting-human` with a nonterminal end. Its human record contains an `Update needed` screenshot disposition conflicting with overall `Ok`, without a later durable reconciliation or done run closeout. The [settled lesson](lessons/lesson-Dev-T2-20261112-2133.md) identifies this gap; later ticket/plan completion does not resolve it. Keep the complete chain together. |
| [Dev-T3-20261113-1606](../runs/Dev-T3-20261113-1606/), [Dev-T3-20261113-1612](../runs/Dev-T3-20261113-1612/), [Dev-T3-20261113-2252](../runs/Dev-T3-20261113-2252/), [Dev-T3-20261114-0933](../runs/Dev-T3-20261114-0933/) | The settled [Dev-T3 lesson](lessons/lesson-Dev-T3-20261114-0933.md) analyzes the final run's evaluations, but does not establish explicit analysis of the three earlier legs. Keep the complete chain together. |
