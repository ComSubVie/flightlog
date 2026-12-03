# Agent-T63. Record actual ticket token usage with a post-run script

## Intent

Run logs currently retain token estimates, while the plan has no Token cost column and the harness does not yet have a demonstrated reliable source for complete actual token collection. The owner merged [Agent-T48](Agent-T48.md) into this ticket and deferred the work until reliable collection is demonstrated. Do not add a plan column as part of this ticket, and do not begin implementation before the readiness prerequisite is met.

## Source

Owner request: “Please prepare a ticket that implements this, but check first if the launcher usage can be captured.”

The read-only feasibility check on 2026-11-15, at repository revision `ab4176669ec8f7029bacea8cc81269dfe271cd4d`, confirmed actual usage is readable in this installed Copilot SDK host's session log while the session is active. The observed `session.usage_record` events contain a `data.usage` object with model identity, `inputTokens`, `outputTokens`, cache and reasoning counters, and accounting identity including `accounting.sourceSessionId`, `accounting.sequence`, and `accounting.usageId`. The same parent log includes subagent usage with distinct source session IDs and an envelope `agentId`. Repeated `session.usage_checkpoint` and `session.shutdown` events contain cumulative metrics; they are not additional requests.

Usage records do not themselves contain a turn ID. Main-agent turn-start/end events carry `data.turnId`; subagent start/completion events carry an envelope `agentId` and `data.toolCallId`. A sampled completed main response persisted its usage record before its turn-end event. These are candidate boundaries and correlation inputs, not evidence that every arbitrary historical run can be reconstructed. The envelope `parentId` is a chronological predecessor, not logical request or dispatch ownership, and must not be used as such.

No `copilot` executable resolved on the inspected PATH, and no repository-owned launcher was found. Capturing a standalone launcher's stdout was therefore not demonstrated and is not a prerequisite: the verified source is the SDK host's structured session records. The existing Orchestrator claim that nothing inside a run can read real usage is too broad for this host. This check proves source availability and schema, not complete attribution of any historical ticket.

## Scope and contract

### Deferral and readiness gate

- Owner instruction on 2026-12-02: “Merge Agent-T48 and Agent-T1. It will probably not be implemented since token cost seems to be not available to the harness. Only add the column after token collection is reliably implemented.” The owner clarified: “It should be deffered.”
- This merged ticket is deferred. Before starting a ticket run or creating an implementation branch, the Orchestrator must verify through a bounded, read-only check that a supported Copilot SDK host exposes completed usage records after the response, with actual input/output token counts, stable request identities, reliable coordinator/subagent attribution and completion boundaries, and coverage of the final response and continuations. The check must demonstrate repeatable, complete accounting without relying on prompt or response content. The Orchestrator records sanitized evidence in the run log if the gate passes; if it fails, stop before branch/run creation and report the exact unsupported or unverified capability. The existing sampled event-schema observation in this ticket's Source section does not meet this gate by itself.
- If any part of the readiness gate cannot be demonstrated, do not dispatch an Implementor, create a branch, or edit the plan schema. Leave the ticket `to-do`, report the specific unsupported or unverified capability, and keep the work deferred.

### Supported workflow and deliverables

- Add `harness/scripts/token-usage.mjs` using Node.js built-ins only, with durable tests in `harness/scripts/token-usage.node-test.mjs`. Do not add a dependency, another role, a background watcher, or a new launcher.
- Provide documented commands to register a run's usage boundary before dispatch, register subsequent continuation turns, and produce a read-only accounting report. Do not provide a plan-finalization command or change `harness/plan.md` in this ticket. Define exact command syntax and exit codes in the implementation and owning documentation.
- Use explicitly supplied local session-log paths, not launcher console-text parsing, a global history scan, or a network service. Stream JSONL input. Support the observed `session.usage_record` schema and explicitly diagnose unsupported schemas.
- Update `harness/roles/orchestrator.md` to register accounting boundaries at run entry and on continuation and preserve the association when pausing. Update `README.md` with prerequisites, invocation, provenance, and recovery instructions. Explain that reports are incomplete until the SDK response and its usage records have been persisted; this ticket does not promise automatic execution after an agent has returned.
- Actual accounting for the final response cannot be claimed from inside that same response. The coordinator must not label a live snapshot as the complete total.

### Attribution and accounting

- Keep a minimal machine-readable association manifest and sanitized usage report in each ignored `harness/runs/` run folder. Capture exact host session/turn boundary event identities and the dispatch, agent, and request/source identities needed to associate coordinator and all dispatched subagent usage. Validate associations against same-agent event ordering and dispatch lifecycle metadata; do not assume usage records have turn IDs or treat chronological predecessor pointers as logical ownership. A timestamp window, model name, ticket ID inferred from conversation prose, or shared working directory alone is insufficient attribution.
- Register each continuation explicitly, whether it reuses a run folder or creates a new run. Include prior attempts belonging to the ticket exactly once. Keep blocking-child tickets' usage assigned to the child rather than counted again in the parent. Exclude other tickets, audits, unrelated discussion turns, and pre-existing usage in a reused host session.
- Account for every selected coordinator turn and all its dispatched subagent work. Establish a verifiable completion boundary for each selected turn and its usage records, including final-response accounting. If the supported host exposes no reliable completeness or parent/child correlation signal for an observed case, report that limitation and refuse a complete actual total; do not infer completeness from file inactivity or a shutdown event alone. A session can resume after shutdown.
- Deduplicate actual request records using their stable accounting identity, including source session identity where needed. Re-reading a source, overlapping continuation inputs, or supplying both a parent log and a subagent log must not count the same request twice. Conflicting records for the same identity are errors. Never add cumulative checkpoints, shutdown snapshots, context-size counters, or run-log estimates to request totals.
- Define the recorded token measure as the sum of reported `inputTokens + outputTokens` for unique attributed requests. Retain per-model input/output and available cache/reasoning counters separately in the sanitized report; do not add cache or reasoning counters again to that measure. Preserve source identity and provenance sufficient to reproduce the sum without copying prompts or responses.
- Distinguish token counts from money and premium-request billing. A usage field named `cost`, request multipliers, or nano-AIU must not be presented as a currency amount or added to tokens. Monetary cost calculation is out of scope.
- Missing, unreadable, malformed, truncated, unsupported, ambiguously attributed, or incomplete sources produce a visible nonzero diagnostic and do not produce a success-shaped report. Do not silently drop bad records, substitute zero, or mix estimates into an actual total. A final unterminated JSONL record is incomplete input, not an invitation to ignore it.

### Plan-column deferral and preservation

- Do not add a Token cost/usage column, change any plan table schema, or write a token total to `harness/plan.md` in this ticket. Keep run-specific actual totals and provenance in the ignored usage report; preserve existing run-log estimates as estimates and do not backfill historical tickets.
- Only after this token-collection workflow has been implemented and independently verified as reliable may a separate owner-approved follow-up add a plan column and define its table-wide scope and update process. Any future column must represent a token count, not a monetary amount. That follow-up is not part of this ticket, regardless of when this ticket is implemented.
- At authoring, this ticket's plan row is `to-do`. During a future run, its status and `Done on` may change only through normal Orchestrator lifecycle closeout; protect every other live row and cell. No plan-content or schema edit is authorized here.
- Prerequisites after the readiness gate: the project's existing Node.js runtime and readable, explicitly identified SDK session logs. No extra installation or credentials are required.

### Lesson provenance

None. This ticket follows the owner's request, not a lesson proposal.

### Scope-gate allowances

- `README.md`
- `harness/roles/orchestrator.md`
- `harness/scripts/token-usage.mjs`
- `harness/scripts/token-usage.node-test.mjs`

The two new script paths are not currently declarable. Authorize a narrowly scoped edit to the already built-in `harness/gates/commit-scope.java` to add exactly those paths to its declarable-path set. Do not broaden an allowed prefix or otherwise change scope policy. Ignored manifests, reports, and per-run evidence are not implementation-commit paths.

## Mechanical checks (the Evaluator re-runs)

Run `node --test harness/scripts/token-usage.node-test.mjs` and `java harness/gates/commit-scope.java --self-test`. The durable test suite must exercise the public script interface with synthetic session records and temporary plan fixtures for the no-mutation scenario; it must not read the user's real session history.

| Named regression scenario | Required observable assertion |
| --- | --- |
| `reported-request-totals` | Multiple models' known input/output counts produce the exact integer sum and per-model breakdown; cache, reasoning, context size, premium-request cost, and cumulative snapshots do not inflate tokens. |
| `run-turn-and-subagent-attribution` | A reused session containing unrelated turns, selected coordinator turns, and correlated subagents counts only the selected run's complete work; unrelated work and a separate blocking child remain excluded. |
| `continuation-and-replay-deduplication` | Same-folder resumes, new-run continuations, repeated inputs, and overlapping parent/child log records count each attributed request once; conflicting identities fail. Estimates and pause snapshots do not contribute to actual totals. |
| `final-response-and-completeness` | Complete persisted final-response usage is included in the report; live, incomplete, uncorrelated, or missing subagent accounting refuses a complete report. A shutdown followed by resumed work is not mistaken for permanent completion. |
| `source-failure-preservation` | Missing/unreadable logs, malformed middle records, truncated final records, unsupported schemas, and invalid token values produce nonzero diagnostics without a success-shaped report; a representative supported source succeeds. |
| `reporting-no-plan-mutation` | The report command leaves a temporary plan fixture byte-for-byte unchanged; invoking a `finalize` command returns a nonzero usage diagnostic and also leaves it unchanged. This ticket adds no Token cost/usage column. |
| `sanitized-evidence` | Synthetic sentinel prompt, response, reasoning, tool-output, and credential-like text never appears in reports or diagnostics; required numeric and identity provenance remains sufficient to reproduce totals. |
| `documented-workflow-and-exact-scope` | The documented register/report commands are exercised by CLI fixtures. The existing gate self-test still passes, the two declared script paths are accepted when declared, and an undeclared sibling script remains rejected. |

This is harness-only work: no backend or frontend application build/test checks are required. No API annotations or generated contracts change. Before committing Markdown, confirm the repository-local formatter exists and run `make -o install format-markdown FILES="README.md harness/roles/orchestrator.md harness/tickets/Agent-T63.md"` with only paths actually changed in that commit, followed by `git diff --check`. Do not include `harness/plan.md` in this ticket's implementation commit.

## One-time manual verification

Implementor-performed: run the documented register/report sequence against synthetic multi-run data with exact known coordinator/subagent totals. Retain commands, exit codes, and sanitized report under the active run's ignored evidence folder. Confirm reporting is read-only and no plan cell or table schema changes.

Pre-dispatch Orchestrator check: satisfy the readiness gate above using only an explicitly selected, completed SDK session and bounded host evidence. Confirm post-response access, stable request identity, coordinator/subagent attribution, and complete final-response and continuation boundaries; record only sanitized field-shape and correlation evidence if a run proceeds. Do not launch paid/model requests, copy prompt or response content, or scan unrelated sessions. If any capability is unsupported or unverified, do not dispatch this ticket; report the exact blocker and leave it deferred.

Implementor-performed, read-only host compatibility check after dispatch is permitted: inspect only explicitly selected SDK session records, confirm the supported parser recognizes the demonstrated source schema, and retain sanitized evidence. Do not claim complete actual usage while a response is active or inspect unrelated sessions.

## Acceptance criteria (the Evaluator judges)

1. The ticket is not dispatched until the Orchestrator's readiness gate is satisfied. If it is not, the ticket remains `to-do` with no branch or implementation changes. Verified by the pre-dispatch Orchestrator check.
2. A documented script, not a new role or launcher, records complete attributable actual request-token usage for a finished synthetic ticket, including coordinator, subagents, and prior ticket attempts, with the exact sum and provenance defined above. Verified by `reported-request-totals`, `run-turn-and-subagent-attribution`, and `continuation-and-replay-deduplication`.
3. The workflow accounts for final-response timing explicitly and never labels incomplete or ambiguous coverage as a complete actual total. Unsupported or corrupt input is an explicit failure, not a success-shaped fallback. Verified by `final-response-and-completeness` and `source-failure-preservation`.
4. Reporting is read-only and does not change `harness/plan.md`; this ticket adds neither a Token cost/usage column nor a plan-finalization command. Any column change requires a separate follow-up after collection is reliably implemented and independently verified. Verified by `reporting-no-plan-mutation` and `documented-workflow-and-exact-scope`.
5. The retained report is sufficient to reproduce per-model totals without disclosing session content or inventing monetary costs. Verified by `reported-request-totals` and `sanitized-evidence`.
6. Orchestrator and usage guidance describe the implemented register/report commands, supported source, registration/continuation boundaries, and truthful incomplete-accounting recovery. Exact script-path gate support is added without broader permission. Verified by `documented-workflow-and-exact-scope`, the gate self-test, and the manual checks.
7. No plan-column, token-cell, or table-schema change is made; only normal Orchestrator lifecycle cells may change. Existing run-log estimates and historical evidence are preserved. Application behavior and generated contracts are outside scope. Verified by `reporting-no-plan-mutation` and the complete implementation diff.

## Optional: Specification changes

None. Product/API specifications and developer guidelines remain unchanged.
