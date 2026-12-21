# Agent-T93. Update Orchestrator tool-managed run inputs and run-log procedures

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/roles/orchestrator.md",
    "harness/roles/procedures/orchestrator/tool-run.md",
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

Nine pending lesson proposal sets describe gaps and repeated failures in the Orchestrator's tool-managed run procedure and in the Orchestrator core's run-log rules. The four run-local allowances-file proposals from `Agent-T88` Proposal 1, `Bug-T22` Proposal 1, `Dev-T42` Proposal 1, and `Dev-T45` Proposal 1 overlap. The two run-log append-at-end proposals from `Dev-T42` Proposal 2 and `Dev-T46` Proposal 1 overlap. The two bounded chronological-order repair proposals from `Dev-T46` Proposal 2 and `Dev-T43` Proposal 2 are distinct requirements for their respective files. The remaining proposals add the initial preflight logging correction bullet from `Bug-T23` Proposal 1, the learning-topic closeout log-order and no-duplicate `check-topics` bullet rule from `Agent-T90` Proposal 1, and the missing Markdown bullet prefix repair from `Agent-T92` Proposal 1.

This ticket implements and reconciles those pending proposals in `harness/roles/procedures/orchestrator/tool-run.md` and `harness/roles/orchestrator.md`. The current `wc -w` authoring baseline is 7,192 words for `harness/roles/orchestrator.md` and 1,201 words for `harness/roles/procedures/orchestrator/tool-run.md`, with core plus `tool-run.md` at 8,393 words. The recorded targets in item 3 of [the token-usage backlog](../../token-usage-backlog.md) are 7,200 words for the Orchestrator core and 8,500 words for core plus `tool-run.md`. The additions need meaning-preserving tightening in the affected role files to stay within those recorded targets, and item 3 needs post-implementation measurements. The target values must not change without owner approval.

Affected roles and surfaces: the full-lane Orchestrator core `harness/roles/orchestrator.md`, the selected `harness/roles/procedures/orchestrator/tool-run.md` procedure, and item 3 of `harness/token-usage-backlog.md`. The manual-run procedure, gate-exceptions procedure, runner, commit-scope gate, preflight gate, wrappers, checks, templates, lightweight contract, other procedures, application code, API contracts, generated files, dependencies, and other tickets remain unchanged. No report source exists for this ticket.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket with `changeClass: standard`. Change only the three exact implementation paths in the execution profile. Do not change any other file during implementation. Do not create a new role, procedure, template, script, or test file. Do not add a dependency, network service, watcher, or launcher. Do not change backend or frontend application behavior, API contracts, generated contracts or types, or other tickets.
- Complete the already-split contract rule: the Orchestrator contract is already split into the mandatory core `harness/roles/orchestrator.md` and selected conditional procedures. The only selected Orchestrator procedure path whose rules this ticket changes is `harness/roles/procedures/orchestrator/tool-run.md`, whose exact selector trigger is "The current run is a tool-managed full-lane run with an explicit execution profile; for an owner-authorized manual recovery, only the preserved stopped run stays tool-managed." List that selected procedure path under `Scope-gate allowances` and in `Execution profile.paths`. No other selected procedure path changes. The Orchestrator core and the selected `tool-run.md` procedure must agree: the core's run-log, preflight, and lifecycle rules govern, and `tool-run.md` adds only the bounded tool-managed details and exceptions defined in this ticket without conflicting with, weakening, or overriding the core. No selector trigger or content summary change is required; if a change becomes necessary, stop for owner refinement rather than editing the selector table.
- Scope-gate classification: all three exact implementation paths are exact declarable paths in the current `harness/gates/commit-scope.java`, not built-in paths. List all three under `Additional implementation paths` and in the execution profile. No gate change, new declarable path, or ticket-assigned gate extension is requested. Do not edit the gate, allowances input, or scope rules.
- Preserve every existing rule, constraint, link, bullet form, timestamp rule, gate exit-code rule, pass-chain rule, approval rule, closeout rule, learning-topic rule, and ownership boundary outside the requested additions. Do not weaken or duplicate rules, add new policy, or edit lesson files.

### Tool-managed run-local allowances input

Reconcile the four overlapping proposals (`Agent-T88` Proposal 1, `Bug-T22` Proposal 1, `Dev-T42` Proposal 1, and `Dev-T45` Proposal 1) into one requirement in `harness/roles/procedures/orchestrator/tool-run.md`. Add one new paragraph in the opening section immediately after the paragraph beginning `For an explicit full execution profile, use [the shared lifecycle commands](../../../README.md) for preflight, branch creation, scope checks, run records, implementation checks, commits, and closeout.`, next to its gate-bullet rule `Each gate bullet records the exact gate command and its exit code.`

- Tell the Orchestrator to read the authoritative ticket's `Scope-gate allowances` section after `start` and before the first Implementor dispatch.
- Write only the exact entries under `Additional implementation paths` to `harness/runs/<run-id>/allowances.txt`, one per line, or create an empty file when that list is `None`.
- `Execution profile.paths` and `profile.json` paths are not allowance entries and are not a substitute for this list. A path in `Execution profile.paths` that is declarable but not built in still needs its exact entry in this file. A path built into the commit-scope gate must not be listed because the gate rejects it as `FAIL: unsupported ticket-declared allowance: <path>`.
- Read the file back and verify each entry is exact, authorized by the ticket, and supported by the commit-scope gate.
- Record the file path and verification in the run log. The readiness log bullet names the exact entries written, or `None`, and does not claim that no run-local file is needed when the file is not empty.
- Keep the file unchanged through the run for the implementation gates, and pass it as the second argument of each `commit-scope gate pass N` command.
- State that the runner's own `check` and `commit` gate probes do not read or replace this Orchestrator-owned input.
- Keep the existing allowance-input paragraph in `harness/roles/procedures/orchestrator/manual-run.md` beginning ``After scope readiness and the decision gate permit dispatch, write only the exact additional implementation paths declared under the ticket's `Scope-gate allowances`, one per line, to `harness/runs/<run-id>/allowances.txt`; for `None`, create an empty file.`` unchanged. Keep the pending gate-extension rule in `harness/roles/procedures/orchestrator/gate-exceptions.md`, the runner, the gate permissions, and the no-inference rule unchanged. Do not change `manual-run.md`, `gate-exceptions.md`, the runner, the gate, or any other procedure.

### Run-log bullet placement at the file end

Reconcile the two overlapping proposals (`Dev-T42` Proposal 2 and `Dev-T46` Proposal 1) into one requirement in `harness/roles/procedures/orchestrator/tool-run.md`. Add one new paragraph in the opening section next to the run-log bullet rule, immediately after the paragraph beginning ``For a tool-managed run, when a run-log bullet or a closeout or merge note reports a command result, reference the exact `check-<attempt>` directory log path or other named run-folder artifact path and exit status instead of copying command output, following [Canonical command evidence](../../../README.md#canonical-command-evidence).`` and before the paragraph beginning ``Before `start` or Implementor dispatch, scan open ticket specifications under `harness/tickets/` and completed ticket specifications under `harness/tickets/done/` for relative links to `<ticket-id>.md`.``

- State that the runner appends its own check, staging, implementation committed, closeout, and other lifecycle bullets to the same `run.log` between Orchestrator writes, including check start, command, and result bullets during an Evaluator pass.
- Tell the Orchestrator to read the current end of `run.log` again immediately before every edit and place all new bullets after the current final line.
- Tell it to use the current last line as the edit target and keep that line unchanged, or to include the complete current end of the file, so no existing bullet moves below new bullets.
- Tell it never to anchor an edit to an earlier Orchestrator bullet such as `Evaluator dispatched` or `Implementor dispatched`, and never to insert a new bullet between existing lines.
- Keep the rule to write the `Implementor dispatched pass N` bullet before dispatch as the existing rule requires.
- State that when several steps become ready together, their bullets still go at the end in timestamp order, and that a missing event is logged as a current-time correction at the end.
- Keep the core append-only rule, the timestamp-order rule, the correction form for late events, the existing time-zone and invalid-offset repair rules, and the runner unchanged.

### Initial preflight logging

In `harness/roles/procedures/orchestrator/tool-run.md`, in the opening section next to the initial preflight statement in the paragraph beginning `For an explicit full execution profile, use [the shared lifecycle commands](../../../README.md) for preflight, branch creation, scope checks, run records, implementation checks, commits, and closeout.`, add one paragraph about the initial preflight from `Bug-T23` Proposal 1.

- State that the Orchestrator captures the initial preflight's start and completion timestamps in coordinator state before calling `start`.
- State that it does not edit the tool-written `preflight 1` and `preflight 2` entries.
- State that after `start` succeeds it appends one current-time correction bullet that names the original command, its exact start and completion timestamps, and exit 0, following the core's correction rule.
- State that it must not use the `start` time and must not reorder or backfill entries.
- Keep the core's initial preflight rule in the paragraph beginning `Before you dispatch anyone, run preflight.`, the runner, and tool state unchanged.

### Learning-topic closeout log order and duplicate check-topics bullet

In `harness/roles/procedures/orchestrator/tool-run.md`, add the two short sentences from `Agent-T90` Proposal 1 in a new paragraph for learning-topic closeout log order immediately after the paragraph beginning `A tool-managed full-lane run uses the bounded revision loop.` The current file has no dedicated learning-topic closeout paragraph; this placement keeps the rule next to the existing final-commit binding and `check-topics` rule.

- State that after independent acceptance the Orchestrator writes and verifies the topic files, logs one `LEARNINGS:` disposition bullet for every candidate from every pass, and then runs `check-topics`, which appends the single `check-topics attempt <attempt> passed` bullet itself.
- State that the order of the `LEARNINGS:` bullets and that runner bullet is not a closeout condition, so the Orchestrator must not append a second copy of the runner bullet and must not reorder existing bullets; when the disposition bullets are written after `check-topics`, the existing runner line stays unchanged.
- Keep the runner, the closeout checks, the canonical command evidence rules, and the existing `LEARNINGS:` bullet requirements unchanged.

### Bounded chronological-order repair for misplaced tool-managed run-log bullets

In `harness/roles/procedures/orchestrator/tool-run.md`, add a separate bounded exception from `Dev-T46` Proposal 2 to the final paragraph beginning ``Every operational bullet the Orchestrator appends to a tool-managed run log must use an explicit time zone offset in a form the record check accepts (`Z`, `±HH:MM`, or `±HHMM`).`` Keep the existing invalid time-zone-offset exception and the missing-bullet-prefix exception below distinct from this exception.

- When `closeout` reports `tool-managed operational timestamps are out of order` and the disorder comes from Orchestrator bullets inserted ahead of runner-appended bullets, the Orchestrator may move only the misplaced bullets to their chronological position, either by moving the misplaced Orchestrator bullets after the runner bullets or by moving only the runner bullets that sit after the misplaced Orchestrator bullets before them.
- Every bullet must keep its original timestamp and exact text, the relative order of all bullets must stay unchanged, and the repair must not add, remove, retime, or reword any line.
- The Orchestrator must append a current-time correction bullet that names the moved bullets, the old and new positions, and that only order changed, then retry closeout.
- Limit the exception to restoring timestamp order where each timestamp is equal to or later than the one before after a documented insertion error.
- Keep the exception out of scope for missing events, changed event text, backdated timestamps, or edits to the runner's state or check evidence. Stop for owner disposition if order cannot be restored without changing a bullet.
- Keep the core's append-only rule, the runner, and the record checks unchanged.

### Bounded exception for one late helper bullet in the Orchestrator core

In `harness/roles/orchestrator.md`, implement `Dev-T43` Proposal 2 in both the run-log rule paragraph beginning `Keep a run log as you go: the ticket, dispatches, gate results, verdicts, and any escalation.` and the matching final-check paragraph beginning `After writing the final footer, list the run folder and check the log against it.`

- Add a narrow exception for a late timestamped operational bullet that was appended after a later-timestamped bullet, such as one written by a manual helper.
- Allow the Orchestrator to move only that bullet to its chronological position, keep its timestamp and text unchanged, and append a current-time correction that names the original position and the move.
- State that this exception does not allow changing event text, backdating a time, or reordering any other bullet, and that it does not cure a missing or out-of-order dispatch, return, gate, or verdict event.
- Keep the general append-only rule and the tool-run procedure's timestamp-offset exception unchanged. Keep this core exception distinct from the tool-managed chronological-order repair in `tool-run.md`, which applies only to misplaced Orchestrator bullets ahead of runner-appended bullets after a documented insertion error.

### Bounded repair for a missing Markdown bullet prefix

In `harness/roles/procedures/orchestrator/tool-run.md`, add a separate bounded exception from `Agent-T92` Proposal 1 to the final paragraph beginning ``Every operational bullet the Orchestrator appends to a tool-managed run log must use an explicit time zone offset in a form the record check accepts (`Z`, `±HH:MM`, or `±HHMM`).``

- When `closeout` reports `tool-managed operational timestamps must start a single Markdown bullet` for an existing line, let the Orchestrator add only the single `- ` prefix at the start of that line, keep the recorded timestamp, the full text, and the log order unchanged, append a current-time correction bullet that names the original line, the missing prefix, and the repair, and then retry closeout.
- Limit the exception to a missing single bullet prefix on an operational timestamp line.
- Do not allow changing event text, retiming or backdating, reordering, adding a missing event, or repairing any other part of the line. Stop for owner disposition when the line has any other defect.
- Keep the existing time zone offset exception, the core's append-only and correction rules, the runner's check logic, and all record checks unchanged.

### Size targets, tightening, and backlog measurement update

- Recorded targets remain unchanged without owner approval: `harness/roles/orchestrator.md` has at most 7,200 words, and `harness/roles/orchestrator.md` plus `harness/roles/procedures/orchestrator/tool-run.md` has at most 8,500 words together. Do not change these target values in the backlog or anywhere else.
- Authoring baseline measured with `wc -w` on HEAD: `harness/roles/orchestrator.md` 7,192 words, `harness/roles/procedures/orchestrator/tool-run.md` 1,201 words, core plus `tool-run.md` 8,393 words. Item 3 of `harness/token-usage-backlog.md` currently records 7,192 and 8,393.
- Add the requirements above concisely and without duplicating rules across the core and `tool-run.md`, and apply meaning-preserving tightening to the affected role files sufficient to keep the Orchestrator core at or below 7,200 words and core plus `tool-run.md` at or below 8,500 words after all additions. Tightening must preserve every existing and new obligation in meaning. Do not drop or weaken any rule, and do not meet a target by moving a shared rule to a procedure.
- If a target cannot be met without dropping an obligation or moving a shared rule, report the measured count and the exact blocking rules in the handoff and stop for owner refinement. Do not exceed a target silently and do not claim that a target is met. The backlog then records the stop result instead of a false claim.
- After implementation and fresh `wc -w` measurements, update item 3 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` in `harness/token-usage-backlog.md` with the post-implementation measured Orchestrator core and core-plus-`tool-run.md` values. This is an explicitly declared owning-file implementation update, not a closeout-only edit: perform it in implementation after the final measurements so the recorded values match the final implementation. Keep the Evaluator and Implementor measurements, the owner decision that the Archiver, Learner, and Lightweight contracts stay unsplit, the pre-sizing safety condition, and all other rows and sections unchanged.

### Preservation and review scenarios

Require the Implementor handoff and the Evaluator verdict to walk through each scenario below, naming the existing artifacts where useful and confirming that the changed role files cover each case without weakening required records, gates, or ownership boundaries.

- R1 Tool-managed allowances input: use [Dev-T45](../done/Dev-T45.md) run `harness/runs/Dev-T45-20261220-2341` with `allowances.txt` containing `README.md` and its `ticket.snapshot.md` listing `README.md` under `Additional implementation paths`, and [Bug-T22](../done/Bug-T22.md) run `harness/runs/Bug-T22-20261221-0725` with built-in `Execution profile.paths` and `Additional implementation paths: None` and a final empty `allowances.txt`. Confirm the new `tool-run.md` paragraph requires exact additional-implementation entries only, an empty file for `None`, no profile paths or built-in paths in the file, the gate rejection form, read-back verification, exact entry logging in the readiness bullet, an unchanged file through the run, passing the file to each gate command, and the runner-probe limit.
- R2 Run-log append placement and repair exceptions: use runs `harness/runs/Dev-T42-20261220-2326`, `harness/runs/Dev-T46-20261220-2347`, `harness/runs/Dev-T43-20261220-2332`, and `harness/runs/Agent-T92-20261221-1025`. Confirm the runner-appended bullet rule and current-final-line append rule cover the overlapping proposals. Confirm the `tool-run.md` misplaced-bullets exception and the core late-helper-bullet exception remain separate requirements for their respective files with their exact limits and correction-bullet rules. Confirm the missing Markdown bullet-prefix exception adds only `- `, preserves timestamp, text, and order, and stops for other defects.
- R3 Initial preflight and learning-topic closeout: use [Bug-T23](../done/Bug-T23.md) run `harness/runs/Bug-T23-20261221-0745` with its late initial-preflight correction bullet, and [Agent-T90](../done/Agent-T90.md) run `harness/runs/Agent-T90-20261221-0929` with the duplicate `check-topics attempt 3 passed (1 topics; no commands): learnings/shared-canonical-command-evidence-convention.md` bullet. Confirm the initial preflight paragraph requires capturing timestamps before `start`, not editing tool-written preflight entries, appending one current-time correction bullet, and not using the `start` time or reordering. Confirm the learning-topic closeout paragraph fixes the `LEARNINGS:` and `check-topics` order and forbids a second copy without reordering.
- R4 Word targets and backlog: run `wc -w` on `harness/roles/orchestrator.md` and `harness/roles/procedures/orchestrator/tool-run.md`; confirm the core is at most 7,200 words and core plus `tool-run.md` is at most 8,500 words. Confirm item 3 in both backlog tables records the post-implementation values, the target values are unchanged, the other role measurements and owner decision are preserved, and unrelated backlog rows and sections are unchanged. Confirm tightening is meaning-preserving and no rule was dropped, weakened, or moved to meet a target.
- R5 Scope and preservation: confirm only the three execution profile paths change during implementation. Confirm `harness/roles/procedures/orchestrator/manual-run.md`, `harness/roles/procedures/orchestrator/gate-exceptions.md`, all other procedure files, the runner, `harness/gates/commit-scope.java`, wrappers, checks, templates, the lightweight contract, application code, API contracts, generated files, dependencies, and lesson files are unchanged. Confirm the Orchestrator core and `tool-run.md` agree and preserve the required preflight self-test phrases, including `java harness/gates/preflight.java <expected-branch>`, `java harness/gates/preflight.java --active-ticket <ticket-id> --expected-branch <ticket-id>`, `initial preflights, branch creation or switching, new runs, and continuations`, `after the Orchestrator has independently attributed pending state`, `does not prove authorship`, `unattributed or ambiguous state`, and `Ticket-assigned gate extensions`.

### Lesson provenance

- `harness/lessons/lesson-Agent-T88-20261220-2103.md`, Proposal 1: pending; not applied. This allowances-file proposal overlaps with `Bug-T22` Proposal 1, `Dev-T42` Proposal 1, and `Dev-T45` Proposal 1.
- `harness/lessons/lesson-Bug-T22-20261221-0725.md`, Proposal 1: pending; not applied. This allowances-file proposal overlaps with `Agent-T88` Proposal 1, `Dev-T42` Proposal 1, and `Dev-T45` Proposal 1.
- `harness/lessons/lesson-Dev-T42-20261220-2326.md`, Proposal 1: pending; not applied. Overlaps with the allowances-file proposals above. Proposal 2: pending; not applied. Overlaps with `Dev-T46` Proposal 1.
- `harness/lessons/lesson-Dev-T45-20261220-2341.md`, Proposal 1: pending; not applied. Overlaps with the allowances-file proposals above and adds the readiness-bullet exact-entry logging rule.
- `harness/lessons/lesson-Dev-T46-20261220-2347.md`, Proposal 1: pending; not applied. Overlaps with `Dev-T42` Proposal 2. Proposal 2: pending; not applied. Distinct tool-managed run-log chronological-order repair requirement for `tool-run.md`.
- `harness/lessons/lesson-Bug-T23-20261221-0745.md`, Proposal 1: pending; not applied.
- `harness/lessons/lesson-Dev-T43-20261220-2332.md`, Proposal 2: pending; not applied. Distinct Orchestrator core late-helper-bullet chronological-order repair requirement.
- `harness/lessons/lesson-Agent-T90-20261221-0929.md`, Proposal 1: pending; not applied.
- `harness/lessons/lesson-Agent-T92-20261221-1025.md`, Proposal 1: pending; not applied.

These eleven proposals are the only lesson sources for this ticket. Other proposals in those lesson files, including `Bug-T22` Proposal 2, `Bug-T23` Proposal 2, `Dev-T43` Proposal 1, and `Agent-T90` Proposal 2, are out of scope and unchanged. No lesson file is edited or marked applied during implementation.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T93.md`
- `harness/tickets/done/Agent-T93.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/roles/orchestrator.md`
- `harness/roles/procedures/orchestrator/tool-run.md`
- `harness/token-usage-backlog.md`

All three paths are exact declarable paths in the current `harness/gates/commit-scope.java`. None is built in, and no ticket-assigned gate extension is requested. The selected Orchestrator procedure path whose rules this ticket changes is `harness/roles/procedures/orchestrator/tool-run.md`; it is listed in `Execution profile.paths` and here. No other selected procedure path changes.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None; this ticket changes role-contract and backlog prose only and adds no executable behavior. No durable automated test asserts the new wording; a wording test would duplicate contract text without testing real runs. The Evaluator verifies the requirements and review scenarios by source inspection. Automation is inappropriate for this wording-only scope.
- Existing `java harness/gates/preflight.java --self-test` includes the `dispatch-guidance` fixtures that read `harness/roles/orchestrator.md` and require `java harness/gates/preflight.java <expected-branch>`, `java harness/gates/preflight.java --active-ticket <ticket-id> --expected-branch <ticket-id>`, `initial preflights, branch creation or switching, new runs, and continuations`, `after the Orchestrator has independently attributed pending state`, `does not prove authorship`, `unattributed or ambiguous state`, and `Ticket-assigned gate extensions`. Keep those phrases in `harness/roles/orchestrator.md` and keep this self-test passing.
- Existing `java harness/gates/commit-scope.java --self-test` validates the exact declarable implementation paths and existing gate behavior; no gate change is requested.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no application build or test checks are required; state that explicitly. Do not run backend or frontend application build or test commands for this ticket.
- Because the change touches `harness/roles/` and `harness/token-usage-backlog.md`, run from the repository root `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test`; both must exit 0.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure, including paragraph boundaries at named paragraphs.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="harness/roles/orchestrator.md harness/roles/procedures/orchestrator/tool-run.md harness/token-usage-backlog.md"` from the repository root, review the exact changed-file list, and run `git diff --check`.
- Bounded link resolution review: for each of the three changed Markdown files, confirm every relative link introduced or changed in that file resolves from that file's own directory. Do not run a repository-wide link check or add tooling.
- Measurement check: run `wc -w` on `harness/roles/orchestrator.md` and `harness/roles/procedures/orchestrator/tool-run.md`. Confirm the core and core-plus-`tool-run.md` values are within the recorded targets and match item 3 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` in `harness/token-usage-backlog.md`. Confirm the target values are unchanged, the other role measurements and owner decision are preserved, and unrelated backlog rows and sections are unchanged.
- Rule review: inspect the changed paragraphs in `harness/roles/orchestrator.md` and `harness/roles/procedures/orchestrator/tool-run.md` against every requirement in this ticket. Confirm all limits are present, the overlapping proposals are reconciled without losing detail, the two chronological-order repair exceptions stay distinct in their respective files, the core and selected procedure agree, and no rule is dropped, weakened, or moved to meet a word target.
- Changed-path review: run `git diff --name-only <baseline>..<implementation>` and confirm it contains only `harness/roles/orchestrator.md`, `harness/roles/procedures/orchestrator/tool-run.md`, and `harness/token-usage-backlog.md`. At closeout, the ticket move and ledger update add only `harness/plan.md`, `harness/tickets/Agent-T93.md`, and `harness/tickets/done/Agent-T93.md`. Confirm no other file changed.

## One-time manual verification

None. No human-only check is required; the Implementor and Evaluator perform the review scenarios as part of their normal handoff and evaluation.

## Acceptance criteria

- The combined allowances-file requirement is in `harness/roles/procedures/orchestrator/tool-run.md` with all details and limits from `Agent-T88` Proposal 1, `Bug-T22` Proposal 1, `Dev-T42` Proposal 1, and `Dev-T45` Proposal 1: exact additional-implementation entries only, one per line, empty file for `None`, no profile or built-in path entries, gate rejection form, read-back verification, exact entry logging in the readiness bullet, unchanged file through the run, second argument of each gate command, runner-probe limit, and unchanged `manual-run.md`, `gate-exceptions.md`, runner, gate, and no-inference rules.
- The combined run-log append-at-end requirement is in `harness/roles/procedures/orchestrator/tool-run.md` with all details from `Dev-T42` Proposal 2 and `Dev-T46` Proposal 1: runner-appended check, staging, implementation committed, closeout, and lifecycle bullets; re-reading the current end before every edit; current-final-line targeting with that line unchanged or the complete current end included; no anchoring to earlier Orchestrator bullets; no insertion between lines; the pre-dispatch `Implementor dispatched pass N` rule; timestamp order for steps ready together; current-time correction for a missing event; and unchanged core append-only, timestamp-order, correction, time-zone, and invalid-offset rules.
- The `Dev-T46` Proposal 2 bounded chronological-order repair is in the final paragraph of `tool-run.md` with its exact trigger, allowed move forms, unchanged timestamps and text, unchanged relative order, no add/remove/retime/reword, correction bullet, documented-insertion-error limit, out-of-scope cases, and owner-disposition stop. The `Dev-T43` Proposal 2 narrow late-helper-bullet exception is in both named `harness/roles/orchestrator.md` paragraphs with its exact move, correction, and prohibition limits. The two requirements remain distinct for their respective files, and the core and selected procedure agree.
- The `Bug-T23` Proposal 1 initial preflight paragraph is in `tool-run.md` and requires capturing start and completion timestamps before `start`, not editing tool-written preflight entries, appending one current-time correction bullet after `start` with the original command, exact timestamps, and exit 0, and not using the `start` time or reordering or backfilling. The core preflight rule, runner, and tool state remain unchanged.
- The `Agent-T90` Proposal 1 learning-topic closeout paragraph is in `tool-run.md` and fixes the `LEARNINGS:` disposition bullets and `check-topics` order, requires the runner to append the single `check-topics attempt <attempt> passed` bullet, forbids a second copy, and forbids reordering existing bullets. The `Agent-T92` Proposal 1 bounded missing-bullet-prefix repair is in the final paragraph of `tool-run.md` with only the single `- ` prefix, unchanged timestamp, full text, and log order, a correction bullet, the missing-prefix limit, the prohibitions, and the owner-disposition stop.
- `wc -w harness/roles/orchestrator.md` is at most 7,200 words and `harness/roles/orchestrator.md` plus `harness/roles/procedures/orchestrator/tool-run.md` is at most 8,500 words after the additions. The targets are met by concise additions and meaning-preserving tightening; no rule is dropped, weakened, or moved to a procedure. If a target cannot be met without dropping an obligation or moving a shared rule, the handoff reports the measured count and exact blocking rules and the run stops for owner refinement; no target is exceeded silently or claimed as met.
- Item 3 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` in `harness/token-usage-backlog.md` records the post-implementation Orchestrator core and core-plus-`tool-run.md` measurements, keeps the Evaluator and Implementor measurements, the owner decision, and the pre-sizing safety condition unchanged, keeps all target values unchanged, and changes no other row or section. If the run stops for owner refinement, the backlog records the stop result rather than a false claim.
- Only the three execution profile paths change during implementation. `manual-run.md`, `gate-exceptions.md`, all other procedure files, the runner, the commit-scope gate, wrappers, checks, templates, the lightweight contract, application code, API contracts, generated files, dependencies, lesson files, and other tickets remain unchanged.
- The Implementor handoff and Evaluator verdict walk through review scenarios R1 through R5. Both gate self-tests exit 0, Prettier formatting leaves the exact three implementation files, every changed relative link resolves from its own directory, `git diff --check` reports no errors, the word-target measurement check passes or records the stop result, and changed-path review matches.
- For lesson-provenance work, each exact proposal association is reconciled only after an independent passing evaluation and current owning-document verification. Verify both ticket and owning-document links resolve, preserve tracked or unresolved status for failed, stopped, awaiting-human, partial, ambiguous, or unverified work, and make retries idempotent. The Orchestrator records any follow-up ticket link or verified owning-document evidence and disposition; the Implementor does not edit lesson files or mark proposals applied.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
