# Agent-T79. Apply harness declaration and compliance guidance follow-ups

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/README.md",
    "harness/checks/Compliance-03.md",
    "harness/roles/auditor.md",
    "harness/roles/evaluator.md",
    "harness/roles/procedures/evaluator/tool-run.md",
    "harness/roles/implementor.md",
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

Six pending lesson proposals from Agent-T73 and Compliance-03-20261215-1334 identify small guidance follow-ups for learning declarations, tool-managed check evidence, and Compliance-03 command boundaries. Apply only those six proposals: declare the plain-line form of learning declarations, stop duplicate execution of declared profile checks by the Implementor and Evaluator, tighten Compliance-03 status and search commands, and replace completed-ticket examples in the README with placeholders. Update the token-usage backlog measurement only when measured values change.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket with `changeClass: standard`. Change only the eight exact implementation paths in the execution profile. Do not change any other file during implementation.
- Apply only the six proposals named below and the conditional backlog measurement update. Do not change other role contracts or wrappers, application behavior, API contracts, generated files, dependencies, gate or runner behavior, ticket status rules, other ticket specs, or unrelated policy.
- Do not edit any lesson file or `Agent-T45`. The Orchestrator records lesson status after closeout; do not mark a proposal applied. Explicitly exclude Compliance-03 Proposal 3 (Point Agent-T45 at moved audit procedure) because `Agent-T45` is postponed.
- Do not modify, weaken, or duplicate any `Agent-T78` requirement.
- No ticket-assigned gate extensions are required; all eight implementation paths are already supported declarable paths in `harness/gates/commit-scope.java`. No gate-source change is required.
- Prerequisites: `Agent-T78` (contract-split consistency follow-ups) must be merged first because both tickets edit shared files: `harness/roles/evaluator.md`, `harness/roles/procedures/evaluator/tool-run.md`, `harness/roles/implementor.md`, `harness/roles/procedures/implementor/tool-run.md`, and `harness/token-usage-backlog.md`. If `Agent-T78` is not merged at implementation time, stop and wait for it; do not weaken or duplicate its changes.
- Preserve all relative Markdown links. Keep the files within the existing recorded core and loaded-path size targets. Do not drop or weaken any rule.

### Required changes

1. **State the plain-line form of learning declarations (Agent-T73 Proposal 1).**
   - In `harness/README.md` under `## Run shared lifecycle commands`, add one sentence to the `handoff-1.md` paragraph: each `LEARNINGS:` and `LEARNINGS LOADED:` declaration must be a plain line starting at the first column with the literal token and must not use backticks, a bullet, or a code fence.
   - Add the same sentence in `harness/roles/implementor.md` under `## Scope and constraints` at the learning-declaration paragraph, in `harness/roles/evaluator.md` under `## Setup and scope` at the learning-declaration paragraph, and in `harness/roles/auditor.md` under `## Orchestrated run` at the handoff declaration instructions for `## What was done` and `## What was verified`, so it applies to both declarations.
   - Change only this format clarification. Do not relax the handoff gate, change the declaration content rules, or add declarations.

2. **Do not run declared profile commands twice as Implementor evidence (Agent-T73 Proposal 2).**
   - In `harness/roles/procedures/implementor/tool-run.md` in the current tool-managed full-run paragraph, state that `run-ticket.mjs check` runs every automatic and profile command once and keeps its logs, so after implementation is ready the Implementor must not also run the same declared profile commands directly as final pre-handoff evidence. The handoff cites the check log paths and exit statuses for those commands.
   - Keep running tests during development, running any command outside the profile, and rerunning a command to diagnose a failure. Do not change manual runs, ticket-required checks, or the tool's check behavior.
   - Do not duplicate this rule in the core. Add a cross-reference in `harness/roles/implementor.md` only if needed to keep the core and loaded-procedure dependency valid.

3. **Treat the tool check rerun as the Evaluator's mechanical rerun (Agent-T73 Proposal 3).**
   - In `harness/roles/procedures/evaluator/tool-run.md` at the tool-managed full-run rule and in `harness/roles/evaluator.md` under `## Verification and evidence` at the completion-check paragraph, state that a fresh successful `run-ticket.mjs check` invocation is the independent mechanical rerun for every automatic and profile command and that its retained logs are evidence for those commands. Do not run the same declared profile commands again unless the tool check failed or the command is outside the profile.
   - Keep the duties to judge the diff, inspect tests and acceptance criteria, confirm recorded results, and run any check the tool does not cover.

4. **Name the permitted status command in Compliance-03 (Compliance-03 Proposal 1).**
   - In `harness/checks/Compliance-03.md` under `## Commands and verification`, replace "Use bounded file reads and `git ls-files`/`git status --short` as needed." with path-scoped forms: enumerate current files with `git ls-files` using the check's exclusions, and read working-tree state only for explicit in-scope paths with `git status --short -- <paths>`.
   - Add that whole-worktree `git status` belongs only to the Orchestrator's preflight clean-tree check and is not an Auditor check in an orchestrated run.
   - Keep every topic, exclusion rule, finding rule, and gate requirement unchanged.

5. **Keep Compliance-03 searches out of archived runs (Compliance-03 Proposal 2).**
   - In `harness/checks/Compliance-03.md` under `## Commands and verification`, add one sentence requiring current-source searches to start from a `git ls-files` path list that excludes `harness/archive/**` as well as the check's excluded paths, and state that a search that unintentionally reaches `harness/archive/` must be reported as a limitation and cannot support a finding.
   - Keep the existing allowance to read a named archived path only when needed to resolve a specific finding. Change no check topic or finding rule.

6. **Use placeholders in README examples (Compliance-03 Proposal 4).**
   - In `harness/README.md` under `## Route a ticket`, change `node harness/scripts/run-ticket.mjs route Dev-T26` to `node harness/scripts/run-ticket.mjs route <ticket-id>` and change "Replace `Dev-T26` with the selected ticket ID." to "Replace `<ticket-id>` with the selected open ticket ID."
   - In `harness/README.md` under `## Run shared lifecycle commands`, replace every completed `Dev-T26` value in the examples with the `<ticket-id>` placeholder: `start`, `check`, `commit`, `closeout`, the illustrative run folder paths (`harness/runs/<ticket-id>-<timestamp>`), and the approval record's `"ticket"` value. Use `<run-folder>` where a complete illustrative run-folder argument is clearer. No example may name a completed ticket ID.
   - Keep commands, options, and lifecycle rules unchanged. Do not change the runner.

7. **Backlog measurement update.**
   - After implementation, measure the impacted role files with `wc -w`. If the recorded Evaluator or Implementor core or procedure measurements changed, update both item 3 rows in `harness/token-usage-backlog.md` to the new measured values.
   - Preserve Orchestrator records, history, and the pre-sizing safety condition. Keep item 3 `Partial` and state that only the Orchestrator, Evaluator, and Implementor contracts are split.
   - Do not claim that a target was met by moving a shared rule.

### Size targets

- The existing recorded targets remain: Evaluator core at most 3,400 words and core plus `procedures/evaluator/tool-run.md` at most 4,000 words; Implementor core at most 3,400 words and core plus `procedures/implementor/tool-run.md` at most 4,000 words.
- At authoring, `wc -w` measures 3,071 words for `harness/roles/evaluator.md`, 149 for `harness/roles/procedures/evaluator/tool-run.md`, 2,728 for `harness/roles/implementor.md`, and 128 for `harness/roles/procedures/implementor/tool-run.md`. `Agent-T78` merges first and changes these shared files, so measure after `Agent-T78` merges and after this ticket's implementation.
- If a required addition cannot fit a target without rule loss, report the measured count and the exact blocking rules in the handoff and stop for owner refinement. Do not exceed a target silently and do not claim a target is met.

### Review scenarios

Require the Implementor handoff and the Evaluator check to walk through at least these manual scenarios:

- S1 plain-line declaration guidance: `harness/README.md` and all three role contracts (`harness/roles/implementor.md`, `harness/roles/evaluator.md`, `harness/roles/auditor.md`) each contain the same plain-line sentence for `LEARNINGS:` and `LEARNINGS LOADED:` declarations, covering backticks, bullets, and code fences and requiring the first column. The handoff gate and declaration content rules are unchanged, and no declaration was added.
- S2 Implementor tool-managed check evidence: `harness/roles/procedures/implementor/tool-run.md` says `run-ticket.mjs check` runs every automatic and profile command once and keeps its logs, and that after implementation is ready the Implementor must not also run the same declared profile commands directly as final pre-handoff evidence. The handoff cites check log paths and exit statuses. Development test runs, commands outside the profile, and diagnostic reruns remain allowed. Manual runs, ticket-required checks, and check behavior are unchanged.
- S3 Evaluator tool-managed check rerun: `harness/roles/evaluator.md` under `## Verification and evidence` at the completion-check paragraph and `harness/roles/procedures/evaluator/tool-run.md` at the tool-managed full-run rule say a fresh successful `run-ticket.mjs check` invocation is the independent mechanical rerun for every automatic and profile command and its retained logs are evidence. The same declared profile commands are not run again unless the tool check failed or the command is outside the profile. The duties to judge the diff, inspect tests and acceptance criteria, confirm recorded results, and run checks outside the tool remain.
- S4 Compliance-03 path-scoped status and search guidance: `harness/checks/Compliance-03.md` under `## Commands and verification` names path-scoped `git ls-files` enumeration using the check's exclusions and `git status --short -- <paths>` for explicit in-scope paths. It states that whole-worktree `git status` belongs only to the Orchestrator's preflight clean-tree check and is not an Auditor check in an orchestrated run. It requires current-source searches to start from a `git ls-files` path list that excludes `harness/archive/**` and the check's excluded paths, and says a search that unintentionally reaches `harness/archive/` must be reported as a limitation and cannot support a finding. The existing allowance to read a named archived path only when needed to resolve a specific finding, and every topic, exclusion rule, finding rule, and gate requirement, remain unchanged.
- S5 README placeholder examples: `## Route a ticket` uses `route <ticket-id>` and "Replace `<ticket-id>` with the selected open ticket ID." `## Run shared lifecycle commands` examples for `start`, `check`, `commit`, `closeout`, run folders, and the approval record use `<ticket-id>` (and `<run-folder>` where applicable) and name no completed ticket ID. A search of README examples finds no completed `Dev-T26` or other completed ticket ID. Commands, options, lifecycle rules, and the runner are unchanged.
- S6 Agent-T78 changes preserved: all merged `Agent-T78` changes in the shared role files and backlog remain present and are not weakened or duplicated: isolated-copy trigger alignment, manual-recovery lane wording, moved-target lesson-status note wording, sentence-level split guidance, and the `Agent-T78` backlog measurements and history. If `Agent-T78` is not merged, the run stops and waits.
- S7 combined and unknown trigger behavior unchanged: procedure selectors, triggers, union selection, fail-closed behavior on unknown or ambiguous trigger state or missing procedure file, and manual and lightweight lane boundaries are unchanged. No rule is weakened or duplicated, and no loaded procedure depends on unloaded text; a core cross-reference is added only if needed.

### Lesson provenance

- `harness/lessons/lesson-Agent-T73-20261215-112115.md`, Proposal 1 — pending; not applied.
- `harness/lessons/lesson-Agent-T73-20261215-112115.md`, Proposal 2 — pending; not applied.
- `harness/lessons/lesson-Agent-T73-20261215-112115.md`, Proposal 3 — pending; not applied.
- `harness/lessons/lesson-Compliance-03-20261215-1334.md`, Proposal 1 — pending; not applied.
- `harness/lessons/lesson-Compliance-03-20261215-1334.md`, Proposal 2 — pending; not applied.
- `harness/lessons/lesson-Compliance-03-20261215-1334.md`, Proposal 4 — pending; not applied.

No additional duplicate proposals apply.

### Scope-gate allowances

For a full execution, list every exact implementation path the ticket requires outside the built-in commit-scope allowlist. Each path must already be declarable by the gate. This ticket assigns no gate extensions and requires no gate-source change. An allowance does not grant an Implementor permission to edit a lifecycle file.

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T79.md`
- `harness/tickets/done/Agent-T79.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/README.md`
- `harness/checks/Compliance-03.md`
- `harness/roles/auditor.md`
- `harness/roles/evaluator.md`
- `harness/roles/procedures/evaluator/tool-run.md`
- `harness/roles/implementor.md`
- `harness/roles/procedures/implementor/tool-run.md`
- `harness/token-usage-backlog.md`

All eight paths are already supported declarable paths in `harness/gates/commit-scope.java`. No path needs a new gate entry.

## Mechanical checks

For full execution, the Implementor runs these checks and the independent Evaluator reruns them. The profile checks add to the runner's automatic checks. They do not replace the required reviews or acceptance criteria.

Durable automated tests: None beyond the profile gate self-tests. The changed behavior is role-contract prose and check-definition guidance that an agent interprets, so the required review is manual.

Required commands, all from the repository root:

- `java harness/gates/commit-scope.java --self-test`: exits 0.
- `java harness/gates/preflight.java --self-test`: exits 0.
- Harness-only and documentation-only change: no backend or frontend application builds or tests are required; state that explicitly in the handoff.

Required review:

- Confirm `frontend/node_modules/.bin/prettier` is available. Run `make -o install format-markdown FILES="<exact repo-relative Markdown paths changed in the commit>"`, review the exact changed-file list, and run `git diff --check` and `git diff --cached --check`.
- Check that every relative Markdown link in each changed Markdown file resolves from that file's own directory. Record the result.
- Run `git diff --name-only <baseline>..<implementation>` and confirm it contains only the eight profile paths. At closeout, the ticket move and ledger update add only `harness/plan.md`, `harness/tickets/Agent-T79.md`, and `harness/tickets/done/Agent-T79.md`. Confirm no other file changed.
- Run `wc -w` on the impacted role files and compare the Evaluator and Implementor core and procedure values with item 3 of `harness/token-usage-backlog.md`. Confirm that both item 3 rows record the new measured values when a value changed, preserve Orchestrator records, history, and the pre-sizing safety condition, keep item 3 `Partial`, state that only the Orchestrator, Evaluator, and Implementor contracts are split, and change no other row or section.
- Check the README examples: no example in `harness/README.md` names `Dev-T26` or any other completed ticket ID. The route example uses `<ticket-id>` and the sentence "Replace `<ticket-id>` with the selected open ticket ID." The lifecycle examples use `<ticket-id>` (and `<run-folder>` where applicable) for `start`, `check`, `commit`, `closeout`, run folders, and the approval record.
- Verify that `Agent-T78` is merged before implementation. If it is not merged, stop and wait for it; do not weaken or duplicate its changes.
- Walk through scenarios S1 through S7 in the handoff and record each result. Confirm plain-line declaration guidance in the README and all three role contracts, Implementor check-log evidence and no duplicate declared command run, Evaluator tool check rerun and no duplicate profile command, Compliance-03 path-scoped status and search guidance, README placeholder examples with no completed ticket IDs, preserved `Agent-T78` changes, and preserved combined and unknown trigger behavior.
- Confirm that no rule was weakened or duplicated, no procedure trigger or lane boundary changed, no loaded procedure depends on unloaded text, and every relative Markdown link still resolves.

Required review is manual because the changed behavior is role-contract and check-definition prose that an agent interprets. The Evaluator independently checks scenarios S1 through S7, links, formatting, changed paths, README examples, measurements, and acceptance criteria.

## One-time manual verification

None that requires a human. The scenario walk-through, link checks, README example checks, and measurements are agent-performed and Evaluator-checked.

## Acceptance criteria

The Evaluator judges the complete declared scope, not only passing commands.

- The `handoff-1.md` paragraph in `harness/README.md` and the learning-declaration instructions in `harness/roles/implementor.md`, `harness/roles/evaluator.md`, and `harness/roles/auditor.md` each state that every `LEARNINGS:` and `LEARNINGS LOADED:` declaration must be a plain line starting at the first column with the literal token and must not use backticks, a bullet, or a code fence. The handoff gate, declaration content rules, and existing declarations are unchanged.
- `harness/roles/procedures/implementor/tool-run.md` states that `run-ticket.mjs check` runs every automatic and profile command once and keeps its logs, and that after implementation is ready the Implementor must not also run the same declared profile commands directly as final pre-handoff evidence. The handoff cites the check log paths and exit statuses for those commands. Running tests during development, running commands outside the profile, and rerunning a command to diagnose a failure remain allowed. Manual runs, ticket-required checks, and check behavior are unchanged. The rule is not duplicated in the core; any core cross-reference exists only to keep the core and loaded-procedure dependency valid.
- The completion-check paragraph in `harness/roles/evaluator.md` under `## Verification and evidence` and the tool-managed full-run rule in `harness/roles/procedures/evaluator/tool-run.md` state that a fresh successful `run-ticket.mjs check` invocation is the independent mechanical rerun for every automatic and profile command and that its retained logs are evidence for those commands. The same declared profile commands are not run again unless the tool check failed or the command is outside the profile. The duties to judge the diff, inspect tests and acceptance criteria, confirm recorded results, and run any check the tool does not cover remain.
- In `harness/checks/Compliance-03.md` under `## Commands and verification`, the bounded-command sentence is replaced with path-scoped forms: enumerate current files with `git ls-files` using the check's exclusions, and read working-tree state only for explicit in-scope paths with `git status --short -- <paths>`. The check states that whole-worktree `git status` belongs only to the Orchestrator's preflight clean-tree check and is not an Auditor check in an orchestrated run. It also requires current-source searches to start from a `git ls-files` path list that excludes `harness/archive/**` as well as the check's excluded paths, and states that a search that unintentionally reaches `harness/archive/` must be reported as a limitation and cannot support a finding. The existing allowance to read a named archived path only when needed to resolve a specific finding, and every topic, exclusion rule, finding rule, and gate requirement, are unchanged.
- `harness/README.md` under `## Route a ticket` uses `node harness/scripts/run-ticket.mjs route <ticket-id>` and the sentence "Replace `<ticket-id>` with the selected open ticket ID." All examples under `## Run shared lifecycle commands` use `<ticket-id>` (and `<run-folder>` where applicable) for the completed `Dev-T26` values in `start`, `check`, `commit`, `closeout`, illustrative run folder paths, and the approval record; no example names `Dev-T26` or another completed ticket ID. Commands, options, lifecycle rules, and the runner are unchanged.
- Both item 3 rows in `harness/token-usage-backlog.md` record the new measured Evaluator or Implementor core or procedure values when those measurements changed. Orchestrator records, history, and the pre-sizing safety condition are preserved. Item 3 stays `Partial`, states that only the Orchestrator, Evaluator, and Implementor contracts are split, and does not claim a target was met by moving a shared rule.
- `Agent-T78` is merged before implementation, and all its changes in the shared role files and backlog remain intact. No `Agent-T78` requirement is weakened or duplicated. If `Agent-T78` is not merged, the run stops and waits.
- Scenarios S1 through S7 are walked through in the handoff and independently checked by the Evaluator. Plain-line declaration guidance in the README and all three role contracts, Implementor check-log evidence and no duplicate declared command run, Evaluator tool check rerun and no duplicate profile command, Compliance-03 path-scoped status and search guidance, README placeholder examples with no completed ticket IDs, preserved `Agent-T78` changes, and unchanged combined and unknown trigger behavior all pass.
- No rule is weakened or duplicated, no procedure trigger or lane boundary changed, no loaded procedure depends on unloaded text, and lifecycle, check, and gate semantics change only as the six named clarifications require.
- All changed Markdown is Prettier-formatted, every relative Markdown link in each changed file resolves from its own directory, and `git diff --check` and `git diff --cached --check` pass. The implementation changes only the eight profile paths; at closeout only the ticket move and plan row change.
- `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test` pass. Harness-only work requires no backend or frontend builds or tests.
- Each changed file stays within its recorded size target. Evaluator core is at most 3,400 words and core plus `procedures/evaluator/tool-run.md` is at most 4,000 words; Implementor core is at most 3,400 words and core plus `procedures/implementor/tool-run.md` is at most 4,000 words. If a required addition cannot fit without rule loss, the handoff reports the measured count and exact blocking rules and the run stops for owner refinement; no target is exceeded silently or claimed as met.
- The six lesson associations start at `pending; not applied`. The Orchestrator reconciles each only after an independent passing evaluation and current owning-document verification, verifies the ticket and owning-document references resolve, preserves unresolved status for failed, stopped, awaiting-human, partial, ambiguous, or unverified work, and keeps retries idempotent. No lesson file or `Agent-T45` is edited.
- Behavior and files outside the declared scope are unchanged. No other role contract or wrapper, application code, product behavior, API contract, generated file, dependency, gate or runner behavior, ticket status rule, other ticket spec, policy, lesson file, `Agent-T45`, or unrelated proposal changes, and Compliance-03 Proposal 3 is not applied.

## Optional: Specification changes

None.
