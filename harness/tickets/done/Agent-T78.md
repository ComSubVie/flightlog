# Agent-T78. Apply contract-split consistency follow-ups

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/roles/evaluator.md",
    "harness/roles/procedures/evaluator/verification-environment.md",
    "harness/roles/procedures/evaluator/protected-inputs.md",
    "harness/roles/procedures/evaluator/tool-run.md",
    "harness/roles/implementor.md",
    "harness/roles/procedures/implementor/tool-run.md",
    "harness/roles/orchestrator.md",
    "harness/roles/ticket-author.md",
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

The Evaluator and Implementor contracts were split into cores and conditional procedures in Agent-T74 and Agent-T75. That split is complete, but four pending lesson proposals identify small consistency follow-ups in trigger and lane guidance and in split-ticket authoring guidance. Apply only those four proposals and keep the change bounded.

The proposals are: align the isolated-copy trigger with the procedure that owns its rule (Agent-T74 Proposal 1); name the manual-recovery lane in the Implementor and Evaluator contracts (Agent-T75 Proposal 1); record moved owning paths for pending proposals (Agent-T74 Proposal 2); and require sentence-level scope checks in split tickets (Agent-T75 Proposal 2). Update the token-usage backlog measurement only when the measured values change.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket with `changeClass: standard`. Change only the nine exact implementation paths in the execution profile. Do not change any other file during implementation.
- Apply only the four proposals named below and the conditional backlog measurement update. Do not change other role contracts or wrappers, application behavior, API contracts, generated files, dependencies, gate or runner behavior, ticket status rules, `harness/README.md`, other ticket specs, or unrelated policy.
- Do not edit any lesson file. The Orchestrator records lesson status after closeout. Do not mark a proposal applied.
- Do not fix unrelated items from other tickets or apply other pending proposals. Keep this ticket focused on these four proposals.
- Prerequisites: None.
- Preserve all relative Markdown links. Keep the files within the existing recorded core and loaded-path size targets. Do not drop or weaken any rule.

### Required changes

1. **Align the isolated-copy trigger with the rule owner (Agent-T74 Proposal 1).**
   - In `harness/roles/evaluator.md` procedure table, remove `isolated evaluation copy output boundaries` from the `procedures/evaluator/verification-environment.md` trigger row, and add that exact boundary phrase to the `procedures/evaluator/protected-inputs.md` trigger row. Keep the other trigger text, the content summaries, and all other rows unchanged.
   - In `harness/roles/procedures/evaluator/verification-environment.md` load statement, remove `isolated evaluation copy output boundaries`. In `harness/roles/procedures/evaluator/protected-inputs.md` load statement, add that phrase.
   - Keep all other triggers, procedure bodies, and the union and fail-closed selector rules unchanged.

2. **Name the manual-recovery lane in Implementor and Evaluator contracts (Agent-T75 Proposal 1).**
   - In `harness/roles/implementor.md` and `harness/roles/evaluator.md`, change the `procedures/*/tool-run.md` trigger row and the procedure load statement so `tool-run.md` loads only for a tool-managed full-lane run, and not for an owner-authorized manual recovery of a stopped tool-managed run.
   - Add one sentence to each core selector paragraph and to the matching first paragraph of `harness/roles/procedures/implementor/tool-run.md` and `harness/roles/procedures/evaluator/tool-run.md`. The sentence copies the Orchestrator wording: an owner-authorized manual recovery of a stopped tool-managed run is a manual run for its new run folder, and `tool-run.md` applies only to the preserved stopped run, which stays unchanged.
   - Keep all other triggers, the union and fail-closed rules, and procedure bodies unchanged.

3. **Record moved owning paths for pending proposals (Agent-T74 Proposal 2).**
   - In `harness/roles/orchestrator.md` under `### Learner dispatch and proposal status`, add one sentence saying that when an accepted run splits or moves role-contract text that a pending or tracked lesson proposal names, the Orchestrator adds a note to that proposal's `Application Status` in the ignored source lesson file naming the new owning core or procedure path and citing the accepted run or implementation.
   - Keep the proposal body, pending and tracked status, and application rules unchanged. This does not mark a proposal applied and does not edit tracked files.

4. **Require sentence-level scope checks in split tickets (Agent-T75 Proposal 2).**
   - In `harness/roles/ticket-author.md` under `## Specialized requirement patterns`, add one authoring paragraph for tickets that split a role contract into a core and conditional procedures.
   - The paragraph must require the ticket's rule-inventory instruction to record where each sentence or obligation applies when a baseline line mixes rules with different triggers, and to require a `split` entry for that line.
   - The paragraph must also require the Implementor and Evaluator to check that every moved sentence loads in every situation where it applies, not only that the full line matches bytes.
   - Keep the existing per-line accounting, learnings topics, and placement rule unchanged. Do not require a new template.

5. **Backlog measurement update.**
   - After implementation, measure the impacted role files with `wc -w`. If the Evaluator, Implementor, or Orchestrator core or procedure measurements in item 3 of `harness/token-usage-backlog.md` changed, update both item 3 rows to the new measured values.
   - Preserve existing history and the pre-sizing safety condition. Keep item 3 `Partial` and state that only the Orchestrator, Evaluator, and Implementor contracts are split.
   - Do not claim that a target was met by moving a shared rule.

### Size targets

- The existing recorded targets remain: Orchestrator core at most 7,200 words and core plus `procedures/orchestrator/tool-run.md` at most 8,500 words; Evaluator core at most 3,400 words and core plus `procedures/evaluator/tool-run.md` at most 4,000 words; Implementor core at most 3,400 words and core plus `procedures/implementor/tool-run.md` at most 4,000 words.
- At authoring, `wc -w` measures 7,171 words for `harness/roles/orchestrator.md`, 3,071 for `harness/roles/evaluator.md`, and 2,728 for `harness/roles/implementor.md`. The Orchestrator core is already close to its 7,200-word target. The required addition must fit without dropping or weakening a rule.
- If a required addition cannot fit a target without rule loss, report the measured count and the exact blocking rules in the handoff and stop for owner refinement. Do not exceed a target silently and do not claim a target is met.

### Review scenarios

Require the Implementor handoff and the Evaluator check to walk through at least these manual scenarios:

- S1 trigger alignment: a ticket with only an isolated evaluation copy output boundary loads `procedures/evaluator/protected-inputs.md`, not `procedures/evaluator/verification-environment.md`. A ticket with only shared dependency mutation or parallel startup still loads `verification-environment.md`. Combined triggers load the union of both.
- S2 manual-recovery lane consistency: an owner-authorized manual recovery of a stopped tool-managed run loads the manual procedure and recovery procedure for the new run folder in the Orchestrator, and `tool-run.md` applies only to the preserved stopped run. The Orchestrator, Implementor, and Evaluator cores and both tool-run procedures use consistent lane wording. An ordinary tool-managed full-lane run still loads `tool-run.md`.
- S3 moved-target lesson-status note: the Orchestrator core under `### Learner dispatch and proposal status` requires a note in the ignored source lesson file `Application Status` when an accepted run splits or moves text named by a pending or tracked proposal. The note names the new owning path and cites the accepted run or implementation. The proposal body, pending or tracked status, and application rules stay unchanged, and the action does not mark a proposal applied or edit tracked files.
- S4 sentence-level split authoring guidance: `harness/roles/ticket-author.md` under `## Specialized requirement patterns` contains the split-ticket paragraph requiring sentence-level applicability records and a `split` entry when a baseline line mixes triggers, plus the Implementor and Evaluator sentence-level loading check. Existing per-line accounting, learnings topics, and the placement rule remain, and no new template is required.
- S5 combined and unknown trigger fail-closed behavior: the Evaluator and Implementor selectors still load the union for combined triggers and still fail closed on an unknown, ambiguous, or missing trigger state or a missing or unreadable procedure file. No other trigger changes. No rule is weakened or duplicated, and no loaded procedure depends on unloaded text.
- S6 integration consistency: all changed files agree on the wording and triggers. Relative links resolve from each file's directory. The measurement update matches `wc -w`, and the scope stays within the nine paths.

### Lesson provenance

- `harness/lessons/lesson-Agent-T74-20261215-122808.md`, Proposal 1 — pending; not applied.
- `harness/lessons/lesson-Agent-T75-20261215-1307.md`, Proposal 1 — pending; not applied.
- `harness/lessons/lesson-Agent-T74-20261215-122808.md`, Proposal 2 — pending; not applied.
- `harness/lessons/lesson-Agent-T75-20261215-1307.md`, Proposal 2 — pending; not applied.

No additional duplicate proposals apply.

### Scope-gate allowances

For a full execution, list every exact implementation path the ticket requires outside the built-in commit-scope allowlist. Each path must already be declarable by the gate. This ticket assigns no gate extensions and requires no gate-source change. An allowance does not grant an Implementor permission to edit a lifecycle file.

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T78.md`
- `harness/tickets/done/Agent-T78.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/roles/evaluator.md`
- `harness/roles/procedures/evaluator/verification-environment.md`
- `harness/roles/procedures/evaluator/protected-inputs.md`
- `harness/roles/procedures/evaluator/tool-run.md`
- `harness/roles/implementor.md`
- `harness/roles/procedures/implementor/tool-run.md`
- `harness/roles/orchestrator.md`
- `harness/roles/ticket-author.md`
- `harness/token-usage-backlog.md`

All nine paths are already supported declarable paths in `harness/gates/commit-scope.java`. No path needs a new gate entry.

## Mechanical checks

For full execution, the Implementor runs these checks and the independent Evaluator reruns them. The profile checks add to the runner's automatic checks. They do not replace the required reviews or acceptance criteria.

Required commands, all from the repository root:

- `java harness/gates/commit-scope.java --self-test`: exits 0.
- `java harness/gates/preflight.java --self-test`: exits 0.
- Harness-only change: no backend or frontend application builds or tests are required; state that explicitly.

Required review:

- Confirm `frontend/node_modules/.bin/prettier` is available. Run `make -o install format-markdown FILES="<exact repo-relative Markdown paths changed in the commit>"`, review the exact changed-file list, and run `git diff --check` and `git diff --cached --check`.
- Check that every relative Markdown link in each changed Markdown file resolves from that file's own directory. Record the result.
- Run `git diff --name-only <baseline>..<implementation>` and confirm it contains only the nine profile paths. At closeout, the ticket move and ledger update add only `harness/plan.md`, `harness/tickets/Agent-T78.md`, and `harness/tickets/done/Agent-T78.md`. Confirm no other file changed.
- Run `wc -w` on the nine implementation paths and compare the Evaluator, Implementor, and Orchestrator core and procedure values with item 3 of `harness/token-usage-backlog.md`. Confirm that both item 3 rows record the new measured values when a value changed, preserve existing history and the pre-sizing safety condition, keep item 3 `Partial`, state that only the Orchestrator, Evaluator, and Implementor contracts are split, and change no other row or section.
- Walk through scenarios S1 through S6 in the handoff and record each result. Confirm trigger alignment, manual-recovery lane consistency, the moved-target lesson-status note, the sentence-level split guidance, preserved combined and unknown trigger fail-closed behavior, and integration consistency.
- Confirm that no other trigger changed, no rule was weakened or duplicated, no loaded procedure depends on unloaded text, and every relative Markdown link still resolves.

Required review is manual because the changed behavior is role-contract prose that an agent interprets. The Evaluator independently checks scenarios S1 through S6, links, formatting, changed paths, measurements, and acceptance criteria.

## One-time manual verification

None that requires a human. The scenario walk-through, link checks, and measurements are agent-performed and Evaluator-checked.

## Acceptance criteria

The Evaluator judges the complete declared scope, not only passing commands.

- In `harness/roles/evaluator.md`, `isolated evaluation copy output boundaries` is removed from the `verification-environment.md` trigger row and added to the `protected-inputs.md` trigger row. The phrase is removed from the `verification-environment.md` load statement and added to the `protected-inputs.md` load statement. All other trigger text, content summaries, procedure bodies, and union and fail-closed rules are unchanged.
- In `harness/roles/implementor.md` and `harness/roles/evaluator.md`, the `tool-run.md` trigger row and procedure load statement say `tool-run.md` loads only for a tool-managed full-lane run, not for an owner-authorized manual recovery of a stopped tool-managed run. Each core selector paragraph and the matching first paragraph of both `tool-run.md` procedures states that an owner-authorized manual recovery of a stopped tool-managed run is a manual run for its new run folder, and that `tool-run.md` applies only to the preserved stopped run, which stays unchanged. All other triggers, union and fail-closed rules, and procedure bodies are unchanged.
- In `harness/roles/orchestrator.md` under `### Learner dispatch and proposal status`, the required sentence directs the Orchestrator to add a note to the `Application Status` of a pending or tracked proposal in the ignored source lesson file when an accepted run splits or moves role-contract text that the proposal names. The note names the new owning core or procedure path and cites the accepted run or implementation. The proposal body, pending or tracked status, and application rules are unchanged. The sentence does not mark a proposal applied and does not edit tracked files.
- In `harness/roles/ticket-author.md` under `## Specialized requirement patterns`, one paragraph covers tickets that split a role contract into a core and conditional procedures. It requires the ticket's rule-inventory instruction to record where each sentence or obligation applies when a baseline line mixes rules with different triggers and to require a `split` entry for that line. It also requires the Implementor and Evaluator to check that every moved sentence loads in every situation where it applies, not only that the full line matches bytes. Existing per-line accounting, learnings topics, and the placement rule remain unchanged, and no new template is required.
- Both item 3 rows in `harness/token-usage-backlog.md` record the new measured values when the Evaluator, Implementor, or Orchestrator core or procedure measurements changed. Existing history and the pre-sizing safety condition are preserved. Item 3 stays `Partial`, states that only the Orchestrator, Evaluator, and Implementor contracts are split, and does not claim a target was met by moving a shared rule.
- Scenarios S1 through S6 are walked through in the handoff and independently checked by the Evaluator. Trigger alignment, manual-recovery lane consistency, the moved-target note, sentence-level split guidance, combined and unknown trigger fail-closed behavior, and integration consistency all pass.
- No other trigger changed, no rule was weakened or duplicated, and no loaded procedure depends on unloaded text.
- All changed Markdown is Prettier-formatted, every relative Markdown link in each changed file resolves from its own directory, and `git diff --check` and `git diff --cached --check` pass. The implementation changes only the nine profile paths; at closeout only the ticket move and plan row change.
- `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test` pass. Harness-only work requires no backend or frontend builds or tests.
- Each changed file stays within its recorded size target. Orchestrator core is at most 7,200 words and core plus `procedures/orchestrator/tool-run.md` is at most 8,500 words; Evaluator core is at most 3,400 words and core plus `procedures/evaluator/tool-run.md` is at most 4,000 words; Implementor core is at most 3,400 words and core plus `procedures/implementor/tool-run.md` is at most 4,000 words. If a required addition cannot fit without rule loss, the handoff reports the measured count and exact blocking rules and the run stops for owner refinement; no target is exceeded silently or claimed as met.
- Behavior and files outside the declared scope are unchanged. No other role contract or wrapper, application code, product behavior, API contract, generated file, dependency, gate or runner behavior, ticket status rule, `harness/README.md`, other ticket spec, policy, lesson file, or unrelated proposal changes, and no unrelated ambiguity is resolved.

## Optional: Specification changes

None.
