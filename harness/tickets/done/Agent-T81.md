# Agent-T81. Split Ticket Author contract into core and conditional procedures

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    ".github/agents/ticket-author.agent.md",
    "harness/README.md",
    "harness/checks/Compliance-03.md",
    "harness/gates/CommitScopeTest.java",
    "harness/gates/commit-scope.java",
    "harness/roles/procedures/ticket-author/acceptance-and-verification.md",
    "harness/roles/procedures/ticket-author/execution-profile-and-paths.md",
    "harness/roles/procedures/ticket-author/refinement-and-delivery.md",
    "harness/roles/procedures/ticket-author/source-evidence-and-design.md",
    "harness/roles/procedures/ticket-author/specialized-api-and-generated.md",
    "harness/roles/procedures/ticket-author/specialized-harness-and-process.md",
    "harness/roles/procedures/ticket-author/specialized-ui-and-import.md",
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
    },
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/TicketAuthorWrapperTest.java"]
    }
  ]
}
```

## Intent

The Orchestrator, Evaluator, and Implementor contracts are split into cores plus conditional procedures under `harness/roles/procedures/`. The Ticket Author contract `harness/roles/ticket-author.md` is still one large file loaded for every ticket-authoring invocation, although many rules are specialized to particular ticket kinds, run modes, or workflows. Apply the same core-plus-procedures pattern to the Ticket Author only. Do not split other roles. At authoring, `wc -w harness/roles/ticket-author.md` measures 5,375 words before Agent-T80 changes. The pre-sizing safety condition in `harness/token-usage-backlog.md` applies.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket with `changeClass: standard`. Change only the 14 exact paths in the execution profile. Do not modify any other file during implementation.
- Apply the split only to the Ticket Author contract. Do not split other roles.
- Prerequisite: `Agent-T80` (apply Feature lesson proposals to harness role guidance) must be merged first because it edits `harness/roles/ticket-author.md`, `harness/roles/evaluator.md`, `harness/roles/implementor.md`, `harness/README.md`, and `harness/token-usage-backlog.md`. The split baseline must include those accepted changes, and the rule inventory must account for them. If Agent-T80 is not merged at implementation time, stop and wait for it; do not weaken or duplicate its changes.
- Keep all rules introduced by Agent-T80 after they are merged, including in the rule inventory.
- Do not change other role contracts or wrappers, application code, product behavior, API contracts, generated files, dependencies, gate or runner behavior, ticket status rules, other ticket specs, or policy. Do not modify lesson files. Do not apply Agent-T82 (Auditor split) work. Do not resolve unrelated ambiguities.
- Preserve all relative links and existing ticket-author rules. Keep gate and wrapper behavior unchanged except the authorized exact path declaration and wrapper contract-pointer text.

### Core and procedure selector

- Replace `harness/roles/ticket-author.md` with a short mandatory core plus a deterministic procedure selector.
- The core must state that it is the mandatory Ticket Author core and that the seven procedure files are role-owned conditional parts of the same Ticket Author contract, not separate roles. Procedures add detail and cannot weaken core safety, authority, evidence, scope, or delivery rules; the core governs.
- Include a procedure table with each file, its exact load trigger, and a short content summary.
- Selector rules must require loading all matching procedures and only those, loading the union for combined triggers, evaluating triggers from the user request, target ticket, ticket type, execution profile, affected surfaces/files, checks, and explicit caller instruction, and re-evaluating whenever the request or ticket state changes (new ticket vs refinement, Auditor draft, owner feedback, tool-managed vs manual, split ticket, follow-up, etc.). When a loaded procedure or owner instruction needs mechanics in another procedure, load that procedure too. Fail closed on unknown, ambiguous, or missing trigger state or a missing or unreadable procedure file; never skip a procedure silently. Lightweight/full boundary and routing remain unchanged.
- The core must keep every rule that applies to every Ticket Author invocation, including at least: role identity and authority/non-goals; template and plan-group/index awareness; reading relevant learnings before finalizing; editing capability/tool limitation reporting; preserving user intent; not inventing product policy/validation/lifecycle/authorization decisions and asking focused clarification; no implementation; the Ticket Author's own reporting, commit, and delivery rules; template cleanup and final validation; write-only-requested-ticket and plan-row scope; the commit-message contract for authored tickets; scope-gate path validation and allowance rules; and model-tier guidance. If no single procedure trigger guarantees loading for a rule's situations, keep that rule in the core. Move only conditional detail.

### Procedures and load triggers

- `harness/roles/procedures/ticket-author/execution-profile-and-paths.md`: loaded when reading the template or target ticket, choosing or adding an execution profile (lightweight vs full), inventorying exact implementation paths or tracked files, checking scope-gate declarations or allowances, checking the ticket's own plan row, identifying the editing tool, refining an Auditor draft marker, or handling tool-managed vs manual profile requirements. Move those detailed intake, profile, and path-inventory rules here.
- `harness/roles/procedures/ticket-author/source-evidence-and-design.md`: loaded when capturing baseline `git rev-parse HEAD` or line citations, designing requirements, checking existing tests that conflict with requested behavior, planning archive relocations, requiring Markdown links, handling runtime normalization request/response examples, planning plan-content edits, or decomposing features or dependencies, including blocking-child authoring. Move source, design, and decomposition detail here.
- `harness/roles/procedures/ticket-author/acceptance-and-verification.md`: loaded when writing or reviewing acceptance criteria, mechanical checks, project checks, one-time manual verification, check install or dependency recipes, documentation-only test proof, explicit prohibitions or scope boundaries, developer-tooling guidance, inter-agent dispatch changes, URL or host validation policy questions, safeguard parity for new editing paths, or policy or decision clarification for acceptance. Move detailed acceptance and verification guidance here.
- `harness/roles/procedures/ticket-author/specialized-api-and-generated.md`: loaded for API authorization or route inventories, API response matrices, container or framework error mapping, generated JSON or YAML preservation comparisons, whole-document equality, exhaustive generated API operation or parameter counts, TypeScript generated request-model rejection, generated OpenAPI format validation, or generated contract or annotation preservation. Move these specialized patterns here.
- `harness/roles/procedures/ticket-author/specialized-ui-and-import.md`: loaded for UI or browser interactive behavior, browser or documentation automation async options, shared stylesheet, class, or component scope, retained screenshot evidence, preview or confirmation token binding, or import feasibility inspections. Move these patterns here.
- `harness/roles/procedures/ticket-author/specialized-harness-and-process.md`: loaded for role-contract split tickets, tickets that change an already split role contract, ticket-own-index or workflow changes, follow-up transient-status wording, tracked learnings edit restrictions, formatter or verbatim-region requirements, reusable mechanism or durable-test checks, optional validator definitions, and other harness or process-specific patterns. It owns the Agent-T66 Proposal 2 rule for tickets that change an already split role contract described under "Changing an already split role contract". Move the existing patterns here.
- `harness/roles/procedures/ticket-author/refinement-and-delivery.md`: loaded when refining an existing ticket, handling owner-routed follow-up feedback, delivering or committing a refined ticket, or verifying final ticket or plan formatting and scope-gate probes beyond the core's general final validation. Move refinement-specific and detailed delivery checks here.
- Any paragraph not clearly covered by a single trigger stays in the core. Do not duplicate rules across independently loaded procedures. Do not let loaded procedures depend on unloaded text. Keep exact per-line accounting and sentence-level applicability checks required by existing Ticket Author split guidance.

### Changing an already split role contract

- The split Ticket Author contract must include this Agent-T66 Proposal 2 rule: when authoring or refining a ticket that changes a role contract that is already split into a core and conditional procedures, the Ticket Author must read the current core selector table and list every selected procedure path whose rules the ticket changes under `Scope-gate allowances`, and under `Execution profile.paths` when a profile exists.
- The ticket scope must state that the core and those selected procedures agree. A precedence sentence that lets a procedure conflict with or override the core is not sufficient.
- Keep the list limited to procedures whose rules the ticket changes. Do not infer allowances or list unrelated procedures. Recheck the selector when a later split lands before dispatch.
- `harness/roles/procedures/ticket-author/specialized-harness-and-process.md` owns this rule. Do not put it in a procedure that is not guaranteed to load for this situation, and do not duplicate it in another procedure or leave it only in the core.

### Rule preservation and traceability

- Preserve every existing Ticket Author obligation in meaning, including Agent-T80 additions. You may rewrite positional references such as "above" or "below" to explicit links so each rule remains valid after the split. Do not add new policy or resolve unrelated ambiguities, except for the explicit Agent-T66 Proposal 2 rule required under "Changing an already split role contract".
- Write an ignored run-folder rule inventory at `harness/runs/<run-id>/rule-inventory.md`, referenced from the handoff. It must account for every nonblank baseline line of `harness/roles/ticket-author.md`, including Agent-T80 additions, with the baseline line number or opening words, the destination file and heading, the disposition (`moved verbatim`, `reworded` with the reason, or `split` with every destination), and the situations and selector trigger that load the destination. The baseline inventory still accounts for every nonblank baseline line of `harness/roles/ticket-author.md`. The Agent-T66 Proposal 2 rule is an explicit ticket-required addition, must be present in `harness/roles/procedures/ticket-author/specialized-harness-and-process.md`, and must not be recorded as moved from the baseline.
- When a baseline line mixes rules with different triggers, split that line and record `split` with every destination. Verify any `moved verbatim` row matches its destination byte-for-byte. No row may be dropped. Confirm that no loaded procedure relies on unloaded text and that no moved rule is duplicated across independently loaded procedures.
- Rewrite relative links in moved text so they resolve from `harness/roles/procedures/ticket-author/`. Verify every relative Markdown link in changed files resolves from its own directory.

### Integration files

- `.github/agents/ticket-author.agent.md`: change only the contract-pointer sentence to say the complete contract is the core `harness/roles/ticket-author.md` plus the procedures that the core selects, and both are read before execution. Keep frontmatter byte-identical, including tools, description, reasoning-effort, and argument-hint. Preserve the substring `harness/roles/ticket-author.md` because `TicketAuthorWrapperTest` checks it. Keep the Simple English pointer and all other text unchanged.
- `harness/README.md`: add a concise statement that the Ticket Author contract core selects conditional procedures under `roles/procedures/ticket-author/`. Make no unrelated changes.
- `harness/checks/Compliance-03.md`: add `harness/roles/procedures/ticket-author/*.md` to the `## Inspect` scope. Keep the shared-ownership wording and all other content unchanged.
- `harness/gates/commit-scope.java`: add only the seven exact new procedure paths to `DECLARABLE_PATHS` in sorted position. Do not change prefixes, built-in files, path patterns, or evaluation logic. Do not add a directory, prefix, wildcard, or other entry.
- `harness/gates/CommitScopeTest.java`: add positive and negative fixtures for each of the seven new paths: the exact path declared exits 0; the undeclared path exits 1; all seven declared together exits 0; changing one while another is declared exits 1; and non-entries are rejected as a changed path and as an allowance. The non-entries are `harness/roles/procedures/ticket-author`, `harness/roles/procedures/ticket-author/`, `harness/roles/procedures/ticket-author/other.md`, and an unsupported other-role path such as `harness/roles/procedures/auditor/other.md`. Use changed paths that otherwise pass for allowance-negative tests. Update any existing non-entry fixture that becomes declarable, preserving a still-unsupported negative control and all existing fixtures and expected results.
- `harness/token-usage-backlog.md`: after measuring `wc -w` for the Ticket Author baseline, new core, and seven procedures, update item 3 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` with the new measured values and the core total. Preserve the Orchestrator, Evaluator, and Implementor records, the pre-sizing safety condition, and all other rows. Keep item 3 `Partial`, state precisely which roles are split (Orchestrator, Evaluator, Implementor, Ticket Author) and that Auditor, Archiver, Learner, and Lightweight are not split. Do not claim that a target was met by moving a shared rule.

### Size targets and pre-sizing

- Follow the pre-sizing safety condition in `harness/token-usage-backlog.md`. Measure the actual post-Agent-T80 baseline with `wc -w` before implementation. Estimate with `wc -w` the baseline rules that must stay in the mandatory core before setting the target.
- Record briefly in this section that the candidate mandatory core selection (identity, general intake and governance, learning scan, policy-decision rule, template cleanup, final validation and commit contract, scope-gate final validation, and model tier) measures about 1,800 to 2,300 words before selector, table, and pointer text. With those additions, estimate about 2,400 to 2,900 words. The baseline at authoring is 5,375 words before Agent-T80 additions.
- Set this size target: `harness/roles/ticket-author.md` has at most 3,200 words.
- Do not drop or weaken a rule to meet a target. If the target cannot be met without loss, report the measured word count and exact blocking rules and stop for owner refinement. A target met only by moving a shared rule to a procedure is not met.

### Review scenarios

Require the Implementor handoff and Evaluator check to walk through at least these scenarios:

- T1 tool-managed ticket authoring: core plus matching procedures including `execution-profile-and-paths.md`.
- T2 manual ticket authoring: core and matching procedures; no false profile requirement.
- T3 refining an Auditor draft or owner-routed refinement: core plus `refinement-and-delivery.md` and any matching procedure.
- T4 specialized API or generated-pattern ticket: core plus `specialized-api-and-generated.md` only when a listed load trigger matches, such as API response matrices or generated contract or annotation preservation; a generic API contract-change ticket stays core-only unless its situation matches a listed trigger.
- T5 UI, browser, or import ticket: core plus `specialized-ui-and-import.md`.
- T6 acceptance or verification work: core plus `acceptance-and-verification.md`.
- T7 source evidence, design, or decomposition: core plus `source-evidence-and-design.md`.
- T8 harness or process ticket: core plus `specialized-harness-and-process.md`. Also walk through a ticket that changes an already split role contract and verify that the new Agent-T66 Proposal 2 rule loads through `specialized-harness-and-process.md`, that the Ticket Author reads the current core selector table, lists every selected procedure path whose rules the ticket changes under `Scope-gate allowances` and under `Execution profile.paths` when a profile exists, states that the core and those selected procedures agree without a conflicting precedence sentence, limits the list to procedures whose rules the ticket changes, and rechecks the selector when a later split lands before dispatch.
- T9 combined triggers: union of all matching procedures; unknown, ambiguous, or missing trigger state or procedure file fails closed; no procedure depends on an unloaded procedure.
- T10 wrapper, README, Compliance-03, gate fixtures, backlog consistency, and Agent-T80 additions preserved.

A scenario label never widens the procedure table's trigger list.

### Lesson provenance

- [lesson-Agent-T66-20261214-2205.md](../../lessons/lesson-Agent-T66-20261214-2205.md): Proposal 2 is included in this ticket. Proposal 1 belongs to the separate follow-up ticket and is not included here.

### Scope-gate allowances

For a full execution, list every exact implementation path the ticket requires outside the built-in commit-scope allowlist. Each path must already be declarable by the gate unless this ticket explicitly assigns an owner-authorized exact declarable-path extension with independently permitted gate-source changes and preservation tests. An allowance does not grant an Implementor permission to edit a lifecycle file.

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T81.md`
- `harness/tickets/done/Agent-T81.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `.github/agents/ticket-author.agent.md`
- `harness/README.md`
- `harness/checks/Compliance-03.md`
- `harness/gates/CommitScopeTest.java`
- `harness/gates/commit-scope.java`
- `harness/roles/procedures/ticket-author/acceptance-and-verification.md`
- `harness/roles/procedures/ticket-author/execution-profile-and-paths.md`
- `harness/roles/procedures/ticket-author/refinement-and-delivery.md`
- `harness/roles/procedures/ticket-author/source-evidence-and-design.md`
- `harness/roles/procedures/ticket-author/specialized-api-and-generated.md`
- `harness/roles/procedures/ticket-author/specialized-harness-and-process.md`
- `harness/roles/procedures/ticket-author/specialized-ui-and-import.md`
- `harness/roles/ticket-author.md`
- `harness/token-usage-backlog.md`

At authoring, probes against the current gate accepted `harness/roles/ticket-author.md`, `.github/agents/ticket-author.agent.md`, `harness/README.md`, `harness/checks/Compliance-03.md`, `harness/gates/CommitScopeTest.java`, and `harness/token-usage-backlog.md` when declared. `harness/gates/commit-scope.java` is a built-in file and is in the profile because this ticket assigns gate extensions. A probe of `harness/roles/procedures/ticket-author/execution-profile-and-paths.md` returned `FAIL: out-of-scope path: harness/roles/procedures/ticket-author/execution-profile-and-paths.md` when undeclared and `FAIL: unsupported ticket-declared allowance: harness/roles/procedures/ticket-author/execution-profile-and-paths.md` when declared. The seven procedure paths are not declarable at authoring time and are the ticket-assigned gate extensions below. The Orchestrator applies its ticket-assigned gate-extension staging procedure.

### Ticket-assigned gate extensions

- `harness/roles/procedures/ticket-author/execution-profile-and-paths.md`
- `harness/roles/procedures/ticket-author/source-evidence-and-design.md`
- `harness/roles/procedures/ticket-author/acceptance-and-verification.md`
- `harness/roles/procedures/ticket-author/specialized-api-and-generated.md`
- `harness/roles/procedures/ticket-author/specialized-ui-and-import.md`
- `harness/roles/procedures/ticket-author/specialized-harness-and-process.md`
- `harness/roles/procedures/ticket-author/refinement-and-delivery.md`

## Mechanical checks

For full execution, the Implementor runs these checks and the independent Evaluator reruns them. The profile checks add to the runner's automatic checks. They do not replace the required reviews or acceptance criteria.

Durable automated tests in `harness/gates/CommitScopeTest.java`:

- `Agent-T81 exact path declared: <path>` and `Agent-T81 exact path undeclared: <path>` for each of the seven procedure paths. The declared case exits 0 and the undeclared case exits 1.
- `Agent-T81 all procedure paths declared together`: all seven procedure paths changed and declared exits 0.
- `Agent-T81 other procedure path not covered: <path>`: for each of the seven paths, changing it while only a different one of the seven is declared exits 1.
- Non-entry fixtures for `harness/roles/procedures/ticket-author`, `harness/roles/procedures/ticket-author/`, `harness/roles/procedures/ticket-author/other.md`, and `harness/roles/procedures/auditor/other.md`. Each exits 1 as a changed path when all seven procedure paths are declared, and exits 1 as an allowance. The allowance-negative fixtures use a changed path that would otherwise pass, and a declared allowance that would otherwise pass, alongside the non-entry, so only the non-entry causes rejection.
- Check existing non-entry fixtures that mention ticket-author procedure paths. Replace any path that becomes declarable by this ticket with a still-unsupported path such as `harness/roles/procedures/auditor/other.md`, preserving the fixture names and expected results. Keep every other existing fixture and expected result.

Required commands, all from the repository root:

- `java harness/gates/commit-scope.java --self-test`: exits 0, including the new Agent-T81 fixtures and any updated existing fixture.
- `java harness/gates/preflight.java --self-test`: exits 0.
- `java harness/gates/TicketAuthorWrapperTest.java`: exits 0.
- Harness-only change: no backend or frontend application builds or tests are required; state that explicitly.
- Confirm `frontend/node_modules/.bin/prettier` is available. Run `make -o install format-markdown FILES="<exact repo-relative Markdown paths changed in the commit>"`, review the exact changed-file list, and run `git diff --check` and `git diff --cached --check`.
- Check that every relative Markdown link in each changed Markdown file resolves from that file's own directory. Record the result.
- Run `git diff --name-only <baseline>..<implementation>` and confirm it contains only the 14 profile paths. At closeout, the ticket move and ledger update add only `harness/plan.md`, `harness/tickets/Agent-T81.md`, and `harness/tickets/done/Agent-T81.md`. Confirm no other file changed.
- Run `wc -w` for the post-Agent-T80 baseline, the new core, each of the seven procedures, and the core plus all seven procedures (all eight files). Record the measurements in the handoff. The Evaluator reruns the measurement.
- Run the rule-inventory comparison against the post-Agent-T80 baseline. Confirm that every nonblank baseline line has a destination, disposition, and load trigger; every line claimed `moved verbatim` matches its destination byte-for-byte by exact-line comparison; every baseline line with mixed triggers is split and recorded as `split`; no rule is dropped, weakened, or duplicated across independently loaded procedures; and no loaded procedure relies on unloaded text. Confirm that the inventory records the Agent-T66 Proposal 2 rule as an explicit ticket-required addition present in `harness/roles/procedures/ticket-author/specialized-harness-and-process.md`, not as a baseline move.
- Compare the gate diff with the baseline: only the seven exact entries are added to `DECLARABLE_PATHS`, in sorted position, with no prefix, wildcard, pattern, built-in change, or evaluation-logic change.
- Compare the wrapper diff with the baseline: frontmatter is byte-identical, including tools, description, reasoning-effort, and argument-hint; the substring `harness/roles/ticket-author.md` is preserved; and only the contract-pointer sentence changes. Confirm the Simple English pointer and all other text are unchanged.
- Verify the `harness/README.md` change and the `harness/checks/Compliance-03.md` change are limited to the required text, and verify `harness/checks/Compliance-03.md` keeps the shared-ownership wording and other content unchanged.
- Compare both item 3 rows in `harness/token-usage-backlog.md` with the baseline: they record the measured post-Agent-T80 baseline, new core, each of the seven procedures, and the core total, keep the Orchestrator, Evaluator, and Implementor records and the pre-sizing safety condition text, keep item 3 `Partial`, state that Orchestrator, Evaluator, Implementor, and Ticket Author are split and that Auditor, Archiver, Learner, and Lightweight are not split, and change no other row or section.

Required review (manual; not automatable because procedure selection is prose that an agent interprets, and no executable selector exists). The Implementor records the rule inventory and the T1 through T10 walk-through in the handoff and the ignored run folder. The Evaluator independently checks the rule inventory, each scenario T1 through T10 including the T8 ticket that changes an already split role contract and its selector recheck, link resolution, formatting, changed paths, and measurements. The Evaluator explicitly verifies that the Agent-T66 Proposal 2 rule is present, that `harness/roles/procedures/ticket-author/specialized-harness-and-process.md` owns it with a load trigger covering tickets that change an already split role contract, that the rule is not placed in a procedure that is not guaranteed to load for this situation, duplicated in another procedure, or left only in the core, that T8 covers the rule and selector recheck, and that the rule does not duplicate or weaken an existing rule.

## One-time manual verification

None that requires a human. The scenario trace, rule inventory, link checks, and measurements are agent-performed and Evaluator-checked.

## Acceptance criteria

The Evaluator judges the complete declared scope, not only passing commands.

- `harness/roles/ticket-author.md` is the mandatory Ticket Author core with the seven-procedure table and deterministic selector. It states that the seven procedure files are role-owned conditional parts of the same Ticket Author contract, not separate roles, that procedures add detail and cannot weaken core safety, authority, evidence, scope, or delivery rules, and that the core governs. The selector covers exact triggers, all matching and only matching procedures, the union for combined triggers, trigger sources, re-evaluation on request or ticket state change, loading a needed procedure, and fail-closed behavior for unknown, ambiguous, or missing trigger state or missing or unreadable procedure files. Lightweight and full boundary and routing are unchanged.
- The core keeps every rule that applies to every Ticket Author invocation listed in Scope and contract, including role identity, authority and non-goals, template and plan-group and index awareness, reading relevant learnings before finalizing, editing capability and tool limitation reporting, preserving user intent, not inventing product policy, validation, lifecycle, or authorization decisions and asking focused clarification, no implementation, the Ticket Author's own reporting, commit, and delivery rules, template cleanup and final validation, write-only-requested-ticket and plan-row scope, the commit-message contract for authored tickets, scope-gate path validation and allowance rules, and model-tier guidance. Rules without a guaranteed procedure trigger remain in the core.
- The seven procedure files exist with the exact load triggers and content listed in Scope and contract. Every baseline Ticket Author obligation, including Agent-T80 additions, is preserved in meaning. No procedure duplicates a rule across independently loaded procedures, and no loaded procedure depends on unloaded text. Conditional detail is moved only when a trigger covers its situations.
- The split Ticket Author contract includes the Agent-T66 Proposal 2 rule for tickets that change an already split role contract. `harness/roles/procedures/ticket-author/specialized-harness-and-process.md` owns the rule, and its procedure description and load trigger cover tickets that change an already split role contract. The rule is not in a procedure that is not guaranteed to load for this situation, not duplicated in another procedure, and not left only in the core. It requires the Ticket Author to read the current core selector table, list every selected procedure path whose rules the ticket changes under `Scope-gate allowances` and under `Execution profile.paths` when a profile exists, state that the core and those selected procedures agree without a precedence sentence that lets a procedure conflict with or override the core, limit the list to procedures whose rules the ticket changes without inferred allowances or unrelated procedures, and recheck the selector when a later split lands before dispatch. It does not duplicate or weaken an existing rule.
- The rule inventory at `harness/runs/<run-id>/rule-inventory.md` accounts for every nonblank baseline line of `harness/roles/ticket-author.md`, including Agent-T80 additions, with the required destination, disposition, and load trigger fields. It records `split` for every baseline line that mixes rules with different triggers. No row is dropped. Every line claimed `moved verbatim` matches its destination byte-for-byte by exact-line comparison. Every relative link in moved text resolves from `harness/roles/procedures/ticket-author/`, and every relative Markdown link in changed files resolves from its own directory. The inventory also records the Agent-T66 Proposal 2 rule as an explicit ticket-required addition present in `harness/roles/procedures/ticket-author/specialized-harness-and-process.md`, not as a move from a baseline line. The inventory is referenced from the handoff and is not in an implementation commit.
- Scenarios T1 through T10 are walked through in the handoff and independently checked by the Evaluator. The T9 combined-trigger case loads the union, unknown, ambiguous, or missing trigger state or procedure file fails closed, and no procedure depends on an unloaded one. T8 includes a ticket that changes an already split role contract and verifies the new Agent-T66 Proposal 2 rule, its ownership and load trigger, and the selector recheck. T10 confirms wrapper, README, Compliance-03, gate fixtures, backlog consistency, and Agent-T80 additions preserved.
- Measured with `wc -w`, `harness/roles/ticket-author.md` has at most 3,200 words after using the actual post-Agent-T80 baseline. The Size targets section records the baseline measurement and the pre-sizing estimate basis. If the target cannot be met without rule loss, the handoff reports the measured count and exact blocking rules and the run stops for owner refinement; the target is not claimed as met. No target is met by moving a shared rule to a procedure.
- `harness/gates/commit-scope.java` adds only the seven exact procedure paths to `DECLARABLE_PATHS` in sorted position, with no prefix, wildcard, pattern, built-in, or evaluation-logic change. `harness/gates/CommitScopeTest.java` adds the positive and negative fixtures for all seven paths, the all-seven and cross-declaration cases, and the non-entry fixtures for the directory with and without trailing slash, the sibling `other.md`, and the unsupported other-role path. It updates any existing fixture that mentions a ticket-author procedure path that becomes declarable, preserving the negative control with a still-unsupported path. The allowance-negative fixtures use a changed path and allowance that otherwise pass, and every existing fixture and expected result remains.
- `java harness/gates/commit-scope.java --self-test`, `java harness/gates/preflight.java --self-test`, and `java harness/gates/TicketAuthorWrapperTest.java` pass. Harness-only work requires no backend or frontend application builds or tests.
- `.github/agents/ticket-author.agent.md` changes only the contract-pointer sentence to name the core plus selected procedures read before execution, with frontmatter byte-identical, the substring `harness/roles/ticket-author.md` preserved, and all other text unchanged. `harness/README.md` adds only the concise Ticket Author procedure statement. `harness/checks/Compliance-03.md` adds `harness/roles/procedures/ticket-author/*.md` to the `## Inspect` scope and keeps the shared-ownership wording, with no other change.
- Both item 3 rows in `harness/token-usage-backlog.md` record the measured post-Agent-T80 baseline, new core, each of the seven procedures, and the core total. They preserve the Orchestrator, Evaluator, and Implementor records and measurements, the pre-sizing safety condition text, and all other rows and sections. Item 3 stays `Partial`, states that the Orchestrator, Evaluator, Implementor, and Ticket Author contracts are split and that Auditor, Archiver, Learner, and Lightweight are not split, and does not claim a target was met by moving a shared rule.
- Changed Markdown is Prettier-formatted, every relative Markdown link in each changed file resolves from its own directory, and `git diff --check` and `git diff --cached --check` pass. The implementation changes only the 14 profile paths; at closeout only the ticket move and plan row change. Behavior and files outside the declared scope are unchanged. No other role contract or wrapper, application code, product behavior, API contract, generated file, dependency, gate or runner behavior, ticket status rule, other ticket spec, policy, lesson file, Agent-T82 work, or unrelated ambiguity changes.

## Optional: Specification changes

None.
