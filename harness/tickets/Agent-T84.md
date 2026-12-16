# Agent-T84. Record explicit run token-usage metadata for token-usage.mjs

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/README.md",
    "harness/roles/lightweight.md",
    "harness/roles/procedures/orchestrator/tool-run.md",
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

The operator must supply every session-log path and interaction mapping by hand when using `harness/scripts/token-usage.mjs`. The run lifecycle already knows the ticket ID. The orchestrating or lightweight agent can also find its explicit session log path from `COPILOT_AGENT_SESSION_ID` and select top-level interaction IDs from `assistant.turn_start` events. The lifecycle should record this explicit metadata when a run starts and completes, and `token-usage.mjs` should consume that record without asking the operator to repeat the mapping.

The new behavior must keep the existing explicit CLI mode. It must fail closed on missing, ambiguous, conflicting, or incomplete metadata. It must not infer ticket attribution from prompt content, timestamps, model names, working directories, plan text, session history, or run-folder names.

## Source

Owner request: "have the run launcher/orchestrator record structured `{ticketId, sessionLogPath, interactionIds}` metadata when it starts and completes a run, then have `token-usage.mjs` consume that explicit record."

Source: owner follow-up context from the completed Agent-T63 run on 2026-12-16, and baseline revision `a4b89b6bd4347ee6856bc75433221d63349dc666`.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket with `changeClass: standard`. Change only the seven exact execution-profile paths. The implementation commit must not change live `harness/plan.md`, application code, API contracts, generated files, dependencies, or the scope gate. Normal tool-managed lifecycle status and closeout changes remain separate from this ticket's implementation.
- The known five-cell ticket-row limitation in `harness/gates/preflight.java` is separate and is already recorded in `learnings/preflight-five-cell-plan-rows.md`. Do not change `harness/gates/preflight.java` or the plan schema in this ticket.
- The Orchestrator core and its selected `harness/roles/procedures/orchestrator/tool-run.md` procedure must agree. Only that selected procedure changes for the full-lane Orchestrator; the selector table, core, and other procedures stay unchanged.
- This applies to tool-managed runs in both lanes that use `harness/scripts/run-ticket.mjs` `start` and `closeout`. Manual full-lane runs do not create lifecycle metadata records and keep their existing workflow. Metadata input is optional at the script interface so existing fixtures and runs without session logs keep working; the role contracts require agents to supply it for recorded tool-managed runs.
- `harness/scripts/run-ticket.mjs` must record metadata only from explicit inputs. It must not read session logs, environment variables, prompt text, plan text, timestamps, model names, working directories, or history to fill metadata. The agent may find its own session log with `COPILOT_AGENT_SESSION_ID` and select explicit top-level `assistant.turn_start` interaction IDs, but it must pass those values explicitly to the lifecycle commands and must not guess unrelated or ambiguous boundaries.
- `harness/scripts/token-usage.mjs` must consume only explicit record fields. It must not infer or repair ticket attribution from prompt content, timestamps, model names, working directories, plan text, session history, or the run-folder name. The existing explicit `--session`, `--interaction`, `--ticket`, `--map`, and `--plan` behavior must stay compatible.

### Structured metadata record

- Use one JSON object with exactly these three keys for both lifecycle records: `ticketId` (a valid ticket ID matching the run's ticket), `sessionLogPath` (a non-empty string stored exactly as supplied), and `interactionIds` (a non-empty array of unique non-empty strings). Reject missing keys, extra keys, wrong types, invalid ticket IDs, empty values, and duplicate interaction IDs.
- `run-ticket.mjs start` writes the start record to `harness/runs/<run-folder>/token-usage.start.json` when metadata options are supplied. `run-ticket.mjs closeout` writes the completion record to `harness/runs/<run-folder>/token-usage.json` only after closeout and merge succeed. Both files are run-local and ignored.
- A recorded run must have both records. Start and completion must agree on `ticketId` and `sessionLogPath`. The completion `interactionIds` must contain every start interaction ID and may add continuation interaction IDs for the run. Do not allow a completion record to drop a start interaction.
- Extend `start` to accept explicit metadata options after the ticket ID: `--session <path>` once and one or more `--interaction <id>` values. Extend `closeout` to accept the same options after the existing run-folder and optional approval arguments. Accept only complete metadata input: reject `--session` without `--interaction`, `--interaction` without `--session`, duplicate or empty values, unknown metadata flags, and malformed option values before any branch, run-folder, ledger, closeout, or merge change.
- When a start record exists, `closeout` must require metadata options and validate them against the start record and run state before any closeout mutation. When closeout metadata options are supplied without a start record, `closeout` must fail before mutation. When neither a start record nor metadata options exist, keep the existing no-metadata behavior and write no completion record.
- A failed start or closeout must not write a misleading record. A failed closeout must leave no completion record. Do not create a completion record when closeout, commit, or merge verification fails. If writing the completion record fails after a successful merge, report the failure and do not report a successful closeout.
- `token-usage.mjs` consumes run records through a new `--run <run-folder>` mode on `report` and `update-plan`. The mode reads the exact files `<run-folder>/token-usage.start.json` and `<run-folder>/token-usage.json` as regular files. It validates both records, their exact schema, and their agreement on `ticketId`, `sessionLogPath`, and the start-to-completion interaction inclusion rule. Missing either file, a start-only run, or any conflict fails closed.
- In `report` mode, `--run` supplies the ticket, session log path, and interaction IDs from the record and produces the same report shape as explicit inputs. Reject more than one `--run` and reject combining `--run` with `--session`, `--interaction`, or `--ticket`.
- In `update-plan` mode, accept one or more `--run` values with `--plan`. Each record supplies one ticket mapping and its session log path. Reject duplicate `ticketId` values across records, conflicting interaction ownership between tickets, and records whose ticket is missing from the plan tables. Keep the plan update behavior, summary recomputation, byte preservation, idempotence, and sorting unchanged. Reject combining `--run` with `--session` or `--map`.
- Update `harness/README.md` with the new lifecycle options, record paths and schema, start and completion consistency rules, failure behavior, and the new `token-usage.mjs` `--run` command forms. State that explicit `--session`, `--interaction`, `--ticket`, and `--map` inputs remain supported for runs without records. Keep the existing sanitized-output, token-measure, and no-inference rules.
- Update `harness/roles/procedures/orchestrator/tool-run.md` and `harness/roles/lightweight.md` to require tool-managed agents to supply explicit session-log and interaction metadata at `start` and `closeout`. State how to obtain their own session-log path and explicit top-level interaction IDs, and require fail-closed handling when the metadata is missing, ambiguous, conflicting, or incomplete. Do not add inference rules, automatic session scanning, or new ticket-attribution sources.

## Lesson provenance

None. This ticket follows the owner request and Agent-T63 follow-up context, not a lesson proposal.

## Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T84.md`
- `harness/tickets/done/Agent-T84.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/README.md`
- `harness/roles/lightweight.md`
- `harness/roles/procedures/orchestrator/tool-run.md`
- `harness/scripts/run-ticket.mjs`
- `harness/scripts/run-ticket.node-test.mjs`
- `harness/scripts/token-usage.mjs`
- `harness/scripts/token-usage.node-test.mjs`

All seven paths are already declarable exact paths in `harness/gates/commit-scope.java` at the recorded baseline. No Ticket-assigned gate extensions are required. Do not change `harness/gates/commit-scope.java` or add declarations.

## Mechanical checks

For full execution, the Implementor runs these checks and the independent Evaluator reruns them. The profile checks add to the runner's automatic checks. They do not replace the required review or acceptance criteria.

Durable automated tests:

| Named regression scenario | Required observable assertion |
| --- | --- |
| `run-lifecycle-metadata-record` | In `harness/scripts/run-ticket.node-test.mjs`, `start` with explicit `--session` and `--interaction` values writes `token-usage.start.json` with exactly `{ticketId, sessionLogPath, interactionIds}` and the run ticket ID. `closeout` with explicit metadata writes `token-usage.json` after success, includes continuation interaction IDs, and keeps both records consistent. A run without metadata options writes neither record and keeps the existing workflow. `run-ticket.mjs` records the supplied path and IDs exactly and does not read or parse the session log. |
| `run-lifecycle-metadata-failures` | In `harness/scripts/run-ticket.node-test.mjs`, partial, duplicate, empty, malformed, unknown, or mismatched metadata fails before relevant branch, run-folder, ledger, closeout, or merge changes. A start record with missing closeout metadata fails closeout. Closeout metadata without a start record fails. Mismatched ticket ID or session log path fails. Completion that drops a start interaction fails. A failed closeout leaves no completion record. A representative valid recorded run succeeds. |
| `token-usage-record-mode` | In `harness/scripts/token-usage.node-test.mjs`, `report --run <run-folder>` and `update-plan --plan <plan-file> --run <run-folder>` consume the two lifecycle records without `--session`, `--interaction`, or `--map`. Results match an equivalent explicit-input run. Multiple `--run` records update multiple tickets. The report stays read-only, and the plan update keeps byte preservation and idempotence. The existing explicit-mode scenarios still pass. |
| `token-usage-record-fail-closed` | In `harness/scripts/token-usage.node-test.mjs`, missing start or completion files, start-only runs, unreadable or non-regular records, malformed JSON, missing or extra keys, wrong types, invalid ticket IDs, empty or duplicate interaction IDs, missing or invalid session logs, start and completion conflicts, duplicate ticket IDs across records, conflicting interaction ownership, missing plan tickets, and mixed `--run` with explicit flags all exit nonzero with `FAIL: ...` diagnostics, no success-shaped stdout, and no plan write. Malformed CLI usage exits 2. A representative valid record succeeds, and the existing manual explicit mode remains accepted. |
| `documented-run-record-workflow` | Public CLI tests exercise the documented `start`, `closeout`, `report --run`, and `update-plan --run` forms and failure cases against synthetic session logs, temporary run folders, and temporary plan fixtures. Review confirms `harness/README.md`, `harness/roles/procedures/orchestrator/tool-run.md`, and `harness/roles/lightweight.md` describe the same options, record schema, failure behavior, and no-inference limits as the implementation. |
| `no-inference-record-attribution` | A synthetic session log with multiple top-level interactions, unrelated interactions, and misleading prompt, model, timestamp, working-directory, and plan text attributes attributes usage only to the explicit record `interactionIds` and ticket. A run-folder name or working directory does not change the record ticket. A missing or invalid record never falls back to scanning logs, other records, plan text, or history. |

Required commands, all from the repository root:

- `node --test harness/scripts/token-usage.node-test.mjs`: exits 0.
- `node --test harness/scripts/run-ticket.node-test.mjs`: exits 0.
- `java harness/gates/commit-scope.java --self-test`: exits 0.
- `java harness/gates/preflight.java --self-test`: exits 0.
- This is harness-only work: no backend or frontend application build or test checks are required. State that explicitly. No API annotations, generated contracts, or dependencies change.
- Confirm `frontend/node_modules/.bin/prettier` is available. Before committing Markdown, run `make -o install format-markdown FILES="harness/README.md harness/roles/lightweight.md harness/roles/procedures/orchestrator/tool-run.md"` for the implementation commit, review the exact changed-file list, and run `git diff --check` and `git diff --cached --check`. If a Markdown path in that commit is different, use exactly that path.
- Check that every relative Markdown link in each changed Markdown file resolves from that file's own directory. Record the result.
- Run `git diff --name-only` for the recorded baseline and implementation commit, and confirm it contains only the seven execution-profile paths. Confirm `harness/plan.md`, `harness/gates/preflight.java`, `harness/gates/commit-scope.java`, and application paths are not changed by the implementation commit. At closeout, the normal lifecycle adds only `harness/plan.md`, `harness/tickets/Agent-T84.md`, and `harness/tickets/done/Agent-T84.md`. Confirm no other file changed.
- Verify tests use synthetic session records, temporary run folders, and temporary plan fixtures only, and that no test or manual verification command changes live `harness/plan.md` token cells or the summary.
- Review that `run-ticket.mjs` records only explicit values and does not parse session logs, and that `token-usage.mjs` consumes only explicit record fields without inference from run-folder names, working directories, prompt content, timestamps, model names, plan text, or history.

## One-time manual verification

None. The public CLI tests cover the lifecycle record writes, record-consumption workflow, failure cases, and explicit-mode compatibility with synthetic inputs. Human-only verification is not required. The operator can later run `token-usage.mjs` against a real completed recorded run after implementation.

## Acceptance criteria

1. `run-ticket.mjs start` records explicit `{ticketId, sessionLogPath, interactionIds}` metadata in `harness/runs/<run-folder>/token-usage.start.json` and `closeout` records the final matching metadata in `harness/runs/<run-folder>/token-usage.json` only after a successful closeout and merge. Both records have the exact required keys and types, use the run ticket ID, and preserve explicit paths and interaction IDs. Runs without metadata keep the existing behavior. Verified by `run-lifecycle-metadata-record`.
2. The lifecycle fails closed on missing, partial, malformed, duplicate, conflicting, or incomplete metadata. Start and completion records must agree on ticket ID and session log path, and completion interaction IDs must include every start interaction ID. Failed start or closeout writes no misleading record, and closeout fails before mutation when metadata is incomplete or conflicting. Verified by `run-lifecycle-metadata-failures`.
3. `token-usage.mjs` supports `--run <run-folder>` for `report` and `update-plan`, consumes both validated lifecycle records, and produces the same report and plan results as equivalent explicit mappings without operator `--session`, `--interaction`, or `--map` input for those runs. Multiple records work for `update-plan`; read-only and plan byte-preservation rules remain unchanged. Verified by `token-usage-record-mode` and `documented-run-record-workflow`.
4. Token-usage record mode fails closed on missing, ambiguous, conflicting, or incomplete explicit metadata and refuses mixed modes. Failures produce visible nonzero diagnostics, no success-shaped stdout, and no plan writes. Existing explicit `--session`, `--interaction`, `--ticket`, and `--map` behavior and tests remain compatible. Verified by `token-usage-record-fail-closed` and the existing token-usage scenarios.
5. Neither lifecycle recording nor token-usage consumption infers ticket attribution from prompt content, timestamps, model names, working directories, plan text, session history, or run-folder names. Lifecycle recording uses only explicit inputs; token-usage uses only explicit record fields and the existing validated session interactions. Verified by `no-inference-record-attribution` and `run-lifecycle-metadata-record`.
6. `harness/README.md`, `harness/roles/procedures/orchestrator/tool-run.md`, and `harness/roles/lightweight.md` document and require the explicit metadata workflow, record schema, `--run` command forms, failure behavior, and no-inference limits, and the documented forms match the implementation. Verified by `documented-run-record-workflow` and documentation review.
7. The implementation commit changes only the seven execution-profile paths and does not change live `harness/plan.md`, `harness/gates/preflight.java`, `harness/gates/commit-scope.java`, application code, API contracts, generated files, or dependencies. All required checks pass, and behavior outside the declared scope remains unchanged. Verified by the complete implementation diff, the named test scenarios, the gate self-tests, and the manual checks.

## Optional: Specification changes

None. Product/API specifications and developer guidelines remain unchanged.
