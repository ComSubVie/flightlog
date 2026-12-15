# Agent-T80. Apply Feature lesson proposals to harness role guidance

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For this tool-managed full-lane Agent ticket, use the [shared lifecycle profile](../../README.md) with this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/README.md",
    "harness/roles/evaluator.md",
    "harness/roles/implementor.md",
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

Several pending lesson proposals from `Feature-T25-20261214-1731`, `Feature-T26-20261215-020034`, and `Feature-T26-20261215-0807` identify missing guidance in the harness role contracts and README. Apply the eight proposals only: teach manual full-lane Evaluators how to rerun checks without `run-ticket.mjs check`, require ticket authors to state safeguard parity for new editing paths, require named browser scenarios for browser-coverage claims, require close precedence for controls with combined open and close triggers, require explicit scope for shared-selector changes, require named retained screenshot evidence for visual UI tickets, require Implementors to preserve failed check evidence before a passing rerun, and record how a manual continuation satisfies the ticket-branch preflight evidence requirement. Update the token-usage backlog measurement only when measured values change.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket with `changeClass: standard`. Change only the five exact implementation paths in the execution profile. Do not change any other file during implementation.
- Apply only the eight proposals named below and the conditional backlog measurement update. Do not change application code, product behavior, API contracts, generated files, dependencies, gate or runner behavior, other role contracts or wrappers, ticket status rules, other ticket specs, or unrelated policy.
- Do not split the Ticket Author or Auditor contracts in this ticket. Later tickets will do that and must preserve these additions. Only the Orchestrator, Evaluator, and Implementor contracts are split.
- Do not modify any lesson file. The Orchestrator records lesson statuses after closeout; do not mark a proposal applied.
- No ticket-assigned gate extensions are required. All five implementation paths are already supported declarable paths in `harness/gates/commit-scope.java`. No gate-source change is required. An allowance does not grant an Implementor permission to edit a lifecycle file.
- Prerequisites: None.
- Preserve all relative Markdown links and existing size targets. Do not drop or weaken any existing rule. Do not duplicate rules.

### Required changes

1. **Manual full-lane Evaluator check guidance (Feature-T25 Proposal 1).**
   - In `harness/roles/evaluator.md`, add the manual-run rule to the always-loaded core (for example in `## Setup and scope` or near the selector paragraph under `## Core and conditional procedures`) so a manual full run without an execution profile sees it. The proposal refers to the old opening sentence `Tickets without execution profiles retain the manual procedure below.`; `Agent-T74` removed that sentence in the split. Do not restore it.
   - State that a manual full run has no `state.json`, so `run-ticket.mjs check` fails; the Evaluator reruns each ticket mechanical check directly from its module directory, independently confirms the changed-path manifest and scope allowance files, and reports the failed `check` attempt as a limitation.
   - Keep the tool-managed check rule in `harness/roles/procedures/evaluator/tool-run.md` unchanged and do not add a runner command. Keep every existing core and procedure trigger and lane boundary unchanged.

2. **Safeguard parity for new editing paths (Feature-T25 Proposal 2).**
   - In `harness/roles/ticket-author.md`, in the paragraph under `## Acceptance and verification` beginning `Do not invent product policy, validation rules, lifecycle behavior, or authorization decisions.`, add one sentence: when a new operation can change a value an existing safeguard protects (for example, a second endpoint that edits a role), the ticket must state explicitly whether the existing safeguard applies to the new path; if the user has not said, ask one focused clarification and record the answer.
   - Limit this rule to new paths for already-guarded values. Do not require a general inventory of every safeguard. Keep the existing paragraph rules, cardinality check, and focused-clarification rules unchanged.

3. **Name the browser scenario behind a browser-coverage claim (Feature-T26-20261215-020034 Proposal 1).**
   - In `harness/roles/ticket-author.md` under `## Acceptance and verification`, in the paragraph beginning `Map every behavioral acceptance criterion to at least one named durable automated test scenario in "Mechanical checks."`, add one sentence: when an acceptance criterion says a check family such as "the browser checks" verifies a behavior, the ticket must name the scenario or fixture that reaches the required state; if no such scenario exists, name the scenario to add under the matching mechanical check or remove the browser-coverage claim.
   - Limit this rule to coverage claims the ticket already makes. Do not require new browser tooling or scenarios outside the ticket's scope. Keep the mapping and manual-only rules unchanged.

4. **Clarify close precedence for combined open and close triggers (Feature-T26-20261215-020034 Proposal 2).**
   - In `harness/roles/ticket-author.md` under `## Source evidence and ticket design`, in the paragraph beginning `For interactive UI behavior, state the success and cancel end states, including refreshed visible data and keyboard focus.`, add one sentence: when a tooltip, popover, or menu opens from pointer hover, keyboard focus, and an explicit toggle, the ticket must state which open state each leave event closes, whether an explicit toggle keeps the control open after the pointer and focus leave, and how Escape reaches a control that opened by hover without focus.
   - Limit this rule to controls with combined open and close triggers. Do not prescribe state names or require a general interaction matrix. Keep the existing interactive UI, pending-selection, and refresh rules unchanged.

5. **Scope shared-selector changes (Feature-T26-20261215-0807 Proposal 1).**
   - In `harness/roles/ticket-author.md` under `## Source evidence and ticket design`, in the paragraph beginning `Preserve the user's intent and any requirements already established in project specifications.`, add one sentence: a ticket that changes a shared stylesheet rule, shared class, or shared component must state explicitly whether the change may apply app-wide or must be scoped to named controls, and must name the preserved views or controls.
   - Limit this rule to shared presentation changes. Do not prescribe a CSS mechanism or require scoping when the ticket intentionally allows app-wide styling. Keep the existing intent-preservation and specification rules unchanged.

6. **Name retained screenshot evidence for visual UI tickets (Feature-T26-20261215-0807 Proposal 2).**
   - In `harness/roles/ticket-author.md` under `## Acceptance and verification`, add one sentence to the paragraph beginning `Map every behavioral acceptance criterion to at least one named durable automated test scenario in "Mechanical checks."`: when a ticket changes visual layout, styling, tooltips, or responsive behavior, the ticket must name the exact retained screenshot paths under the active run folder, the viewport(s), and the state each screenshot must show, and require the handoff to cite those literal paths.
   - Keep screenshot files as run evidence, not implementation-commit paths. Allow the ticket to state that automated geometry assertions suffice instead of screenshots when visual inspection is not required. Keep the mapping and manual-only rules unchanged.

7. **Preserve failed check evidence before a passing rerun (Feature-T26-20261215-0807 Proposal 3).**
   - In `harness/roles/implementor.md` under `## Handoff`, add one paragraph immediately before the three fixed headings and after the sentence that introduces them: when a required check fails and a later rerun passes without code changes, the Implementor must copy the failed attempt's output and evidence to a separate attempt path inside the run folder before rerunning, and must record under `## What's uncertain` the exact command, environment, failing scenario or step, error output, and preserved path.
   - Limit this rule to failed attempts of required checks. Keep secrets and private data out of retained evidence. Do not change check commands or weaken check requirements. Keep the three fixed handoff headings verbatim and change no other handoff instruction.

8. **Record the run-start preflight for manual continuations (Feature-T26-20261215-0807 Proposal 4).**
   - In `harness/README.md`, in the `manual-record-check` paragraph under `## Manual workflow bookkeeping`, add two sentences. The first says that for a manual continuation, the active-ticket preflight recorded at run start satisfies the ticket-branch preflight evidence requirement when the log records it as a ticket-branch preflight with its command and exit 0, or when a current-time correction cites that original timestamp, command, and exit 0. The second says not to run a fresh active-ticket preflight after writing untracked learning topics before the closeout commit, because active mode rejects untracked paths.
   - Limit this rule to how the run log records the existing preflight. Do not change gate behavior or weaken the requirement for a successful preflight. Keep every existing record-check requirement and supported-log-structure rule unchanged.

9. **Backlog measurement update.**
   - After implementation, measure the impacted role files with `wc -w`. If the recorded Evaluator or Implementor core or procedure measurements changed, update both item 3 rows in `harness/token-usage-backlog.md` to the new measured values.
   - Preserve Orchestrator records, history, and the pre-sizing safety condition. Keep item 3 `Partial` and state that only the Orchestrator, Evaluator, and Implementor contracts are split. Do not change another row or section. Do not claim that a target was met by moving a shared rule.

### Size targets

- The existing recorded targets remain: Evaluator core at most 3,400 words and core plus `procedures/evaluator/tool-run.md` at most 4,000 words; Implementor core at most 3,400 words and core plus `procedures/implementor/tool-run.md` at most 4,000 words. The Ticket Author and README have no recorded split size target.
- At authoring, `wc -w` measures 3,230 words for `harness/roles/evaluator.md`, 2,835 for `harness/roles/implementor.md`, 5,375 for `harness/roles/ticket-author.md`, 4,852 for `harness/README.md`, and 2,678 for `harness/token-usage-backlog.md`. Measure again after implementation.
- If a required addition cannot fit a target without rule loss, report the measured count and the exact blocking rules in the handoff and stop for owner refinement. Do not exceed a target silently and do not claim a target is met.

### Review scenarios

Require the Implementor handoff and the Evaluator check to walk through at least these manual scenarios:

- S1 manual full-lane Evaluator check guidance: the always-loaded `harness/roles/evaluator.md` core contains the rule for a manual full run without an execution profile. It says a manual full run has no `state.json`, so `run-ticket.mjs check` fails; the Evaluator reruns each ticket mechanical check directly from its module directory, independently confirms the changed-path manifest and scope allowance files, and reports the failed `check` attempt as a limitation. The old removed sentence is not restored. The tool-managed check rule in `harness/roles/procedures/evaluator/tool-run.md` is unchanged and no runner command was added.
- S2 safeguard parity guidance: the `harness/roles/ticket-author.md` paragraph under `## Acceptance and verification` beginning `Do not invent product policy, validation rules, lifecycle behavior, or authorization decisions.` contains the new sentence for new operations that can change a value an existing safeguard protects, including the one focused clarification and recording the answer. The rule is limited to new paths for already-guarded values and does not require a general safeguard inventory. Existing rules in the paragraph are unchanged.
- S3 browser scenario naming: the `harness/roles/ticket-author.md` paragraph under `## Acceptance and verification` beginning `Map every behavioral acceptance criterion to at least one named durable automated test scenario in "Mechanical checks."` contains the new sentence requiring a named scenario or fixture for a check-family coverage claim, or the scenario to add under the matching mechanical check, or removal of the browser-coverage claim. The rule is limited to coverage claims the ticket already makes and requires no new browser tooling or out-of-scope scenarios.
- S4 close precedence guidance: the `harness/roles/ticket-author.md` paragraph under `## Source evidence and ticket design` beginning `For interactive UI behavior, state the success and cancel end states, including refreshed visible data and keyboard focus.` contains the new sentence naming which open state each leave event closes, whether an explicit toggle keeps the control open after pointer and focus leave, and how Escape reaches a control opened by hover without focus. The rule is limited to controls with combined open and close triggers and prescribes no state names or general interaction matrix.
- S5 shared-selector scope guidance: the `harness/roles/ticket-author.md` paragraph under `## Source evidence and ticket design` beginning `Preserve the user's intent and any requirements already established in project specifications.` contains the new sentence requiring explicit app-wide or named-control scope for shared stylesheet, class, or component changes and naming preserved views or controls. The rule is limited to shared presentation changes, prescribes no CSS mechanism, and permits intentional app-wide styling.
- S6 retained screenshot evidence guidance: the `harness/roles/ticket-author.md` paragraph under `## Acceptance and verification` beginning `Map every behavioral acceptance criterion to at least one named durable automated test scenario in "Mechanical checks."` contains the new sentence requiring exact retained screenshot paths under the active run folder, viewport(s), state per screenshot, and literal citation in the handoff for visual layout, styling, tooltip, or responsive changes. Screenshots remain run evidence, not implementation-commit paths, and automated geometry assertions may replace screenshots when visual inspection is not required.
- S7 failed check evidence preservation: `harness/roles/implementor.md` under `## Handoff` contains the new paragraph immediately before the three fixed headings. It requires copying a failed required check attempt's output and evidence to a separate attempt path inside the run folder before a later passing rerun without code changes, and recording the exact command, environment, failing scenario or step, error output, and preserved path under `## What's uncertain`. The rule is limited to failed attempts of required checks, excludes secrets and private data from retained evidence, does not change check commands or weaken requirements, and leaves the three fixed headings verbatim.
- S8 manual continuation preflight recording: the `manual-record-check` paragraph in `harness/README.md` under `## Manual workflow bookkeeping` contains both new sentences. The run-start active-ticket preflight satisfies the ticket-branch preflight evidence requirement when the log records it as a ticket-branch preflight with its command and exit 0, or when a current-time correction cites that original timestamp, command, and exit 0. The paragraph also says not to run a fresh active-ticket preflight after writing untracked learning topics before the closeout commit because active mode rejects untracked paths. Gate behavior and the successful-preflight requirement are unchanged.
- S9 preserved rules and links: every existing role rule, procedure trigger, lane boundary, relative Markdown link, and size target is preserved. No rule is dropped, weakened, or duplicated. Ticket Author and Auditor remain unsplit. Only the five profile paths change during implementation; no lesson file, other role contract or wrapper, application file, API contract, generated file, dependency, gate, or runner changes.
- S10 backlog measurements: the handoff records `wc -w` results for the impacted role files. Both item 3 rows in `harness/token-usage-backlog.md` record the new measured Evaluator or Implementor core or procedure values when those values changed. Orchestrator records, history, and the pre-sizing safety condition are preserved. Item 3 stays `Partial`, states that only the Orchestrator, Evaluator, and Implementor contracts are split, and claims no target was met by moving a shared rule. No other row or section changes.

### Lesson provenance

- `harness/lessons/lesson-Feature-T25-20261214-1731.md`, Proposal 1 — pending; not applied.
- `harness/lessons/lesson-Feature-T25-20261214-1731.md`, Proposal 2 — pending; not applied.
- `harness/lessons/lesson-Feature-T26-20261215-020034.md`, Proposal 1 — pending; not applied.
- `harness/lessons/lesson-Feature-T26-20261215-020034.md`, Proposal 2 — pending; not applied.
- `harness/lessons/lesson-Feature-T26-20261215-0807.md`, Proposal 1 — pending; not applied.
- `harness/lessons/lesson-Feature-T26-20261215-0807.md`, Proposal 2 — pending; not applied.
- `harness/lessons/lesson-Feature-T26-20261215-0807.md`, Proposal 3 — pending; not applied.
- `harness/lessons/lesson-Feature-T26-20261215-0807.md`, Proposal 4 — pending; not applied.

No additional duplicate proposals apply.

### Scope-gate allowances

For a full execution, list every exact implementation path the ticket requires outside the built-in commit-scope allowlist. Each path must already be declarable by the gate. This ticket assigns no gate extensions and requires no gate-source change. An allowance does not grant an Implementor permission to edit a lifecycle file.

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T80.md`
- `harness/tickets/done/Agent-T80.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/README.md`
- `harness/roles/evaluator.md`
- `harness/roles/implementor.md`
- `harness/roles/ticket-author.md`
- `harness/token-usage-backlog.md`

All five paths are already supported declarable paths in `harness/gates/commit-scope.java`. No path needs a new gate entry.

## Mechanical checks

For full execution, the Implementor runs these checks and the independent Evaluator reruns them. The profile checks add to the runner's automatic checks. They do not replace the required reviews or acceptance criteria.

Durable automated tests: None beyond the profile gate self-tests. The changed behavior is role-contract and README prose that an agent interprets, so the required review is manual.

Required commands, all from the repository root:

- `java harness/gates/commit-scope.java --self-test`: exits 0.
- `java harness/gates/preflight.java --self-test`: exits 0.
- Harness-only and documentation-only change: no backend or frontend application builds or tests are required; state that explicitly in the handoff.

Required review:

- Confirm `frontend/node_modules/.bin/prettier` is available. Run `make -o install format-markdown FILES="<exact repo-relative Markdown paths changed in the commit>"`, review the exact changed-file list, and run `git diff --check` and `git diff --cached --check`.
- Check that every relative Markdown link in each changed Markdown file resolves from that file's own directory. Record the result.
- Run `git diff --name-only <baseline>..<implementation>` and confirm it contains only the five profile paths. At closeout, the ticket move and ledger update add only `harness/plan.md`, `harness/tickets/Agent-T80.md`, and `harness/tickets/done/Agent-T80.md`. Confirm no other file changed.
- Run `wc -w` on the impacted role files and compare the Evaluator and Implementor core and procedure values with item 3 of `harness/token-usage-backlog.md`. Confirm that both item 3 rows record the new measured values when a value changed, preserve Orchestrator records, history, and the pre-sizing safety condition, keep item 3 `Partial`, state that only the Orchestrator, Evaluator, and Implementor contracts are split, and change no other row or section.
- Walk through scenarios S1 through S10 and record each result in the handoff.

Required review is manual because the changed behavior is role-contract and README prose that an agent interprets. The Evaluator independently checks scenarios S1 through S10, preserved rules and triggers, links, formatting, changed paths, measurements, and acceptance criteria.

## One-time manual verification

None that requires a human. The scenario walk-through, link checks, measurements, and backlog consistency checks are agent-performed and Evaluator-checked.

## Acceptance criteria

The Evaluator judges the complete declared scope, not only passing commands.

- `harness/roles/evaluator.md` always-loaded core states that a manual full run has no `state.json`, so `run-ticket.mjs check` fails; the Evaluator reruns each ticket mechanical check directly from its module directory, independently confirms the changed-path manifest and scope allowance files, and reports the failed `check` attempt as a limitation. The old sentence `Tickets without execution profiles retain the manual procedure below.` is not restored. The tool-managed check rule in `harness/roles/procedures/evaluator/tool-run.md` is unchanged and no runner command was added.
- The `harness/roles/ticket-author.md` paragraph under `## Acceptance and verification` beginning `Do not invent product policy, validation rules, lifecycle behavior, or authorization decisions.` states that when a new operation can change a value an existing safeguard protects (for example, a second endpoint that edits a role), the ticket must state explicitly whether the existing safeguard applies to the new path, and if the user has not said, ask one focused clarification and record the answer. The rule is limited to new paths for already-guarded values and does not require a general inventory of every safeguard.
- The `harness/roles/ticket-author.md` paragraph under `## Acceptance and verification` beginning `Map every behavioral acceptance criterion to at least one named durable automated test scenario in "Mechanical checks."` states that when an acceptance criterion says a check family such as "the browser checks" verifies a behavior, the ticket must name the scenario or fixture that reaches the required state; if no such scenario exists, name the scenario to add under the matching mechanical check or remove the browser-coverage claim. The rule is limited to coverage claims the ticket already makes and requires no new browser tooling or scenarios outside the ticket's scope.
- The `harness/roles/ticket-author.md` paragraph under `## Source evidence and ticket design` beginning `For interactive UI behavior, state the success and cancel end states, including refreshed visible data and keyboard focus.` states that when a tooltip, popover, or menu opens from pointer hover, keyboard focus, and an explicit toggle, the ticket must state which open state each leave event closes, whether an explicit toggle keeps the control open after the pointer and focus leave, and how Escape reaches a control that opened by hover without focus. The rule is limited to controls with combined open and close triggers, prescribes no state names, and requires no general interaction matrix.
- The `harness/roles/ticket-author.md` paragraph under `## Source evidence and ticket design` beginning `Preserve the user's intent and any requirements already established in project specifications.` states that a ticket that changes a shared stylesheet rule, shared class, or shared component must state explicitly whether the change may apply app-wide or must be scoped to named controls, and must name the preserved views or controls. The rule is limited to shared presentation changes, prescribes no CSS mechanism, and does not require scoping when the ticket intentionally allows app-wide styling.
- The `harness/roles/ticket-author.md` paragraph under `## Acceptance and verification` beginning `Map every behavioral acceptance criterion to at least one named durable automated test scenario in "Mechanical checks."` states that when a ticket changes visual layout, styling, tooltips, or responsive behavior, the ticket must name the exact retained screenshot paths under the active run folder, the viewport(s), and the state each screenshot must show, and require the handoff to cite those literal paths. Screenshot files remain run evidence, not implementation-commit paths, and a ticket may state that automated geometry assertions suffice instead of screenshots when visual inspection is not required.
- `harness/roles/implementor.md` under `## Handoff` contains, immediately before the three fixed headings, a paragraph stating that when a required check fails and a later rerun passes without code changes, the Implementor must copy the failed attempt's output and evidence to a separate attempt path inside the run folder before rerunning, and must record under `## What's uncertain` the exact command, environment, failing scenario or step, error output, and preserved path. The rule is limited to failed attempts of required checks, keeps secrets and private data out of retained evidence, does not change check commands or weaken check requirements, and leaves the three fixed headings verbatim.
- The `manual-record-check` paragraph in `harness/README.md` under `## Manual workflow bookkeeping` states that for a manual continuation, the active-ticket preflight recorded at run start satisfies the ticket-branch preflight evidence requirement when the log records it as a ticket-branch preflight with its command and exit 0, or when a current-time correction cites that original timestamp, command, and exit 0, and states not to run a fresh active-ticket preflight after writing untracked learning topics before the closeout commit because active mode rejects untracked paths. Gate behavior and the successful-preflight requirement are unchanged.
- Both item 3 rows in `harness/token-usage-backlog.md` record the new measured Evaluator or Implementor core or procedure values when those measurements changed. Orchestrator records, history, and the pre-sizing safety condition are preserved. Item 3 stays `Partial`, states that only the Orchestrator, Evaluator, and Implementor contracts are split, and does not claim that a target was met by moving a shared rule. No other row or section changes.
- Scenarios S1 through S10 are walked through in the handoff and independently checked by the Evaluator. Each of the eight proposals is applied as stated, preserved role rules, procedure triggers, lane boundaries, and relative Markdown links remain intact, and the backlog measurements are consistent with the measured values.
- No rule is dropped, weakened, or duplicated, no procedure trigger or lane boundary changes, and the Ticket Author and Auditor contracts remain unsplit. Later tickets that split them must preserve these additions.
- All changed Markdown is Prettier-formatted, every relative Markdown link in each changed file resolves from its own directory, and `git diff --check` and `git diff --cached --check` pass. The implementation changes only the five profile paths; at closeout only the ticket move and plan row change.
- `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test` pass. Harness-only work requires no backend or frontend builds or tests.
- Each changed role file stays within its recorded size target. Evaluator core is at most 3,400 words and core plus `procedures/evaluator/tool-run.md` is at most 4,000 words; Implementor core is at most 3,400 words and core plus `procedures/implementor/tool-run.md` is at most 4,000 words. If a required addition cannot fit without rule loss, the handoff reports the measured count and exact blocking rules and the run stops for owner refinement; no target is exceeded silently or claimed as met.
- The eight lesson associations start at `pending; not applied`. The Orchestrator reconciles each only after an independent passing evaluation and current owning-document verification, verifies the ticket and owning-document links resolve, preserves unresolved status for failed, stopped, awaiting-human, partial, ambiguous, or unverified work, and keeps retries idempotent. No lesson file is edited.
- Behavior and files outside the declared scope are unchanged. No application code, product behavior, API contract, generated file, dependency, gate or runner behavior, other role contract or wrapper, ticket status rule, other ticket spec, policy, or unrelated proposal changes.

## Optional: Specification changes

None.
