# Agent-T1. Record actual ticket token usage with a post-run script

## Intent

Finished tickets can retain `not recorded` in the plan's Token cost column even when run logs contain estimates. Add deterministic post-run accounting from actual Copilot usage records, without another agent role, so a finished ticket has an attributable, reproducible token total rather than an invented estimate.

## Source

Owner request: “Please prepare a ticket that implements this, but check first if the launcher usage can be captured.”

The read-only feasibility check on 2026-11-15, at repository revision `ab4176669ec8f7029bacea8cc81269dfe271cd4d`, confirmed actual usage is readable in this installed Copilot SDK host's session log while the session is active. The observed `session.usage_record` events contain a `data.usage` object with model identity, `inputTokens`, `outputTokens`, cache and reasoning counters, and accounting identity including `accounting.sourceSessionId`, `accounting.sequence`, and `accounting.usageId`. The same parent log includes subagent usage with distinct source session IDs and an envelope `agentId`. Repeated `session.usage_checkpoint` and `session.shutdown` events contain cumulative metrics; they are not additional requests.

Usage records do not themselves contain a turn ID. Main-agent turn-start/end events carry `data.turnId`; subagent start/completion events carry an envelope `agentId` and `data.toolCallId`. A sampled completed main response persisted its usage record before its turn-end event. These are candidate boundaries and correlation inputs, not evidence that every arbitrary historical run can be reconstructed. The envelope `parentId` is a chronological predecessor, not logical request or dispatch ownership, and must not be used as such.

No `copilot` executable resolved on the inspected PATH, and no repository-owned launcher was found. Capturing a standalone launcher's stdout was therefore not demonstrated and is not a prerequisite: the verified source is the SDK host's structured session records. The existing Orchestrator claim that nothing inside a run can read real usage is too broad for this host. This check proves source availability and schema, not complete attribution of any historical ticket.

## Scope and contract

### Supported workflow and deliverables

- Add `harness/scripts/token-usage.mjs` using Node.js built-ins only, with durable tests in `harness/scripts/token-usage.node-test.mjs`. Do not add a dependency, another role, a background watcher, or a new launcher.
- Provide documented commands to register a run's usage boundary before dispatch, register subsequent continuation turns, produce a read-only accounting report, and explicitly finalize a finished ticket's Token cost cell. Define exact command syntax and exit codes in the implementation and owning documentation.
- Use explicitly supplied local session-log paths, not launcher console-text parsing, a global history scan, or a network service. Stream JSONL input. Support the observed `session.usage_record` schema and explicitly diagnose unsupported schemas.
- Update `harness/roles/orchestrator.md` to register accounting boundaries at run entry and on continuation, preserve the association when pausing, and leave an actionable post-run finalization command at terminal closeout. Update `README.md` with prerequisites, invocation, provenance, and recovery instructions. Explain that an operator invokes finalization after the SDK response and its usage records have been persisted; this ticket does not promise automatic execution after an agent has returned.
- Actual accounting for the final response cannot be finalized from inside that same response. The coordinator must not label a live snapshot as the complete total. Finalization runs without an LLM after the selected turns have completed. Existing ticket status, acceptance, branch, and merge rules still apply; successful ticket finalization requires the accepted merge, not just a ticket-branch `done` row.

### Attribution and accounting

- Keep a minimal machine-readable association manifest and sanitized usage report in each ignored `harness/runs/` run folder. Capture exact host session/turn boundary event identities and the dispatch, agent, and request/source identities needed to associate coordinator and all dispatched subagent usage. Validate associations against same-agent event ordering and dispatch lifecycle metadata; do not assume usage records have turn IDs or treat chronological predecessor pointers as logical ownership. A timestamp window, model name, ticket ID inferred from conversation prose, or shared working directory alone is insufficient attribution.
- Register each continuation explicitly, whether it reuses a run folder or creates a new run. Include prior attempts belonging to the ticket exactly once. Keep blocking-child tickets' usage assigned to the child rather than counted again in the parent. Exclude other tickets, audits, unrelated discussion turns, and pre-existing usage in a reused host session.
- Account for every selected coordinator turn and all its dispatched subagent work. Establish a verifiable completion boundary for each selected turn and its usage records, including final-response accounting. If the supported host exposes no reliable completeness or parent/child correlation signal for an observed case, report that limitation and refuse a complete actual total; do not infer completeness from file inactivity or a shutdown event alone. A session can resume after shutdown.
- Deduplicate actual request records using their stable accounting identity, including source session identity where needed. Re-reading a source, overlapping continuation inputs, or supplying both a parent log and a subagent log must not count the same request twice. Conflicting records for the same identity are errors. Never add cumulative checkpoints, shutdown snapshots, context-size counters, or run-log estimates to request totals.
- Define the recorded token measure as the sum of reported `inputTokens + outputTokens` for unique attributed requests. Retain per-model input/output and available cache/reasoning counters separately in the sanitized report; do not add cache or reasoning counters again to that measure. Preserve source identity and provenance sufficient to reproduce the sum without copying prompts or responses.
- Distinguish token counts from money and premium-request billing. A usage field named `cost`, request multipliers, or nano-AIU must not be presented as a currency amount or added to tokens. Monetary cost calculation is out of scope.
- Missing, unreadable, malformed, truncated, unsupported, ambiguously attributed, or incomplete sources produce a visible nonzero diagnostic and leave the ledger unchanged. Do not silently drop bad records, substitute zero, mix estimates into an actual total, or downgrade an existing recorded value. A final unterminated JSONL record is incomplete input, not an invitation to ignore it.

### Ledger finalization and preservation

- After a ticket reaches terminal `done` or `failed`, the explicit finalization command may update only that exact ticket's Token cost cell in `harness/plan.md`, using an integer token total labeled `actual`. Record the associated run IDs, source identities, counting definition, and coverage in ignored evidence. Never finalize a `to-do`, `in-progress`, or `awaiting-human` ticket or a stopped/preflight-only run as a finished ticket.
- The script must target exactly one existing canonical row, resolve only the plan's explicit legacy ID mapping when applicable, and reject missing, duplicate, or ambiguous rows. It must not create rows, move specifications, change statuses, stage files, commit, switch branches, or merge.
- Require the expected ledger state before updating. Preserve every byte outside the selected Token cost cell and use an atomic update; a conflicting edit or any failure leaves the plan untouched. Repeating finalization with identical evidence is idempotent.
- This is a separate post-run ledger update, not part of the already completed lifecycle closeout commit. Document reviewing, formatting, and committing that exact cell change on the appropriate clean branch. Preserve any unrelated owner changes; never stash, reset, or use blanket staging to force the update.
- Existing run-log estimates remain labeled estimates and are preserved as historical evidence. Do not reconstruct or backfill old ticket costs in this implementation. The implementation may not change existing ticket rows' Token cost cells; exercise finalization against synthetic temporary plans, not the live ledger.
- At authoring time this ticket is indexed as `to-do`. During execution its own normal lifecycle may advance. Protect all other live ledger rows; implementation and evaluation must not require this ticket to remain `to-do`.
- Prerequisites: the project's existing Node.js runtime and readable, explicitly identified SDK session logs. If a host version lacks the supported actual-usage source, report unsupported accounting and keep the existing ledger value; no extra installation or credentials are required.

### Lesson provenance

None. This ticket follows the owner's request, not a lesson proposal.

### Scope-gate allowances

- `README.md`
- `harness/roles/orchestrator.md`
- `harness/scripts/token-usage.mjs`
- `harness/scripts/token-usage.node-test.mjs`

The two new script paths are not currently declarable. Authorize a narrowly scoped edit to the already built-in `harness/gates/commit-scope.java` to add exactly those paths to its declarable-path set. Do not broaden an allowed prefix or otherwise change scope policy. Ignored manifests, reports, and per-run evidence are not implementation-commit paths.

## Mechanical checks (the Evaluator re-runs)

Run `node --test harness/scripts/token-usage.node-test.mjs` and `java harness/gates/commit-scope.java --self-test`. The durable test suite must exercise the public script interface with synthetic session records and temporary plans; it must not read the user's real session history.

| Named regression scenario | Required observable assertion |
| --- | --- |
| `reported-request-totals` | Multiple models' known input/output counts produce the exact integer sum and per-model breakdown; cache, reasoning, context size, premium-request cost, and cumulative snapshots do not inflate tokens. |
| `run-turn-and-subagent-attribution` | A reused session containing unrelated turns, selected coordinator turns, and correlated subagents counts only the selected run's complete work; unrelated work and a separate blocking child remain excluded. |
| `continuation-and-replay-deduplication` | Same-folder resumes, new-run continuations, repeated inputs, and overlapping parent/child log records count each attributed request once; conflicting identities fail. Estimates and pause snapshots do not contribute to actual totals. |
| `final-response-and-completeness` | Complete persisted final-response usage is included; live, incomplete, uncorrelated, or missing subagent accounting refuses finalization. A shutdown followed by resumed work is not mistaken for permanent completion. |
| `source-failure-preservation` | Missing/unreadable logs, malformed middle records, truncated final records, unsupported schemas, and invalid token values produce nonzero diagnostics with no ledger change; a representative supported source succeeds. |
| `terminal-row-selection` | Exactly one canonical or explicitly mapped legacy ticket is selected; done-after-merge and failed tickets are supported, while missing/duplicate rows, unmerged done closeout, nonterminal tickets, audits, and stopped-only runs are rejected without writes. |
| `atomic-idempotent-ledger-update` | Only the intended Token cost cell changes; a repeat is a no-op, concurrent/unexpected ledger changes and write failures preserve the original bytes, and the script never stages or commits. |
| `sanitized-evidence` | Synthetic sentinel prompt, response, reasoning, tool-output, and credential-like text never appears in reports or diagnostics; required numeric and identity provenance remains sufficient to reproduce totals. |
| `documented-workflow-and-exact-scope` | The documented commands are exercised by CLI fixtures. The existing gate self-test still passes, the two declared script paths are accepted when declared, and an undeclared sibling script remains rejected. |

This is harness-only work: no backend or frontend application build/test checks are required. No API annotations or generated contracts change. Before committing Markdown, confirm the repository-local formatter exists and run `make -o install format-markdown FILES="README.md harness/roles/orchestrator.md harness/tickets/Agent-T1.md"` with only paths actually changed in that commit, followed by `git diff --check`. Include `harness/plan.md` only in its appropriate lifecycle or separate post-run accounting commit. Preserve protected plan bytes rather than accepting unrelated formatting changes.

## One-time manual verification

Implementor-performed: run the documented register/report/finalize sequence against a synthetic completed multi-run ticket and temporary ledger, with exact known coordinator/subagent totals. Retain commands, exit codes, sanitized report, and before/after ledger diff under the active run's ignored evidence folder. Confirm only the intended cell changes and a second invocation makes no change.

Implementor-performed, read-only host compatibility check: inspect only the explicitly selected current SDK session's usage schema, confirm the supported parser recognizes its request records, and retain sanitized field-shape evidence. Do not close the active session, launch paid/model requests, mutate the real ledger, claim complete actual usage while the response is active, or scan unrelated sessions. If the installed host has changed and the source is unsupported, report the exact schema limitation for coordinator disposition rather than silently accepting it. No human-only acceptance check is required.

## Acceptance criteria (the Evaluator judges)

1. A documented script, not a new role or launcher, records complete attributable actual request-token usage for a finished synthetic ticket, including coordinator, subagents, and prior ticket attempts, with the exact sum and provenance defined above. Verified by `reported-request-totals`, `run-turn-and-subagent-attribution`, and `continuation-and-replay-deduplication`.
2. The workflow accounts for final-response timing explicitly and never labels incomplete or ambiguous coverage as a complete actual total. Unsupported or corrupt input is an explicit failure, not a success-shaped fallback. Verified by `final-response-and-completeness` and `source-failure-preservation`.
3. Explicit post-run finalization updates only the selected terminal ticket's Token cost cell, is atomic and repeatable, and leaves lifecycle, other rows, branches, and Git staging untouched. Verified by `terminal-row-selection` and `atomic-idempotent-ledger-update`.
4. The retained report is sufficient to reproduce per-model totals without disclosing session content or inventing monetary costs. Verified by `reported-request-totals` and `sanitized-evidence`.
5. Orchestrator and usage guidance describe the implemented commands, supported source, registration/continuation boundaries, separate post-run update, and truthful incomplete-accounting recovery. Exact script-path gate support is added without broader permission. Verified by `documented-workflow-and-exact-scope`, the gate self-test, and the two manual checks.
6. Existing ledger costs and historical evidence are not backfilled or rewritten during implementation. Only this ticket's authorized lifecycle changes occur in the live plan; application behavior and generated contracts are outside scope. Verified by the complete implementation diff and the synthetic-ledger tests above.

## Optional: Specification changes

None. Product/API specifications and developer guidelines remain unchanged.
