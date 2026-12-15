# Agent-T82. Split Auditor contract into core and conditional procedures

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    ".github/agents/auditor.agent.md",
    "harness/README.md",
    "harness/checks/Compliance-03.md",
    "harness/gates/CommitScopeTest.java",
    "harness/gates/commit-scope.java",
    "harness/roles/auditor.md",
    "harness/roles/procedures/auditor/exclusions-and-scope.md",
    "harness/roles/procedures/auditor/fixes-and-followups.md",
    "harness/roles/procedures/auditor/orchestrated-run.md",
    "harness/roles/procedures/auditor/report-evidence.md",
    "harness/roles/procedures/auditor/standalone-run.md",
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

The Orchestrator, Evaluator, Implementor, and Ticket Author contracts are split into mandatory cores plus conditional procedures under `harness/roles/procedures/`. The Auditor contract `harness/roles/auditor.md` is still one large file loaded for every compliance check, although many rules apply only to standalone runs, orchestrated runs, exclusions and scope decisions, report evidence, or fix and follow-up handling. Apply the same core-plus-procedures pattern to the Auditor only. Do not split other roles. At authoring, `wc -w harness/roles/auditor.md` measures 4,299 words. The pre-sizing safety condition in `harness/token-usage-backlog.md` applies.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket with `changeClass: standard`. Change only the 12 exact paths in the execution profile. Do not modify any other file during implementation.
- Apply the split only to the Auditor contract. Do not split other roles.
- Prerequisite: `Agent-T81` (split Ticket Author contract) must be merged first because it also edits `harness/README.md`, `harness/checks/Compliance-03.md`, `harness/gates/commit-scope.java`, `harness/gates/CommitScopeTest.java`, and `harness/token-usage-backlog.md`. The split baseline must include those accepted changes and the rule inventory must account for any Auditor-related guidance they add. If Agent-T81 is not merged at implementation time, stop and wait for it; do not weaken or duplicate its changes.
- Keep all applicable changes from Agent-T81 after they are merged, including any Auditor-related guidance.
- Do not change other role contracts or wrappers, application code, product behavior, API contracts, generated files, dependencies, gate or runner behavior, ticket status rules, other ticket specs, or policy. Do not modify lesson files. Do not apply Agent-T81 (Ticket Author split) work. Do not resolve unrelated ambiguities.
- Preserve all relative links and existing Auditor rules. Keep gate behavior unchanged except the authorized exact path declaration and wrapper contract-pointer text.

### Core and procedure selector

- Replace `harness/roles/auditor.md` with a short mandatory core plus a deterministic procedure selector.
- The core must state that it is the mandatory Auditor core and that the five procedure files are role-owned conditional parts of the same Auditor contract, not separate roles. Procedures add detail and cannot weaken core safety, authority, evidence, scope, or reporting rules; the core governs.
- Include a procedure table with each file, its exact load trigger, and a short content summary.
- Selector rules must require loading all matching procedures and only those, loading the union for combined triggers, evaluating triggers from the user request, assigned compliance check or checks, run mode, orchestration versus standalone context, affected files or surfaces, findings and fix policy, and explicit caller instruction, and re-evaluating whenever run mode, findings, or scope changes. When a loaded procedure or caller instruction needs mechanics in another procedure, load that procedure too. Fail closed on unknown, ambiguous, or missing trigger state or a missing or unreadable procedure file; never skip a procedure silently. Check-level routing and full-lane and lightweight boundaries remain unchanged.
- The core must keep every rule that applies to every Auditor invocation, including at least: role identity, authority, and non-goals; how to resolve the assigned check and check brief; classification vocabulary and severity of outcomes; source-of-truth hierarchy and evidence requirements that apply in all modes; what an Auditor must not do; ledger update contract; required report and return block; and model-tier guidance. If no single procedure trigger guarantees loading for a rule's situations, keep that rule in the core. Move only conditional detail.

### Procedures and load triggers

- `harness/roles/procedures/auditor/standalone-run.md`: loaded for a standalone, directly invoked, or manually requested compliance audit, including run folder and ledger setup, baseline and check command selection, PR, branch, and worktree rules, commit behavior, and any mechanics that differ from tool-managed orchestrated runs. Move standalone-only mechanics here. Shared rules stay in the core or in the applicable shared procedure.
- `harness/roles/procedures/auditor/orchestrated-run.md`: loaded for a tool-managed or orchestrated compliance audit dispatched by the Orchestrator, including batch handling, shared audit branch and run-folder conventions, preflight, start, and closeout commands, allowance and approval expectations, commit and merge mechanics, and dispatch report format. Move orchestrated-only mechanics here.
- `harness/roles/procedures/auditor/exclusions-and-scope.md`: loaded when determining check scope, explicit exclusions, ignore or skip rules, file or pattern exclusion rationale, scope boundaries, or whether a finding or file is in scope. Move detailed exclusion and scope guidance here.
- `harness/roles/procedures/auditor/report-evidence.md`: loaded when producing the audit report, finding evidence, command output capture, citations, severity or confidence statements, report file paths, and final return or evidence formatting beyond the core required report block. Move detailed evidence and report mechanics here.
- `harness/roles/procedures/auditor/fixes-and-followups.md`: loaded when the Auditor may fix trivial defects directly, when findings need follow-up tickets, when ticket or lesson creation or status updates are permitted, when a check result allows no fix, or when deciding report versus fix versus follow-up. Move detailed fix and follow-up rules here. Keep the universal prohibition or authority and escalation rule in the core if it applies in all situations.
- Any paragraph not clearly covered by a single trigger stays in the core. Do not duplicate rules across independently loaded procedures. Do not let loaded procedures depend on unloaded text. Keep exact per-line accounting and sentence-level applicability checks.

### Rule preservation and traceability

- Preserve every existing Auditor obligation in meaning. You may rewrite positional references such as "above" or "below" to explicit links so each rule remains valid after the split. Do not add new policy or resolve unrelated ambiguities.
- Write an ignored run-folder rule inventory at `harness/runs/<run-id>/rule-inventory.md`, referenced from the handoff. It must account for every nonblank baseline line of `harness/roles/auditor.md` with the baseline line number or opening words, the destination file and heading, the disposition (`moved verbatim`, `reworded` with the reason, or `split` with every destination), and the situations and selector trigger that load the destination.
- When a baseline line mixes rules with different triggers, split that line, record `split` with every destination, and record where each sentence or obligation applies. Verify that every moved sentence loads in every situation where it applies, not only that the full line matches bytes. No row may be dropped.
- Verify any row marked `moved verbatim` matches its destination byte-for-byte. Confirm that no loaded procedure relies on unloaded text and that no moved rule is duplicated across independently loaded procedures.
- Rewrite relative links in moved text so they resolve from `harness/roles/procedures/auditor/`. Verify every relative Markdown link in changed files resolves from its own directory.

### Integration files

- `.github/agents/auditor.agent.md`: change only the contract-pointer sentence to say the complete contract is the core `harness/roles/auditor.md` plus the procedures that the core selects, and both are read before execution. Keep frontmatter byte-identical, including tools, description, reasoning-effort, and argument-hint. Preserve the substring `harness/roles/auditor.md`. Keep the Simple English pointer and all other text unchanged.
- `harness/README.md`: add a concise statement that the Auditor contract core selects conditional procedures under `roles/procedures/auditor/`. Make no unrelated changes.
- `harness/checks/Compliance-03.md`: add `harness/roles/procedures/auditor/*.md` to the `## Inspect` scope. Keep the shared-ownership wording and all other content unchanged.
- `harness/gates/commit-scope.java`: add only the five exact new procedure paths to `DECLARABLE_PATHS` in sorted position. Do not change prefixes, built-in files, path patterns, or evaluation logic. Do not add a directory, prefix, wildcard, or other entry.
- `harness/gates/CommitScopeTest.java`: add positive and negative fixtures for each of the five new paths: the exact path declared exits 0; the undeclared path exits 1; all five declared together exits 0; changing one while another is declared exits 1; and non-entries are rejected as a changed path and as an allowance. The non-entries are `harness/roles/procedures/auditor`, `harness/roles/procedures/auditor/`, `harness/roles/procedures/auditor/other.md`, and an unsupported other-role path such as `harness/roles/procedures/ticket-author/other.md`. Keep `harness/roles/procedures/auditor/other.md` as an unsupported non-entry fixture. Use changed paths that otherwise pass for allowance-negative tests. Update any existing non-entry fixture that becomes declarable, preserving a still-unsupported negative control and all existing fixtures and expected results.
- `harness/token-usage-backlog.md`: after measuring `wc -w` for the Auditor baseline, new core, and five procedures, update item 3 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` with the new measured values and core total. Preserve the Orchestrator, Evaluator, Implementor, and Ticket Author records, the pre-sizing safety condition, and all other rows. Keep item 3 `Partial`, state precisely which roles are split (Orchestrator, Evaluator, Implementor, Ticket Author, Auditor) and that Archiver, Learner, and Lightweight are not split. Do not claim that a target was met by moving a shared rule.

### Size targets and pre-sizing

- Follow the pre-sizing safety condition in `harness/token-usage-backlog.md`. Measure the actual post-Agent-T81 baseline with `wc -w` before implementation. Estimate with `wc -w` the baseline rules that must stay in the mandatory core before setting the target.
- Record briefly in this section that the candidate mandatory core selection (identity and authority, check resolution, outcome vocabulary, shared source of truth and evidence, universal prohibitions, ledger update, required report and return block, and model tier) measures about 1,500 to 2,000 words before selector, table, and pointer text. With those additions, estimate about 2,100 to 2,500 words. The baseline at authoring is 4,299 words.
- Set this size target: `harness/roles/auditor.md` has at most 2,700 words.
- Do not drop or weaken a rule to meet a target. If the target cannot be met without loss, report the measured word count and exact blocking rules and stop for owner refinement. A target met only by moving a shared rule to a procedure is not met.

### Review scenarios

Require the Implementor handoff and Evaluator check to walk through at least these scenarios:

- T1 standalone compliance audit: core plus `standalone-run.md` and matching procedures.
- T2 orchestrated or tool-managed compliance audit: core plus `orchestrated-run.md` and matching procedures.
- T3 exclusions or scope decision: core plus `exclusions-and-scope.md`.
- T4 report or evidence generation: core plus `report-evidence.md`.
- T5 trivial fix or follow-up decision: core plus `fixes-and-followups.md`.
- T6 combined triggers: union of all matching procedures; unknown, ambiguous, or missing trigger state or procedure file fails closed; no procedure depends on an unloaded procedure.
- T7 common trivial audit: core plus only the matching procedures; no false loading of unrelated procedures.
- T8 wrapper, README, Compliance-03, gate fixtures, backlog consistency, and Agent-T81 changes preserved.

### Lesson provenance

- None.

### Scope-gate allowances

For a full execution, list every exact implementation path the ticket requires outside the built-in commit-scope allowlist. Each path must already be declarable by the gate unless this ticket explicitly assigns an owner-authorized exact declarable-path extension with independently permitted gate-source changes and preservation tests. An allowance does not grant an Implementor permission to edit a lifecycle file.

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T82.md`
- `harness/tickets/done/Agent-T82.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `.github/agents/auditor.agent.md`
- `harness/README.md`
- `harness/checks/Compliance-03.md`
- `harness/gates/CommitScopeTest.java`
- `harness/gates/commit-scope.java`
- `harness/roles/auditor.md`
- `harness/roles/procedures/auditor/exclusions-and-scope.md`
- `harness/roles/procedures/auditor/fixes-and-followups.md`
- `harness/roles/procedures/auditor/orchestrated-run.md`
- `harness/roles/procedures/auditor/report-evidence.md`
- `harness/roles/procedures/auditor/standalone-run.md`
- `harness/token-usage-backlog.md`

At authoring, `harness/roles/auditor.md`, `.github/agents/auditor.agent.md`, `harness/README.md`, `harness/checks/Compliance-03.md`, `harness/gates/CommitScopeTest.java`, and `harness/token-usage-backlog.md` are declarable through the current gate. `harness/gates/commit-scope.java` is a built-in file and is in the profile because this ticket assigns gate extensions. The five procedure paths are not declarable at authoring time and are the ticket-assigned gate extensions below. The Orchestrator applies its ticket-assigned gate-extension staging procedure.

### Ticket-assigned gate extensions

- `harness/roles/procedures/auditor/standalone-run.md`
- `harness/roles/procedures/auditor/orchestrated-run.md`
- `harness/roles/procedures/auditor/exclusions-and-scope.md`
- `harness/roles/procedures/auditor/report-evidence.md`
- `harness/roles/procedures/auditor/fixes-and-followups.md`

## Mechanical checks

For full execution, the Implementor runs these checks and the independent Evaluator reruns them. The profile checks add to the runner's automatic checks. They do not replace the required reviews or acceptance criteria.

Durable automated tests in `harness/gates/CommitScopeTest.java`:

- `Agent-T82 exact path declared: <path>` and `Agent-T82 exact path undeclared: <path>` for each of the five procedure paths. The declared case exits 0 and the undeclared case exits 1.
- `Agent-T82 all procedure paths declared together`: all five procedure paths changed and declared exits 0.
- `Agent-T82 other procedure path not covered: <path>`: for each of the five paths, changing it while only a different one of the five is declared exits 1.
- Non-entry fixtures for `harness/roles/procedures/auditor`, `harness/roles/procedures/auditor/`, `harness/roles/procedures/auditor/other.md`, and `harness/roles/procedures/ticket-author/other.md`. Each exits 1 as a changed path when all five procedure paths are declared, and exits 1 as an allowance. The allowance-negative fixtures use a changed path that would otherwise pass, and a declared allowance that would otherwise pass, alongside the non-entry, so only the non-entry causes rejection.
- Check existing non-entry fixtures that mention Auditor procedure paths. Keep `harness/roles/procedures/auditor/other.md` as an unsupported negative control and preserve every other existing fixture and expected result.

Required commands, all from the repository root:

- `java harness/gates/commit-scope.java --self-test`: exits 0, including the new Agent-T82 fixtures and any updated existing fixture.
- `java harness/gates/preflight.java --self-test`: exits 0.
- Harness-only change: no backend or frontend application builds or tests are required; state that explicitly.
- There is no Auditor wrapper static test at authoring time. If one is added by Agent-T81 or another merged ticket, run it and record the result in the handoff, and note the added test.
- Confirm `frontend/node_modules/.bin/prettier` is available. Run `make -o install format-markdown FILES="<exact repo-relative Markdown paths changed in the commit>"`, review the exact changed-file list, and run `git diff --check` and `git diff --cached --check`.
- Check that every relative Markdown link in each changed Markdown file resolves from that file's own directory. Record the result.
- Run `git diff --name-only <baseline>..<implementation>` and confirm it contains only the 12 profile paths. At closeout, the ticket move and ledger update add only `harness/plan.md`, `harness/tickets/Agent-T82.md`, and `harness/tickets/done/Agent-T82.md`. Confirm no other file changed.
- Run `wc -w` for the post-Agent-T81 baseline, the new core, each of the five procedures, and the core plus all five procedures (all six files). Record the measurements in the handoff. The Evaluator reruns the measurement.
- Run the rule-inventory comparison against the post-Agent-T81 baseline. Confirm that every nonblank baseline line has a destination, disposition, and load trigger; every line claimed `moved verbatim` matches its destination byte-for-byte by exact-line comparison; every baseline line with mixed triggers is split and recorded as `split`; every moved sentence loads in every situation where it applies; no rule is dropped, weakened, or duplicated across independently loaded procedures; and no loaded procedure relies on unloaded text.
- Compare the gate diff with the baseline: only the five exact entries are added to `DECLARABLE_PATHS`, in sorted position, with no prefix, wildcard, pattern, built-in change, or evaluation-logic change.
- Compare the wrapper diff with the baseline: frontmatter is byte-identical, including tools, description, reasoning-effort, and argument-hint; the substring `harness/roles/auditor.md` is preserved; and only the contract-pointer sentence changes. Confirm the Simple English pointer and all other text are unchanged.
- Verify the `harness/README.md` change and the `harness/checks/Compliance-03.md` change are limited to the required text, and verify `harness/checks/Compliance-03.md` keeps the shared-ownership wording and other content unchanged.
- Compare both item 3 rows in `harness/token-usage-backlog.md` with the baseline: they record the measured post-Agent-T81 baseline, new core, each of the five procedures, and the core total, keep the Orchestrator, Evaluator, Implementor, and Ticket Author records and the pre-sizing safety condition text, keep item 3 `Partial`, state that Orchestrator, Evaluator, Implementor, Ticket Author, and Auditor are split and that Archiver, Learner, and Lightweight are not split, and change no other row or section.

Required review (manual; not automatable because procedure selection is prose that an agent interprets, and no executable selector exists). The Implementor records the rule inventory and the T1 through T8 walk-through in the handoff and the ignored run folder. The Evaluator independently checks the rule inventory, each scenario T1 through T8, link resolution, formatting, changed paths, and measurements.

## One-time manual verification

None that requires a human. The scenario trace, rule inventory, link checks, and measurements are agent-performed and Evaluator-checked.

## Acceptance criteria

The Evaluator judges the complete declared scope, not only passing commands.

- `harness/roles/auditor.md` is the mandatory Auditor core with the five-procedure table and deterministic selector. It states that the five procedure files are role-owned conditional parts of the same Auditor contract, not separate roles, that procedures add detail and cannot weaken core safety, authority, evidence, scope, or reporting rules, and that the core governs. The selector covers exact triggers, all matching and only matching procedures, the union for combined triggers, trigger sources from the request, check, run mode, context, affected files or surfaces, findings, fix policy, and caller instruction, re-evaluation on run-mode, findings, or scope change, loading a needed procedure, and fail-closed behavior for unknown, ambiguous, or missing trigger state or missing or unreadable procedure files. Check-level routing and full-lane and lightweight boundaries are unchanged.
- The core keeps every rule that applies to every Auditor invocation listed in Scope and contract, including role identity, authority and non-goals, check and check-brief resolution, outcome vocabulary and severity, shared source-of-truth hierarchy and evidence requirements, what an Auditor must not do, ledger update contract, required report and return block, and model-tier guidance. Rules without a guaranteed procedure trigger remain in the core. Conditional detail moves only when a trigger covers its situations.
- The five procedure files exist with the exact load triggers and content listed in Scope and contract. Every baseline Auditor obligation is preserved in meaning. No procedure duplicates a rule across independently loaded procedures, and no loaded procedure depends on unloaded text.
- The rule inventory at `harness/runs/<run-id>/rule-inventory.md` accounts for every nonblank baseline line of `harness/roles/auditor.md` with the required destination, disposition, and load trigger fields. It records `split` for every baseline line that mixes rules with different triggers and records where each sentence or obligation applies. No row is dropped. Every line claimed `moved verbatim` matches its destination byte-for-byte by exact-line comparison. Every moved sentence loads in every situation where it applies. Every relative link in moved text resolves from `harness/roles/procedures/auditor/`, and every relative Markdown link in changed files resolves from its own directory. The inventory is referenced from the handoff and is not in an implementation commit.
- Scenarios T1 through T8 are walked through in the handoff and independently checked by the Evaluator. T6 loads the union, fails closed on unknown, ambiguous, or missing trigger state or procedure file, and no procedure depends on an unloaded one. T7 loads no unrelated procedure. T8 confirms wrapper, README, Compliance-03, gate fixtures, backlog consistency, and Agent-T81 changes preserved.
- Measured with `wc -w`, `harness/roles/auditor.md` has at most 2,700 words after using the actual post-Agent-T81 baseline. The Size targets section records the baseline measurement and the pre-sizing estimate basis. If the target cannot be met without rule loss, the handoff reports the measured count and exact blocking rules and the run stops for owner refinement; the target is not claimed as met. No target is met by moving a shared rule to a procedure.
- `harness/gates/commit-scope.java` adds only the five exact procedure paths to `DECLARABLE_PATHS` in sorted position, with no prefix, wildcard, pattern, built-in, or evaluation-logic change. `harness/gates/CommitScopeTest.java` adds the positive and negative fixtures for all five paths, the all-five and cross-declaration cases, and the non-entry fixtures for the directory with and without trailing slash, the sibling `other.md`, and the unsupported other-role path. It keeps `harness/roles/procedures/auditor/other.md` as an unsupported negative control and updates any existing fixture that becomes declarable while preserving a still-unsupported control and all existing fixtures and expected results. The allowance-negative fixtures use a changed path and allowance that otherwise pass.
- `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test` pass. If an Auditor wrapper test exists after Agent-T81 or another merged ticket, it is run and recorded in the handoff. Harness-only work requires no backend or frontend application builds or tests.
- `.github/agents/auditor.agent.md` changes only the contract-pointer sentence to name the core plus selected procedures read before execution, with frontmatter byte-identical, the substring `harness/roles/auditor.md` preserved, and all other text unchanged. `harness/README.md` adds only the concise Auditor procedure statement. `harness/checks/Compliance-03.md` adds `harness/roles/procedures/auditor/*.md` to the `## Inspect` scope and keeps the shared-ownership wording, with no other change.
- Both item 3 rows in `harness/token-usage-backlog.md` record the measured post-Agent-T81 baseline, new core, each of the five procedures, and the core total. They preserve the Orchestrator, Evaluator, Implementor, and Ticket Author records and measurements, the pre-sizing safety condition text, and all other rows and sections. Item 3 stays `Partial`, states that the Orchestrator, Evaluator, Implementor, Ticket Author, and Auditor contracts are split and that Archiver, Learner, and Lightweight are not split, and does not claim a target was met by moving a shared rule.
- Changed Markdown is Prettier-formatted, every relative Markdown link in each changed file resolves from its own directory, and `git diff --check` and `git diff --cached --check` pass. The implementation changes only the 12 profile paths; at closeout only the ticket move and plan row change. Behavior and files outside the declared scope are unchanged. No other role contract or wrapper, application code, product behavior, API contract, generated file, dependency, gate or runner behavior, ticket status rule, other ticket spec, policy, lesson file, Agent-T81 work, or unrelated ambiguity changes.

## Optional: Specification changes

None.
