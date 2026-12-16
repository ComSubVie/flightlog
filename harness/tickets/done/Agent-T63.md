# Agent-T63. Record actual ticket token usage with a post-run script

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/README.md",
    "harness/gates/CommitScopeTest.java",
    "harness/gates/commit-scope.java",
    "harness/scripts/run-ticket.mjs",
    "harness/scripts/run-ticket.node-test.mjs",
    "harness/scripts/token-usage.mjs",
    "harness/scripts/token-usage.node-test.mjs"
  ],
  "checks": [
    {
      "cwd": ".",
      "argv": ["node", "--test", "harness/scripts/token-usage.node-test.mjs"]
    },
    {
      "cwd": ".",
      "argv": ["node", "--test", "harness/scripts/run-ticket.node-test.mjs"]
    },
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

The operator needs a manual, local script that records actual token usage for a completed ticket from explicitly selected Copilot session logs. It must produce a read-only sanitized report and, when the operator supplies explicit ticket-to-interaction mappings, update `harness/plan.md` with a trailing `Tokens` column in the one-off ticket tables and a `Ticket token usage` summary. Agent-T48's merged requirements are incorporated into this ticket.

Usage collection is no longer deferred behind a readiness gate. The script must accept explicitly selected local session logs, validate the observed schema, and fail closed on unsupported or incomplete input. It must not run automatically from inside a response and must not add a role, watcher, launcher, or network service.

## Source

Owner request: “Please prepare a ticket that implements this, but check first if the launcher usage can be captured.” Owner decisions recorded during refinement on 2026-12-16 replace the earlier deferral: the manual script updates `harness/plan.md` with ticket token usage when explicitly mapped usage is available, uses explicit local session-log paths and interaction boundaries, supports explicit historical backfill, and runs manually after a run finishes.

Source: bounded read-only check at repository revision `ba7554e2d168a65c16c038dce76711763901afc6` of the active Copilot session log `events.jsonl` selected by `COPILOT_AGENT_SESSION_ID` under the Copilot session-state root: 1,772 `session.usage_record` events with valid integer input/output/cache/reasoning fields and unique `(accounting.sourceSessionId, accounting.usageId)` identities; 37 distinct source sessions; 36 completed subagents; all 36 `subagent.completed.totalTokens` values equal to the sum of their `inputTokens + outputTokens` usage records; every usage record inside an active `assistant.turn_start`/`assistant.turn_end` interval. Usage records usually have `parentId` pointing to `assistant.turn_start`; some auxiliary usage records point to `session.compaction_start`, `session.compaction_complete`, `instruction.update`, or `hook.end` while still inside an active turn. `assistant.turn_start` carries `agentId` (for subagents), `turnId`, `interactionId`, and `parentToolCallId`; `subagent.started` carries `agentId` and `toolCallId`; main-agent usage records have no `agentId` and use the main session identity. A current session contains multiple top-level interactions; one interaction can contain multiple tool/model turns; a ticket run can span multiple interactions, such as implementation and continuation. No actual session UUID or prompt/response content is recorded here.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket with `changeClass: standard`. Change only the seven exact execution-profile paths. The implementation commit must not change live `harness/plan.md`; live token columns and summary are updated only when the operator runs the documented manual command. Normal tool-managed lifecycle status and closeout changes remain separate from this ticket's implementation.
- Do not add an automatic Orchestrator registration requirement, a new role, a background watcher, a launcher, a dependency, or a network service. Do not change `harness/roles/orchestrator.md`, root `README.md`, or `harness/token-usage-backlog.md`. Do not change application code, API contracts, generated artifacts, or policy.
- Prerequisites: the existing Node.js runtime and readable local session logs that the operator explicitly supplies. The script must validate the observed schema and fail closed on unsupported or incomplete input. No extra installation or credentials are required.
- Keep Agent-T48's merged requirements incorporated: a plan token column and plan summary are in scope now, replacing the earlier deferral and merged pointer.

### Script behavior and manual workflow

- Add `harness/scripts/token-usage.mjs` using Node.js built-ins only, with durable tests in `harness/scripts/token-usage.node-test.mjs`. No dependencies, new role, watcher, launcher, or network service.
- Read explicitly supplied local session JSONL paths only. Do not scan all session history, parse launcher console text, infer boundaries from prompt or response content, rely on timestamps alone, or use a network service. Stream JSONL input and diagnose unsupported schemas. Treat a final unterminated JSONL record as incomplete input.
- Support the observed current schema, including `session.usage_record`, `assistant.turn_start`, `assistant.turn_end`, `interactionId`, `agentId`, `parentToolCallId`, `parentId`, `subagent.started`, `subagent.completed`, `accounting.sourceSessionId`, `accounting.usageId`, and `accounting.sequence`.
- Attribute main-agent and dispatched-subagent usage to explicit top-level interaction boundaries using event relationships and active-turn/agent context. Do not use prompt content, timestamps alone, model names, shared working directories, or chronological `parentId` predecessor semantics. `parentId` is not logical request or dispatch ownership. Main-agent usage records have no `agentId` and use the main session identity; subagent usage uses its agent and tool-call relationships.
- Account for auxiliary usage records whose `parentId` points to `session.compaction_start`, `session.compaction_complete`, `instruction.update`, or `hook.end` while still inside an active turn. Include them in attribution instead of silently dropping them. Reject unsupported schemas and incomplete final-response, continuation, compaction, or hook usage with nonzero diagnostics.
- Require completion evidence for every selected turn and subagent. Validate `subagent.completed.totalTokens` against summed `inputTokens + outputTokens` when available. Do not treat a shutdown event or file inactivity as permanent completion because a session can resume.
- Use manual explicit boundaries only. The operator supplies local session-log path(s) and explicit interaction boundary ID(s) per ticket. A ticket run may span multiple explicit interaction IDs or continuations; include all selected interactions and deduplicate request records. When multiple tickets share one interaction, the documented workflow must require separate per-ticket sessions or agents or another unambiguous explicit boundary; do not guess an attribution.
- Token scope is the implementation or evaluation run only, from the run's start through its final response. Exclude ticket-authoring or refinement conversations unless the operator explicitly records those interactions as the ticket boundary. Keep blocking-child ticket usage assigned to the child rather than counted again in the parent. Exclude other tickets, audits, unrelated discussion turns, and pre-existing usage in a reused host session. Historical backfill must support updating existing completed ticket rows when the operator can explicitly map usable session-log interactions to those tickets; do not perform automatic global backfill or inference.
- Define the token measure as the sum of `inputTokens + outputTokens` per unique attributed request. Retain per-model input/output and available cache/reasoning counters separately; do not add cache or reasoning counters again to that measure. Deduplicate using stable request identity, including `accounting.sourceSessionId` and `accounting.usageId` with source identity where needed. Re-reading a source, overlapping continuations, or supplying both parent and subagent logs must not count a request twice. Conflicting records for the same identity are errors.
- Never add cumulative checkpoints such as `session.usage_checkpoint`, shutdown snapshots, context-size counters, run-log estimates, monetary costs, request multipliers, or nano-AIU to token totals. Do not present cost fields or AIU as a currency amount or as tokens. Monetary cost calculation is out of scope.
- Missing, unreadable, malformed middle records, truncated final records, unsupported schemas, invalid token values, ambiguously attributed, or incomplete sources must produce a visible nonzero diagnostic and must not produce a success-shaped report. Do not silently drop bad records, substitute zero, or mix estimates into actual totals. A final unterminated JSONL record is incomplete input.
- Sanitized reports and diagnostics must not include prompt, response, reasoning, tool-output, or credential content. Preserve numeric and identity provenance sufficient to reproduce totals without copying prompts or responses. The report command is read-only. Manual execution after a finished run is acceptable; final-response usage is included only after that response is persisted. Do not label a live snapshot as a complete total, and do not require automatic execution from inside a response.
- Document manual commands that produce a read-only sanitized usage report for one ticket from explicit session-log path(s) and interaction boundary ID(s), and that update `harness/plan.md` for one or more explicit ticket mappings. The implementation defines and documents exact command syntax and exit codes in `harness/README.md`; tests must exercise the documented CLI.

### Plan update requirements

- Add a trailing `Tokens` column after `Done on` to every one-off ticket table (`Bugs`, `Development`, `Features`, `Optimizations`, and `Agents`) if absent. Update each table's header, separator, and ticket rows consistently. Refuse missing, duplicated, ambiguous, malformed, or inconsistent table structure, including a `Tokens` column that is not trailing after `Done on`.
- Add a `## Ticket token usage` summary section if absent, or update it if present; refuse duplicate, ambiguous, or malformed sections. The summary table has group rows for `Bugs`, `Development`, `Features`, `Optimizations`, `Agents`, and `Total`, with recorded-ticket counts and token sums. Recompute counts and sums from the five tables' nonblank integer token cells on every update. The implementation defines and documents the exact summary columns and placement in `harness/README.md`.
- Fill each ticket's `Tokens` cell with its integer total when explicitly mapped usage is available. Leave new or unavailable cells blank, and preserve existing nonblank integer cells for unmapped tickets. Do not infer ticket mappings or token values from plan text, session content, timestamps, or history. Refuse invalid existing values. Update must be idempotent and must not alter `Status`, `Done on`, links, titles, row order, whitespace, or other plan content.
- Preserve all other rows, cells, lifecycle values, links, and plan text byte-for-byte except the required trailing cell additions and summary changes. Existing run-log estimates remain estimates. Historical backfill updates existing completed rows only through explicit ticket mappings.
- Tests use temporary plan fixtures. Do not run the plan-update command against live `harness/plan.md` in the implementation commit. The documented manual command may update the real plan later.

### Runner, gate, and documentation requirements

- Update `harness/scripts/run-ticket.mjs` to tolerate both the current 4-cell ticket rows and migrated 5-cell rows with the trailing `Tokens` column. Preserve the token cell in every lifecycle row update and closeout, and keep existing 4-column behavior compatible. Add or update tests in `harness/scripts/run-ticket.node-test.mjs` for both shapes and preservation.
- Add only the two exact new script paths to the declarable-path set in the already built-in `harness/gates/commit-scope.java`. Do not add a prefix, wildcard, path pattern, or broader policy change. Update `harness/gates/CommitScopeTest.java` with exact positive and negative fixtures for the two new paths and preserve existing gate controls and expectations.
- Update `harness/README.md` with the manual prerequisites, explicit boundary and mapping workflow, report and plan-update commands, final-response and continuation timing, historical backfill, incomplete-source recovery, and the limitation when one interaction covers multiple tickets. Replace the stale statement that existing usage-collection tickets retain readiness conditions so the documentation matches this manual workflow. Keep other documentation outside the execution profile unchanged.

### Lesson provenance

- None. This ticket follows owner decisions and the current session-log schema check, not a lesson proposal.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T63.md`
- `harness/tickets/done/Agent-T63.md`

Additional Orchestrator-closeout-only paths:

- `harness/tickets/Agent-T48.md` — repair only its `[Agent-T63](Agent-T63.md)` relative links so they resolve to the moved parent ticket after Agent-T63 moves to `harness/tickets/done/Agent-T63.md`.

Additional implementation paths:

- `harness/README.md`
- `harness/gates/CommitScopeTest.java`
- `harness/scripts/run-ticket.mjs`
- `harness/scripts/run-ticket.node-test.mjs`
- `harness/scripts/token-usage.mjs`
- `harness/scripts/token-usage.node-test.mjs`

`harness/gates/commit-scope.java` is a built-in changed path and is in the execution profile because this ticket assigns gate extensions; it is not listed as an additional implementation declaration. At revision `ba7554e2d168a65c16c038dce76711763901afc6`, `harness/README.md`, `harness/gates/CommitScopeTest.java`, `harness/scripts/run-ticket.mjs`, and `harness/scripts/run-ticket.node-test.mjs` are already declarable exact paths in `harness/gates/commit-scope.java`. The two new script paths are not declarable yet: bounded probes returned `FAIL: out-of-scope path` when undeclared and `FAIL: unsupported ticket-declared allowance` when declared. The list below is the machine-readable record of the ticket-assigned gate extensions, and the Orchestrator applies its ticket-assigned gate-extension staging procedure.

### Ticket-assigned gate extensions

- `harness/scripts/token-usage.mjs`
- `harness/scripts/token-usage.node-test.mjs`

## Mechanical checks

For full execution, the Implementor runs these checks and the independent Evaluator reruns them. The profile checks add to the runner's automatic checks. They do not replace the required reviews or acceptance criteria.

Durable automated tests in `harness/scripts/token-usage.node-test.mjs` and `harness/scripts/run-ticket.node-test.mjs` must exercise the public CLI and script behavior with synthetic session records and temporary plan fixtures; they must not read the user's real session history. Named durable test scenarios:

| Named regression scenario | Required observable assertion |
| --- | --- |
| `reported-request-totals` | Multiple models' known input/output counts produce the exact integer total and per-model breakdown. Cache, reasoning, context size, checkpoint events, shutdown snapshots, estimates, premium-request cost, multipliers, and AIU do not inflate the token measure, which is `inputTokens + outputTokens` per unique attributed request. |
| `interaction-subagent-attribution` | Current-schema fixtures with multiple top-level interactions, multiple tool/model turns in one interaction, main-agent usage with no `agentId`, dispatched subagents, and auxiliary usage records with `parentId` pointing to `session.compaction_start`, `session.compaction_complete`, `instruction.update`, or `hook.end` inside active turns attribute only the explicit interaction and its complete subagent work. Auxiliary records are included, completion evidence is required, and `subagent.completed.totalTokens` is validated when available. Unrelated interactions are excluded, and attribution does not use prompt content, timestamps alone, or chronological predecessor semantics. |
| `continuation-boundaries-deduplication` | Multiple explicit interaction IDs or continuations are included and deduplicated by `(accounting.sourceSessionId, accounting.usageId)` and source identity. Re-read sources, overlapping logs, and supplied parent plus subagent logs count each request once. Conflicting records for one identity fail. Missing or inferred boundaries fail, authoring interactions and separate blocking-child work are excluded unless explicitly recorded, and an ambiguous shared interaction for multiple tickets is not guessed. |
| `final-response-and-completeness` | Complete persisted final-response usage is included. Live, incomplete, uncorrelated, missing-subagent, resume-after-shutdown, or mismatched-subagent-total inputs refuse a complete report. A final unterminated JSONL record is incomplete input. |
| `source-failure-preservation` | Missing or unreadable logs, malformed middle records, truncated final records, unsupported schemas, invalid token values, and incomplete final, continuation, compaction, or hook usage produce visible nonzero diagnostics without a success-shaped report or zero substitution. A representative supported source succeeds. |
| `sanitized-evidence` | Synthetic sentinel prompt, response, reasoning, tool-output, and credential-like text never appears in reports, diagnostics, or retained output. Required numeric and identity provenance remains sufficient to reproduce totals. |
| `plan-schema-migration-and-summary` | A temporary plan fixture updates header, separator, and ticket rows for all five ticket tables to add a trailing `Tokens` column after `Done on`, adds or updates `## Ticket token usage` with five group rows plus `Total`, and recomputes recorded-ticket counts and token sums. All other plan text, rows, cells, lifecycle values, links, and whitespace remain byte-for-byte unchanged. Missing, duplicate, ambiguous, malformed, or non-trailing structures fail without writes. |
| `plan-explicit-backfill-and-idempotence` | Explicit mappings fill only mapped ticket `Tokens` cells with integer totals, including existing completed rows for historical backfill. Unmapped cells stay blank or keep existing valid integers, and no mapping or value is inferred. Invalid existing values fail without writes. Repeating an identical update is byte-for-byte idempotent, and `Status`, `Done on`, links, and titles remain unchanged. |
| `runner-four-and-five-cell-compatibility` | `harness/scripts/run-ticket.node-test.mjs` covers current 4-cell rows and migrated 5-cell rows for lifecycle transitions and closeout. The 4-cell behavior remains compatible, and the trailing token cell is preserved in every row update and closeout, including a nonblank backfilled value. Malformed cell counts are rejected. |
| `gate-exact-path-support` | `harness/gates/CommitScopeTest.java` proves each new script path passes when exactly declared and fails when undeclared, both pass together when declared, and neighboring or sibling script paths fail as changed paths and as allowances. Existing gate fixtures and controls still pass, and the gate diff adds only the two exact declarable paths. |
| `documented-cli-workflow` | Tests exercise the documented report and plan-update command syntax and exit codes against synthetic session logs and a temporary plan fixture. The report command is read-only and leaves the plan fixture byte-for-byte unchanged; the plan-update command updates explicit mappings and matches the documented behavior. Review confirms `harness/README.md` documents the prerequisites, explicit boundary and mapping workflow, final-response and continuation timing, historical backfill, incomplete-source recovery, and shared-interaction limitation. |

Required commands, all from the repository root:

- `node --test harness/scripts/token-usage.node-test.mjs`: exits 0.
- `node --test harness/scripts/run-ticket.node-test.mjs`: exits 0.
- `java harness/gates/commit-scope.java --self-test`: exits 0, including the Agent-T63 exact-path fixtures.
- `java harness/gates/preflight.java --self-test`: exits 0.
- This is harness-only work: no backend or frontend application build or test checks are required. State that explicitly. No API annotations or generated contracts change.
- Confirm `frontend/node_modules/.bin/prettier` is available. Before committing Markdown, run `make -o install format-markdown FILES="harness/README.md"` for the implementation commit, review the exact changed-file list, and run `git diff --check` and `git diff --cached --check`. If another Markdown path is actually changed in that commit, use exactly that path instead.
- Check that every relative Markdown link in each changed Markdown file resolves from that file's own directory. Record the result.
- Run `git diff --name-only` for the recorded baseline and implementation commit, and confirm it contains only the seven execution-profile paths. Confirm `harness/plan.md` is not changed by the implementation commit. At closeout, the normal lifecycle adds only `harness/plan.md`, `harness/tickets/Agent-T63.md`, and `harness/tickets/done/Agent-T63.md`. Confirm no other file changed.
- Compare the gate diff with the baseline: only the two exact new script entries are added to `DECLARABLE_PATHS` in sorted position, with no prefix, wildcard, pattern, built-in change, or evaluation-logic change.
- Verify token-usage tests use synthetic session records and temporary plan fixtures only, and that no test or manual verification command changes live `harness/plan.md` token cells or the summary.

## One-time manual verification

Implementor-performed: run the documented report command and plan-update command against synthetic multi-interaction session data with exact known main-agent and subagent totals and a temporary plan fixture. Retain commands, exit codes, and the sanitized report under the active run's ignored evidence folder. Confirm the report command is read-only, the plan update adds only the documented trailing column and summary in the fixture, and live `harness/plan.md` receives no token column or summary change from the implementation.

Human-only use after implementation: the operator may run the documented commands manually after a completed run with explicit local session-log path(s), explicit interaction boundary ID(s), and explicit ticket mapping(s), including historical backfill. Include final-response usage only after that response is persisted. This ticket implements and documents the capability; it does not perform or claim a live plan backfill.

## Acceptance criteria

1. The manual `harness/scripts/token-usage.mjs` script and its tests exist, use Node.js built-ins only, and add no dependency, role, watcher, launcher, or network service. There is no remaining readiness gate or deferral. The script accepts explicitly selected local session logs, validates the observed schema, and fails closed on unsupported or incomplete input. Verified by `source-failure-preservation` and `documented-cli-workflow`.
2. The script attributes main-agent and dispatched-subagent usage to explicit interaction boundary IDs using event relationships and active-turn/agent context, includes auxiliary usage records, requires completion evidence, validates subagent totals, and supports multiple explicit interactions or continuations with stable-identity deduplication and conflict detection. It excludes unrelated work and authoring conversations unless explicitly included, and does not infer from content, timestamps alone, or chronological predecessor semantics. Verified by `reported-request-totals`, `interaction-subagent-attribution`, and `continuation-boundaries-deduplication`.
3. The recorded token measure is the sum of `inputTokens + outputTokens` per unique attributed request, with per-model input/output/cache/reasoning counters retained separately and no checkpoints, shutdown snapshots, estimates, costs, multipliers, or AIU added. Missing, unreadable, malformed, truncated, unsupported, unattributed, or incomplete sources produce visible nonzero diagnostics and no success-shaped report. Verified by `reported-request-totals`, `final-response-and-completeness`, and `source-failure-preservation`.
4. Sanitized reports and diagnostics contain no prompt, response, reasoning, tool-output, or credential content and preserve enough numeric and identity provenance to reproduce totals. Verified by `sanitized-evidence`.
5. Manual documented commands produce a read-only report for one ticket and update `harness/plan.md` for one or more explicit ticket mappings. The plan update adds the trailing `Tokens` column after `Done on` to every one-off ticket table if absent, adds or updates the `## Ticket token usage` summary with group rows plus `Total`, fills only explicitly mapped integer totals, supports explicit historical backfill, recomputes summary counts and sums, is idempotent, and preserves all other plan rows, cells, lifecycle values, links, and bytes. It refuses malformed or ambiguous structures and invalid existing values and never infers mappings or values. Verified by `plan-schema-migration-and-summary`, `plan-explicit-backfill-and-idempotence`, and `documented-cli-workflow`.
6. `harness/scripts/run-ticket.mjs` tolerates both 4-cell and 5-cell ticket rows, preserves any trailing token cell in every lifecycle update and closeout, and keeps existing 4-column behavior compatible. Verified by `runner-four-and-five-cell-compatibility`.
7. `harness/gates/commit-scope.java` adds only the two exact new script paths to its declarable-path set, and `harness/gates/CommitScopeTest.java` proves exact positive and negative support while preserving existing controls. Verified by `gate-exact-path-support` and the gate self-tests.
8. `harness/README.md` documents prerequisites, explicit boundary and mapping workflow, report and plan-update commands, final-response and continuation timing, historical backfill, incomplete-source recovery, and the shared-interaction limitation. The stale readiness-condition statement is removed or replaced. No automatic Orchestrator registration is required. Verified by `documented-cli-workflow` and documentation review.
9. The implementation commit changes only the seven execution-profile paths and does not change live `harness/plan.md`. Live token columns and summary are updated only by the documented manual command, and the ticket does not claim a live historical backfill. All required checks pass, and behavior outside the declared scope remains unchanged. Verified by the complete implementation diff, the named test scenarios, and the manual checks.

## Optional: Specification changes

None. Product/API specifications and developer guidelines remain unchanged.
