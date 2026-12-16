# Agent-T85. Record explicit token-usage metadata for manual full-lane runs

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/README.md",
    "harness/roles/procedures/orchestrator/manual-run.md",
    "harness/roles/procedures/orchestrator/tool-run.md",
    "harness/scripts/run-ticket.mjs",
    "harness/scripts/run-ticket.node-test.mjs",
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

Agent-T84 added explicit `{ticketId, sessionLogPath, interactionIds}` token-usage records for tool-managed runs through `run-ticket.mjs start` and `closeout`. It also added `token-usage.mjs --run <run-folder>` consumption, but it leaves manual full-lane runs without these records. Manual full-lane runs have no `state.json` and use run folders such as `harness/runs/<ticket-id>-<yyyymmdd-hhmm>`.

Extend the same explicit records to manual full-lane runs. The Orchestrator must be able to record the start and completion metadata in the manual run folder with the same schema, explicit-input, start and completion consistency, fail-closed, and no-inference rules as Agent-T84. `harness/scripts/token-usage.mjs --run <run-folder>` must consume those manual run records without changes to its validation or `--run` mode. Existing tool-managed lifecycle behavior and existing manual workflows for runs without session logs or metadata must stay unchanged.

## Source

Owner request: "Please provide such a follow-up ticket." This follows the owner's observation that Agent-T48 was a manual full-lane run and therefore did not create `token-usage.start.json` or `token-usage.json`.

Source: owner follow-up context from the completed Agent-T84 specification `harness/tickets/done/Agent-T84.md`, and baseline revision `4e60d98dca477663c4d044f5aa733a76ca85811e`.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket with `changeClass: standard`. Change only the six exact execution-profile paths. The implementation commit must not change live `harness/plan.md`, application code, API contracts, generated files, dependencies, `harness/scripts/token-usage.mjs`, or the scope gate. Normal tool-managed lifecycle status and closeout changes remain separate from this ticket's implementation.
- Manual full-lane runs have no `state.json`. They use run folders named `harness/runs/<ticket-id>-<yyyymmdd-hhmm>` and existing manual helpers such as `manual-event`, `manual-manifest`, and `manual-status`. Do not add `state.json` or make the manual workflow tool-managed.
- Add two manual bookkeeping commands to `harness/scripts/run-ticket.mjs`: `manual-token-usage-start <run-folder> --session <session-log> --interaction <interaction-id> ...` and `manual-token-usage-complete <run-folder> --session <session-log> --interaction <interaction-id> ...`. Each command requires exactly one `--session` value and one or more `--interaction` values. Both commands are run-scoped state-changing commands and use the existing manual run-folder validation and `.lifecycle.lock` handling. They do not change `run.log` or `heartbeat`.
- `manual-token-usage-start` writes `harness/runs/<run-folder>/token-usage.start.json` for the validated manual run folder. `manual-token-usage-complete` writes `harness/runs/<run-folder>/token-usage.json`. The records use the exact Agent-T84 schema: one JSON object with exactly `ticketId` (the validated run-folder ticket ID), `sessionLogPath` (stored exactly as supplied), and `interactionIds` (a nonempty array of unique nonempty strings in supplied order). Reuse the existing metadata option parser, record validator, record readers, and atomic JSON write behavior in `run-ticket.mjs`; do not add a weaker manual-only schema or duplicate validation rules.
- The start command must be used when the manual run starts and has an explicit session log and interaction boundaries. The completion command must be used only after the manual closeout commit and merge verification succeed, and before the final `## SPEC CHANGE` and `## Metrics` sections are added to the run log. Both commands fail closed when the metadata is missing, partial, malformed, duplicate, conflicting, or incomplete. Do not infer ticket attribution, session paths, or interaction IDs from prompt content, timestamps, model names, working directories, plan text, session history, or run-folder names beyond the validated run-folder ticket ID. Do not read or parse the session log.
- A recorded manual run must have both records. Start and completion must agree on `ticketId` and `sessionLogPath`. The completion `interactionIds` must contain every start interaction ID and may add continuation interaction IDs for the run. The completion command requires a valid start record and must fail without writing a completion record when the start record is missing, unreadable, non-regular, malformed, has the wrong ticket, or conflicts with the completion metadata. The start command fails without writing a start record when a start record already exists. The completion command fails without writing a completion record when a completion record already exists. Existing record files are never overwritten, including through symlinks or non-regular files.
- Both commands fail before writing on partial options, duplicate or empty values, unknown options, malformed values, missing run folder, invalid run-folder name, `state.json` presence, invalid run log or heartbeat, final-footer presence, or a held `.lifecycle.lock`. A failed write leaves no misleading record and cleans its temporary file. A failed completion leaves no completion record and preserves the start record. A completion record failure must be reported and must not be reported as a successful metadata record.
- Manual runs without session logs or metadata keep the existing manual workflow and write no token-usage records. Existing `manual-event`, `manual-manifest`, `manual-status`, `manual-record-check`, `manual-merge-message-check`, and `manual-merge-check` behavior and record formats stay unchanged. `manual-record-check` must not require token-usage records.
- Preserve all existing tool-managed `start` and `closeout` metadata behavior, schema, validation, and failure behavior from Agent-T84. `harness/scripts/token-usage.mjs` and its `--run` mode stay unchanged and must not weaken validation. Because manual records use the same file names and schema, `report --run <run-folder>` and `update-plan --run <run-folder>` must consume manual run records with the same validation, fail-closed behavior, report shape, plan updates, byte preservation, and idempotence as tool-managed records. Existing explicit `--session`, `--interaction`, `--ticket`, and `--map` behavior stays compatible.
- Update `harness/README.md` to document the new manual helper commands, arguments, record paths and schema, start and completion consistency rules, overwrite and failure behavior, placement before the final footer, no-inference limits, and the unchanged workflow for manual runs without session logs. Replace the stale statements that manual full-lane runs do not create these records, and state that `token-usage.mjs --run` consumes records from tool-managed and manual full-lane runs. Keep the existing sanitized-output, token-measure, and no-inference rules.
- Update the selected `harness/roles/procedures/orchestrator/manual-run.md` procedure to require the explicit manual metadata workflow for a manual full-lane run that has a session log. State how to find the session log path from `COPILOT_AGENT_SESSION_ID` and select explicit top-level main-agent interaction IDs from `assistant.turn_start` events. State the start and completion command placement, consistency, fail-closed, and no-inference rules, and state that manual runs without session logs keep the existing workflow and write no records. Update `harness/roles/procedures/orchestrator/tool-run.md` so its manual-run statement agrees with `manual-run.md`. The Orchestrator core and those selected procedures must agree. Only those two selected procedures change; the selector table, core, and other procedures stay unchanged.
- Do not change application code, API contracts, generated files, dependencies, `harness/gates/preflight.java`, `harness/gates/commit-scope.java`, `harness/scripts/token-usage.mjs`, live `harness/plan.md` token cells or summary, or unrelated tickets. No new ticket-assigned gate extensions are required; all six implementation paths are already exact declarable paths in `harness/gates/commit-scope.java` at the recorded baseline.
- Dependencies: None. This ticket extends the completed Agent-T84 behavior and does not depend on another open ticket.

## Lesson provenance

None.

## Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T85.md`
- `harness/tickets/done/Agent-T85.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/README.md`
- `harness/roles/procedures/orchestrator/manual-run.md`
- `harness/roles/procedures/orchestrator/tool-run.md`
- `harness/scripts/run-ticket.mjs`
- `harness/scripts/run-ticket.node-test.mjs`
- `harness/scripts/token-usage.node-test.mjs`

All six paths are already declarable exact paths in `harness/gates/commit-scope.java` at the recorded baseline. No Ticket-assigned gate extensions are required. Do not change `harness/gates/commit-scope.java` or add declarations.

## Mechanical checks

For full execution, the Implementor runs these checks and the independent Evaluator reruns them. The profile checks add to the runner's automatic checks. They do not replace the required review or acceptance criteria.

Durable automated tests:

| Named regression scenario | Required observable assertion |
| --- | --- |
| `manual-run-metadata-record` | In `harness/scripts/run-ticket.node-test.mjs`, `manual-token-usage-start` on a synthetic manual run folder writes `token-usage.start.json` with exactly `{ticketId, sessionLogPath, interactionIds}` and the validated run-folder ticket ID. `manual-token-usage-complete` writes `token-usage.json` with the same ticket and session path and with continuation interaction IDs that include every start ID. Both records are regular JSON files with the exact schema, supplied values are preserved exactly, the start record is unchanged by completion, and `run.log`, `heartbeat`, and the synthetic session log bytes are unchanged. A manual run without metadata writes neither record and keeps existing manual helper behavior. The helpers accept a synthetic non-JSONL session path without reading or parsing it. |
| `manual-run-metadata-failures` | In `harness/scripts/run-ticket.node-test.mjs`, manual helpers reject partial `--session` or `--interaction`, duplicate or empty values, unknown flags, unexpected arguments, missing or invalid run folders, `state.json` runs, final-footer logs, and a held `.lifecycle.lock` before writing. Missing, unreadable, non-regular, symlinked, malformed, wrong-ticket, or schema-invalid start records fail completion without a completion record. Completion metadata without a start record fails. Start and completion session path mismatches and completion records that drop a start interaction fail. Existing start or completion records are not overwritten. A failed write leaves no misleading record and no temporary file. Representative valid start and completion succeed, and existing tool-managed metadata failure scenarios still pass. |
| `manual-run-record-consumption` | In `harness/scripts/token-usage.node-test.mjs`, `report --run <run-folder>` and `update-plan --plan <plan-file> --run <run-folder>` consume manual run records with synthetic session logs and temporary plan fixtures. For the same session log, ticket, interaction IDs, and initial plan bytes, results match explicit-input mode when only the input source changes from record files to explicit flags. Multiple manual runs update multiple tickets. The report stays read-only, and plan updates keep byte preservation and idempotence. Missing or incomplete manual records fail closed without a plan write. Existing explicit-mode and tool-managed record-mode scenarios still pass. |
| `manual-run-record-no-inference` | Synthetic session logs with unrelated interactions and misleading prompt, model, timestamp, working-directory, plan, and run-folder attributes, plus manual run records, attribute usage only to the explicit record `interactionIds` and record `ticketId`. Manual helpers do not read or parse session logs and do not infer session paths or interaction IDs from prompts, timestamps, models, working directories, plan text, history, or run-folder names beyond the validated run-folder ticket ID. Missing or invalid records never fall back to scanning logs, other records, plan text, or history. |
| `documented-manual-run-record-workflow` | Public CLI tests exercise the documented `manual-token-usage-start`, `manual-token-usage-complete`, `report --run`, and `update-plan --run` forms and representative failure cases against synthetic session logs, temporary manual run folders, and temporary plan fixtures. Review confirms `harness/README.md`, `harness/roles/procedures/orchestrator/manual-run.md`, and `harness/roles/procedures/orchestrator/tool-run.md` describe the same commands, record schema, start and completion consistency, failure behavior, overwrite rule, placement, no-inference limits, manual-run preservation, and `--run` interoperability as the implementation and Agent-T84's unchanged tool-managed rules. |

Required commands, all from the repository root:

- `node --test harness/scripts/token-usage.node-test.mjs`: exits 0.
- `node --test harness/scripts/run-ticket.node-test.mjs`: exits 0.
- `java harness/gates/commit-scope.java --self-test`: exits 0.
- `java harness/gates/preflight.java --self-test`: exits 0.
- This is harness-only work: no backend or frontend application build or test checks are required. State that explicitly. No API annotations, generated contracts, or dependencies change.
- Confirm `frontend/node_modules/.bin/prettier` is available. Before committing Markdown, run `make -o install format-markdown FILES="harness/README.md harness/roles/procedures/orchestrator/manual-run.md harness/roles/procedures/orchestrator/tool-run.md"` for the implementation commit, review the exact changed-file list, and run `git diff --check` and `git diff --cached --check`. If a Markdown path in that commit is different, use exactly that path.
- Check that every relative Markdown link in each changed Markdown file resolves from that file's own directory. Record the result.
- Run `git diff --name-only` for the recorded baseline and implementation commit, and confirm it contains only the six execution-profile paths. Confirm `harness/scripts/token-usage.mjs`, `harness/plan.md`, `harness/gates/preflight.java`, `harness/gates/commit-scope.java`, application paths, API contracts, generated files, and dependencies are not changed by the implementation commit. During closeout, only the normal Orchestrator-owned ledger and ticket artifacts (`harness/plan.md`, `harness/tickets/Agent-T85.md`, and `harness/tickets/done/Agent-T85.md`) plus standard verified learning-topic files, if any, may change outside those paths. Confirm the implementation commit changed no other file.
- Verify tests use synthetic session records, temporary manual run folders, and temporary plan fixtures only, and that no test or manual verification command changes live `harness/plan.md` token cells or the summary.
- Review that the manual helpers record only explicit values and do not parse session logs, that they reuse the Agent-T84 parser, validator, readers, and atomic write behavior rather than duplicating or weakening validation, and that `token-usage.mjs` consumes only explicit record fields without inference from run-folder names, working directories, prompt content, timestamps, model names, plan text, or history.
- Review that the existing tool-managed lifecycle behavior from Agent-T84 remains unchanged by comparing the existing named lifecycle and token-usage record scenarios from `run-ticket.node-test.mjs` and `token-usage.node-test.mjs`; those scenarios must still pass while only the manual recording path is added.

## One-time manual verification

None. The public CLI tests cover manual start and completion recording, failure cases, `--run` consumption, and no-inference behavior with synthetic inputs. Human-only verification is not required. The operator can later run `token-usage.mjs --run` against a real completed manual run after implementation.

## Acceptance criteria

The Evaluator judges full-lane changes.

1. `manual-token-usage-start` records explicit `{ticketId, sessionLogPath, interactionIds}` metadata in `harness/runs/<run-folder>/token-usage.start.json` for a validated manual run folder, and `manual-token-usage-complete` records the final matching metadata in `harness/runs/<run-folder>/token-usage.json`. Both records have the exact Agent-T84 schema and types, use the validated run-folder ticket ID, preserve explicit paths and interaction IDs, and do not change `run.log`, `heartbeat`, or the session log. Manual runs without metadata keep the existing workflow and write no records. Verified by `manual-run-metadata-record`.
2. The manual helpers fail closed on missing, partial, malformed, duplicate, conflicting, or incomplete metadata. Start and completion records must agree on ticket ID and session log path, and completion interaction IDs must include every start interaction ID. Missing, invalid, or conflicting start records block completion; existing records are not overwritten; failed helpers write no misleading record and leave no completion record on failure; lock, run-folder, log, and footer checks run before writes. Verified by `manual-run-metadata-failures`.
3. `token-usage.mjs --run <run-folder>` consumes manual run records without changing `token-usage.mjs`. Comparing the same synthetic session log, ticket, interaction IDs, and initial plan bytes, record mode produces the same report and plan results as equivalent explicit-input mode when only the input source changes. Multiple manual runs work with `update-plan --run`, and read-only, plan byte-preservation, idempotence, and fail-closed missing or incomplete record behavior remain unchanged. Existing explicit and tool-managed record scenarios still pass. Verified by `manual-run-record-consumption` and `documented-manual-run-record-workflow`.
4. Manual recording and token-usage consumption do not infer ticket attribution, session paths, or interaction IDs from prompts, timestamps, model names, working directories, plan text, session history, or run-folder names beyond the validated run-folder ticket ID. The manual helpers do not read or parse session logs, and `token-usage.mjs` uses only explicit record fields. Verified by `manual-run-record-no-inference` and `manual-run-metadata-record`.
5. `harness/README.md`, `harness/roles/procedures/orchestrator/manual-run.md`, and `harness/roles/procedures/orchestrator/tool-run.md` document and require the manual metadata workflow, exact commands, record schema, consistency, overwrite and failure behavior, placement before the final footer, no-inference limits, workflow preservation for runs without session logs, and `--run` interoperability. The Orchestrator core and selected procedures agree, and the documented forms match the implementation and unchanged tool-managed rules. Verified by `documented-manual-run-record-workflow`.
6. Existing tool-managed lifecycle behavior and existing manual workflows without metadata remain unchanged. The existing named scenarios in `run-ticket.node-test.mjs` and `token-usage.node-test.mjs` pass as the baseline for that claim while the new manual workflow is added. Verified by the named test scenarios and review.
7. The implementation commit changes only the six execution-profile paths. It does not change live `harness/plan.md`, `harness/scripts/token-usage.mjs`, `harness/gates/preflight.java`, `harness/gates/commit-scope.java`, application code, API contracts, generated files, dependencies, or unrelated tickets. All required checks pass, and behavior outside the declared scope remains unchanged. Verified by the complete implementation diff, the named test scenarios, the gate self-tests, and the manual checks.

## Optional: Specification changes

None. Product/API specifications and developer guidelines remain unchanged.
