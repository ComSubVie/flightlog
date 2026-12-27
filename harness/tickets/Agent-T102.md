# Agent-T102. Reconcile role-core word counts with recorded targets and the item 3 measurements

Draft from Compliance-05-20261227-2157: needs Ticket Author refinement before implementation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/roles/orchestrator.md",
    "harness/roles/evaluator.md",
    "harness/roles/implementor.md",
    "harness/roles/procedures/orchestrator/tool-run.md",
    "harness/roles/procedures/evaluator/tool-run.md",
    "harness/roles/procedures/implementor/tool-run.md",
    "harness/token-usage-backlog.md"
  ],
  "checks": [
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/commit-scope.java", "--self-test"]
    },
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/preflight.java", "--self-test"]
    }
  ]
}
```

## Intent

Item 3 of `harness/token-usage-backlog.md` records post-implementation `wc -w` measurements and targets for the Orchestrator, Evaluator, and Implementor cores and their core-plus-`tool-run.md` totals. The recorded values no longer match the current role files. Three target checks now fail: Orchestrator core plus `tool-run.md`, Evaluator core, and Implementor core and core plus `tool-run.md`. This ticket records the competing statements and the decision the owner must make before implementation.

### Source

Source: Run `Compliance-05-20261227-2157`, report `## Findings` entry 1, at revision `829183cac72eb224f8a3a73b18b4473b3fc90de5`: `harness/token-usage-backlog.md:27` and `harness/token-usage-backlog.md:40` record "Orchestrator core 6,703 and core plus `tool-run.md` 8,492 against targets of 7,200 and 8,500; Evaluator core 3,384 and core plus `tool-run.md` 3,737 against 3,400 and 4,000; Implementor core 3,377 and core plus `tool-run.md` 4,000 against 3,400 and 4,000". `harness/token-usage-backlog.md:60` says "The word counts in this note use `wc -w` on the working tree. Earlier measurements were collected on 2026-12-20; the item 3 values were refreshed on 2026-12-21." `wc -w` on the current tree returns `harness/roles/orchestrator.md` 6,752 with `harness/roles/procedures/orchestrator/tool-run.md` 1,877 (total 8,629); `harness/roles/evaluator.md` 3,483 with `harness/roles/procedures/evaluator/tool-run.md` 421 (total 3,904); `harness/roles/implementor.md` 3,588 with `harness/roles/procedures/implementor/tool-run.md` 691 (total 4,279). Commit `0eadb642` on 2026-12-25 changed `harness/roles/orchestrator.md`, `harness/roles/evaluator.md`, `harness/roles/implementor.md`, `harness/roles/procedures/evaluator/tool-run.md`, and `harness/roles/procedures/implementor/tool-run.md` after the item 3 update. `harness/roles/procedures/ticket-author/specialized-harness-and-process.md:27` requires measuring affected role contracts against the item 3 targets and updating item 3 instead of leaving a stale measurement.

## Scope and contract

- Competing statements: item 3 records 6,703 and 8,492 for Orchestrator, 3,384 and 3,737 for Evaluator, and 3,377 and 4,000 for Implementor against targets of 7,200 and 8,500, 3,400 and 4,000, and 3,400 and 4,000. The current `wc -w` values are 6,752 and 8,629, 3,483 and 3,904, and 3,588 and 4,279. The Orchestrator core-plus-`tool-run.md` total, the Evaluator core, the Implementor core, and the Implementor core-plus-`tool-run.md` total exceed their recorded targets.
- Required owner decision: choose either meaning-preserving tightening of the role contracts to meet the recorded targets, or an owner-approved change to the recorded word targets. Do not prescribe or implement an answer before the owner records the choice in this ticket.
- If the owner chooses tightening, keep every rule's meaning. Do not drop, weaken, or move a shared rule to a procedure to meet a target. Confirm the core and every selected procedure still agree, and keep every affected paragraph opening, quoted phrase, limiting word, and verification step.
- After the chosen repair, update item 3 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` in `harness/token-usage-backlog.md` with fresh `wc -w` measurements. Preserve the existing measurement history and the owner decision that the Archiver, Learner, and Lightweight contracts stay unsplit. Keep unrelated rows and sections unchanged.
- Do not change the target values without the recorded owner decision.
- Prerequisites: The owner decision between tightening to the recorded targets and approving new word targets.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T102.md`
- `harness/tickets/done/Agent-T102.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/roles/orchestrator.md`
- `harness/roles/evaluator.md`
- `harness/roles/implementor.md`
- `harness/roles/procedures/orchestrator/tool-run.md`
- `harness/roles/procedures/evaluator/tool-run.md`
- `harness/roles/procedures/implementor/tool-run.md`
- `harness/token-usage-backlog.md`

Every path is an exact declarable path in `harness/gates/commit-scope.java`; no gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None; this ticket changes role-contract documentation and a tracking note only, with no application behavior change.

Standard project checks:

- Documentation-only or harness-only change: no backend or frontend application build or test applies.
- Harness change: from the repository root, run `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test`; each must exit 0.
- Measurement check: run `wc -w` on `harness/roles/orchestrator.md`, `harness/roles/procedures/orchestrator/tool-run.md`, `harness/roles/evaluator.md`, `harness/roles/procedures/evaluator/tool-run.md`, `harness/roles/implementor.md`, and `harness/roles/procedures/implementor/tool-run.md`. Compare the six values and three totals with the recorded targets and with both item 3 rows in `harness/token-usage-backlog.md`. Confirm the final values match the recorded measurements, every target is met or the owner-approved target change is recorded, and unrelated backlog rows and sections are unchanged.
- Rule review if tightening is chosen: compare each changed paragraph with the baseline for removed or reworded limiting words such as `explicitly`, `exactly`, `only`, `before`, `until`, and `still`, every verification step, every quoted phrase, and every paragraph opening named in the ticket.
- Before committing Markdown, confirm `frontend/node_modules/.bin/prettier` is available, run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check` and `git diff --cached --check`.

## One-time manual verification

None. The owner decision is recorded in this ticket, and the measurement and diff checks are agent-performed.

## Acceptance criteria

- The owner decision between tightening to the recorded targets and approving new word targets is recorded in this ticket before implementation starts.
- `wc -w` values for the three cores and their `tool-run.md` procedures match the recorded item 3 values in both backlog rows, and every recorded target check is met or covered by the recorded owner-approved target change.
- No rule is dropped, weakened, or moved to a procedure to meet a target, and each core and its selected procedures agree.
- Only the declared paths change, the gate self-tests and Markdown checks pass, and behavior outside the declared scope remains unchanged.

## Optional: Specification changes

None.
