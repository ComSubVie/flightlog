# Agent-T83. Apply remaining pending harness lesson proposals

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For this tool-managed full-lane Agent ticket, use the [shared lifecycle profile](../../README.md) with this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/gates/handoff-complete.java",
    "harness/roles/evaluator.md",
    "harness/roles/implementor.md",
    "harness/roles/lightweight.md",
    "harness/roles/orchestrator.md",
    "harness/roles/procedures/evaluator/plan-content-exceptions.md",
    "harness/roles/procedures/implementor/plan-content-exception.md",
    "harness/roles/procedures/implementor/tool-run.md",
    "harness/roles/procedures/implementor/verification-patterns.md",
    "harness/roles/procedures/orchestrator/gate-exceptions.md",
    "harness/roles/procedures/orchestrator/recovery.md",
    "harness/templates/ticket.md"
  ],
  "checks": [
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/handoff-complete.java", "--self-test"]
    },
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/preflight.java", "--self-test"]
    }
  ]
}
```

## Intent

Apply the twelve pending harness lesson proposals that do not belong to Agent-T81 or Agent-T82. The proposals add pre-dispatch checks for split contracts and missing role-dispatch tools, name the learning-declaration format in the handoff gate and lightweight contract, add a metadata-form check for returned artifacts, generalize the exact-paragraph plan-content exception for Implementor and Evaluator procedures, add decision-record authorization and allowed-path test guidance, add a guide-claim evidence rule, and add run-replacement and source-run attribution rules. The harness rules must match the supported gate and role contracts without changing application behavior.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket with `changeClass: standard`. Change only the twelve exact implementation paths in the execution profile. Do not modify any other file during implementation.
- Apply only the twelve proposals named below. Do not include any other lesson proposal or change Agent-T81 or Agent-T82 work. Agent-T66 Proposal 2 is already included in Agent-T81 and must not be duplicated here.
- Preserve every existing rule, constraint, naming rule, link, procedure trigger, and ownership boundary outside the requested additions. Do not weaken unrelated requirements, duplicate rules, add policy, or edit lesson files. Keep inline links and Simple English style.
- Apply each proposal in its current owning file. The owning file is the mandatory core or an existing conditional procedure. For split role contracts, keep selector triggers consistent and loadable: add universally applicable rules to the mandatory core. Do not put a universally applicable rule only in a conditional procedure.
- No new files are required. No new gate declarable paths or Ticket-assigned gate extensions are required. At authoring, all twelve exact implementation paths are already listed in `DECLARABLE_PATHS` in `harness/gates/commit-scope.java`. Do not change `harness/gates/commit-scope.java`.
- Do not change application code, product behavior, API contracts, generated files, dependencies, task wrappers, or ticket status rules. Do not mark any lesson proposal applied. The Orchestrator records lesson status after closeout.
- At authoring, `git rev-parse HEAD` returned `bcdd8f42373b61e24f34454f295c83ad4d1cae48`. Requirement references below use headings and paragraph openings rather than line numbers.
- Prerequisite: None.

### Required changes

1. **Agent-T66 Proposal 1: resolve selected procedure paths for a ticket that changes an already split role contract.** In `harness/roles/orchestrator.md`, in the scope-readiness paragraph under `### Run records, dispatch, and ledger ownership` beginning `For scope readiness, distinguish historical requirement references from required edit paths.`, add a check for tickets that change an already split role contract. The Orchestrator must resolve every conditional procedure path selected by the current core trigger table for the rules the ticket changes, and stop for Ticket Author refinement before branch creation or Implementor dispatch when such a selected procedure path is not built-in or exactly declared in the ticket's implementation allowances or execution profile. Keep this limited to split role contracts and selected procedures whose rules the ticket changes. Do not infer allowances. Preserve the rest of the paragraph and the existing path-to-owner rule.
2. **Agent-T78 Proposal 1: name the declaration format in the handoff gate failure messages.** In `harness/gates/handoff-complete.java`, change the two learning-declaration failure messages to name the plain-line, first-column rule and the ban on backticks, bullets, and code fences. Add self-test fixtures for a learning declaration written in an inline code span and a bullet declaration, and make each fixture expect exit 1. The new fixtures must cover the declaration forms that the gate rejects. Keep the gate's acceptance rules unchanged: a valid `LEARNINGS:` declaration, a valid `LEARNINGS LOADED:` declaration, and all existing fixtures keep their current results.
3. **Agent-T76 Proposal 1: cover missing coordinator role-dispatch capability in the tool-capability blocker rule.** In `harness/roles/orchestrator.md`, extend the tool-capability blocker paragraph under `### Run records, dispatch, and ledger ownership` beginning `If a dispatched role reports that no supported editing tool is exposed, require its exact tool-discovery evidence` to cover missing coordinator role-dispatch capability. The Orchestrator must record the exact tool-discovery evidence, pause or stop for owner disposition under the existing environment-blocker rule, and must not perform an Implementor or Evaluator pass itself or log a self-performed pass as a role dispatch. Keep existing tool-capability pause rules and preflight unchanged. Apply this together with Agent-T77 Proposal 1 without contradiction; the pre-dispatch stop rule in Agent-T77 Proposal 1 applies before branch, run-folder, or ledger creation.
4. **Agent-T76 Proposal 2: add the plain-line declaration rule to the lightweight handoff contract.** In `harness/roles/lightweight.md`, in the paragraph after the handoff template beginning ``Under `## What was done`, state `LEARNINGS: candidates` with at least one candidate entry``, add the same plain-line rule used in `harness/README.md` and the full-lane role contracts: each `LEARNINGS:` and `LEARNINGS LOADED:` declaration must be a plain line starting at the first column with the literal token and must not use backticks, a bullet, or a code fence. Keep the declarations, template, exact three headings, `Acceptance criteria reviewed: yes` line, and no-separate-Learner rule unchanged.
5. **Agent-T76 Proposal 3: check learning declaration format when accepting role artifacts.** In `harness/roles/orchestrator.md`, in the `### Technical learnings` paragraph beginning `Follow [technical learning capture](../../learnings/README.md) for every ticket and audit run.`, specifically in the sentence beginning `Before accepting a returned artifact`, add a check that each required `LEARNINGS:` and `LEARNINGS LOADED:` declaration in a handoff or verdict is a plain first-column line with the literal token and no backticks, bullet, or code fence. When only that metadata form is wrong, use the existing metadata-only correction rule instead of accepting the artifact. Keep the declaration content rules and downstream gates unchanged.
6. **Agent-T77 Proposal 1: stop before dispatch when no role-dispatch capability exists.** In `harness/roles/orchestrator.md`, in the mandatory core where role dispatch is described under `### Run records, dispatch, and ledger ownership`, add a rule that requires the Orchestrator to check for an available role-dispatch capability before it creates a branch, run folder, or ledger change. When no capability exists, the Orchestrator must stop with `Outcome: stopped`, `Run folder: none`, and `Ledger: unchanged` plus the missing tool name, instead of performing Implementor or Evaluator passes directly. Implement this direct stop behavior. Do not add an inline-execution fallback. A coordinator must never pass its own work as an Evaluator verdict. Keep the existing recovery rules for an attempted failed dispatch in `harness/roles/procedures/orchestrator/recovery.md` and leave preflight unchanged. Do not place this rule only in a conditional procedure.
7. **Agent-T77 Proposal 2: give paragraph-only plan tickets a reviewed implementation path.** In `harness/roles/procedures/orchestrator/gate-exceptions.md`, extend the `**Authorized plan-content exception.**` section so a ticket may name one exact paragraph under `## Tickets` by the paragraph's actual opening words as authorized plan content. It must use the same committed-baseline and implementation-entry snapshots, protected-content preservation, selective staging, formatting, and separate lifecycle-hunk rules that already apply to authorized cells. Keep the exclusion of row, cell, status, date, and other plan text changes. Require the ticket to give the exact paragraph opening and intended changed wording so the Implementor and Evaluator compare only that paragraph against the retained snapshots. Do not authorize general plan prose edits or unspecified paragraphs. Because the existing Implementor and Evaluator plan-content procedures limit paragraph exceptions to Agent-T65, update `harness/roles/procedures/implementor/plan-content-exception.md` and `harness/roles/procedures/evaluator/plan-content-exceptions.md` to generalize that exact-paragraph exception to any ticket satisfying the extended rule. Preserve all snapshot, byte-comparison, no-edit, and access-boundary safeguards and remove the Agent-T65-only limitation from those procedures. In `harness/roles/implementor.md`, update only the `procedures/implementor/plan-content-exception.md` procedure-table trigger and description as needed to remove the Agent-T65-only limitation and cover an authorized exact plan paragraph, keeping other rows unchanged. In `harness/roles/evaluator.md`, update only the `procedures/evaluator/plan-content-exceptions.md` procedure-table description to remove the Agent-T65-only limitation and match the generalized exact-paragraph exception; keep its existing trigger coverage for authorized plan-content exceptions and preserve all other procedure-table rows and text. This alignment is part of Proposal 2. Do not broaden it to general plan prose.
8. **Agent-T69-20261214-201818 Proposal 1: add recorded human-decision or authorization gate checks to verification guidance.** In `harness/roles/procedures/implementor/verification-patterns.md`, add a paragraph for recorded human-decision or authorization gates that read several form fields or cells. Require a bounded matrix with one exact approving positive control and durable negative cases for contracted negation, bare negative or refusal answers, contradictions between a selected option and its rationale or another decision cell, and blocking or stop fields in other sections. Require each negative case to assert that state stays unchanged. State that a fixed phrase list is not evidence for a general negation or conflict rule. Keep this bounded to ticket-named decision record fields and existing public CLI tests. Do not require exhaustive natural-language parsing, fuzzing, or a new test framework. In `harness/roles/implementor.md`, update the `procedures/implementor/verification-patterns.md` procedure-table trigger and description to cover recorded human-decision or authorization gates that read several form fields or cells, keeping other triggers unchanged.
9. **Agent-T69-20261214-201818 Proposal 2: require a positive regression for each explicitly allowed gate path.** In `harness/templates/ticket.md`, add a bullet under `## Mechanical checks` and `Durable automated tests` requiring a durable positive test for each narrow path or exception the ticket explicitly allows through a gate. That test must pass the gate and at least one later validation step. Keep rejection cases for adjacent disallowed changes beside it, and do not treat rejection-only tests as coverage for an allowed-path requirement. Keep this bounded to ticket-named allowed paths and immediate follow-on validation. Do not require an exhaustive cross-product or a new test framework. Preserve all other template instructions, bullets, and placeholders.
10. **Agent-T69-20261214-201818 Proposal 3: verify harness-guide behavior claims against code and tests before handoff.** In `harness/roles/implementor.md`, in the pre-handoff evidence-mapping paragraph under `## Handoff` beginning `Before handoff, map each "Durable automated tests" bullet and each explicit preservation requirement`, add a rule that when a ticket edits harness guides or role contracts that describe gate or runner behavior, the Implementor maps each new or changed behavioral claim to a named code path and a durable test or check under "What was verified". If no behavior or test proves a claim, fix the behavior or report the gap under "What's uncertain" instead of presenting guide text as done. Keep this bounded to new or changed claims in edited guides and ticket behavior. Do not require review of unchanged guide text or a new documentation tool.
11. **Agent-T69-20261214-213025 Proposal 1: finalize and link a replaced tool-managed run after a revise verdict.** In `harness/roles/procedures/orchestrator/recovery.md`, add a short subsection for replacing a tool-managed full-lane run after a `revise` verdict. Require the prior run log to be finalized with the stopped-run ending and `Outcome: stopped` before any replacement run starts. Require the replacement run log to record the owner's fresh-run authorization and link the prior run folder with unresolved findings. Require an explicit disposition of any existing same-named branch and a clean tree from the recorded baseline or existing branch. Do not add automated revision support or change the single-implementation-commit rule. In `harness/roles/orchestrator.md`, update only the `procedures/orchestrator/recovery.md` procedure-table trigger and description to cover replacing a tool-managed run after a `revise` verdict, keeping other triggers unchanged.
12. **Agent-T69-20261214-213025 Proposal 2: name the source run when reusing findings or work.** In `harness/roles/procedures/implementor/tool-run.md`, add a sentence that when the implementation or a learning candidate reuses findings, solutions, or verified work from an earlier run folder, the handoff and candidate name that earlier run folder and retained artifact and attribute the finding to that run instead of the current run. Keep the current-run evidence mapping and do not require extra searches beyond the cited evidence. Preserve the existing tool-managed run, check, commit, and lifecycle ownership rules.

### Lesson provenance

- [lesson-Agent-T66-20261214-2205.md](../../lessons/lesson-Agent-T66-20261214-2205.md): Proposal 1 is tracked in Agent-T83; not applied. Proposal 2 is excluded because Agent-T81 owns it.
- [lesson-Agent-T69-20261214-201818.md](../../lessons/lesson-Agent-T69-20261214-201818.md): Proposals 1, 2, and 3 are tracked in Agent-T83; not applied.
- [lesson-Agent-T69-20261214-213025.md](../../lessons/lesson-Agent-T69-20261214-213025.md): Proposals 1 and 2 are tracked in Agent-T83; not applied.
- [lesson-Agent-T76-20261215-1430.md](../../lessons/lesson-Agent-T76-20261215-1430.md): Proposals 1, 2, and 3 are tracked in Agent-T83; not applied.
- [lesson-Agent-T77-20261215-1440.md](../../lessons/lesson-Agent-T77-20261215-1440.md): Proposals 1 and 2 are tracked in Agent-T83; not applied.
- [lesson-Agent-T78-20261215-150610.md](../../lessons/lesson-Agent-T78-20261215-150610.md): Proposal 1 is tracked in Agent-T83; not applied.

All twelve proposals listed above are tracked in Agent-T83 and not applied. The six lesson files above are the only lesson sources for this ticket. Agent-T66 Proposal 2 is excluded because Agent-T81 owns it. No additional duplicate proposal applies. No lesson file is edited or marked applied during implementation.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T83.md`
- `harness/tickets/done/Agent-T83.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/gates/handoff-complete.java`
- `harness/roles/evaluator.md`
- `harness/roles/implementor.md`
- `harness/roles/lightweight.md`
- `harness/roles/orchestrator.md`
- `harness/roles/procedures/evaluator/plan-content-exceptions.md`
- `harness/roles/procedures/implementor/plan-content-exception.md`
- `harness/roles/procedures/implementor/tool-run.md`
- `harness/roles/procedures/implementor/verification-patterns.md`
- `harness/roles/procedures/orchestrator/gate-exceptions.md`
- `harness/roles/procedures/orchestrator/recovery.md`
- `harness/templates/ticket.md`

All twelve paths are currently declarable in `harness/gates/commit-scope.java`. No Ticket-assigned gate extensions are required.

## Mechanical checks

For full execution, the Implementor runs these checks and the independent Evaluator reruns them. The profile checks add to the runner's automatic checks. They do not replace the required reviews or acceptance criteria.

Durable automated tests:

- `java harness/gates/handoff-complete.java --self-test`: exits 0. The existing fixtures keep their current results. The new fixtures for a learning declaration in an inline code span and a bulleted learning declaration each expect exit 1 and pass.
- `java harness/gates/preflight.java --self-test`: exits 0.

Required review (agent-performed; not automatable for the prose rules because role and procedure requirements are natural-language obligations and the handoff gate self-test only asserts fixture exit status). The Implementor and the independent Evaluator each review the changed files against the twelve proposals:

- Inspect the two learning-declaration failure messages in `harness/gates/handoff-complete.java`. Both must name the plain-line, first-column rule and the ban on backticks, bullets, and code fences, while keeping the existing acceptance rules and valid declaration forms unchanged.
- Review the new inline-code and bullet self-test fixtures and confirm each expects exit 1.
- Review all twelve proposal edits in their owning files and confirm each required rule is present in the correct core or existing procedure. For Agent-T77 Proposal 2, confirm the coupled Implementor and Evaluator procedure and core procedure-table alignment is present, the Agent-T65-only limitation is removed from the procedures and the Evaluator core procedure-table description, and all snapshot, byte-comparison, no-edit, and access-boundary safeguards are preserved. Confirm the Implementor core procedure-table description and trigger match the generalized exact-paragraph exception, and the `procedures/implementor/verification-patterns.md` trigger and description cover recorded human-decision or authorization gates that read several form fields or cells.
- Confirm every existing role rule, procedure trigger, template instruction, link, and ownership boundary is preserved, no rule is duplicated or weakened, and no new policy or unrelated work is added.
- Confirm procedure selector triggers remain consistent and load for every situation the new rules cover: split-contract procedure paths, exact plan paragraphs, recorded human-decision or authorization gates, and replacing a tool-managed run after a `revise` verdict.
- Confirm the lesson files are unchanged and no proposal status was marked applied during implementation.

Standard project checks:

- Harness-only change: no backend or frontend application build or test is required; state that explicitly. Do not run backend or frontend build or test commands for this ticket.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Confirm `frontend/node_modules/.bin/prettier` is available. Run `make -o install format-markdown FILES="<exact repo-relative Markdown paths changed in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check` and `git diff --cached --check`.
- Check that every relative Markdown link in each changed Markdown file resolves from that file's own directory, including the lesson links in this ticket. Record the result.
- Run `git diff --name-only <recorded implementation baseline>..<implementation commit>` and confirm it contains only the twelve profile paths, including the declared `harness/gates/handoff-complete.java` change. Confirm no other gate source, lesson file, wrapper, application file, or other ticket changed.
- Confirm the execution-profile checks are the two checks above and that `harness/tickets/Agent-T83.md` still declares `lane: full`, `changeClass: standard`, and exactly the twelve profile paths.
- Verify the self-test fixtures and both gate commands by running them from the repository root.

## One-time manual verification

None. No human verification is required. The reviews above are agent-performed and Evaluator-checked.

## Acceptance criteria

The Evaluator judges the complete declared scope, not only passing commands. Map each proposal to its owning file and required outcome:

| Proposal | Owning file(s) | Required outcome |
| --- | --- | --- |
| Agent-T66 Proposal 1 | `harness/roles/orchestrator.md` | The scope-readiness rule resolves every conditional procedure path selected by the current core trigger table for the rules a ticket changes in an already split role contract, and stops for Ticket Author refinement before branch creation or Implementor dispatch when a selected procedure path is not built-in or exactly declared in the ticket's implementation allowances or execution profile. The check is limited to split role contracts and selected procedures whose rules the ticket changes, and does not infer allowances. |
| Agent-T78 Proposal 1 | `harness/gates/handoff-complete.java` | Both learning-declaration failure messages name the plain-line, first-column rule and the ban on backticks, bullets, and code fences. New self-test fixtures cover an inline-code-span learning declaration and a bulleted learning declaration, each expecting exit 1. Gate acceptance rules and existing fixtures are unchanged, and the handoff-complete self-test passes. |
| Agent-T76 Proposal 1 | `harness/roles/orchestrator.md` | The tool-capability blocker rule covers missing coordinator role-dispatch capability, requires exact tool-discovery evidence and an owner pause or stop under the existing environment-blocker rule, forbids self-performed Implementor or Evaluator passes, and forbids logging a self-performed pass as a role dispatch. Existing tool-capability pause rules and preflight are unchanged. |
| Agent-T76 Proposal 2 | `harness/roles/lightweight.md` | The paragraph after the handoff template contains the plain-line rule for `LEARNINGS:` and `LEARNINGS LOADED:` declarations: plain first-column line with the literal token, and no backticks, bullet, or code fence. Declarations, template, exact headings, `Acceptance criteria reviewed: yes`, and the no-separate-Learner rule are unchanged. |
| Agent-T76 Proposal 3 | `harness/roles/orchestrator.md` | The Technical learnings check verifies that each required `LEARNINGS:` and `LEARNINGS LOADED:` declaration in a handoff or verdict is a plain first-column line with the literal token and no backticks, bullet, or code fence. When only that metadata form is wrong, the existing metadata-only correction rule is used instead of accepting the artifact. Content rules and downstream gates are unchanged. |
| Agent-T77 Proposal 1 | `harness/roles/orchestrator.md` | The mandatory core role-dispatch rule requires a role-dispatch capability check before branch, run-folder, or ledger changes, and requires `Outcome: stopped`, `Run folder: none`, `Ledger: unchanged`, and the missing tool name when no capability exists. It forbids performing Implementor or Evaluator passes directly, adds no inline fallback, and keeps existing attempted-failed-dispatch recovery and preflight unchanged. |
| Agent-T77 Proposal 2 | `harness/roles/procedures/orchestrator/gate-exceptions.md`, `harness/roles/procedures/implementor/plan-content-exception.md`, `harness/roles/procedures/evaluator/plan-content-exceptions.md`, `harness/roles/implementor.md`, `harness/roles/evaluator.md` | The authorized plan-content exception allows one exact paragraph under `## Tickets` named by actual opening words, with exact paragraph opening and intended changed wording, under the same snapshots, protected-content preservation, selective staging, formatting, and separate lifecycle-hunk rules as authorized cells. Row, cell, status, date, and other plan text changes remain excluded, and general plan prose or unspecified paragraphs are not authorized. The Implementor and Evaluator procedures generalize the exact-paragraph exception to any qualifying ticket, preserve snapshot, byte-comparison, no-edit, and access-boundary safeguards, and remove the Agent-T65-only limitation. The Implementor core procedure-table trigger and description match the generalized exception and other rows are unchanged. The Evaluator core procedure-table description removes the Agent-T65-only limitation and matches the generalized exact-paragraph exception, keeps its existing trigger coverage for authorized plan-content exceptions, and preserves all other procedure-table rows and text. |
| Agent-T69-20261214-201818 Proposal 1 | `harness/roles/procedures/implementor/verification-patterns.md`, `harness/roles/implementor.md` | The verification guidance contains a bounded recorded human-decision or authorization gate matrix with one exact approving positive control and durable negative cases for contracted negation, bare negative or refusal answers, contradictions between a selected option and its rationale or another decision cell, and blocking or stop fields in other sections. Each negative case asserts unchanged state, and the guidance states that a fixed phrase list is not evidence for a general negation or conflict rule. The rule stays bounded to ticket-named decision record fields and existing public CLI tests, without exhaustive natural-language parsing, fuzzing, or a new test framework. The `procedures/implementor/verification-patterns.md` core procedure-table trigger and description cover recorded human-decision or authorization gates that read several form fields or cells, and other triggers are unchanged. |
| Agent-T69-20261214-201818 Proposal 2 | `harness/templates/ticket.md` | The template requires a durable positive test for each narrow path or exception the ticket explicitly allows through a gate, passing the gate and at least one later validation step, with rejection cases for adjacent disallowed changes beside it. Rejection-only tests are not coverage for an allowed-path requirement. The rule is bounded to ticket-named allowed paths and immediate follow-on validation, without an exhaustive cross-product or new test framework, and all other template content is unchanged. |
| Agent-T69-20261214-201818 Proposal 3 | `harness/roles/implementor.md` | The Implementor pre-handoff evidence mapping requires each new or changed behavioral claim in edited harness guides or role contracts that describe gate or runner behavior to map to a named code path and a durable test or check under "What was verified". Unproved claims are fixed or reported under "What's uncertain" instead of presented as done. The rule is bounded to new or changed claims and ticket behavior, without review of unchanged guide text or a new documentation tool. |
| Agent-T69-20261214-213025 Proposal 1 | `harness/roles/procedures/orchestrator/recovery.md`, `harness/roles/orchestrator.md` | The recovery procedure has a short subsection for replacing a tool-managed full-lane run after a `revise` verdict. It requires the prior run log to be finalized with the stopped-run ending and `Outcome: stopped` before a replacement run starts, the replacement log to record the owner's fresh-run authorization and link the prior run folder with unresolved findings, and an explicit disposition of any existing same-named branch and a clean tree from the recorded baseline or existing branch. No automated revision support is added and the single-implementation-commit rule is unchanged. The recovery trigger covers this case. |
| Agent-T69-20261214-213025 Proposal 2 | `harness/roles/procedures/implementor/tool-run.md` | The tool-run procedure states that when the implementation or a learning candidate reuses findings, solutions, or verified work from an earlier run folder, the handoff and candidate name that earlier run folder and retained artifact and attribute the finding to that run instead of the current run. Current-run evidence mapping is preserved and no extra searches beyond cited evidence are required. |

- All twelve proposals are implemented in the owning files above. Existing rules, procedure triggers, template instructions, links, and ownership boundaries remain valid and are not weakened, duplicated, or contradicted. The split-contract structure is respected: universally applicable rules are in the mandatory core, conditional rules are in existing procedures, and selector triggers load the procedures for every covered situation.
- `java harness/gates/handoff-complete.java --self-test` and `java harness/gates/preflight.java --self-test` pass from the repository root. Harness-only work requires no backend or frontend application builds or tests.
- Only the twelve profile paths change during implementation, including the declared `harness/gates/handoff-complete.java` gate-source change. No other file changes, including any other gate source, lesson files, wrappers, application code, or Agent-T81 or Agent-T82 work. At closeout, only the ticket move and plan row change.
- Changed Markdown is Prettier-formatted, every relative Markdown link in each changed file resolves from its own directory, and `git diff --check` and `git diff --cached --check` pass.
- The lesson provenance lists all six lesson files and all twelve included proposals as tracked in Agent-T83 and not applied, states that Agent-T66 Proposal 2 is excluded because Agent-T81 owns it, and confirms no lesson file is edited or marked applied during implementation.
- Behavior and files outside the declared scope remain unchanged. No human verification is required.

## Optional: Specification changes

None.
