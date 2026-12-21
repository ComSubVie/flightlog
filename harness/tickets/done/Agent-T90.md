# Agent-T90. Reference retained command evidence across full-lane artifacts

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/README.md",
    "harness/roles/implementor.md",
    "harness/roles/procedures/implementor/tool-run.md",
    "harness/roles/evaluator.md",
    "harness/roles/procedures/evaluator/tool-run.md",
    "harness/roles/procedures/evaluator/continuations-and-amendments.md",
    "harness/roles/orchestrator.md",
    "harness/roles/procedures/orchestrator/tool-run.md",
    "harness/roles/procedures/orchestrator/manual-run.md",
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

Item 7 of [the token-usage backlog](../../token-usage-backlog.md) reports that full-lane artifacts still repeat command evidence. [harness/README.md](../../README.md) says the runner retains command arguments, working directories, exit statuses, and output in the run folder, and the Implementor and Evaluator tool-run procedures say handoffs and evaluations cite retained logs. However, no shared convention identifies one retained command result and its exact consumers across the Implementor handoff, the Evaluator evaluation artifact, and the Orchestrator run log, closeout notes, and merge notes. Evidence can therefore be copied, condensed, or described inconsistently, and a reader cannot always tell which retained file proves a recorded result.

Add a shared convention for full-lane artifacts: reference existing retained command evidence by exact path and exit status instead of copying command output, while preserving all analysis, findings, candidate dispositions, unresolved items, and required declarations. Keep learning declarations mandatory. This ticket changes role contracts and harness documentation only. No report source exists for this ticket.

Affected roles and surfaces: the full-lane Implementor, Evaluator, and Orchestrator contracts with the selected procedures named below, [harness/README.md](../../README.md), and item 7 of [the token-usage backlog](../../token-usage-backlog.md). The lightweight lane, application behavior, API contracts, generated files, dependencies, gates, runner scripts, and record validations remain unchanged.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket with `changeClass: standard`. Change only the ten exact implementation paths in the execution profile. Do not change any other file during implementation. Do not create a new procedure file.
- Define one shared convention in [harness/README.md](../../README.md) under the new heading `### Canonical command evidence` in the `## Run shared lifecycle commands` section. The heading anchor must be `#canonical-command-evidence`. The existing paragraph beginning `The tool retains command arguments, working directories, exit statuses, and output in the run folder.` records retention behavior. The paragraph beginning ``Write `handoff-N.md` in the run folder, where `N` is the pass number starting at 1.`` contains the sentence `State the actual acceptance review and reference command evidence rather than copying all output.`; update both paragraphs to point to the shared convention without changing the retention behavior, freshness rules, learning declaration rules, or the lightweight sentence.
- The shared convention must state that the run folder's retained command result is the single canonical command evidence for a command result. For a tool-managed run, that evidence is the runner's `check-<attempt>` directory log file, referenced by its exact path including the check attempt number and command log filename (the exact form is `<run-folder>/check-<attempt>/<command-log-file>`). For a manual run, that evidence is the named run-local retained artifact under the run folder when one exists. Do not treat copied or condensed output as equivalent to the required retained log.
- Name the consumers explicitly: the Implementor handoff `## What was verified` section for every full-lane run, the Evaluator evaluation artifact (`evaluation-N.md`), and the Orchestrator run log and closeout or merge notes where they report command results. Each consumer references exact retained paths and exit statuses instead of copying command output.
- Preserve every artifact's own content: analysis, criterion mapping, findings, verdict, learning candidate dispositions, unresolved findings, uncertainty notes, and required declarations. The convention changes only how command evidence is cited, not what each artifact must analyze or record.
- State the provenance rules in the convention: a reference names an exact existing retained file under the same run folder, or another named run folder and retained artifact when evidence is explicitly reused; it includes the check attempt number and command log filename where applicable. Never invent a path, cite a missing file, or treat a reference as proof without checking that the file exists and supports the claim. Keep every original retained log and artifact unchanged; do not move, rename, delete, overwrite, or truncate them. Do not substitute copied or condensed output for a required retained log.
- State the fallback for evidence without a retained command log, including manual checks, observations, generated reports, screenshots, external state, and out-of-scope notes: preserve the existing named artifact or a concise inline observation with its provenance, and do not present it as a command log. Do not reproduce a retained command log as fallback when that log exists.
- Preserve every existing role-specific rule that requires retaining failed-attempt evidence or browser, trace, screenshot, probe, and generated-report artifacts. This ticket adds the reference convention; it does not weaken those retention requirements.
- In [harness/roles/implementor.md](../../roles/implementor.md), extend the `## Handoff` rules and the `## What was verified` paragraph beginning `Which completion checks you ran, and their result.` so every full-lane handoff follows the shared convention: cite exact canonical retained paths and exit statuses instead of copying command output, use the stated fallback when no retained command log exists, keep provenance and unchanged retained files, and preserve the three fixed headings, the mapping of durable automated tests, learning candidates, unresolved findings, and the mandatory `LEARNINGS: candidates` or `LEARNINGS: none - <specific reason>` and `LEARNINGS LOADED: <paths>` or `LEARNINGS LOADED: none` declarations. Keep the paragraph beginning `When a required check fails and a later rerun passes without code changes, the Implementor must copy the failed attempt's output and evidence to a separate attempt path inside the run folder before rerunning,` unchanged in meaning. Do not make any declaration optional.
- In [harness/roles/procedures/implementor/tool-run.md](../../roles/procedures/implementor/tool-run.md), update the paragraph beginning ``For a tool-managed full run, use the supplied run folder with the shared `check` and `commit` commands.`` so the handoff cites the exact `check-<attempt>` directory log path and exit status for each automatic and profile check command instead of copying output. Keep the existing rule that reused findings name the earlier run folder and retained artifact, and keep the runner ownership, failed-check blocking, no-manual-staging, and no-profile-edit rules unchanged.
- In [harness/roles/evaluator.md](../../roles/evaluator.md), add the consumer rule to the `## Verification and evidence` and verdict reporting rules, and update the paragraphs beginning `Map every acceptance criterion and each expressly required artifact or check to specific diff, test, or command evidence.` and `For ticket-required retained evidence, open every literal path cited by the handoff, confirm it exists under the exact supplied run folder, and check that its content matches the named viewport or scenario.` so the evaluation artifact follows the shared convention. The verdict must cite exact retained paths and exit statuses instead of copying command output, open and check cited retained files before treating them as proof, use the stated fallback, and preserve criterion mapping, findings, verdict, candidate dispositions, unresolved items, `LEARNINGS` declarations, the failed-attempt preservation rule, and the manual full-run limitation report.
- In [harness/roles/procedures/evaluator/tool-run.md](../../roles/procedures/evaluator/tool-run.md), update the paragraph beginning ``For a tool-managed full run, rerun mechanical checks with `node harness/scripts/run-ticket.mjs check <run-folder>`.`` so the evaluation artifact cites the exact `check-<attempt>` directory log paths and exit statuses for the independent rerun instead of copying output, while keeping the fresh-check rerun, independent judgment, implementation SHA recording, approval context, and no-tool-state-edit and no-closeout rules unchanged.
- In [harness/roles/procedures/evaluator/continuations-and-amendments.md](../../roles/procedures/evaluator/continuations-and-amendments.md), update the paragraphs beginning `For a same-run handoff-only correction, a narrow exception to this contract's completion-check rerun requirements applies only when the preceding independent evaluation established every technical acceptance criterion and the sole finding concerns a declaration or other handoff metadata.` and `If the Implementor's handoff says manual evidence from an earlier pass was reused on a revise pass, check that claim against the files changed in the revise commit and treat any changed UI behavior the reused evidence does not cover as an unmet criterion.` so reused or historical evidence references name the exact earlier run folder and retained artifact path, including the check attempt and command log filename when applicable, with its exit status. Confirm the cited path exists and do not treat the reference as proof without checking it. Keep the existing equivalence, rerun, amendment, continuation, human-acceptance, and declaration rules unchanged.
- In [harness/roles/orchestrator.md](../../roles/orchestrator.md), add the consumer rule for the run log and for closeout and merge notes: when a bullet, closeout record, or merge note reports a command result with canonical retained evidence, reference the exact retained path and exit status instead of copying command output, follow the shared convention, and use the stated fallback when no retained command log exists. Preserve every required run-log bullet form, accepted literal phrase, timestamp rule, gate exit code, pass-chain entry, `## SPEC CHANGE` section, `## Metrics` footer, closeout and merge verification field, the verbatim `OUT OF SCOPE:` copy rule, and the machine-readable return block. Keep tool-managed runner-owned records and state unchanged, and do not change revision, acceptance, or lifecycle policy.
- In [harness/roles/procedures/orchestrator/tool-run.md](../../roles/procedures/orchestrator/tool-run.md), add the tool-managed consumer rule: when a tool-managed run-log bullet or closeout or merge note reports a command result, reference the exact `check-<attempt>` directory log path or other named run-folder artifact path and exit status instead of copying output. Keep the existing run-log formats, tool-owned state, lifecycle ledger ownership, revision loop, approval, closeout, and learning-topic rules unchanged. Do not add or change runner commands or behavior.
- In [harness/roles/procedures/orchestrator/manual-run.md](../../roles/procedures/orchestrator/manual-run.md), add the manual-run consumer rule: when a manual run-log bullet, closeout record, or merge note reports a command result and the run folder retains a named run-local artifact, reference that exact path and exit status instead of copying output. Keep the canonical `manual-record-check` literal bullet forms and required fields unchanged, keep the manual bookkeeping helpers, token-usage records, merge checks, and final record-check rules unchanged, and state the fallback for evidence without a retained command log. Do not add or change helper commands or behavior.
- Complete the already-split contract rule: the selected procedure paths whose rules this ticket changes are `harness/roles/procedures/implementor/tool-run.md` for the Implementor, `harness/roles/procedures/evaluator/tool-run.md` and `harness/roles/procedures/evaluator/continuations-and-amendments.md` for the Evaluator, and `harness/roles/procedures/orchestrator/tool-run.md` and `harness/roles/procedures/orchestrator/manual-run.md` for the Orchestrator. No other procedure path changes, and no selector trigger changes. Each role core and its selected procedures must use and agree on the shared convention; a procedure must not conflict with or weaken its core.
- Preserve the required record structures and validations: the handoff headings `## What was done`, `## What was verified`, and `## What's uncertain`; the mandatory and exact `LEARNINGS:` and `LEARNINGS LOADED:` declarations; the `tool-record-check` and `manual-record-check` required bullets, literal wording, timestamps, gate exit codes, pass-chain entries, metrics, and closeout fields; and the behavior of `harness/scripts/run-ticket.mjs`, all gates, and all scripts. Do not weaken independent verification, acceptance criteria, or evidence truth. Do not make learning declarations optional and do not change revision or acceptance policy. Do not claim in any edited file or backlog row that declarations were made optional.
- Do not change the lightweight lane contract or its handoff rules. The shared convention applies only to full-lane artifacts. Do not change application code, product behavior, API contracts, generated contracts or types, dependencies, gates, runner scripts, wrappers, checks, other tickets, or unrelated backlog rows or sections. Do not resolve unrelated ambiguities.
- After implementation, update item 7 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` in [the token-usage backlog](../../token-usage-backlog.md) to record that the shared canonical evidence-reference convention is implemented while keeping item 7 `Partial`. Record that selective learning capture and making learning declarations optional remain an explicit policy decision that this ticket does not take; do not claim declarations were made optional. Keep all other rows, sections, and safety-condition text unchanged.
- Prerequisites: None.

### Review scenarios

Require the Implementor handoff and the Evaluator verdict to walk through each scenario below, naming the relevant existing artifacts and confirming that the updated contracts and convention cover the case without weakening required records or declarations.

- R1 tool-managed full-lane pass with check logs: example run `harness/runs/Bug-T21-20261221-0808` with `check-1/01-backend-test.log`, `check-1/02-backend-checkstyle.log`, and `handoff-1.md`, and multi-pass run `harness/runs/Agent-T89-20261221-0839` with `handoff-1.md` through `handoff-3.md`, `evaluation-1.md` through `evaluation-3.md`, and `check-1` through `check-7`. Confirm references use exact `check-<attempt>/<command-log-file>` paths and exit statuses instead of copying command output, and that analysis, criterion mapping, findings, verdict, candidate dispositions, unresolved findings, and declarations remain.
- R2 revision and reused evidence: example `harness/runs/Feature-T37-20261220-0946/handoff-1.md`, which names the earlier run folder `harness/runs/Feature-T37-20261220-0853/handoff-1.md`, and revision artifacts under `harness/runs/Agent-T89-20261221-0839`. Confirm reused evidence names an exact named run folder and retained artifact, includes the attempt and command log filename when applicable, is checked before it is treated as proof, and is not replaced by copied output.
- R3 manual full-lane run with a retained run-local evidence file: example `harness/runs/Dev-T44-20261220-2224` with `handoff-1.md`, `evaluation-1.md`, `run.log`, `closeout-checks.txt`, `manual-record-check.txt`, and `evidence/legacy-merge-nullable-destinations.baseline.md`. Confirm manual artifacts reference the exact named run-local path and exit status instead of copying output, and that the canonical `manual-record-check` bullet forms and closeout fields stay unchanged.
- R4 evidence without a command log: example manual browser screenshots under `harness/runs/Feature-T37-20261220-0946/evidence/` and generated reports `harness/runs/Bug-T21-20261221-0808/evidence/openapi-before.json` and `harness/runs/Bug-T21-20261221-0808/evidence/openapi-after.json`. Confirm the fallback keeps the named artifact or concise inline observation with provenance and does not present it as a command log or copy a retained log.
- R5 lightweight lane unchanged: confirm [the lightweight contract](../../roles/lightweight.md) and its handoff instructions, including `Acceptance criteria reviewed: yes`, keep their existing requirements and do not receive the full-lane convention.
- R6 handoff and record validations unchanged: confirm the handoff-completeness gate still requires the exact three headings and both mandatory learning declarations, `tool-record-check` and `manual-record-check` keep their required bullets, timestamps, gate exit codes, pass-chain entries, metrics, and closeout fields, and `harness/scripts/run-ticket.mjs`, gates, and scripts are unchanged.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T90.md`
- `harness/tickets/done/Agent-T90.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/README.md`
- `harness/roles/implementor.md`
- `harness/roles/procedures/implementor/tool-run.md`
- `harness/roles/evaluator.md`
- `harness/roles/procedures/evaluator/tool-run.md`
- `harness/roles/procedures/evaluator/continuations-and-amendments.md`
- `harness/roles/orchestrator.md`
- `harness/roles/procedures/orchestrator/tool-run.md`
- `harness/roles/procedures/orchestrator/manual-run.md`
- `harness/token-usage-backlog.md`

All ten paths are exact declarable paths in the current `harness/gates/commit-scope.java`. None is built in, and no ticket-assigned gate extension is requested.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None; this ticket changes documentation and role-contract prose only and adds no executable behavior. No durable automated test asserts the new convention prose; a wording test would duplicate contract text without testing real handoffs. The Evaluator verifies the documentation content by source inspection against the requirements and review scenarios. Automation is inappropriate for this wording-only scope.
- Existing `java harness/gates/preflight.java --self-test` includes the `dispatch-guidance` fixtures that read `harness/roles/orchestrator.md`, `harness/roles/procedures/orchestrator/gate-exceptions.md`, and `harness/roles/procedures/orchestrator/blocking-child.md`. Keep the required phrases in those files, including `java harness/gates/preflight.java <expected-branch>`, `java harness/gates/preflight.java --active-ticket <ticket-id> --expected-branch <ticket-id>`, `initial preflights, branch creation or switching, new runs, and continuations`, `after the Orchestrator has independently attributed pending state`, `does not prove authorship`, `unattributed or ambiguous state`, and `Ticket-assigned gate extensions`, and keep this self-test passing.
- Existing `java harness/gates/commit-scope.java --self-test` validates the exact declarable implementation paths and existing gate behavior; no gate change is requested.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no application build or test checks are required; state that explicitly. Do not run backend or frontend application builds or tests for this ticket.
- Because the change touches `harness/README.md`, `harness/roles/`, and `harness/token-usage-backlog.md`, run from the repository root `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test`; both must exit 0.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure, including paragraph boundaries at named paragraphs.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="harness/README.md harness/roles/implementor.md harness/roles/procedures/implementor/tool-run.md harness/roles/evaluator.md harness/roles/procedures/evaluator/tool-run.md harness/roles/procedures/evaluator/continuations-and-amendments.md harness/roles/orchestrator.md harness/roles/procedures/orchestrator/tool-run.md harness/roles/procedures/orchestrator/manual-run.md harness/token-usage-backlog.md"` from the repository root, review the exact changed-file list, and run `git diff --check`.
- Bounded link resolution review: for each of the ten changed Markdown files, confirm every relative link and heading anchor introduced or changed in that file resolves from that file's own directory. The new `### Canonical command evidence` heading in `harness/README.md` must provide the `#canonical-command-evidence` anchor used by changed links. Do not run a repository-wide link check or add tooling.
- Changed-path review: confirm the implementation commit contains exactly the ten execution profile paths and no other tracked paths, no new procedure file, and no edits to `harness/plan.md`, ticket specifications, gates, scripts, or unrelated backlog rows.

## One-time manual verification

None. No human-only check is required; the Implementor and Evaluator perform the review scenarios as part of their normal handoff and evaluation.

## Acceptance criteria

- `harness/README.md` contains the `### Canonical command evidence` convention under the shared lifecycle section, defining the retained run-folder command result as canonical command evidence for tool-managed `check-<attempt>` logs and named manual run-local artifacts, naming the Implementor, Evaluator, and Orchestrator consumers, requiring exact retained path and exit status references instead of copied output, stating the provenance and unchanged-retained-file rules, providing the fallback for evidence without a command log, and preserving mandatory declarations and record validations.
- The Implementor core and `harness/roles/procedures/implementor/tool-run.md` require exact canonical retained path and exit status references in the handoff `## What was verified`, with the manual fallback, provenance, and preserved mapping, declarations, candidates, and unresolved findings; the core and its selected procedure agree and no other Implementor procedure changes.
- The Evaluator core, `harness/roles/procedures/evaluator/tool-run.md`, and `harness/roles/procedures/evaluator/continuations-and-amendments.md` require exact canonical retained path and exit status references in evaluation artifacts, check cited retained paths before treating them as proof, name the exact earlier run folder and retained artifact for reused evidence, and preserve criterion mapping, findings, verdict, candidate dispositions, unresolved items, and declarations; the core and selected procedures agree and no other Evaluator procedure changes.
- The Orchestrator core, `harness/roles/procedures/orchestrator/tool-run.md`, and `harness/roles/procedures/orchestrator/manual-run.md` require exact canonical retained path and exit status references in run logs and closeout or merge notes, preserve all required literal bullet forms, fields, timestamps, gate exit codes, pass-chain entries, metrics, closeout and merge fields, and keep runner or manual state rules unchanged; the core and selected procedures agree and no other Orchestrator procedure changes.
- Copied or condensed command output no longer appears in the changed full-lane artifact rules in place of a required retained path; the fallback preserves a named artifact or concise observation with provenance and does not present it as a command log; failed-attempt and other evidence-retention rules remain unchanged.
- All existing required declarations and validations remain mandatory and exact: the three handoff headings, `LEARNINGS: candidates` or `LEARNINGS: none - <specific reason>`, `LEARNINGS LOADED: <paths>` or `LEARNINGS LOADED: none`, `tool-record-check` and `manual-record-check` required content, and the behavior of `harness/scripts/run-ticket.mjs`, gates, and scripts; no declaration is optional and revision or acceptance policy is unchanged.
- Item 7 in both `Remaining original recommendations` and `Concrete gaps and safety conditions` in `harness/token-usage-backlog.md` records that the canonical evidence-reference convention is implemented, keeps item 7 `Partial`, and records that selective capture and optional learning declarations remain a policy decision not taken here; all other rows and sections are unchanged.
- Only the ten execution profile paths change; no application code, API, generated contract, dependency, gate, runner script, wrapper, check, lightweight contract, new procedure file, or unrelated documentation changes.
- The Implementor handoff and Evaluator verdict walk through review scenarios R1 through R6, and all applicable checks pass: both gate self-tests exit 0, Prettier formatting leaves the exact changed files, every changed relative link and anchor resolves, and `git diff --check` reports no errors.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
