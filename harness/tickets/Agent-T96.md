# Agent-T96. Validate learning declarations and tool-managed check evidence

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/README.md",
    "harness/gates/handoff-complete.java",
    "harness/roles/implementor.md",
    "harness/roles/procedures/implementor/tool-run.md",
    "harness/roles/procedures/evaluator/tool-run.md",
    "harness/token-usage-backlog.md"
  ],
  "checks": [
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/handoff-complete.java", "--self-test"]
    },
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
      "argv": ["node", "--test", "harness/scripts/run-ticket.node-test.mjs"]
    }
  ]
}
```

## Intent

Five pending lesson proposals describe validation and documentation gaps in learning declarations and tool-managed check evidence. `harness/lessons/lesson-Agent-T87-20261220-2126.md`, Proposal 1 records that `harness/gates/handoff-complete.java` accepts a `LEARNINGS LOADED:` list whose last path ends with a period, so the Orchestrator had to detect the invalid path by hand and spend a second dispatch. Proposal 2 records that the Implementor contract and `harness/README.md` do not tell the writer to use bare paths without trailing punctuation. `harness/lessons/lesson-Agent-T90-20261221-0929.md`, Proposal 2 records that `harness/roles/procedures/implementor/tool-run.md` does not name the runner's automatic Markdown formatting logs as the tool-managed Prettier step. `harness/lessons/lesson-Bug-T21-20261221-0808.md`, Proposal 1 records that `harness/roles/procedures/evaluator/tool-run.md` does not require a fresh backend test rerun when the retained log reports Gradle `test` as `UP-TO-DATE`. Proposal 2 records that `harness/README.md` does not state that a rejected `check-topics` attempt clears the previous successful check or the required approval write order.

This ticket implements those five proposals in `harness/gates/handoff-complete.java`, `harness/roles/implementor.md`, `harness/README.md`, `harness/roles/procedures/implementor/tool-run.md`, and `harness/roles/procedures/evaluator/tool-run.md`. It also requires the changed split role files to stay within their recorded word targets and requires item 3 of `harness/token-usage-backlog.md` to record the post-implementation measurements.

Authoring `wc -w` measurements on HEAD `46c0d69eb42eef083107f1c10afc888d1426d3de`: `harness/roles/implementor.md` 3,381 words, `harness/roles/procedures/implementor/tool-run.md` 577 words, and Implementor core plus `tool-run.md` 3,958 words against targets of 3,400 and 4,000; `harness/roles/evaluator.md` 3,384 words, `harness/roles/procedures/evaluator/tool-run.md` 273 words, and Evaluator core plus `tool-run.md` 3,657 words against targets of 3,400 and 4,000. Item 3 records the same values.

Affected roles and surfaces: the Implementor core `harness/roles/implementor.md`, the selected Implementor procedure `harness/roles/procedures/implementor/tool-run.md`, the selected Evaluator procedure `harness/roles/procedures/evaluator/tool-run.md`, the shared command reference `harness/README.md`, the handoff-completeness gate `harness/gates/handoff-complete.java`, and item 3 of `harness/token-usage-backlog.md`. The Evaluator core `harness/roles/evaluator.md`, the existing Evaluator `continuations-and-amendments.md` rule used as the wording source, the runner, the runner tests, all other procedures, wrappers, checks, templates, the lightweight contract, application code, API contracts, generated files, dependencies, and other tickets remain unchanged. No report source exists for this ticket.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket with `changeClass: standard`. Change only the six exact implementation paths in the execution profile. Do not change any other file during implementation. Do not create a new role, procedure, script, template, or test file. Do not add a dependency, network service, watcher, or launcher. Do not change backend or frontend application behavior, API contracts, generated contracts or types, or other tickets.
- Complete the already-split contract rule: the Implementor and Evaluator contracts are already split into mandatory cores and selected conditional procedures. The only selected procedure paths whose rules this ticket changes are `harness/roles/procedures/implementor/tool-run.md` and `harness/roles/procedures/evaluator/tool-run.md`, both with the exact selector trigger "The run is a tool-managed full-lane run with an explicit execution profile; for an owner-authorized manual recovery, only the preserved stopped run stays tool-managed." List both selected procedure paths under `Scope-gate allowances` and in `Execution profile.paths`. No other selected procedure path changes. The Implementor core and selected `implementor/tool-run.md` procedure must agree: the core's learning, formatting, scope, and ownership rules govern, and `tool-run.md` adds only the bounded tool-managed details defined in this ticket without conflicting with, weakening, or overriding the core. The Evaluator core and selected `evaluator/tool-run.md` procedure must agree: the core's independent mechanical rerun and evidence rules govern, and `tool-run.md` adds only the bounded `UP-TO-DATE` rerun exception defined in this ticket without conflicting with, weakening, or overriding the core. No selector trigger or content summary change is required; if a change becomes necessary, stop for owner refinement rather than editing the selector table.
- Scope-gate classification: all six exact implementation paths are exact declarable paths in the current `harness/gates/commit-scope.java`, not built-in paths. List all six under `Additional implementation paths` and in `Execution profile.paths`. No gate change, new declarable path, or ticket-assigned gate extension is requested. Do not edit the gate, allowances input, or scope rules.
- Preserve every existing rule, constraint, link, message, bullet form, declaration rule, check, and ownership boundary outside the requested additions. Do not weaken or duplicate rules, add new policy, or edit lesson files. Do not change the runner behavior or its tests, the automatic check commands, or any profile command. Do not edit `harness/roles/evaluator.md`, `harness/roles/procedures/evaluator/continuations-and-amendments.md`, `harness/scripts/run-ticket.mjs`, or `harness/scripts/run-ticket.node-test.mjs`.

### Handoff gate validation of `LEARNINGS LOADED:`

In `harness/gates/handoff-complete.java`, change the `LEARNINGS LOADED:` validation so that after the literal `LEARNINGS LOADED:` prefix the only accepted values are `none` or a comma-separated list of trimmed entries that each match `^learnings/[A-Za-z0-9._-]+\.md$`.

- Reject every other value, including any entry that ends with a period or other trailing punctuation, an empty entry, extra non-list text, a backticked value, a bulleted value, a code-fenced value, or a path with an extra slash.
- Keep the first-column plain-line rule, the single-declaration rule, the `LEARNINGS: candidates` and `LEARNINGS: none - <specific reason>` checks, the three handoff headings, and every existing self-test fixture result unchanged.
- Add self-test fixtures for an accepted comma-separated list of bare `learnings/<topic>.md` paths and for a rejected list whose last entry ends with a period. Keep the existing `complete blocked handoff`, `empty loaded declaration`, `invalid loaded declaration`, `bulleted learning declaration`, and `fenced learning declarations` fixtures and their expected results unchanged.
- Change the `LEARNINGS LOADED:` failure text to state the exact accepted form: `none` or a comma-separated list of bare `learnings/<topic>.md` paths, with no trailing punctuation. Keep the failure conditions and exit status behavior unchanged.

### Bare path-list wording for `LEARNINGS LOADED:`

In `harness/roles/implementor.md`, in the paragraph beginning `Follow [technical learning capture](../../learnings/README.md): consume relevant topics before implementation.`, add this exact sentence to the `LEARNINGS LOADED:` rule: ``Write each path bare as `learnings/<topic>.md`, separate the paths with commas, and do not add a trailing period or other punctuation.`` Keep the `none` form, the plain-line rule, and the other learning declaration rules in that paragraph unchanged.

In `harness/README.md`, in the paragraph beginning ``Write `handoff-N.md` in the run folder, where `N` is the pass number starting at 1.``, add the same clause to the handoff format sentence that repeats the `LEARNINGS LOADED:` declaration rule. Keep the `none` form, the plain-line rule, the `LEARNINGS: candidates` list rule, and the other handoff rules in that paragraph unchanged.

### Tool-managed Prettier evidence

In `harness/roles/procedures/implementor/tool-run.md`, in the paragraph beginning ``For a tool-managed full run, use the supplied run folder with the shared `check` and `commit` commands.``, add one sentence that in a tool-managed full-lane run the runner's automatic Markdown formatting commands are the ticket's Prettier formatting step.

- State that `check-<attempt>/01-format-markdown.log` (the runner's `prettier --write` on the changed Markdown paths before commit) and `check-<attempt>/01-format-markdown-check.log` (the runner's `prettier --check` on a committed tree) satisfy the core's `make -o install format-markdown FILES=...` requirement, so the Implementor cites those exact retained logs in the handoff and does not run the `make` command again for handoff evidence.
- Keep the requirement that Markdown files stay formatted and `git diff --check` passes. Keep the runner commands, the core Prettier rule, the ticket's explicit checks, and the check and commit behavior unchanged.

### Fresh backend test rerun for `UP-TO-DATE` evidence

In `harness/roles/procedures/evaluator/tool-run.md`, in the paragraph beginning ``For a tool-managed full run, rerun mechanical checks with `node harness/scripts/run-ticket.mjs check <run-folder>`.``, add a rule for a retained `backend-test` log that shows the Gradle `test` task as `UP-TO-DATE` or otherwise not executed.

- State that the Evaluator must not treat that log as independent test evidence.
- State that the Evaluator must rerun the backend suite from `backend/` with `./gradlew test --rerun-tasks` (or `cleanTest test`) before a `pass` and report the observed totals.
- State that this fresh rerun is allowed even though the tool check already ran `./gradlew test`.
- Reuse the wording of the existing rule in `harness/roles/procedures/evaluator/continuations-and-amendments.md`: a task reported `UP-TO-DATE` has not been re-executed, so do not quote its report totals as your own observation, and report the totals you observed.
- Keep the rest of the procedure, the existing Evaluator core rule, the automatic check commands, and the profile commands unchanged. Keep `continuations-and-amendments.md` unchanged and confirm both procedures state the same rule.

### `check-topics` failure effect and approval ordering

In `harness/README.md`, in the paragraph beginning ``After the Orchestrator writes and verifies the final topic files, run `check-topics` on the run folder when a fresh successful committed check and independent acceptance already exist.``, add a sentence that a rejected `check-topics` attempt clears the previous successful check in the run state, so a retry needs a full `check` rerun, and that the Orchestrator must write and validate the bound `approval.json` before the first `check-topics` attempt.

Keep the existing `check-topics` rules and do not change the runner behavior or its tests. Keep `harness/scripts/run-ticket.mjs` and `harness/scripts/run-ticket.node-test.mjs` unchanged.

### Size targets, tightening, and backlog measurement update

- Keep the recorded targets unchanged without owner approval: `harness/roles/implementor.md` has at most 3,400 words; `harness/roles/implementor.md` plus `harness/roles/procedures/implementor/tool-run.md` has at most 4,000 words together; `harness/roles/evaluator.md` has at most 3,400 words; and `harness/roles/evaluator.md` plus `harness/roles/procedures/evaluator/tool-run.md` has at most 4,000 words together. Do not change these target values in the backlog or anywhere else.
- Authoring baseline measured with `wc -w` on HEAD: Implementor core 3,381 words, Implementor `tool-run.md` 577 words, core plus `tool-run.md` 3,958 words; Evaluator core 3,384 words, Evaluator `tool-run.md` 273 words, core plus `tool-run.md` 3,657 words. Item 3 of `harness/token-usage-backlog.md` currently records those values.
- Add the requirements above concisely and without duplicating rules across cores and procedures, and apply meaning-preserving tightening to the affected role files sufficient to keep each core and core-plus-`tool-run.md` count within the recorded targets after all additions. Tightening must preserve every existing and new obligation in meaning. Do not drop or weaken any rule, and do not meet a target by moving a shared rule to a procedure.
- If a target cannot be met without dropping an obligation or moving a shared rule, report the measured count and the exact blocking rules in the handoff and stop for owner refinement. Do not exceed a target silently and do not claim that a target is met. The backlog then records the stop result instead of a false claim.
- After implementation and fresh `wc -w` measurements, update item 3 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` in `harness/token-usage-backlog.md` with the post-implementation measured Implementor core and core-plus-`tool-run.md` values and Evaluator core and core-plus-`tool-run.md` values. This is an explicitly declared owning-file implementation update, not a closeout-only edit: perform it in implementation after the final measurements so the recorded values match the final implementation. Keep the Orchestrator and other role measurements, the owner decisions, the target values, the pre-sizing safety condition, and all other rows and sections unchanged.
- Keep item 3 status `Implemented` when both role targets are met and the measurements are updated. If the run stops for owner refinement, record the measured counts and the exact blocking rules as the stop result, not a false claim that a target is met.

### Preservation and review scenarios

Require the Implementor handoff and the Evaluator verdict to walk through each scenario below, naming the existing artifacts where useful and confirming that the changed files cover each case without weakening required records, gates, or ownership boundaries.

- R1 Handoff declaration gate: use `harness/runs/Agent-T87-20261220-2126/handoff-1.md` and its bare comma-separated `LEARNINGS LOADED:` list, and a trailing-period variant of that line. Confirm the accepted list passes, the trailing-period list fails with exit 1 and failure text that states the exact accepted form, `LEARNINGS LOADED: none` still passes, and the existing fixture results are unchanged.
- R2 Bare path-list wording: inspect the `LEARNINGS LOADED:` rules in `harness/roles/implementor.md` and `harness/README.md`. Confirm both contain the bare-path, comma-separated, no-trailing-punctuation clause, and confirm the `none` form, plain-line rule, and other learning declaration rules are unchanged.
- R3 Tool-managed Prettier evidence: use `harness/runs/Agent-T90-20261221-0929/check-1/01-format-markdown.log` and `harness/runs/Agent-T90-20261221-0929/check-2/01-format-markdown-check.log`. Confirm the Implementor procedure names those exact log forms as the tool-managed Prettier step, requires citing them in the handoff, forbids running `make` again for handoff evidence, and preserves the formatting and `git diff --check` requirements and the runner behavior.
- R4 Evaluator backend test evidence: use `harness/runs/Bug-T21-20261221-0808/check-1/01-backend-test.log` and `harness/runs/Bug-T21-20261221-0808/check-2/01-backend-test.log`, which show `> Task :test UP-TO-DATE`. Confirm the Evaluator procedure rejects that log as independent test evidence, requires the fresh `./gradlew test --rerun-tasks` or `cleanTest test` run from `backend/` before a `pass`, allows the rerun despite the earlier tool check, reports observed totals, and matches the wording in `continuations-and-amendments.md`. Confirm the automatic check commands and profile commands are unchanged.
- R5 `check-topics` failure effect and approval ordering: use `harness/runs/Bug-T21-20261221-0808/run.log`, which records the missing `approval.json` failure, the later missing previous successful committed check failure, and the full check rerun. Confirm the `harness/README.md` `check-topics` paragraph states that a rejected attempt clears the previous successful check, that a retry needs a full `check` rerun, and that the Orchestrator writes and validates the bound `approval.json` before the first `check-topics` attempt. Confirm the remaining `check-topics` rules and runner behavior are unchanged.
- R6 Word targets and backlog: run `wc -w` on `harness/roles/implementor.md`, `harness/roles/procedures/implementor/tool-run.md`, `harness/roles/evaluator.md`, and `harness/roles/procedures/evaluator/tool-run.md`. Confirm every core and core-plus-`tool-run.md` count is within its recorded target, item 3 in both backlog tables records the post-implementation values, the target values and other role measurements are unchanged, and tightening is meaning-preserving with no rule dropped, weakened, or moved.
- R7 Scope and preservation: confirm only the six execution profile paths change during implementation. Confirm the Implementor core and `tool-run.md` agree and the Evaluator core and `tool-run.md` agree. Confirm `harness/roles/evaluator.md`, `continuations-and-amendments.md`, all other procedure files, the runner, its tests, the commit-scope gate, wrappers, checks, templates, the lightweight contract, application code, API contracts, generated files, dependencies, and lesson files are unchanged.

### Lesson provenance

- `harness/lessons/lesson-Agent-T87-20261220-2126.md`, Proposal 1: pending; not applied.
- `harness/lessons/lesson-Agent-T87-20261220-2126.md`, Proposal 2: pending; not applied.
- `harness/lessons/lesson-Agent-T90-20261221-0929.md`, Proposal 2: pending; not applied.
- `harness/lessons/lesson-Bug-T21-20261221-0808.md`, Proposal 1: pending; not applied.
- `harness/lessons/lesson-Bug-T21-20261221-0808.md`, Proposal 2: pending; not applied.

These five proposals are the only lesson sources for this ticket. Other proposals in those lesson files, including `Agent-T90` Proposal 1, are out of scope and unchanged. No lesson file is edited or marked applied during implementation.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T96.md`
- `harness/tickets/done/Agent-T96.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/README.md`
- `harness/gates/handoff-complete.java`
- `harness/roles/implementor.md`
- `harness/roles/procedures/implementor/tool-run.md`
- `harness/roles/procedures/evaluator/tool-run.md`
- `harness/token-usage-backlog.md`

All six paths are exact declarable paths in the current `harness/gates/commit-scope.java`. None is built in, and no ticket-assigned gate extension is requested. The selected procedure paths whose rules this ticket changes are `harness/roles/procedures/implementor/tool-run.md` and `harness/roles/procedures/evaluator/tool-run.md`; both are listed in `Execution profile.paths` and here. No other selected procedure path changes.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks. The profile checks add to the runner's automatic checks. They do not replace the acceptance criteria.

Durable automated tests:

- `java harness/gates/handoff-complete.java --self-test`: exits 0 and prints the passing fixture list. It includes the existing 22 fixtures with unchanged expected results plus new fixtures for an accepted comma-separated bare path list (expected 0) and a rejected list ending with a period (expected 1). The failure message for a rejected loaded declaration states the exact accepted form.
- Existing `node --test harness/scripts/run-ticket.node-test.mjs`: exits 0. It confirms the unchanged runner behavior and its existing `check-topics` tests still pass. Do not change this test file or the runner.

Standard project checks (retain only those that apply):

- This is harness-only work: no backend or frontend application build or test checks are required; state that explicitly. Do not run backend or frontend application build or test commands for this ticket.
- Because the change touches `harness/gates/handoff-complete.java`, `harness/roles/`, `harness/README.md`, and `harness/token-usage-backlog.md`, run from the repository root `java harness/gates/handoff-complete.java --self-test`, `java harness/gates/commit-scope.java --self-test`, and `java harness/gates/preflight.java --self-test`; all must exit 0.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure, including paragraph boundaries at the named paragraphs in `harness/roles/implementor.md`, `harness/README.md`, `harness/roles/procedures/implementor/tool-run.md`, and `harness/roles/procedures/evaluator/tool-run.md`.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="harness/README.md harness/roles/implementor.md harness/roles/procedures/implementor/tool-run.md harness/roles/procedures/evaluator/tool-run.md harness/token-usage-backlog.md"` from the repository root, review the exact changed-file list, and run `git diff --check`.
- Measurement check: run `wc -w` on `harness/roles/implementor.md`, `harness/roles/procedures/implementor/tool-run.md`, `harness/roles/evaluator.md`, and `harness/roles/procedures/evaluator/tool-run.md`. Confirm each core and core-plus-`tool-run.md` count is within its recorded target and matches item 3 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` in `harness/token-usage-backlog.md`. Confirm the target values, other role measurements, owner decisions, and unrelated backlog content are unchanged.
- Text review: inspect the gate declaration parsing, failure text, and new fixtures against `Agent-T87` Proposal 1; inspect both bare-path wording paragraphs against `Agent-T87` Proposal 2; inspect the Implementor tool-run Prettier paragraph against `Agent-T90` Proposal 2; inspect the Evaluator tool-run `UP-TO-DATE` rule and compare its wording with `continuations-and-amendments.md` against `Bug-T21` Proposal 1; inspect the `check-topics` paragraph against `Bug-T21` Proposal 2. Confirm the Implementor core and selected procedure agree, the Evaluator core and selected procedure agree, no rule is dropped or weakened for a word target, and the runner, its tests, the automatic check commands, and the profile commands are unchanged.
- Scope-gate classification check: confirm all six implementation paths are exact declarable paths in the current `harness/gates/commit-scope.java` and none is built in. Confirm no gate, allowance input, or scope source changes.
- Changed-path review: run `git diff --name-only` between the recorded baseline and the implementation commit and confirm it contains only `harness/README.md`, `harness/gates/handoff-complete.java`, `harness/roles/implementor.md`, `harness/roles/procedures/implementor/tool-run.md`, `harness/roles/procedures/evaluator/tool-run.md`, and `harness/token-usage-backlog.md`. At closeout, the ticket move and ledger update change `harness/plan.md` for this ticket's lifecycle only and add `harness/tickets/Agent-T96.md` and `harness/tickets/done/Agent-T96.md`, plus standard verified learning-topic files when present. Preserve all existing unrelated plan rows, totals, and uncommitted plan content. Confirm no other file changed.

## One-time manual verification

None. The Implementor and Evaluator verify the gate fixtures, wording changes, measurement update, and preservation scenarios with the named self-tests, the existing Node test, `wc -w`, and source review. No human-only check applies.

## Acceptance criteria

- `harness/gates/handoff-complete.java` accepts only `none` or a comma-separated list of trimmed entries matching `^learnings/[A-Za-z0-9._-]+\.md$` after `LEARNINGS LOADED:` and rejects every other value, including any entry ending with a period. The failure text states the exact accepted form. New self-test fixtures cover an accepted list and a trailing-period rejection, and all existing fixture results, headings, single-declaration rule, first-column plain-line rule, and learning declaration rules are unchanged. `java harness/gates/handoff-complete.java --self-test` exits 0.
- `harness/roles/implementor.md` and the handoff format paragraph in `harness/README.md` both contain the bare-path, comma-separated, no-trailing-punctuation clause for `LEARNINGS LOADED:` and keep the `none` form, plain-line rule, and other learning declaration rules unchanged.
- `harness/roles/procedures/implementor/tool-run.md` names the runner's automatic Markdown formatting logs `check-<attempt>/01-format-markdown.log` and `check-<attempt>/01-format-markdown-check.log` as the tool-managed Prettier step that satisfies `make -o install format-markdown FILES=...`, requires citing those retained logs in the handoff, and forbids running `make` again for handoff evidence. The formatting requirement, `git diff --check`, runner commands, core Prettier rule, ticket checks, and check/commit behavior are unchanged.
- `harness/roles/procedures/evaluator/tool-run.md` rejects a `backend-test` log that reports Gradle `test` as `UP-TO-DATE` or otherwise not executed as independent test evidence, requires a fresh `./gradlew test --rerun-tasks` or `cleanTest test` run from `backend/` before a `pass`, allows that rerun despite the tool check, reports observed totals, and uses the same rule wording as `continuations-and-amendments.md`. Automatic check commands and profile commands are unchanged.
- The `check-topics` paragraph in `harness/README.md` states that a rejected `check-topics` attempt clears the previous successful check in the run state, so a retry needs a full `check` rerun, and that the Orchestrator must write and validate the bound `approval.json` before the first `check-topics` attempt. The remaining `check-topics` rules, runner behavior, and runner tests are unchanged.
- `wc -w` confirms Implementor core at most 3,400 words, Implementor core plus `tool-run.md` at most 4,000 words, Evaluator core at most 3,400 words, and Evaluator core plus `tool-run.md` at most 4,000 words. The targets are met by concise additions and meaning-preserving tightening; no rule is dropped, weakened, or moved to a procedure. If a target cannot be met without dropping an obligation or moving a shared rule, the handoff reports the measured count and exact blocking rules and the run stops for owner refinement; no target is exceeded silently or claimed as met.
- Item 3 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` in `harness/token-usage-backlog.md` records the post-implementation measurements, keeps the targets and other role measurements unchanged, keeps the owner decisions and pre-sizing safety condition, and changes no other row or section. If the run stops for owner refinement, the backlog records the stop result rather than a false claim.
- Only the six execution profile paths change during implementation. The Implementor core and selected procedure agree, the Evaluator core and selected procedure agree, and no other selected procedure path changes. At closeout, the ticket move and ledger update add only this ticket's lifecycle content in `harness/plan.md`, `harness/tickets/Agent-T96.md`, and `harness/tickets/done/Agent-T96.md`, plus standard verified learning-topic files when present. No runner, runner test, automatic check command, profile command, other procedure, gate, wrapper, check, template, application code, API contract, generated file, dependency, lesson file, or other ticket changes.
- The Implementor handoff and Evaluator verdict walk through review scenarios R1 through R7. The gate self-test, existing gate self-tests, `node --test harness/scripts/run-ticket.node-test.mjs`, Prettier formatting, `git diff --check`, measurement check, scope-gate classification check, and changed-path review pass or record the owner-refinement stop result.
- For lesson-provenance work, each exact proposal association is reconciled only after an independent passing evaluation and current owning-document verification. Verify both ticket and owning-document links resolve, preserve tracked or unresolved status for failed, stopped, awaiting-human, partial, ambiguous, or unverified work, and make retries idempotent. The Orchestrator records any follow-up ticket link or verified owning-document evidence and disposition; the Implementor does not edit lesson files or mark proposals applied.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
