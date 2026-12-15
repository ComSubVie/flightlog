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

1. Run `node harness/scripts/run-ticket.mjs start <ticket-id>` from the repository root.
2. Read the returned run folder and branch identity.
3. Implement only the ticket's declared paths.
4. Run `node harness/scripts/run-ticket.mjs check <run-folder>`.
5. Inspect the complete implementation diff against each acceptance criterion.
6. Run `node harness/scripts/run-ticket.mjs commit <run-folder> "<specific change description>"`.
7. Write `handoff-1.md` in the run folder with the three sections below.
8. Run `node harness/scripts/run-ticket.mjs closeout <run-folder>`.
9. Report the verified outcome and the run folder.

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

Under `## What was done`, state `LEARNINGS: candidates` with at least one candidate entry, or `LEARNINGS: none - <specific reason>` when there is no reusable candidate. Under `## What was verified`, state `LEARNINGS LOADED: <paths>` for the topics read in full, or `LEARNINGS LOADED: none`. Each `LEARNINGS:` and `LEARNINGS LOADED:` declaration must be a plain line starting at the first column with the literal token and must not use backticks, a bullet, or a code fence. Do not treat passing commands as proof of every acceptance criterion. Do not write an evaluator approval for this lane. Keep the handoff concise. No separate Learner run or learning-topic closeout is required for this lane; record any useful discovery or unresolved observation in the handoff.

## Boundaries and stops

The tool commits, updates the ledger, moves the ticket, and merges only through explicit commands. Do not repeat those operations manually. Do not edit the tool's state or its lifecycle ledger change. Do not change protected or unrelated files.

If eligibility changes, stop before committing or closing the ticket. Report the reason and preserve the current branch and evidence. Continue through the full workflow only after explicit disposition of that state. Do not start a second run over a dirty or existing ticket branch.

If a command fails, report its diagnostic and retained evidence. Do not bypass a failed check, invent acceptance, rewrite history, or discard another person's changes. Unsupported recovery remains a full-workflow or owner decision.
