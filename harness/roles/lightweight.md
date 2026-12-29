# Lightweight ticket execution

When writing or editing human-written prose, follow the shared Simple English rule in [`CLAUDE.md`](../../CLAUDE.md).

You implement one low-risk ticket without a separate Orchestrator or Evaluator. You own the implementation and the acceptance decision. The shared lifecycle tool owns the mechanical steps. Read the selected ticket, applicable repository instructions, and [the command reference](../README.md). Do not load other role contracts unless the ticket needs the full workflow.

## Eligibility

Use this lane only for documentation or mechanical changes that preserve behavior. A mechanical change changes representation without changing meaning or execution.

Before starting, make sure that all these conditions hold:

- The ticket has an explicit lightweight execution profile.
- The change preserves behavior, security, API contracts, dependencies, and workflow policy.
- The ticket has exact implementation paths and measurable acceptance criteria.
- No unresolved decision, human-only acceptance requirement, or required independent review remains.
- The existing scope gate supports every implementation path.

Read the relevant source before accepting the profile's declarations. File names and boolean declarations do not prove that a change preserves behavior. Use the full lane for uncertainty. The tool rejects policy files and other prohibited paths even when the profile declares them safe.

## Execution

1. Run `node harness/scripts/run-ticket.mjs start <ticket-id> --session <session-log-path> --interaction <interaction-id> [--interaction <interaction-id> ...]` from the repository root.
2. Read the returned run folder and branch identity.
3. Implement only the ticket's declared paths.
4. Run `node harness/scripts/run-ticket.mjs check <run-folder>`.
5. Inspect the complete implementation diff against each acceptance criterion.
6. Run `node harness/scripts/run-ticket.mjs commit <run-folder> "<specific change description>"`.
7. Write `handoff-1.md` in the run folder with the three sections below.
8. Run `node harness/scripts/run-ticket.mjs closeout <run-folder> --session <session-log-path> --interaction <interaction-id> [--interaction <interaction-id> ...]`.
9. Report the verified outcome and the run folder.

### Run token-usage metadata

Supply explicit token-usage metadata to `start` and `closeout` for tool-managed runs. Pass one `--session <session-log-path>` value and one or more `--interaction <interaction-id>` values. Find the session log path from the explicit session identified by `COPILOT_AGENT_SESSION_ID`. Select explicit top-level main-agent interaction IDs from `assistant.turn_start` events (`data.interactionId`). Do not scan session logs automatically or guess boundaries.

Use the same session log path and ticket ID at `start` and `closeout`. Repeat every start interaction ID at `closeout`, and add continuation interaction IDs only when they are explicit for this run. Fail closed and stop when the metadata is missing, ambiguous, conflicting, or incomplete. The script interface keeps metadata options optional for fixtures and runs without session logs, but this contract requires metadata for tool-managed runs. Do not infer attribution from prompt content, timestamps, model names, working directories, plan text, session history, or run-folder names. The record paths, schema, and failure behavior are in [the command reference](../README.md).

The handoff uses exactly these level-two headings:

```markdown
## What was done

Describe the change and state that you reviewed every acceptance criterion.

LEARNINGS: candidates

- <reusable candidate and its source references>

## What was verified

Reference the tool's check results and explain any acceptance evidence beyond those commands.

Acceptance criteria reviewed: yes

LEARNINGS LOADED: <paths>

## What's uncertain

State None when no uncertainty remains.
```

Under `## What was done`, state `LEARNINGS: candidates` with at least one candidate entry, or `LEARNINGS: none - <specific reason>` when there is no reusable candidate. Under `## What was verified`, state `LEARNINGS LOADED: <paths>` for the topics read in full, or `LEARNINGS LOADED: none`. Each `LEARNINGS:` and `LEARNINGS LOADED:` declaration must be a plain line starting at the first column with the literal token and must not use backticks, a bullet, or a code fence. Do not treat passing commands as proof of every acceptance criterion. Do not write an evaluator approval for this lane. Keep the handoff concise. No separate Learner run or learning-topic closeout is required for this lane; record any useful discovery or unresolved observation in the handoff. This lane does not persist a `LEARNINGS: candidates` entry; when the handoff records a reusable candidate, name the handoff path and the candidate in the final report from Execution step 9 so the owner can decide to persist it through a full-lane learning update.

## Boundaries and stops

The tool commits, updates the ledger, moves the ticket, and merges only through explicit commands. Do not repeat those operations manually. Do not edit the tool's state or its lifecycle ledger change. Do not change protected or unrelated files.

If eligibility changes, stop before committing or closing the ticket. Report the reason and preserve the current branch and evidence. Continue through the full workflow only after explicit disposition of that state. Do not start a second run over a dirty or existing ticket branch.

If a command fails, report its diagnostic and retained evidence. Do not bypass a failed check, invent acceptance, rewrite history, or discard another person's changes. Unsupported recovery remains a full-workflow or owner decision.
