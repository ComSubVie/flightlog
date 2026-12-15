# Conditional Contract Split Applicability

Place each rule in a contract split by every situation where it applies, and check "verbatim" inventory claims with a byte comparison.

## What Happened

In FlightLog Agent-T70 (run `Agent-T70-20261214-1547`), Evaluator pass 1 found rules in procedures that did not load in every situation where the rules apply. The human-decline rule for an unresolved pause was only in `recovery.md`, while an ordinary `awaiting-human` pause loads `human-acceptance.md` (finding N2). The rule that approval is never inferred from successful checks was only in `tool-run.md`, so manual and audit runs missed it (I found it in core line 117 after the fix; evidence in `harness/runs/Agent-T70-20261214-1547/evaluation-1.md`, finding N3). The SPEC change check was only in `manual-run.md`, although the runner does not perform it for tool-managed runs (finding N4). Commit `8fb659d67a61edd75d216f515635953d81d77fc3` moved each rule to its mandatory location.

In the same run, Evaluator pass 2 found that a rule-inventory row marked "moved verbatim" did not match its destination byte for byte: baseline line 208 gained a bold label in `harness/roles/procedures/orchestrator/gate-exceptions.md` (advisory A1 in `harness/runs/Agent-T70-20261214-1547/evaluation-2.md`). A scripted exact-line check found this after two manual reviews missed it. The rule inventory was corrected to "reworded" with the reason.

In FlightLog ticket Agent-T72 (run `Agent-T72-20261215-103010`), the core's `## Compliance audit batches` section moved into `harness/roles/procedures/orchestrator/audit.md`, which already contained related batch rules. The implementation merged each moved sentence into an existing owning paragraph or recorded it as already covered in `harness/runs/Agent-T72-20261215-103010/rule-inventory.md` instead of pasting the whole section and duplicating obligations. The independent Evaluator pass 1 accepted the change in `harness/runs/Agent-T72-20261215-103010/evaluation-1.md`.

## Takeaway

Before choosing a procedure file, list every lane, run state and trigger in which a rule applies, and confirm the selector loads its destination in every one of those situations. If no single conditional procedure covers them all, keep the rule in the mandatory core. Do not rely on a recovery-only or lane-only file for a shared rule.

Before marking an inventory line "moved verbatim" or "kept verbatim", compare the baseline and destination text exactly. Mark any difference "reworded" and state why the meaning stayed the same. When a moved section joins a procedure that already contains related rules, reconcile each sentence with the existing obligations, add only missing clauses, and record the destination, load situation, and disposition in the rule inventory so each rule appears once in every independently loaded procedure.

## History

- 2026-12-14 (FlightLog/Agent-T70, run `Agent-T70-20261214-1547`, Evaluator pass 1 findings N2-N4 and pass 2 advisory A1): initial.
- 2026-12-15 (FlightLog/Agent-T72, run `Agent-T72-20261215-103010`, Implementor and Evaluator pass 1): added moved-section reconciliation guidance.
