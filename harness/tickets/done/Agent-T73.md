# Agent-T73. Harden tool-managed run-log and closeout-topic checks

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/scripts/run-ticket.mjs",
    "harness/scripts/run-ticket.node-test.mjs",
    "harness/README.md",
    "harness/roles/orchestrator.md"
  ],
  "checks": [
    {
      "cwd": ".",
      "argv": ["node", "--check", "harness/scripts/run-ticket.mjs"]
    },
    {
      "cwd": ".",
      "argv": ["node", "--test", "harness/scripts/run-ticket.node-test.mjs"]
    },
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

Tool-managed closeout can accept a run log whose operational bullets are out of timestamp order because `toolRecordCheck` in `harness/scripts/run-ticket.mjs` does not apply the timestamp-order check that `manualRecordCheck` applies. An accepted closeout also does not name who updates a tracked lesson proposal's `Application Status` in the ignored source lesson file after independent evaluation and owning-document verification. After closeout adds only learning topic files under `learnings/`, `check` reruns every automatic and profile command even when all non-topic inputs are unchanged.

This ticket applies Proposals 1, 2, and 3 in `harness/lessons/lesson-Agent-T72-20261215-103010.md` without changing lifecycle policy, check semantics, or run state beyond what each proposal states.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket. Change only the four exact paths in the execution profile. Do not change any other file during implementation.
- Do not change lifecycle policy, application code, product behavior, API contracts, generated files, dependencies, gate behavior, unrelated role contracts, other ticket specs, or other policy. Do not modify any lesson file. Do not resolve unrelated ambiguities.
- Existing candidate pre-sizing work and other pending lesson proposals are outside scope.
- Prerequisites: None.

### Proposal 1: Ordered operational bullets in tool-managed run records

- In `harness/scripts/run-ticket.mjs`, change `toolRecordCheck` so every operational timestamp line in a tool-managed `run.log` must be a single Markdown `- ` bullet with a valid timestamp. Require every operational timestamp to be the same as or later than the preceding operational timestamp, matching `manualRecordCheck`.
- Keep the existing checks in `toolRecordCheck` for implementation SHA, successful check state, handoff, approval conflicts, and done outcome.
- Keep the existing late-correction rule: a discovered ordering error is fixed only by appending a current-time correction; never rewrite earlier entries. Do not relax or change `manualRecordCheck`, and do not change run state or add a runner mutation command.
- Update the `tool-record-check` description in `harness/README.md` to state the ordered-bullet, valid-timestamp, and nondecreasing-timestamp requirements.
- Add durable tests in `harness/scripts/run-ticket.node-test.mjs` for an out-of-order operational bullet rejected before closeout acceptance, an operational timestamp line that is not a single `- ` bullet rejected, an invalid timestamp rejected, and equal and increasing timestamps accepted. Existing valid tool-managed runs and existing tests must still pass. Assert that a failure leaves run state, Git state, and the log unchanged.

### Proposal 2: Record who updates lesson Application Status after closeout

- In `harness/roles/orchestrator.md`, under `### Learner dispatch and proposal status`, state that when an accepted closeout applied a tracked proposal and the independent Evaluator pass verified it in the owning document, the Orchestrator updates that proposal's `Application Status` in the ignored source lesson file before reporting the run complete, and cites the implementation SHA, evaluation artifact, and owning document there.
- State that because `harness/lessons/` is ignored by Git, this update needs no commit and no scope allowance. It is not an implementation edit, so an implementation-time bar on lesson edits does not block it. If the owner reserves this update for a separate authorized step, name that step in the same paragraph and say where the pending update is tracked.
- Keep the rule that failed, stopped, awaiting-human, partial, ambiguous, or unverified work stays pending or tracked. Do not change other core rules or add a procedure.

### Proposal 3: Topic-only closeout check without rerunning every command

- In `harness/scripts/run-ticket.mjs`, add an explicit closeout-topic check path after a successful committed check and independent acceptance for the case where the only changed paths since that successful check are new or updated files matching `learnings/<lowercase-kebab-case-name>.md`.
- Use the documented subcommand `check-topics <run-folder>` and document it in `harness/README.md`. Keep the default `check` command and its full rerun behavior unchanged.
- The topic-only path must verify the exact topic paths, exact topic bytes, Prettier formatting, and that every non-topic input is unchanged. Then record the topic evidence in the run state or check evidence without executing the automatic or profile check commands. Preserve the approval binding to the active ticket hash and exact implementation SHA, and let a normal closeout use that fresh successful evidence.
- Keep the full rerun for any non-topic change, implementation drift, failed check, amended ticket, missing previous successful committed check, or any unknown or ambiguous state. Do not weaken topic binding, formatting checks, the existing check freshness rules, or scope rules.
- Update `harness/README.md` in the full-lane learning closeout rules to describe `check-topics`, what it verifies, its prerequisite (a fresh successful committed check and independent acceptance), and the cases that still require a full `check` rerun.
- Add durable tests in `harness/scripts/run-ticket.node-test.mjs` using temporary repositories and the public CLI. The topic-only path succeeds and records the exact topic paths and bytes without rerunning a profile command; prove the profile command is not executed with a side-effect marker. Reject a changed non-topic file, changed topic bytes after the recorded check, invalid or non-kebab-case topic paths, a missing prior successful committed check, a registered amendment, and an unformatted topic. Permit closeout with fresh topic evidence and unchanged approval. Keep all existing runner tests passing.

### Lesson provenance

- `harness/lessons/lesson-Agent-T72-20261215-103010.md`, Proposal 1: pending; not applied.
- `harness/lessons/lesson-Agent-T72-20261215-103010.md`, Proposal 2: pending; not applied.
- `harness/lessons/lesson-Agent-T72-20261215-103010.md`, Proposal 3: pending; not applied.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T73.md`
- `harness/tickets/done/Agent-T73.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/scripts/run-ticket.mjs`
- `harness/scripts/run-ticket.node-test.mjs`
- `harness/README.md`
- `harness/roles/orchestrator.md`

All four paths are already supported exact declarations in the current commit-scope gate. No ticket-assigned gate extension is needed.

## Mechanical checks

For full execution, the Implementor runs these checks and the independent Evaluator reruns them. The profile checks add to the runner's automatic checks. They do not replace the required reviews or acceptance criteria.

Durable automated tests:

- In `harness/scripts/run-ticket.node-test.mjs`, use temporary repositories and the public CLI to prove that `tool-record-check` rejects a tool-managed run log with an out-of-order operational bullet before closeout acceptance. It accepts equal and increasing operational timestamps. It rejects an operational timestamp line that is not a single `- ` bullet and rejects an invalid timestamp. Assert that each rejection leaves run state, Git state, and the log unchanged, and keep existing valid tool-managed run tests and the complete suite passing.
- In `harness/scripts/run-ticket.node-test.mjs`, use a temporary repository and the public CLI to prove the `check-topics` success path. After a successful committed check and independent acceptance, add only new or updated kebab-case topic files under `learnings/`. Assert that `check-topics` succeeds, records the exact topic paths and bytes in the run state or check evidence, and does not execute the ticket's profile command. Prove the profile command was not executed with a side-effect marker file. Assert that closeout succeeds with the fresh topic evidence and an unchanged approval bound to the active ticket hash and implementation SHA.
- In `harness/scripts/run-ticket.node-test.mjs`, use temporary repositories and the public CLI to prove that `check-topics` rejects a changed non-topic file, changed topic bytes after the recorded check, invalid or non-kebab-case topic paths, a run without a prior successful committed check, a run after a registered amendment, and an unformatted topic. Assert that each rejection returns a nonzero status, records no fresh successful evidence, and executes no profile command.

Required commands, all from the repository root:

- `node --check harness/scripts/run-ticket.mjs`: exits 0.
- `node --test harness/scripts/run-ticket.node-test.mjs`: the complete suite passes, not a filtered subset.
- `java harness/gates/commit-scope.java --self-test`: exits 0.
- `java harness/gates/preflight.java --self-test`: exits 0, including the `dispatch-guidance` scenario.
- Harness-only change: no backend or frontend application build or test checks are required; state that explicitly.
- Confirm `frontend/node_modules/.bin/prettier` is available. Run `make -o install format-markdown FILES="harness/README.md harness/roles/orchestrator.md"`, review the exact changed-file list, and run `git diff --check` and `git diff --cached --check`.
- Check that every relative Markdown link in each changed Markdown file resolves from that file's directory. Record the result.
- Run `git diff --name-only <baseline>..<implementation>` and confirm it contains only the four profile paths. At closeout, the ticket move and ledger update add only `harness/plan.md`, `harness/tickets/Agent-T73.md`, and `harness/tickets/done/Agent-T73.md`. Confirm no other file changed.

Required review:

- Confirm from source and tests that `toolRecordCheck` keeps its existing implementation SHA, successful check state, handoff, approval conflict, and done outcome checks, and that `manualRecordCheck` is unchanged.
- Confirm from source and tests that the default `check` command still reruns all automatic and profile commands and that `check-topics` covers only the topic-only case. Confirm it keeps the full rerun for a non-topic change, implementation drift, failed check, amended ticket, missing prior successful committed check, and unknown or ambiguous state.
- Confirm `harness/README.md` and `harness/roles/orchestrator.md` agree with the implemented behavior, existing freshness and scope rules, and the other core rules. No lesson file changes.

## One-time manual verification

None that requires a human. The tests and source review cover the behavior.

## Acceptance criteria

The Evaluator judges the complete declared scope, not only passing commands.

- `toolRecordCheck` in `harness/scripts/run-ticket.mjs` requires every operational timestamp line in a tool-managed `run.log` to be a single Markdown `- ` bullet with a valid timestamp and requires every operational timestamp to be the same as or later than the preceding one, matching `manualRecordCheck`. It keeps the existing implementation SHA, successful check state, handoff, approval conflict, and done outcome checks. The `tool-record-check` description in `harness/README.md` states the ordered-bullet, valid-timestamp, and nondecreasing-timestamp requirements. `manualRecordCheck` is unchanged, the late-correction rule is preserved, no run state or runner mutation command is added, and the durable tests prove the required acceptance and rejection cases and unchanged state on failure.
- `harness/roles/orchestrator.md` states under `### Learner dispatch and proposal status` that the Orchestrator updates a tracked proposal's `Application Status` in the ignored source lesson file before reporting the run complete when an accepted closeout applied the proposal and the independent Evaluator pass verified it in the owning document, citing the implementation SHA, evaluation artifact, and owning document there. It states that the ignored path needs no commit or scope allowance and that the implementation-time lesson-edit bar does not block it, names the separate authorized step if the owner reserves the update, and records where pending updates are tracked. The pending or tracked rule for failed, stopped, awaiting-human, partial, ambiguous, or unverified work is preserved. No other core rule or procedure is added.
- `harness/scripts/run-ticket.mjs` exposes `check-topics <run-folder>` for the case after a successful committed check and independent acceptance where the only changed paths are new or updated files matching `learnings/<lowercase-kebab-case-name>.md`. The path verifies the exact topic paths, exact topic bytes, Prettier formatting, and that every non-topic input is unchanged. It records the topic evidence in the run state or check evidence without executing automatic or profile check commands, preserves the approval binding to the active ticket hash and exact implementation SHA, and lets a normal closeout use that fresh successful evidence. The default `check` command and its full rerun behavior are unchanged. The full rerun remains for any non-topic change, implementation drift, failed check, amended ticket, missing previous successful committed check, and unknown or ambiguous state. Topic binding, formatting checks, check freshness rules, and scope rules are not weakened. `harness/README.md` describes `check-topics`, what it verifies, its prerequisite, and the cases that still require a full `check` rerun.
- The durable tests in `harness/scripts/run-ticket.node-test.mjs` use temporary repositories and the public CLI and cover the required tool-record-check and `check-topics` success and rejection cases. The `check-topics` success test proves with a side-effect marker that the profile command did not run, verifies recorded topic paths and bytes, and permits closeout with fresh topic evidence and unchanged approval. All existing runner tests still pass.
- The complete `node --test harness/scripts/run-ticket.node-test.mjs` suite and `node --check harness/scripts/run-ticket.mjs` pass from the repository root. The gate self-tests `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test` pass. Harness-only work requires no backend or frontend application build or test checks. Changed Markdown is Prettier-formatted, relative links resolve, and `git diff --check` and `git diff --cached --check` pass. The implementation changes only the four profile paths; only the ticket move and plan row change at closeout.
- The updated `harness/README.md` text and `harness/roles/orchestrator.md` text agree with the implemented runner behavior and with the existing lifecycle, freshness, and scope rules. They introduce no duplicate or contradictory rule, and no other role contract or procedure changes.
- Behavior outside the declared scope is unchanged. No lifecycle policy, check semantics, run state beyond the three proposals, application code, product behavior, API contract, generated file, dependency, gate behavior, unrelated role contract, other ticket spec, lesson file, or other policy changes. Existing candidate pre-sizing work and other pending lesson proposals remain outside scope. Any implementation failure or unverified result stops for disposition without being reported as complete.
- Each of the three lesson provenance associations remains `pending; not applied` in this ticket, and no lesson file is edited. Reconcile an association only after an independent passing evaluation and current owning-document verification, and record evidence and links without resolving unrelated proposals. Failed, stopped, awaiting-human, partial, ambiguous, or unverified work stays pending or tracked, and retries are idempotent.

## Optional: Specification changes

None.
