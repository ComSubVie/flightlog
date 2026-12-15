# Conditional Contract Split Applicability

Place each rule in a contract split by every situation where it applies, and check "verbatim" inventory claims with a byte comparison.

## What Happened

In FlightLog Agent-T70 (run `Agent-T70-20261214-1547`), Evaluator pass 1 found rules in procedures that did not load in every situation where the rules apply. The human-decline rule for an unresolved pause was only in `recovery.md`, while an ordinary `awaiting-human` pause loads `human-acceptance.md` (finding N2). The rule that approval is never inferred from successful checks was only in `tool-run.md`, so manual and audit runs missed it (I found it in core line 117 after the fix; evidence in `harness/runs/Agent-T70-20261214-1547/evaluation-1.md`, finding N3). The SPEC change check was only in `manual-run.md`, although the runner does not perform it for tool-managed runs (finding N4). Commit `8fb659d67a61edd75d216f515635953d81d77fc3` moved each rule to its mandatory location.

In the same run, Evaluator pass 2 found that a rule-inventory row marked "moved verbatim" did not match its destination byte for byte: baseline line 208 gained a bold label in `harness/roles/procedures/orchestrator/gate-exceptions.md` (advisory A1 in `harness/runs/Agent-T70-20261214-1547/evaluation-2.md`). A scripted exact-line check found this after two manual reviews missed it. The rule inventory was corrected to "reworded" with the reason.

In FlightLog ticket Agent-T72 (run `Agent-T72-20261215-103010`), the core's `## Compliance audit batches` section moved into `harness/roles/procedures/orchestrator/audit.md`, which already contained related batch rules. The implementation merged each moved sentence into an existing owning paragraph or recorded it as already covered in `harness/runs/Agent-T72-20261215-103010/rule-inventory.md` instead of pasting the whole section and duplicating obligations. The independent Evaluator pass 1 accepted the change in `harness/runs/Agent-T72-20261215-103010/evaluation-1.md`.

In FlightLog ticket Agent-T81 (runs `Agent-T81-20261215-161111` and continuation `Agent-T81-20261215-1629`), Evaluator pass 1 finding 1 found that generic API requirement-design rules moved to `harness/roles/procedures/ticket-author/specialized-api-and-generated.md` had no matching load trigger, while the rule inventory paraphrased the trigger as "API, generated artifacts, response matrices, or generated schemas". Continuation commit `7b4dba7c8ed5c0c177dbd4d114939794937991f7` moved the four generic sentences to the mandatory core and updated inventory row 31 to quote the exact `API response matrices` trigger. Evaluator pass 1 accepted the fix in `harness/runs/Agent-T81-20261215-1629/evaluation-1.md`. Both runs also verified structural heading lines and split-row fragments by sentence-level scans, since byte comparison covers only `moved verbatim` rows.

## Takeaway

Before choosing a procedure file, list every lane, run state and trigger in which a rule applies, and confirm the selector loads its destination in every one of those situations. If no single conditional procedure covers them all, keep the rule in the mandatory core. Do not rely on a recovery-only or lane-only file for a shared rule.

Before marking an inventory line "moved verbatim" or "kept verbatim", compare the baseline and destination text exactly. Mark any difference "reworded" and state why the meaning stayed the same. When a moved section joins a procedure that already contains related rules, reconcile each sentence with the existing obligations, add only missing clauses, and record the destination, load situation, and disposition in the rule inventory so each rule appears once in every independently loaded procedure. Quote or name the exact procedure-table trigger in each inventory trigger cell, not a broader paraphrase, so rules without a matching trigger stay visible. For `split` rows and heading-only lines, check every moved fragment at sentence level and record each destination, because byte comparison cannot cover them.

## History

- 2026-12-14 (FlightLog/Agent-T70, run `Agent-T70-20261214-1547`, Evaluator pass 1 findings N2-N4 and pass 2 advisory A1): initial.
- 2026-12-15 (FlightLog/Agent-T72, run `Agent-T72-20261215-103010`, Implementor and Evaluator pass 1): added moved-section reconciliation guidance.
- 2026-12-15 (FlightLog/Agent-T81, runs `Agent-T81-20261215-161111` and `Agent-T81-20261215-1629`, Evaluator pass 1 finding 1, Implementor continuation, Evaluator continuation pass 1): added exact-trigger inventory cells and sentence-level split-row guidance.
