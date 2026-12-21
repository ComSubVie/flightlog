# Agent-T92. Record owner decisions on check reports, learning declarations, and model comparisons

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/README.md",
    "harness/roles/procedures/ticket-author/acceptance-and-verification.md",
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

Three related owner decisions from [the token-usage backlog](../../token-usage-backlog.md) items 6, 7, and 8 remain to be recorded in the repository documentation. Item 6 chooses a report-only check recommendation step without changing any check or audit obligation. Item 7 keeps both learning declarations mandatory and does not adopt optional or simplified declarations. Item 8 chooses measure-first comparison reports for equivalent tickets before any model routing change. This ticket records those decisions in the shared command reference, the Ticket Author conditional procedure, and both backlog tables so the repository has one truthful source for the decisions and the remaining boundaries. No report source or report run ID exists for this ticket; the owner decisions in the backlog note are the authoring input.

Affected roles and surfaces: [harness/README.md](../../README.md), the Ticket Author [acceptance and verification procedure](../../roles/procedures/ticket-author/acceptance-and-verification.md), and [harness/token-usage-backlog.md](../../token-usage-backlog.md). Mandatory role cores, other procedures, gates, scripts, checks, templates, wrappers, application code, API contracts, generated files, dependencies, and other tickets remain unchanged.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket with `changeClass: standard`. Change only the three exact implementation paths in the execution profile. Do not change any other file during implementation. Do not create a new role, procedure, template, or script file. Do not add a dependency, network service, watcher, or launcher. Do not change backend, frontend, application behavior, API contracts, or generated files.
- Keep every existing ticket-required check, automatic project check, and scheduled Compliance audit and its cadence unchanged. Do not remove, waive, weaken, or reorder any check or audit obligation, and do not edit `harness/checks/` or any role core. A later change to those obligations needs a separate owner decision and regression evidence.
- Complete the already-split contract rule: the only selected procedure whose rules this ticket changes is `harness/roles/procedures/ticket-author/acceptance-and-verification.md`. Its existing selector trigger already loads when the Ticket Author writes or reviews acceptance criteria, mechanical checks, project checks, or developer-tooling guidance, so no selector trigger or content summary changes. The Ticket Author core is unchanged, and the edited procedure adds advisory guidance that agrees with the core and does not conflict with, weaken, or override it. No other selected procedure path changes.
- Preserve the Agent-T91 word targets and current measured values on HEAD with `wc -w`: `harness/roles/orchestrator.md` 7,192 words and core plus `harness/roles/procedures/orchestrator/tool-run.md` 8,393 words against 7,200 and 8,500; `harness/roles/evaluator.md` 3,384 words and core plus `harness/roles/procedures/evaluator/tool-run.md` 3,657 words against 3,400 and 4,000; and `harness/roles/implementor.md` 3,381 words and core plus `harness/roles/procedures/implementor/tool-run.md` 3,958 words against 3,400 and 4,000. This ticket does not edit any of those six files or any other role core. No core edit is required. If implementation finds that a core edit is genuinely required, stop for owner refinement with a pre-sizing `wc -w` record, the affected core rules, and no target claim instead of exceeding a target or moving a shared rule.
- The shared document and backlog paths are not built-in paths; all three implementation paths are exact declarable paths in the current `harness/gates/commit-scope.java`. No gate change or ticket-assigned gate extension is requested. Do not edit the gate, allowances input, or scope rules.

### Item 6: report-only check recommendation step

- In [harness/README.md](../../README.md), append a new heading `## Check recommendation report` with anchor `#check-recommendation-report` after the existing content, without changing existing sections or their wording. Define a manually invoked, read-only, advisory report step that maps changed paths and affected contracts or surfaces to recommended checks. No script, lifecycle command, hook, gate, or automatic workflow produces or runs it, and no run requires it to proceed.
- The report step must accept these inputs: the changed paths (the ticket's exact execution profile paths or the run's changed-path manifest), the affected contracts or surfaces (for example API contracts, generated contracts or types, `SPEC.md` or developer guides, browser or UI behavior, validation or persisted data, or harness roles, templates, and checks), the existing ticket execution profile and ticket-required checks, and the standard project checks and scheduled Compliance check definitions and cadence. Use only explicit ticket and repository records; do not infer paths, scope, or results.
- The report step must define this output location and format: an ignored, uncommitted Markdown report at `<run-folder>/check-recommendation.md` when an active run folder exists, or a named read-only note supplied to the requester when no run folder exists. The report is never a tracked deliverable and never enters an implementation commit. Give a Markdown table with one row per changed path or change group and columns for the changed path, the affected contract or surface, the recommended check, the existing ticket-required, automatic, or scheduled Compliance check that already covers it (or `none`), and any gap or follow-up. Include the inputs used and the report's advisory status.
- The report step must name the producer and consumers: the Ticket Author or the Orchestrator or Implementor may prepare it manually on request; the Ticket Author uses it as advisory input when selecting checks, the Implementor uses it when planning completion checks, the Evaluator uses it when reviewing check coverage, and the Orchestrator uses it when dispatching or closing out. None of these roles is required to produce it unless the ticket or owner requests a report.
- State these rules explicitly in the new section: the report is advisory only and never replaces, removes, waives, or weakens any ticket-required check, automatic project check, or scheduled Compliance audit or its cadence; it never changes a check obligation or claims a check was run; it never authorizes path changes, scope changes, allowances, or gate changes; a recommended check that is not already required stays a recommendation or follow-up and becomes required only through normal ticket authoring and owner decision; and the existing ticket profile, standard checks, and Compliance check definitions and cadence remain the authority.
- In [the Ticket Author acceptance and verification procedure](../../roles/procedures/ticket-author/acceptance-and-verification.md), add a new paragraph at the end of `## Acceptance and verification` that points to the shared report at `../../../README.md#check-recommendation-report`. State that the Ticket Author may use the report as advisory input when selecting or reviewing mechanical checks; it never replaces ticket-required or automatic checks or scheduled Compliance audits and cadence; it never changes paths, scope, allowances, or gate rules; and any recommendation not adopted by the ticket is recorded as a follow-up or rationale, not as a removal of an existing check. Preserve every existing requirement in the procedure and keep the core and procedure in agreement.
- In [harness/token-usage-backlog.md](../../token-usage-backlog.md), update item 6 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` to record the owner decision `REPORT-ONLY`: the check recommendation report step is documented as advisory guidance in the shared command reference and the Ticket Author procedure; every existing ticket-required check, automatic project check, and scheduled Compliance audit and cadence remains unchanged; and general risk-based audit selection or targeted-check enforcement is not implemented. Preserve the existing Agent-T54, Agent-T60, Agent-T61, and Compliance-04 evidence and the pre-sizing safety condition. State that any change to check or audit obligations needs a separate owner decision and regression evidence. Keep all other rows and sections unchanged.
- No executable tooling is added, so no durable automated test is required for this item. The implementation and evaluation evidence is documentation and prose review of the new README section, the Ticket Author procedure paragraph and link, and the updated item 6 backlog rows while the check and audit definitions remain unchanged. Do not add a script or test framework for this report.

### Item 7: keep learning declarations mandatory

- In [harness/token-usage-backlog.md](../../token-usage-backlog.md), update item 7 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` to record the owner decision `KEEP MANDATORY`: both `LEARNINGS:` and `LEARNINGS LOADED:` declarations remain mandatory on every full-lane pass, as currently required by the role contracts, `harness/gates/handoff-complete.java`, and [the learning contract](../../../learnings/README.md). Optional or simplified declarations are not adopted. Do not make declarations optional and do not change the gate, role contracts, or learning contract.
- Remove the stale wording that making learning declarations optional remains an open policy decision, and replace it with the recorded decision that optional or simplified declarations are not adopted. Keep the item truthful: do not claim that optional declarations or selective learning capture were implemented. State the remaining boundary that selective learning capture is not implemented and that any future change to mandatory declarations, the handoff-completeness gate, or the learning contract needs a separate explicit owner decision and regression evidence.
- Preserve the implemented Agent-T76 lightweight declaration alignment and the implemented Agent-T90 canonical evidence-reference convention evidence in both item 7 rows, including the links to [the command reference](../../README.md#canonical-command-evidence), [Agent-T76](../done/Agent-T76.md), and [Agent-T90](../done/Agent-T90.md). Keep the existing mandatory declaration text and the handoff-completeness gate unchanged.
- Keep item 7 status truthful and not `Implemented` for the whole item unless the remaining selective-capture boundary is also implemented. Keep all other backlog rows, sections, the pre-sizing safety condition, and unrelated text unchanged.

### Item 8: measure-first model comparison report

- In [harness/README.md](../../README.md), append a new heading `## Compare equivalent tickets` with anchor `#compare-equivalent-tickets` after the existing content, without changing existing sections or their wording. Define a manually invoked, read-only comparison report procedure and required-fields template for equivalent tickets. It is invoked manually by the owner or Orchestrator on owner request. No automatic model selection or routing, network service, dependency, new role, watcher, launcher, or script command is added.
- The comparison report must use only existing retained records and explicit inputs: [harness/plan.md](../../plan.md) `Tokens` totals, `harness/runs/<run-id>/run.log` and `state.json` timestamps, passes, revise cycles, verdicts, and outcome, evaluation artifacts and their findings, learning records, and explicit `token-usage.mjs report` output from explicit session logs and explicit interaction or agent boundaries. Do not scan session logs automatically, infer attribution, infer a model from command success, or read protected data. Do not treat token counts as money or infer cost from them.
- The required fields template must include: compared ticket IDs; the equivalence criteria and any differences (change class and scope, comparable check set, comparable role and model assignment, ticket size or risk); per-ticket token measures with uncached input, cached input, output, reasoning, and total shown separately, with the exact `token-usage.mjs` report or plan provenance; elapsed time from recorded run timestamps only where explicit timestamps exist, otherwise `not recorded`; cost only where an explicit source supplies it, otherwise `not supplied`, never inferred from tokens; defects found and the exact source artifacts (for example evaluation findings, fix commits, Compliance findings, or learning records); provenance (exact run-folder paths, record paths, session log paths, interaction or agent boundaries, and plan revision); and limitations (small samples, non-equivalent tickets, missing elapsed time or cost data, partial session coverage, and attribution limits). Include either a required-fields template or a worked example that does not fabricate measurements.
- State these rules explicitly in the new section: all current role and model assignments and model-tier guidance remain unchanged; no routing policy is approved or implied by a comparison report; automatic model selection and routing are not implemented; do not infer a model from command success; do not bypass an explicitly requested model; token counts are not money and must not be converted to cost or inferred money; and a routing change needs a separate explicit owner decision and regression evidence.
- State the invocation and storage rules: the report is a manual read-only report; the owner or Orchestrator names its output path under the ignored `harness/runs/` tree (for example `<run-folder>/model-comparison-report.md`) or returns it in the response; it is never a tracked deliverable, implementation path, lifecycle record, or plan update, and it never changes run state, ledger, or routing. It adds no read-only script command unless an implementation could not support these required fields with existing tooling; this ticket requires documentation and template guidance only and does not change `harness/scripts/token-usage.mjs` or its Node test.
- In [harness/token-usage-backlog.md](../../token-usage-backlog.md), update item 8 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` to record the owner decision `MEASURE-FIRST`: current role and model assignments and model-tier guidance stay unchanged; a manual comparison report with tokens, elapsed time, explicit cost only where supplied, and defects found is documented first; no routing policy is approved; and automatic model selection or routing is not implemented. Keep the existing descriptions of the missing risk classification, allowed mapping, escalation rules, model-cost measurement, and lifecycle runner behavior truthful. Do not add or claim automatic routing.
- In both item 8 rows, state the safe boundaries: keep current role assignments until a routing policy is approved; never infer a model from command success or bypass an explicitly requested model; do not treat token counts as money or infer cost from them; use only existing retained records and explicit inputs; and add no network service, dependency, new role, watcher, or launcher. Keep all other backlog rows and sections unchanged.

### Preservation boundaries and review scenarios

Require the Implementor handoff and the Evaluator verdict to walk through each scenario below, naming the existing artifacts where useful and confirming that the changed documentation covers each case without weakening required checks, declarations, audits, or routing boundaries.

- R1 Item 6 report-only mapping: use example tickets [Agent-T90](../done/Agent-T90.md) with run `harness/runs/Agent-T90-20261221-0929` and [Agent-T91](../done/Agent-T91.md) with run `harness/runs/Agent-T91-20261221-1002`, and the scheduled check definitions under `harness/checks/` including [Compliance-03](../../checks/Compliance-03.md) with its existing cadence. Confirm the `## Check recommendation report` section defines the inputs, output location and table format, producer and consumers, and the explicit rules that the report never replaces or waives ticket-required checks, automatic project checks, or Compliance audits and cadence, never claims checks ran, and never authorizes path, scope, allowance, or gate changes. Confirm the Ticket Author procedure's paragraph links to `../../../README.md#check-recommendation-report`, keeps every existing rule, and agrees with the unchanged core.
- R2 Item 7 mandatory declarations: use [Agent-T90](../done/Agent-T90.md) and run `harness/runs/Agent-T90-20261221-0929` with `handoff-1.md` and `evaluation-1.md`, [harness/gates/handoff-complete.java](../../gates/handoff-complete.java), and [the learning contract](../../../learnings/README.md). Confirm both `LEARNINGS:` and `LEARNINGS LOADED:` declarations remain mandatory and unchanged, the handoff-completeness gate and role contracts are unchanged, the Agent-T90 canonical evidence-reference convention and links remain, and both item 7 backlog rows record that optional or simplified declarations are not adopted, remove stale open-policy wording, and do not claim optional declarations were implemented.
- R3 Item 8 measure-first comparison report: use `harness/plan.md` `Tokens` totals, `harness/runs/Agent-T89-20261221-0839`, `harness/runs/Agent-T90-20261221-0929`, and `harness/runs/Agent-T91-20261221-1002` `run.log`/`state.json` timestamps and outcomes, and the `token-usage.mjs` report mode documented in [harness/README.md](../../README.md#token-usage-recording). Confirm the `## Compare equivalent tickets` section names every required field, provenance, and limitation; does not fabricate measurements; states explicit cost only where supplied; separates cached and reasoning tokens; states that token counts are not money; keeps all model assignments and tier guidance unchanged; and approves no routing policy. Confirm no script, network service, dependency, new role, watcher, or launcher is added.
- R4 Word targets and scope: run `wc -w` on the six Agent-T91 target files and confirm the values and combined totals are unchanged from the baseline recorded above and still within target. Confirm no role core or `tool-run.md` procedure changes, only `harness/roles/procedures/ticket-author/acceptance-and-verification.md` changes among procedures, and only the three execution profile paths change during implementation. Confirm existing `harness/README.md` sections and `harness/token-usage-backlog.md` unrelated rows and sections, including the pre-sizing safety condition, are unchanged.
- R5 Existing checks, records, and lightweight lane: confirm `harness/checks/`, `harness/gates/`, `harness/scripts/`, `harness/templates/`, `harness/roles/lightweight.md`, other role cores and procedures, and all backend/frontend/API/generated files and dependencies are unchanged; all ticket-required checks, automatic project checks, Compliance audits and cadences, `manual-record-check`/`tool-record-check` requirements, and role-contract declarations remain unchanged.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T92.md`
- `harness/tickets/done/Agent-T92.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/README.md`
- `harness/roles/procedures/ticket-author/acceptance-and-verification.md`
- `harness/token-usage-backlog.md`

All three paths are exact declarable paths in the current `harness/gates/commit-scope.java`. None is built in, and no ticket-assigned gate extension is requested. The selected procedure path whose rules change is `harness/roles/procedures/ticket-author/acceptance-and-verification.md`; no other procedure path changes, and the Ticket Author core and that procedure agree.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None; this ticket changes documentation and one conditional procedure's prose only and adds no executable behavior or tooling. No durable automated test asserts the new report prose or the owner-decision text; a wording test would duplicate documentation without testing a run. The Evaluator verifies items 6, 7, and 8 and review scenarios R1 through R5 by source and document review. Automation is inappropriate for this wording and policy-recording scope.
- Existing `java harness/gates/commit-scope.java --self-test` must exit 0 and confirms the exact declarable paths and existing gate behavior; this ticket changes no gate.
- Existing `java harness/gates/preflight.java --self-test` must exit 0; this ticket changes no preflight behavior or fixture phrase.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no application build or test checks are required; state that explicitly. Do not run backend or frontend application builds or tests for this ticket.
- Because the change touches `harness/README.md`, `harness/roles/`, and `harness/token-usage-backlog.md`, run from the repository root `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test`; both must exit 0. No script changes, so no Node test is added or required.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure, paragraph boundaries, and single-line Markdown paragraphs.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="harness/README.md harness/roles/procedures/ticket-author/acceptance-and-verification.md harness/token-usage-backlog.md"` from the repository root, review the exact changed-file list, and run `git diff --check`.
- Bounded link resolution review: in `harness/README.md`, confirm the new `## Check recommendation report` and `## Compare equivalent tickets` headings provide anchors `#check-recommendation-report` and `#compare-equivalent-tickets` and every relative link introduced or changed in the three implementation paths resolves from its own directory. In the Ticket Author procedure, confirm `../../../README.md#check-recommendation-report` resolves from `harness/roles/procedures/ticket-author/`. In the backlog, confirm every preserved link remains valid. Do not run a repository-wide link check or add tooling.
- Word-target check: run `wc -w` on the six Agent-T91 target files and on `harness/roles/ticket-author.md` if an informative count is desired. Confirm the six values and three combined totals match the baseline recorded above and remain within target. Confirm no core or `tool-run.md` file changed.
- Backlog review: inspect `harness/token-usage-backlog.md` and confirm items 6, 7, and 8 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` accurately record the owner decisions, preserve Agent-T90/Agent-T76 evidence and the pre-sizing safety condition, resolve stale policy-decision text for optional declarations without claiming optional declarations implemented, and change no unrelated row or section.
- Report-prose review: inspect the new README sections against the item 6 and item 8 requirements. Confirm the check recommendation report names inputs, output location and table format, producer and consumers, advisory-only rules, and unchanged check/audit/scope authority. Confirm the comparison report names required fields, provenance, limitations, manual invocation and ignored storage, explicit-only cost, separated cached/reasoning tokens, unchanged model assignments, and no routing approval or automatic routing.
- Changed-path review: run `git diff --name-only <baseline>..<implementation>` and confirm it contains only `harness/README.md`, `harness/roles/procedures/ticket-author/acceptance-and-verification.md`, and `harness/token-usage-backlog.md`. At closeout, the ticket move and ledger update add only `harness/plan.md`, `harness/tickets/Agent-T92.md`, and `harness/tickets/done/Agent-T92.md`. Confirm no other file changed.

## One-time manual verification

None. No human-only check is required; the Implementor and Evaluator perform the review scenarios as part of their normal handoff and evaluation.

## Acceptance criteria

- Item 6 is recorded report-only. `harness/README.md` has the `## Check recommendation report` section with anchor `#check-recommendation-report`; it defines the inputs, output location and table format, producer and consumers, and explicit rules that the report never replaces, removes, waives, or weakens ticket-required checks, automatic project checks, or scheduled Compliance audits and cadence, never claims a check ran, and never authorizes path, scope, allowance, or gate changes. The Ticket Author procedure has the advisory-use paragraph and resolving link, agrees with the unchanged core, and every existing rule and check remains unchanged. Both item 6 backlog rows record the `REPORT-ONLY` decision, the documented advisory step, the unchanged checks and audits, the unimplemented general risk-based audit selection, and the need for a separate owner decision and regression evidence for any obligation change.
- Item 7 is recorded as `KEEP MANDATORY`. Both item 7 rows in `harness/token-usage-backlog.md` state that optional or simplified `LEARNINGS:` and `LEARNINGS LOADED:` declarations are not adopted, both declarations remain mandatory on every full-lane pass, stale open-policy wording is removed, no optional-declaration implementation is claimed, and Agent-T76 and Agent-T90 evidence and canonical convention links remain. The handoff-completeness gate, role contracts, and learning contract are unchanged.
- Item 8 is recorded as `MEASURE-FIRST`. `harness/README.md` has the `## Compare equivalent tickets` section with anchor `#compare-equivalent-tickets`; it defines required fields, provenance, limitations, manual invocation and ignored storage, explicit-only cost, separated cached and reasoning tokens, unchanged role/model assignments and tier guidance, no routing approval, no automatic selection or routing, no model inference from command success, no bypass of an explicitly requested model, and no treating token counts as money. It includes a required-fields template or non-fabricated example, and both item 8 backlog rows record the decision and safe boundaries truthfully.
- All existing ticket-required checks, automatic project checks, scheduled Compliance audits and cadence, role cores, other procedures, gates, scripts, checks, templates, wrappers, application code, API contracts, generated files, dependencies, lightweight lane rules, record checks, and learning declarations remain unchanged.
- The six Agent-T91 word-target measurements and three combined totals remain unchanged and within target, no role core or `tool-run.md` changed, and no core edit is needed; if implementation believed a core edit was required, it stopped for owner refinement with the pre-sizing record instead of editing a core or exceeding a target.
- Only the three execution profile paths change during implementation. `harness/README.md` existing sections, `harness/token-usage-backlog.md` unrelated rows and sections and pre-sizing safety condition, and all other files remain unchanged.
- The Implementor handoff and Evaluator verdict walk through review scenarios R1 through R5. Both gate self-tests exit 0, Prettier formatting leaves the exact three implementation files, every changed relative link and anchor resolves, `git diff --check` reports no errors, and changed-path review matches.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
