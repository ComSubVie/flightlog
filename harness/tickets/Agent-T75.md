# Agent-T75. Split Implementor contract into core and conditional procedures

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    ".github/agents/implementor.agent.md",
    "harness/README.md",
    "harness/checks/Compliance-03.md",
    "harness/gates/CommitScopeTest.java",
    "harness/gates/commit-scope.java",
    "harness/roles/implementor.md",
    "harness/roles/procedures/implementor/api-and-contract.md",
    "harness/roles/procedures/implementor/browser-and-ui.md",
    "harness/roles/procedures/implementor/data-and-validation.md",
    "harness/roles/procedures/implementor/documentation-and-harness.md",
    "harness/roles/procedures/implementor/environment-and-boundaries.md",
    "harness/roles/procedures/implementor/plan-content-exception.md",
    "harness/roles/procedures/implementor/tool-run.md",
    "harness/roles/procedures/implementor/verification-patterns.md",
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

The Orchestrator contract was split into a short core plus conditional procedures under `harness/roles/procedures/orchestrator/` in Agent-T70 and Agent-T72. Agent-T74 splits the Evaluator contract in the same way. The Implementor contract at `harness/roles/implementor.md` is still one 6,346-word file loaded for every full-lane implementation, although most rules apply only to specific run states, evidence types, browser or UI work, API contracts, documentation, protected boundaries, or ticket-specific verification patterns.

Apply the same core-plus-procedures pattern to the Implementor contract only. Do not split other roles. At authoring, `wc -w harness/roles/implementor.md` measures 6,346 words. The pre-sizing safety condition in `harness/token-usage-backlog.md` applies to the size targets below.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket. Change only the 15 exact paths in the execution profile. Do not change any other file during implementation.
- Apply the split only to the Implementor contract. Do not split other roles.
- Do not change other role contracts or wrappers, application code, product behavior, API contracts, generated files, dependencies, gate or runner behavior, ticket status rules, `harness/README.md` unrelated text, other ticket specs, or policy. Do not modify any lesson file. Do not apply pending lesson proposals from other lessons. Do not resolve unrelated ambiguities.
- Prerequisite: `Agent-T74` (Evaluator contract split) must be merged first because both tickets edit the same shared harness files (`harness/README.md`, `harness/checks/Compliance-03.md`, `harness/gates/commit-scope.java`, `harness/gates/CommitScopeTest.java`, and `harness/token-usage-backlog.md`). If Agent-T74 is not merged when implementation is requested, stop and wait for it. Do not weaken or duplicate its changes.

### Core and procedure selector

- Replace `harness/roles/implementor.md` with a short mandatory core plus a deterministic procedure selector.
- The core must state that it is the mandatory Implementor core and that the eight procedure files are role-owned conditional parts of the same Implementor contract, not separate roles. Procedures add detail and cannot weaken core safety, ownership, evidence, scope, or handoff rules; the core governs.
- Include a procedure table with each procedure file, its exact load trigger, and a short content summary.
- The selector must require loading all matching procedures and only those, and loading the union for combined triggers. It must evaluate triggers from the ticket, the execution profile, the run state, the files to change, the required checks, the acceptance criteria, and any explicit caller instruction.
- The selector must require re-evaluating the triggers whenever the run state changes, including a revision, correction, continuation, amendment, owner instruction, or tool or manual change. When a loaded procedure or an owner instruction needs mechanics in another procedure, the selector must require loading that procedure too.
- Fail closed on an unknown, ambiguous, or missing trigger state, or a missing or unreadable procedure file. Never skip a procedure silently.
- Keep the lightweight-lane routing unchanged.
- Update the existing manual sentence so it matches the split: a ticket without an explicit execution profile does not load `tool-run.md`; it uses the core and any other matching procedures. Do not add a new manual-implementation procedure or new manual-implementation policy.
- The core must keep every rule that applies to every full-lane implementation, including at least: role identity and plan-group understanding; routing and lightweight boundary; technical learning capture and declaration; supported non-deprecated API diagnostics; demonstrated out-of-scope defect distinction; use of only the matching ticket specification; ticket branch and no branch switching; editing-tool discovery; conflicting-constraint and `DECISION NEEDED` handling; scope-gate allowance input immutability; path-to-requirement mapping and readiness; the `SPEC.md` exception; `harness/plan.md` and `harness/runs/` ownership, evidence, and handoff file rules; no destructive Git commands; `Status` and `Done on` ownership; plan read-only default; the dependency-restoration rule; general completion checks; the commit-message contract; durable-test and evidence mapping; the exact three handoff headings and handoff format; and model-tier guidance. If no single procedure trigger guarantees loading for a rule's situations, keep that rule in the core. Move only conditional detail.

### Procedures and load triggers

- `harness/roles/procedures/implementor/tool-run.md`: loaded when the ticket has an explicit execution profile (tool-managed full lane). It contains the tool-managed run instructions: use the supplied run folder and the shared `check` and `commit` commands, do not repeat manual staging, gate, or commit steps, the tool owns lifecycle ledger edits, and a failed tool command blocks progress. It must not duplicate general core rules.
- `harness/roles/procedures/implementor/browser-and-ui.md`: loaded when the ticket requires or reports browser, UI, document-preview, download, filename-safety, keyboard, CDP-trace, browser-archive, missing-UI-message, or edit-and-cancel verification. Move those implementation and evidence rules here.
- `harness/roles/procedures/implementor/api-and-contract.md`: loaded when the ticket changes API contracts, generated contracts or types, API operation metadata, API contract-preservation work, API contract tests, or type-only API migrations. Move those rules here.
- `harness/roles/procedures/implementor/verification-patterns.md`: loaded when the ticket's acceptance criteria or checks require specialized test-design or verification patterns: report-count or structural JSON checks, producer-derived complete surfaces, mapping or localizing complete surfaces, "all" or "every" coverage claims, matrix prerequisite workflows, source-inspection or policy-checker changes, algorithm strategy or correctness-critical decision paths, collection search or pagination, negative boundaries, process-level failure, no-state or history-unchanged requirements, record processing or pages, JSON response field presence, and JSON structural assertions. Move those rules here.
- `harness/roles/procedures/implementor/data-and-validation.md`: loaded when the ticket changes parsing or replay of layered untrusted formats, runtime normalization or generated regex comparison, or validation, normalization, or copy behavior measured against another component. Move those rules here.
- `harness/roles/procedures/implementor/documentation-and-harness.md`: loaded when the ticket edits developer guides, reusable templates with relative links, or shared harness templates with conditional inclusion or omission instructions. Move those rules here.
- `harness/roles/procedures/implementor/plan-content-exception.md`: loaded when the ticket authorizes a plan-content exception, names exact editable plan content cells, or supplies plan snapshots. Move the exception authorization and selective staging and snapshot rules here. Keep the default plan and runs ownership rules in the core.
- `harness/roles/procedures/implementor/environment-and-boundaries.md`: loaded when the ticket bars reading records or requires a file-free or restricted copy, requires an isolated source copy or isolated local-runtime check, requires mechanism probes, parallel startup or shared dependency mutation, a suite resource failure, or an exact command whose recipe installs dependencies. Move those boundary and environment rules here.
- Any paragraph not clearly covered by a single procedure trigger must stay in the core. Do not create duplicate rules across independently loaded procedures or procedures that depend on unloaded text.

### Rule preservation and traceability

- Preserve every existing Implementor obligation in meaning. Reworded or relocated rules must keep the same requirement and scope. Do not add new implementation policy or resolve unrelated ambiguities. You may rewrite positional references such as "above" or "below" as explicit file links so each rule remains valid after the split.
- Write an ignored run-folder rule inventory at `harness/runs/<run-id>/rule-inventory.md` and reference it from the handoff. It must account for every nonblank baseline line of `harness/roles/implementor.md` with the baseline line number or opening words, the destination file and heading, the disposition (`moved verbatim`, `reworded` with the reason, or `split` with every destination), and the situations and selector trigger that load the destination.
- Verify by exact-line comparison that any line claimed `moved verbatim` matches its destination byte-for-byte. No row may be dropped.
- Confirm that no loaded procedure relies on unloaded text and that no moved rule is duplicated across independently loaded procedures.
- Rewrite relative links in moved text so they resolve from `harness/roles/procedures/implementor/`, including the shared Simple English link and links to `harness/commit-messages.md` or `learnings/README.md` if they are moved. Verify every relative Markdown link in changed files resolves from its own directory.

### Integration files

- `.github/agents/implementor.agent.md`: change only the sentence naming the full-lane complete contract to say that the complete contract is the core `harness/roles/implementor.md` plus the procedures that the core selects, and that both are read before execution. Keep the frontmatter byte-identical, including `tools`, `description`, `reasoning-effort`, and `argument-hint`. Keep the lightweight routing paragraph and all other text unchanged.
- `harness/README.md`: add a concise statement that the Implementor contract core selects conditional procedures under `roles/procedures/implementor/`. Make no unrelated changes.
- `harness/checks/Compliance-03.md`: add `harness/roles/procedures/implementor/*.md` to the `## Inspect` scope. Keep the existing shared-ownership wording and other content unchanged.
- `harness/gates/commit-scope.java`: add only the eight exact new procedure paths to `DECLARABLE_PATHS` in sorted position. Do not change prefixes, built-in files, path patterns, or evaluation logic. Do not add a directory, prefix, wildcard, or other entry.
- `harness/gates/CommitScopeTest.java`: add positive and negative fixtures for each of the eight new paths: the exact path declared exits 0; the undeclared path exits 1; all eight declared together exits 0; changing one while only another of the eight is declared exits 1; and non-entries are rejected as a changed path and as an allowance. The non-entries are `harness/roles/procedures/implementor`, `harness/roles/procedures/implementor/`, `harness/roles/procedures/implementor/other.md`, and an unsupported other-role path such as `harness/roles/procedures/auditor/other.md`. Use changed paths that would otherwise pass for the allowance-negative tests. Check existing fixtures that mention implementor procedure paths as non-entries and update any that would become declarable by this ticket, preserving the negative control with a still-unsupported path. Keep all existing fixtures and expected results.
- `harness/token-usage-backlog.md`: update item 3 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` after measuring `wc -w` for the new Implementor core and eight procedures, including the core, each procedure, the core plus `tool-run.md`, and the total of all nine files. Preserve the Orchestrator and Evaluator split records and measurements, the pre-sizing safety condition text, and all other rows. Keep item 3 `Partial`. State precisely which roles are split now (Orchestrator, Evaluator, and Implementor) and that other roles are not split. Do not claim that a target was met by moving a shared rule.

### Size targets and pre-sizing

- Follow the pre-sizing safety condition in `harness/token-usage-backlog.md`: estimate with `wc -w` the baseline rules that the placement rule keeps in the mandatory core before setting the target.
- Record briefly in this section that the candidate mandatory core selection (identity, general constraints, completion checks, handoff format, and learning and branch rules) measures about 2,080 words before selector, table, and pointer text. With those additions, the estimate is about 2,600 to 2,900 words. The baseline is 6,346 words.
- Set these size targets: `harness/roles/implementor.md` has at most 3,400 words; `harness/roles/implementor.md` plus `harness/roles/procedures/implementor/tool-run.md` has at most 4,000 words together.
- Do not drop or weaken a rule to meet a target. If a target cannot be met without loss, report the measured count and the exact blocking rules in the handoff and stop for owner refinement. A target met only by moving a shared rule to a procedure is not met.

### Review scenarios

Require the Implementor's handoff and the Evaluator check to walk through at least these scenarios:

- I1 ordinary tool-managed ticket: core plus `tool-run.md` only, plus any other matching specialized procedure when its trigger applies.
- I2 manual ticket: core and matching procedures only; `tool-run.md` is not loaded, and the updated manual sentence is accurate.
- I3 browser, UI, document-preview, keyboard, CDP, or edit-and-cancel ticket: core, applicable lane procedure, and `browser-and-ui.md`.
- I4 API or contract work: core, applicable lane procedure, and `api-and-contract.md`.
- I5 specialized test design: core, applicable lane procedure, and `verification-patterns.md`.
- I6 parsing, validation, or normalization change: core, applicable lane procedure, and `data-and-validation.md`.
- I7 documentation or harness-template change: core, applicable lane procedure, and `documentation-and-harness.md`.
- I8 authorized plan-content exception: core, applicable lane procedure, and `plan-content-exception.md`.
- I9 protected-input, isolated copy, runtime, environment, suite-resource, or mechanism-probe case: core, applicable lane procedure, and `environment-and-boundaries.md`.
- I10 combined triggers: union of all matching procedures; unknown, ambiguous, or missing trigger state or procedure file fails closed; a revise or correction pass has all applicable rules loaded; no procedure depends on an unloaded one.
- I11 wrapper, README, Compliance-03, and gate description consistency.

### Lesson provenance

- None.

### Scope-gate allowances

For a full execution, list every exact implementation path the ticket requires outside the built-in commit-scope allowlist. Each path must already be declarable by the gate unless this ticket explicitly assigns an owner-authorized exact declarable-path extension with independently permitted gate-source changes and preservation tests. An allowance does not grant an Implementor permission to edit a lifecycle file.

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T75.md`
- `harness/tickets/done/Agent-T75.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `.github/agents/implementor.agent.md`
- `harness/README.md`
- `harness/checks/Compliance-03.md`
- `harness/gates/CommitScopeTest.java`
- `harness/gates/commit-scope.java`
- `harness/roles/implementor.md`
- `harness/roles/procedures/implementor/api-and-contract.md`
- `harness/roles/procedures/implementor/browser-and-ui.md`
- `harness/roles/procedures/implementor/data-and-validation.md`
- `harness/roles/procedures/implementor/documentation-and-harness.md`
- `harness/roles/procedures/implementor/environment-and-boundaries.md`
- `harness/roles/procedures/implementor/plan-content-exception.md`
- `harness/roles/procedures/implementor/tool-run.md`
- `harness/roles/procedures/implementor/verification-patterns.md`
- `harness/token-usage-backlog.md`

The seven paths before the procedure paths and the last path are already supported declarations in the current commit-scope gate. `harness/checks/Compliance-03.md` matches the existing Compliance check path pattern and `harness/gates/commit-scope.java` is a built-in file. The change to `harness/gates/commit-scope.java` is in the profile because this ticket assigns gate extensions. The eight procedure paths are not declarable at authoring time: synthetic probes against the current gate returned `FAIL: out-of-scope path: <path>` when undeclared and `FAIL: unsupported ticket-declared allowance: <path>` when declared. The list below is the machine-readable record of the eight ticket-assigned gate extensions. The Orchestrator applies its ticket-assigned gate-extension staging procedure.

### Ticket-assigned gate extensions

- `harness/roles/procedures/implementor/api-and-contract.md`
- `harness/roles/procedures/implementor/browser-and-ui.md`
- `harness/roles/procedures/implementor/data-and-validation.md`
- `harness/roles/procedures/implementor/documentation-and-harness.md`
- `harness/roles/procedures/implementor/environment-and-boundaries.md`
- `harness/roles/procedures/implementor/plan-content-exception.md`
- `harness/roles/procedures/implementor/tool-run.md`
- `harness/roles/procedures/implementor/verification-patterns.md`

## Mechanical checks

For full execution, the Implementor runs these checks and the independent Evaluator reruns them. The profile checks add to the runner's automatic checks. They do not replace the required reviews or acceptance criteria.

Durable automated tests in `harness/gates/CommitScopeTest.java`:

- `Agent-T75 exact path declared: <path>` and `Agent-T75 exact path undeclared: <path>` for each of the eight procedure paths, using the existing exact-path fixture helper. The declared case exits 0 and the undeclared case exits 1.
- `Agent-T75 all procedure paths declared together`: all eight procedure paths changed and declared exits 0.
- `Agent-T75 other procedure path not covered: <path>`: for each of the eight paths, changing it while only a different one of the eight is declared exits 1.
- Non-entry fixtures for `harness/roles/procedures/implementor`, `harness/roles/procedures/implementor/`, `harness/roles/procedures/implementor/other.md`, and `harness/roles/procedures/auditor/other.md`. Each exits 1 as a changed path when all eight procedure paths are declared, and exits 1 as an allowance. The allowance-negative fixtures use `harness/roles/implementor.md` as the changed path and as a declared allowance alongside the non-entry, so the changed path would otherwise pass and only the non-entry causes rejection.
- Check existing non-entry fixtures that mention implementor procedure paths. Replace any path that becomes declarable by this ticket with a still-unsupported path such as `harness/roles/procedures/auditor/other.md`, keeping the fixture names and expected results. Keep every other existing fixture and expected result.

Required commands, all from the repository root:

- `java harness/gates/commit-scope.java --self-test`: exits 0, including the new Agent-T75 fixtures and any updated existing fixture.
- `java harness/gates/preflight.java --self-test`: exits 0.
- Harness-only change: no backend or frontend builds or tests are required; state that explicitly.
- Confirm `frontend/node_modules/.bin/prettier` is available. Run `make -o install format-markdown FILES="<exact repo-relative Markdown paths changed in the commit>"`, review the exact changed-file list, and run `git diff --check` and `git diff --cached --check`.
- Check that every relative Markdown link in each changed Markdown file resolves from that file's own directory. Record the result.
- Run `git diff --name-only <baseline>..<implementation>` and confirm it contains only the 15 profile paths. At closeout, the ticket move and ledger update add only `harness/plan.md`, `harness/tickets/Agent-T75.md`, and `harness/tickets/done/Agent-T75.md`. Confirm no other file changed.
- Run `wc -w harness/roles/implementor.md harness/roles/procedures/implementor/*.md` and record the core, each procedure, the core plus `tool-run.md`, and the total of all nine files in the handoff. The Evaluator reruns the measurement.
- Run the rule-inventory comparison against the pre-change baseline. Confirm that every nonblank baseline line has a destination, disposition, and load trigger; every line claimed `moved verbatim` matches its destination byte-for-byte by exact-line comparison; no rule is dropped, weakened, or duplicated across independently loaded procedures; and no loaded procedure relies on unloaded text.
- Compare the gate diff with the baseline: only the eight exact entries are added to `DECLARABLE_PATHS`, in sorted position, with no prefix, wildcard, pattern, built-in change, or evaluation-logic change.
- Compare the wrapper diff with the baseline: frontmatter is byte-identical, including `tools`, `description`, `reasoning-effort`, and `argument-hint`, and only the contract-pointer sentence changes.
- Verify the `harness/README.md` change and the `harness/checks/Compliance-03.md` change are limited to the required text, and verify `harness/checks/Compliance-03.md` keeps the existing shared-ownership wording and other content unchanged.
- Compare both item 3 rows in `harness/token-usage-backlog.md` with the baseline: they record the measured counts, keep the Orchestrator and Evaluator records and the pre-sizing safety condition text, keep item 3 `Partial`, and change no other row or section.

Required review (manual; not automatable because procedure selection is prose that an agent interprets, and no executable selector exists). The Implementor records the rule inventory and the I1 through I11 walk-through in the handoff and the ignored run folder. The Evaluator independently checks the rule inventory, each scenario I1 through I11, link resolution, formatting, changed paths, and measurements.

## One-time manual verification

None that requires a human. The scenario trace, rule inventory, link checks, and measurements are agent-performed and Evaluator-checked.

## Acceptance criteria

The Evaluator judges the complete declared scope, not only passing commands.

- `harness/roles/implementor.md` is the mandatory Implementor core with the eight-procedure table and deterministic selector. It states that the procedure files are role-owned conditional parts of the same Implementor contract, not separate roles, that procedures add detail and cannot weaken core safety, ownership, evidence, scope, or handoff rules, and that the core governs. The selector covers exact triggers, all matching and only matching procedures, the union for combined triggers, trigger sources, re-evaluation on run-state change, loading a needed procedure, and fail-closed behavior for unknown, ambiguous, or missing trigger state or missing or unreadable procedure files. Lightweight-lane routing is unchanged.
- The manual sentence is updated so a ticket without an explicit execution profile uses the core and any other matching procedures and does not load `tool-run.md`. No new manual-implementation procedure or policy is added.
- The core keeps every rule that applies to every full-lane implementation listed in Scope and contract, including role identity, plan-group understanding, routing and lightweight boundary, learning capture and declaration, supported API diagnostics, out-of-scope defect distinction, only the matching ticket specification, ticket branch and no branch switching, editing-tool discovery, conflicting-constraint and `DECISION NEEDED` handling, scope-gate allowance input immutability, path-to-requirement mapping and readiness, the `SPEC.md` exception, plan and runs ownership, evidence and handoff file rules, no destructive Git commands, `Status` and `Done on` ownership, plan read-only default, the dependency-restoration rule, general completion checks, the commit-message contract, durable-test and evidence mapping, the exact three handoff headings and handoff format, and model-tier guidance. Rules without a guaranteed procedure trigger remain in the core.
- The eight procedure files exist with the exact load triggers and content listed in Scope and contract. Every baseline Implementor obligation is preserved in meaning. No procedure duplicates a rule across independently loaded procedures, and no loaded procedure depends on unloaded text. `tool-run.md` does not duplicate general rules from the core.
- The rule inventory at `harness/runs/<run-id>/rule-inventory.md` accounts for every nonblank baseline line of `harness/roles/implementor.md` with the required destination, disposition, and load trigger fields. No row is dropped. Every line claimed `moved verbatim` matches its destination byte-for-byte by exact-line comparison. The inventory is referenced from the handoff and is not in an implementation commit.
- Scenarios I1 through I11 are walked through in the handoff and independently checked by the Evaluator. The I10 combined-trigger case loads the union, a revise or correction pass loads all applicable rules, unknown, ambiguous, or missing state fails closed, and no procedure depends on an unloaded one. I11 confirms wrapper, README, Compliance-03, and gate description consistency.
- Measured with `wc -w`, `harness/roles/implementor.md` has at most 3,400 words, and the core plus `harness/roles/procedures/implementor/tool-run.md` has at most 4,000 words together. The Size targets section records the pre-sizing estimate basis. If a target cannot be met without rule loss, the handoff reports the measured count and exact blocking rules and the run stops for owner refinement; the target is not claimed as met. No target is met by moving a shared rule to a procedure.
- `harness/gates/commit-scope.java` adds only the eight exact procedure paths to `DECLARABLE_PATHS` in sorted position, with no prefix, wildcard, pattern, built-in, or evaluation-logic change. `harness/gates/CommitScopeTest.java` adds the positive and negative fixtures for all eight paths, the all-eight and cross-declaration cases, and the non-entry fixtures for the directory with and without trailing slash, the sibling `other.md`, and the unsupported other-role path. It updates any existing fixture that mentions an implementor procedure path that becomes declarable, preserving the negative control with a still-unsupported path. The allowance-negative fixtures use a changed path that otherwise passes, and every existing fixture and expected result remains.
- `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test` pass. Harness-only work requires no backend or frontend builds or tests.
- `.github/agents/implementor.agent.md` changes only the contract-pointer sentence to name the core plus selected procedures read before execution, with frontmatter byte-identical and all other text unchanged. `harness/README.md` adds only the concise Implementor procedure statement. `harness/checks/Compliance-03.md` adds `harness/roles/procedures/implementor/*.md` to the `## Inspect` scope and keeps the shared-ownership wording, with no other change.
- Both item 3 rows in `harness/token-usage-backlog.md` record the new measured core, each of the eight procedures, the core plus `tool-run.md`, and the total of all nine files. They preserve the Orchestrator and Evaluator split records and measurements, the pre-sizing safety condition text, and all other rows and sections. Item 3 stays `Partial`, states that the Orchestrator, Evaluator, and Implementor contracts are split and the other roles are not split, and does not claim a target was met by moving a shared rule.
- Changed Markdown is Prettier-formatted, every relative Markdown link in each changed file resolves from its own directory, and `git diff --check` and `git diff --cached --check` pass. The implementation changes only the 15 profile paths; at closeout only the ticket move and plan row change. Behavior and files outside the declared scope are unchanged. No other role contract or wrapper, application code, product behavior, API contract, generated file, dependency, gate or runner behavior, ticket status rule, `harness/README.md` unrelated text, other ticket spec, policy, lesson file, or pending lesson proposal changes, and no unrelated ambiguity is resolved.

## Optional: Specification changes

None.
