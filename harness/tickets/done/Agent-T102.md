# Agent-T102. Reconcile role-core word counts with recorded targets and the item 3 measurements

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": ["harness/token-usage-backlog.md"],
  "checks": [
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/commit-scope.java", "--self-test"]
    },
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/preflight.java", "--self-test"]
    },
    {
      "cwd": ".",
      "argv": [
        "wc",
        "-w",
        "harness/roles/orchestrator.md",
        "harness/roles/procedures/orchestrator/tool-run.md",
        "harness/roles/evaluator.md",
        "harness/roles/procedures/evaluator/tool-run.md",
        "harness/roles/implementor.md",
        "harness/roles/procedures/implementor/tool-run.md"
      ]
    }
  ]
}
```

## Intent

Item 3 of `harness/token-usage-backlog.md` records post-implementation `wc -w` measurements and targets for the Orchestrator, Evaluator, and Implementor cores and their core-plus-`tool-run.md` totals. The recorded values no longer match the current role files. Four target checks now fail: Orchestrator core plus `tool-run.md`, Evaluator core, Implementor core, and Implementor core plus `tool-run.md`. On 2026-12-28 the owner chose Option B: approve updated word targets and record fresh measurements, rather than tightening the role contracts.

### Source

Source: Run `Compliance-05-20261227-2157`, report `## Findings` entry 1, at revision `829183cac72eb224f8a3a73b18b4473b3fc90de5`: `harness/token-usage-backlog.md:27` and `harness/token-usage-backlog.md:40` record "Orchestrator core 6,703 and core plus `tool-run.md` 8,492 against targets of 7,200 and 8,500; Evaluator core 3,384 and core plus `tool-run.md` 3,737 against 3,400 and 4,000; Implementor core 3,377 and core plus `tool-run.md` 4,000 against 3,400 and 4,000". `harness/token-usage-backlog.md:60` says "The word counts in this note use `wc -w` on the working tree. Earlier measurements were collected on 2026-12-20; the item 3 values were refreshed on 2026-12-21." `wc -w` on the current tree returns `harness/roles/orchestrator.md` 6,752 with `harness/roles/procedures/orchestrator/tool-run.md` 1,877 (total 8,629); `harness/roles/evaluator.md` 3,483 with `harness/roles/procedures/evaluator/tool-run.md` 421 (total 3,904); `harness/roles/implementor.md` 3,588 with `harness/roles/procedures/implementor/tool-run.md` 691 (total 4,279). Commit `0eadb642` on 2026-12-25 changed `harness/roles/orchestrator.md`, `harness/roles/evaluator.md`, `harness/roles/implementor.md`, `harness/roles/procedures/evaluator/tool-run.md`, and `harness/roles/procedures/implementor/tool-run.md` after the item 3 update. `harness/roles/procedures/ticket-author/specialized-harness-and-process.md:27` requires measuring affected role contracts against the item 3 targets and updating item 3 instead of leaving a stale measurement.

## Scope and contract

- Competing statements: item 3 records 6,703 and 8,492 for Orchestrator, 3,384 and 3,737 for Evaluator, and 3,377 and 4,000 for Implementor against targets of 7,200 and 8,500, 3,400 and 4,000, and 3,400 and 4,000. At authoring HEAD `3f7dc70087372469860a59e914e2aaceb04079d2` on 2026-12-28, `wc -w` returned 6,752 for `harness/roles/orchestrator.md` and 1,928 for `harness/roles/procedures/orchestrator/tool-run.md` (total 8,680), 3,538 for `harness/roles/evaluator.md` and 433 for `harness/roles/procedures/evaluator/tool-run.md` (total 3,971), and 3,644 for `harness/roles/implementor.md` and 691 for `harness/roles/procedures/implementor/tool-run.md` (total 4,335). In the current working tree after pending lesson edits, the same measurements are Orchestrator core 6,917 and total 9,024, Evaluator core 3,538 and total 3,971, and Implementor core 3,644 and total 4,384. These are authoring-time snapshots only, not current acceptance facts; the Implementor must measure fresh at the ticket branch baseline before updating item 3.
- Owner decision recorded on 2026-12-28: Option B. Approve these updated targets: Orchestrator core 7,200 and core plus `tool-run.md` 9,100; Evaluator core 3,600 and core plus `tool-run.md` 4,000; Implementor core 3,700 and core plus `tool-run.md` 4,450.
- Do not tighten, edit, or move rules in the role cores or their `tool-run.md` procedures. Keep every role contract and procedure unchanged, and update only the item 3 measurements and targets in the two named rows of `harness/token-usage-backlog.md`.
- If the fresh ticket-branch baseline measurement exceeds any owner-approved target, stop for owner disposition instead of editing the role contracts or changing the approved targets. Record any difference between the fresh baseline and the authoring snapshots in the handoff and verdict.
- Update item 3 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` in `harness/token-usage-backlog.md` with the fresh `wc -w` measurements and the owner-approved targets above. Preserve the existing measurement history and the owner decision that the Archiver, Learner, and Lightweight contracts stay unsplit. Keep unrelated rows and sections unchanged.
- Prerequisites: None; the owner decision and exact approved target values are recorded above.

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

- `harness/token-usage-backlog.md`

Every path is an exact declarable path in `harness/gates/commit-scope.java`; no gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None; this ticket changes only the tracking note in `harness/token-usage-backlog.md` and has no application behavior change.

Standard project checks:

- Documentation-only change: no backend or frontend application build or test applies. The role contracts and procedures stay unchanged.
- Harness checks: from the repository root, run `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test`; each must exit 0. These commands are in the execution profile `checks`, which also retains `wc -w` output.
- Measurement check: run `wc -w` on `harness/roles/orchestrator.md`, `harness/roles/procedures/orchestrator/tool-run.md`, `harness/roles/evaluator.md`, `harness/roles/procedures/evaluator/tool-run.md`, `harness/roles/implementor.md`, and `harness/roles/procedures/implementor/tool-run.md`. Compare the six values and three totals with the approved targets and with both item 3 rows in `harness/token-usage-backlog.md`. Confirm the final values match the measurements recorded in item 3, every approved target is met, and unrelated backlog rows and sections are unchanged. Record any difference between the fresh branch-baseline values and the authoring snapshots.
- Confirm the implementation commit changes only `harness/token-usage-backlog.md` using pinned commit endpoints: `git diff --name-only <baseline>..<implementation-commit>`; do not use the bare worktree `git diff --name-only`.
- Markdown change: confirm the repository-local `frontend/node_modules/.bin/prettier` is available. The tool-managed check runs one automatic formatting command per check attempt: `format-markdown` in write mode for an uncommitted Markdown change before the commit, or `format-markdown-check` in read-only mode on a committed tree. Require the applicable formatting log from each check attempt to exit 0 and do not require both logs in one attempt. Run `git diff --check` and `git diff --cached --check`; both must pass.

## One-time manual verification

None. The owner decision is recorded in this ticket, and the measurement and diff checks are agent-performed.

## Acceptance criteria

- The owner decision Option B and its exact approved targets are recorded in this ticket: Orchestrator core 7,200 and total 9,100; Evaluator core 3,600 and total 4,000; Implementor core 3,700 and total 4,450.
- The Implementor measures fresh at the ticket branch baseline and records any difference from the authoring snapshots. Final `wc -w` values for the three cores and their `tool-run.md` procedures match the values recorded in both item 3 backlog rows, and every approved target is met.
- All role cores, procedures, rules, and other backlog rows remain unchanged. Only `harness/token-usage-backlog.md` changes, the gate self-tests and Markdown checks pass, and behavior outside the declared scope remains unchanged.

## Optional: Specification changes

None.
