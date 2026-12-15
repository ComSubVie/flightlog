# Agent-T74. Split Evaluator contract into core and conditional procedures

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    ".github/agents/evaluator.agent.md",
    "harness/README.md",
    "harness/checks/Compliance-03.md",
    "harness/gates/CommitScopeTest.java",
    "harness/gates/commit-scope.java",
    "harness/roles/evaluator.md",
    "harness/roles/procedures/evaluator/api-and-contract-review.md",
    "harness/roles/procedures/evaluator/browser-and-ui-evidence.md",
    "harness/roles/procedures/evaluator/continuations-and-amendments.md",
    "harness/roles/procedures/evaluator/plan-content-exceptions.md",
    "harness/roles/procedures/evaluator/protected-inputs.md",
    "harness/roles/procedures/evaluator/ticket-review-patterns.md",
    "harness/roles/procedures/evaluator/tool-run.md",
    "harness/roles/procedures/evaluator/verification-environment.md",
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

The Orchestrator contract was split into a short core plus conditional procedures under `harness/roles/procedures/orchestrator/` in Agent-T70 and Agent-T72. The Evaluator contract at `harness/roles/evaluator.md` is still one 6,868-word file loaded for every full-lane evaluation, although much of it applies only to specific run states, evidence types, or ticket surfaces.

Apply the same core-plus-procedures pattern to the Evaluator contract only. Do not split other roles. At authoring, `wc -w harness/roles/evaluator.md` measures 6,868 words. The pre-sizing safety condition in `harness/token-usage-backlog.md` applies to the size targets below.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket. Change only the 15 exact paths in the execution profile. Do not change any other file during implementation.
- Apply the split only to the Evaluator contract. Do not split other roles.
- Do not change other role contracts or wrappers, application code, product behavior, API contracts, generated files, dependencies, gate or runner behavior, ticket status rules, `harness/README.md` unrelated text, other ticket specs, or policy. Do not modify any lesson file. Do not apply pending lesson proposals from other lessons. Do not resolve unrelated ambiguities.
- Prerequisites: Agent-T70 (directory structure and precedent) is already merged; none open.

### Core and procedure selector

- Replace `harness/roles/evaluator.md` with a short mandatory core plus a deterministic procedure selector.
- The core must state that it is the mandatory Evaluator core and that the eight procedure files are role-owned conditional parts of the same Evaluator contract, not separate roles. Procedures add detail and cannot weaken core safety, ownership, evidence, verdict, or acceptance rules; the core governs.
- Include a procedure table with each procedure file, its exact load trigger, and a short content summary.
- The selector must require loading all matching procedures and only those, and loading the union for combined triggers. It must evaluate triggers from the ticket, the execution profile, the run state, the diff, the handoff, the acceptance criteria, and any explicit caller instruction.
- The selector must require re-evaluating the triggers whenever the run state changes, including a verdict, revise, correction, continuation, amendment, pause, human acceptance, failed-ticket continuation, or owner instruction. When a loaded procedure or an owner instruction needs mechanics in another procedure, the selector must require loading that procedure too.
- Fail closed on an unknown, ambiguous, or missing trigger state, or a missing or unreadable procedure file. Never skip a procedure silently.
- Keep the lightweight-lane, Compliance-audit, and routing boundaries unchanged. Recurring Compliance audits still use no Evaluator and create no evaluation artifacts. An eligible lightweight ticket still has no separate Evaluator.
- Update the stale sentence `Tickets without execution profiles retain the manual procedure below.` so it reflects the split: a ticket without an execution profile uses the core and any other matching procedures and does not load `tool-run.md`. Do not add a new manual-run procedure or new manual-run policy.
- The core must keep every rule that applies to every full-lane evaluation, including at least: role identity and Compliance-audit and lightweight boundaries; ticket input and plan-group understanding; branch and blocking-child rules; technical learning capture; status and index checks; the supplied scope-allowance file description; the generic requirement to rerun every completion check; criterion-to-test and evidence mapping; retained evidence path checks; failed-attempt and runtime-settings checks; verdict definitions; advisory and non-blocking classification; awaiting-human decision questions; revision-tally and bounded-review rules; same-class defect listing; contradictory-evidence reconciliation; reporting boundaries; missing file-writing fallback; model-tier guidance; human-only item reporting; and the procedure selector and table. If no single procedure trigger guarantees loading for a rule's situations, keep that rule in the core. Move only conditional detail.

### Procedures and load triggers

- `harness/roles/procedures/evaluator/tool-run.md`: loaded when the ticket has an explicit execution profile (tool-managed full lane). It contains the tool-managed evaluation setup and mechanical check rerun, verdict artifact recording, approval-record context, and the no-tool-state-edit and no-closeout rules from the opening tool-managed paragraph. It must not duplicate generic evaluation rules from the core.
- `harness/roles/procedures/evaluator/ticket-review-patterns.md`: loaded when the ticket's acceptance criteria, mechanical checks, or handoff require specialized review beyond criterion mapping. These are evidence migrations; generated regex or runtime normalization comparisons; controlled selection, ordering, or fallback claims; collection search or pagination; edit-and-cancel scenarios; process-level failure; producer-derived complete surfaces; preservation claims and baseline expected values; layered untrusted format parsing or replay; source-inspection or policy-checker changes; authorization regression mapping; deprecation-prevention work; algorithm strategy or correctness-critical decision paths; and ticket-specified report-count or structural JSON checks.
- `harness/roles/procedures/evaluator/api-and-contract-review.md`: loaded when the ticket changes or reviews API contracts, generated contracts or types, operation metadata, API response matrices, `SPEC.md` files, or developer guides. Move the API contract documentation, API response-matrix, contract-preservation, operation-metadata, SPEC-change, whole-SPEC reading, and developer-guide review rules here.
- `harness/roles/procedures/evaluator/browser-and-ui-evidence.md`: loaded when the ticket requires or reports browser or CDP checks, keyboard verification, UI checks, manual browser evidence, reused manual evidence, or browser privacy-guard checks. Move the keyboard verification, browser journey adapter claims, browser capture privacy guards, CDP trace review, and manual or browser evidence rules here. Keep the generic evidence-path existence check in the core.
- `harness/roles/procedures/evaluator/verification-environment.md`: loaded when the required checks involve shared dependency mutation or parallel startup, isolated evaluation copy output boundaries, suite resource failures, optional validators, external-platform observations, external build or run risks, formatter, fixer, or generator probe write behavior, or dependency restoration. Move those rules here.
- `harness/roles/procedures/evaluator/protected-inputs.md`: loaded when the ticket bars reading records or requires a file-free copy or a restricted evaluation-copy boundary. Move the record-read versus file or copy distinction and the isolated-copy symlink and output-destination boundary rules here.
- `harness/roles/procedures/evaluator/plan-content-exceptions.md`: loaded when the ticket restricts plan access, authorizes a ticket-specific plan-content comparison or exception, or supplies snapshot comparison requirements. Move the status and index restriction exception, the reusable non-row exception, and the Agent-T65-only plan paragraph rules here. Do not resolve or remove existing policy.
- `harness/roles/procedures/evaluator/continuations-and-amendments.md`: loaded when the ticket has a recorded amendment, a same-run handoff-only correction, a revision addressing missing manual or browser evidence or generated reports, a verification-only continuation, a human-acceptance record, a failed-ticket continuation, or reused manual evidence on a revise pass. Move the amendment and chain and approval rules, same-run correction, rerun-on-missing-evidence, reused-evidence checks, verification-only continuation, human-acceptance and Part B, failed-ticket continuation, and Part A row rules here.
- Any paragraph not clearly covered by a single procedure trigger must stay in the core. Do not create duplicate rules across independently loaded procedures or procedures that depend on unloaded text.

### Rule preservation and traceability

- Preserve every existing Evaluator obligation in meaning. Reworded or relocated rules must keep the same requirement and scope. Do not add new evaluation policy or resolve unrelated ambiguities. For example, keep the existing Agent-T65-specific wording as it is and only relocate it.
- You may rewrite positional references such as "above" or "below" as explicit file links so each rule remains valid after the split.
- Rewrite relative links in moved text so they resolve from `harness/roles/procedures/evaluator/`. Verify every relative Markdown link in every changed file resolves from that file's own directory.
- Write an ignored run-folder rule inventory at `harness/runs/<run-id>/rule-inventory.md` and reference it from the handoff. It must account for every nonblank baseline line of `harness/roles/evaluator.md` with the baseline line number or opening words, the destination file and heading, the disposition (`moved verbatim`, `reworded` with the reason, or `split` with every destination), and the situations and selector trigger that load the destination. Verify by exact-line comparison that any line claimed `moved verbatim` matches its destination byte-for-byte. No row may be dropped. Confirm that no loaded procedure relies on unloaded text and that no moved rule is duplicated across independently loaded procedures.

### Integration files

- `.github/agents/evaluator.agent.md`: change only the contract-pointer sentence to say the complete contract is the core `harness/roles/evaluator.md` plus the procedures that the core selects, and both are read before execution. Keep the frontmatter byte-identical, including `tools`, `description`, `reasoning-effort`, and `argument-hint`. Keep all other text unchanged.
- `harness/README.md`: add a concise statement where it describes the role contracts that the Evaluator contract core selects conditional procedures under `roles/procedures/evaluator/`. Make no unrelated changes.
- `harness/checks/Compliance-03.md`: add `harness/roles/procedures/evaluator/*.md` to the `## Inspect` scope and keep the existing shared-ownership wording that a role core and its loaded procedures share contract ownership and must agree. Make no other change to topics, fix rules, commands, report requirements, or cadence.
- `harness/gates/commit-scope.java`: add only the eight exact new procedure paths to `DECLARABLE_PATHS` in sorted position. Do not change prefixes, built-in files, path patterns, or evaluation logic. Do not add a directory, prefix, wildcard, or other entry.
- `harness/gates/CommitScopeTest.java`: add positive and negative fixtures for each of the eight new paths under Mechanical checks. The existing Agent-T70 non-entry fixture currently uses `harness/roles/procedures/evaluator/tool-run.md`, which becomes declarable. Replace that one entry with a still-unsupported path such as `harness/roles/procedures/auditor/other.md` so the fixture remains meaningful. Keep every existing fixture and expected result.
- `harness/token-usage-backlog.md`: after measuring `wc -w` for the new Evaluator core and eight procedures, update item 3 in both `Remaining original recommendations` and `Concrete gaps and safety conditions`. Include the core, each procedure, the core plus `tool-run.md`, and the total of all nine files. Preserve the Orchestrator pilot records and measurements, the pre-sizing safety condition text, and all other rows. Keep item 3 `Partial`. State precisely which roles are split now (Orchestrator and Evaluator) and that other roles are not split. Do not claim a target was met by moving a shared rule.

### Size targets and pre-sizing

- Follow the pre-sizing safety condition in `harness/token-usage-backlog.md`: estimate with `wc -w` the baseline rules that the placement rule keeps in the mandatory core before setting the target.
- Record briefly in this section that the candidate mandatory core selection (identity, general evidence, verdict, and reporting rules, and learning, branch, and status rules) measures about 2,145 words before selector, table, and pointer text. With those additions, the estimate is about 2,700 to 3,000 words. The baseline is 6,868 words.
- Set these size targets: `harness/roles/evaluator.md` has at most 3,400 words; `harness/roles/evaluator.md` plus `harness/roles/procedures/evaluator/tool-run.md` has at most 4,000 words together.
- Do not drop or weaken a rule to meet a target. If a target cannot be met without loss, report the measured count and the exact blocking rules in the handoff and stop for owner refinement. A target met only by moving a shared rule to a procedure is not met.

### Review scenarios

Require the Implementor's handoff and the Evaluator check to walk through at least these scenarios:

- E1 ordinary tool-managed ticket: core plus `tool-run.md` only, plus any other matching specialized procedures when their triggers apply.
- E2 manual ticket: core and matching procedures only; `tool-run.md` is not loaded, and the updated manual sentence is accurate.
- E3 recorded amendment, continuation, human acceptance, or failed-ticket continuation: core, applicable lane procedure, and `continuations-and-amendments.md`; every applicable continuation rule is loaded.
- E4 protected-input evaluation: core plus `protected-inputs.md`.
- E5 plan-content exception or restriction: core plus `plan-content-exceptions.md`.
- E6 browser, UI, or manual evidence ticket: core plus `browser-and-ui-evidence.md`.
- E7 API, contract, SPEC, or developer-guide ticket: core plus `api-and-contract-review.md`.
- E8 specialized review ticket: core plus `ticket-review-patterns.md`.
- E9 environment or tooling ticket: core plus `verification-environment.md`.
- E10 combined triggers: union of all matching procedures; unknown, ambiguous, or missing trigger state or procedure file fails closed; a revise verdict has all applicable rules loaded; no procedure depends on an unloaded one.
- E11 wrapper, README, Compliance-03, and gate description consistency.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T74.md`
- `harness/tickets/done/Agent-T74.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `.github/agents/evaluator.agent.md`
- `harness/README.md`
- `harness/checks/Compliance-03.md`
- `harness/gates/CommitScopeTest.java`
- `harness/gates/commit-scope.java`
- `harness/roles/evaluator.md`
- `harness/roles/procedures/evaluator/api-and-contract-review.md`
- `harness/roles/procedures/evaluator/browser-and-ui-evidence.md`
- `harness/roles/procedures/evaluator/continuations-and-amendments.md`
- `harness/roles/procedures/evaluator/plan-content-exceptions.md`
- `harness/roles/procedures/evaluator/protected-inputs.md`
- `harness/roles/procedures/evaluator/ticket-review-patterns.md`
- `harness/roles/procedures/evaluator/tool-run.md`
- `harness/roles/procedures/evaluator/verification-environment.md`
- `harness/token-usage-backlog.md`

The seven paths before the procedure paths and the last path are already supported declarations in the current commit-scope gate; `harness/checks/Compliance-03.md` matches the existing Compliance check path pattern and `harness/gates/commit-scope.java` is a built-in file. The change to `harness/gates/commit-scope.java` is in the profile because this ticket assigns gate extensions. The eight procedure paths are not declarable at authoring time: synthetic probes against the current gate returned `FAIL: out-of-scope path: <path>` when undeclared and `FAIL: unsupported ticket-declared allowance: <path>` when declared. The list below is the machine-readable record of the eight ticket-assigned gate extensions. The Orchestrator applies its ticket-assigned gate-extension staging procedure.

### Ticket-assigned gate extensions

- `harness/roles/procedures/evaluator/api-and-contract-review.md`
- `harness/roles/procedures/evaluator/browser-and-ui-evidence.md`
- `harness/roles/procedures/evaluator/continuations-and-amendments.md`
- `harness/roles/procedures/evaluator/plan-content-exceptions.md`
- `harness/roles/procedures/evaluator/protected-inputs.md`
- `harness/roles/procedures/evaluator/ticket-review-patterns.md`
- `harness/roles/procedures/evaluator/tool-run.md`
- `harness/roles/procedures/evaluator/verification-environment.md`

## Mechanical checks

For full execution, the Implementor runs these checks and the independent Evaluator reruns them. The profile checks add to the runner's automatic checks. They do not replace the required reviews or acceptance criteria.

Durable automated tests in `harness/gates/CommitScopeTest.java`:

- `Agent-T74 exact path declared: <path>` and `Agent-T74 exact path undeclared: <path>` for each of the eight procedure paths, using the existing exact-path fixture helper. The declared case exits 0 and the undeclared case exits 1.
- `Agent-T74 all procedure paths declared together`: all eight procedure paths changed and declared exits 0.
- `Agent-T74 other procedure path not covered: <path>`: for each of the eight paths, changing it while only a different one of the eight is declared exits 1.
- Non-entry fixtures for `harness/roles/procedures/evaluator`, `harness/roles/procedures/evaluator/`, `harness/roles/procedures/evaluator/other.md`, and `harness/roles/procedures/auditor/other.md`. Each exits 1 as a changed path when all eight procedure paths are declared, and exits 1 as an allowance. The allowance-negative fixtures use `harness/roles/evaluator.md` as the changed path and as a declared allowance alongside the non-entry, so the changed path would otherwise pass and only the non-entry causes rejection.
- Replace only the `harness/roles/procedures/evaluator/tool-run.md` entry in the existing Agent-T70 non-entry fixture with `harness/roles/procedures/auditor/other.md`, keeping the fixture names and expected results. Keep every other existing fixture and expected result.
- All existing positive and negative fixtures keep their expected results.

Required commands, all from the repository root:

- `java harness/gates/commit-scope.java --self-test`: exits 0, including the new Agent-T74 fixtures and the updated Agent-T70 non-entry fixture.
- `java harness/gates/preflight.java --self-test`: exits 0.
- Harness-only change: no backend or frontend builds or tests are required; state that explicitly.
- Confirm `frontend/node_modules/.bin/prettier` is available. Run `make -o install format-markdown FILES="<exact repo-relative Markdown paths changed in the commit>"`, review the exact changed-file list, and run `git diff --check` and `git diff --cached --check`.
- Check that every relative Markdown link in each changed Markdown file resolves from that file's own directory. Record the result.
- Run `git diff --name-only <baseline>..<implementation>` and confirm it contains only the 15 profile paths. At closeout, the ticket move and ledger update add only `harness/plan.md`, `harness/tickets/Agent-T74.md`, and `harness/tickets/done/Agent-T74.md`. Confirm no other file changed.
- Run `wc -w harness/roles/evaluator.md harness/roles/procedures/evaluator/*.md` and record the core, each procedure, the core plus `tool-run.md`, and the total of all nine files in the handoff. The Evaluator reruns the measurement.
- Run the rule-inventory comparison against the pre-change baseline. Confirm that every nonblank baseline line has a destination, disposition, and load trigger; every line claimed `moved verbatim` matches its destination byte-for-byte by exact-line comparison; no rule is dropped, weakened, or duplicated across independently loaded procedures; and no loaded procedure relies on unloaded text.
- Compare the gate diff with the baseline: only the eight exact entries are added to `DECLARABLE_PATHS`, in sorted position, with no prefix, wildcard, pattern, built-in change, or evaluation-logic change.
- Compare the wrapper diff with the baseline: frontmatter is byte-identical, including `tools`, `description`, `reasoning-effort`, and `argument-hint`, and only the contract-pointer sentence changes.
- Verify the `harness/README.md` change and the `harness/checks/Compliance-03.md` change are limited to the required text, and verify `harness/checks/Compliance-03.md` keeps the existing shared-ownership wording and other topics, commands, report requirements, and cadence unchanged.

Required review (manual; not automatable because procedure selection is prose that an agent interprets, and no executable selector exists). The Implementor records the rule inventory and the E1 through E11 walk-through in the handoff and the ignored run folder. The Evaluator independently checks the rule inventory, each scenario E1 through E11, link resolution, formatting, changed paths, and measurements.

## One-time manual verification

None that requires a human. The scenario trace, rule inventory, link checks, and measurements are agent-performed and Evaluator-checked.

## Acceptance criteria

The Evaluator judges the complete declared scope, not only passing commands.

- `harness/roles/evaluator.md` is the mandatory Evaluator core with the eight-procedure table and deterministic selector. It states that the procedure files are role-owned conditional parts of the same Evaluator contract, not separate roles, that procedures add detail and cannot weaken core safety, ownership, evidence, verdict, or acceptance rules, and that the core governs. The selector covers exact triggers, all matching and only matching procedures, union for combined triggers, trigger sources, re-evaluation on run-state change, loading a needed procedure, and fail-closed behavior for unknown, ambiguous, or missing trigger state or missing or unreadable procedure files. Lightweight-lane, Compliance-audit, and routing boundaries are unchanged.
- The stale sentence is updated so a ticket without an execution profile uses the core and any other matching procedures and does not load `tool-run.md`. No new manual-run procedure or manual-run policy is added.
- The core keeps every rule that applies to every full-lane evaluation listed in Scope and contract, including role identity, Compliance-audit and lightweight boundaries, ticket input and plan-group understanding, branch and blocking-child rules, technical learning capture, status and index checks, scope-allowance file description, generic check rerun, criterion-to-test mapping, retained evidence paths, failed-attempt and runtime-settings checks, verdict definitions, advisory classification, awaiting-human questions, revision tally and bounded review, same-class defects, contradictory evidence, reporting boundaries, file-writing fallback, model tier, human-only reporting, and the selector and table. Rules without a guaranteed procedure trigger remain in the core.
- The eight procedure files exist with the exact load triggers and content listed in Scope and contract. Every baseline Evaluator obligation is preserved in meaning. No procedure duplicates a rule across independently loaded procedures, and no loaded procedure depends on unloaded text. `tool-run.md` does not duplicate generic rules from the core. The Agent-T65-specific plan wording is preserved as existing policy.
- The rule inventory at `harness/runs/<run-id>/rule-inventory.md` accounts for every nonblank baseline line of `harness/roles/evaluator.md` with the required destination, disposition, and load trigger fields. No row is dropped. Every line claimed `moved verbatim` matches its destination byte-for-byte by exact-line comparison. The inventory is referenced from the handoff and is not in an implementation commit.
- Scenarios E1 through E11 are walked through in the handoff and independently checked by the Evaluator. The E10 combined-trigger case loads the union, a revise verdict loads all applicable rules, unknown, ambiguous, or missing state fails closed, and no procedure depends on an unloaded one. E11 confirms wrapper, README, Compliance-03, and gate description consistency.
- Measured with `wc -w`, `harness/roles/evaluator.md` has at most 3,400 words, and the core plus `harness/roles/procedures/evaluator/tool-run.md` has at most 4,000 words together. The Size targets section records the pre-sizing estimate basis. If a target cannot be met without rule loss, the handoff reports the measured count and exact blocking rules and the run stops for owner refinement; the target is not claimed as met. No target is met by moving a shared rule to a procedure.
- `harness/gates/commit-scope.java` adds only the eight exact procedure paths to `DECLARABLE_PATHS` in sorted position, with no prefix, wildcard, pattern, built-in, or evaluation-logic change. `harness/gates/CommitScopeTest.java` adds the positive and negative fixtures for all eight paths, the all-eight and cross-declaration cases, and the non-entry fixtures for the directory with and without trailing slash, the sibling `other.md`, and the unsupported other-role path. It replaces only the becoming-declarable path in the Agent-T70 non-entry fixture with a still-unsupported path. The allowance-negative fixtures use a changed path that otherwise passes, and every existing fixture and expected result remains.
- `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test` pass. Harness-only work requires no backend or frontend builds or tests.
- `.github/agents/evaluator.agent.md` changes only the contract-pointer sentence to name the core plus selected procedures read before execution, with frontmatter byte-identical and all other text unchanged. `harness/README.md` adds only the concise Evaluator procedure statement. `harness/checks/Compliance-03.md` adds `harness/roles/procedures/evaluator/*.md` to the `## Inspect` scope and keeps the shared-ownership wording, with no other change.
- Both item 3 rows in `harness/token-usage-backlog.md` record the new measured core, each of the eight procedures, the core plus `tool-run.md`, and the total of all nine files. They preserve the Orchestrator pilot records and measurements, the pre-sizing safety condition text, and all other rows and sections. Item 3 stays `Partial`, states that the Orchestrator and Evaluator contracts are split and the other roles are not split, and does not claim a target was met by moving a shared rule.
- Changed Markdown is Prettier-formatted, every relative Markdown link in each changed file resolves from its own directory, and `git diff --check` and `git diff --cached --check` pass. The implementation changes only the 15 profile paths; at closeout only the ticket move and plan row change. Behavior and files outside the declared scope are unchanged. No other role contract or wrapper, application code, product behavior, API contract, generated file, dependency, gate or runner behavior, ticket status rule, `harness/README.md` unrelated text, other ticket spec, policy, lesson file, or pending lesson proposal changes, and no unrelated ambiguity is resolved.

## Optional: Specification changes

None.
