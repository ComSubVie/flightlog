# Agent-T70. Pilot a short Orchestrator core with conditional procedures

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    ".github/agents/orchestrator.agent.md",
    "harness/README.md",
    "harness/checks/Compliance-03.md",
    "harness/gates/CommitScopeTest.java",
    "harness/gates/commit-scope.java",
    "harness/roles/orchestrator.md",
    "harness/roles/procedures/orchestrator/audit.md",
    "harness/roles/procedures/orchestrator/blocking-child.md",
    "harness/roles/procedures/orchestrator/gate-exceptions.md",
    "harness/roles/procedures/orchestrator/human-acceptance.md",
    "harness/roles/procedures/orchestrator/manual-run.md",
    "harness/roles/procedures/orchestrator/recovery.md",
    "harness/roles/procedures/orchestrator/tool-run.md",
    "harness/token-usage-backlog.md"
  ],
  "checks": [
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/commit-scope.java", "--self-test"]
    },
    {
      "cwd": ".",
      "argv": ["node", "--test", "harness/scripts/run-ticket.node-test.mjs"]
    }
  ]
}
```

## Intent

The full-lane Orchestrator reads one large contract, [`harness/roles/orchestrator.md`](../../roles/orchestrator.md), for every ticket and audit run. Much of it applies only to manual runs, audits, recovery, human acceptance, blocking children, or gate exceptions. An ordinary tool-managed ticket still loads all of it.

At authoring `HEAD` `1075f49f65719cd805ac118e9501758a464ea925`, `wc -w harness/roles/orchestrator.md` reports 15,935 words. The owner's request cites an earlier count of 15,226 words. The size targets below are absolute and meet the 40% reduction against either count.

Item 3 of the [token-usage backlog](../../token-usage-backlog.md) asks for a short mandatory core per role and deterministic selection of conditional procedures, without dropping applicable rules. This ticket is a bounded pilot of that idea for the Orchestrator only. After the change, the Orchestrator reads a short core and then only the procedures that the core selects for the current run. Every existing Orchestrator rule stays in force, with no loss of authority, ownership, evidence, or stop conditions.

## Scope and contract

### General boundaries

- This is a full-lane, tool-managed Agent ticket. Change only the 14 exact paths in the execution profile. Create the new directory `harness/roles/procedures/orchestrator/` only through its seven listed files.
- Change only the Orchestrator contract, its wrapper text, and the named supporting files. Do not change any other role contract or wrapper, application code, product behavior, API contracts, generated files, dependencies, ticket status rules, the manual workflow policy, or the existing acceptance policy.
- Do not resolve unrelated ambiguities or known open issues in the moved text. For example, keep the existing Compliance-06 manifest instruction as it is; Agent-T45 owns that change.
- Prerequisites: none.
- Open tickets [Agent-T45](../Agent-T45.md), [Agent-T63](../Agent-T63.md), [Agent-T66](../Agent-T66.md), and [Agent-T69](../Agent-T69.md) also require edits to `harness/roles/orchestrator.md`; Agent-T66 also names the Orchestrator wrapper. This ticket does not change those tickets. If one of them merges first, its accepted text is part of this run's baseline and must be preserved like every other rule. If this ticket merges first, text those tickets target may move to a procedure file that their profiles do not list. They then need Ticket Author refinement before dispatch.

### Procedure files

Create these seven files. They are role-owned conditional parts of the Orchestrator contract, not separate roles. Start each file with the shared Simple English pointer line, using a link that resolves from the file's own directory.

| File | Load when | Content |
| --- | --- | --- |
| `harness/roles/procedures/orchestrator/tool-run.md` | The ticket has an explicit execution profile (full lane). | Tool-managed full-lane lifecycle mechanics, and closeout and approval details that apply only to tickets with an execution profile. |
| `harness/roles/procedures/orchestrator/manual-run.md` | The ticket has no execution profile. | Manual full-lane ticket mechanics, the manual bookkeeping helpers, and the manual merge checks that apply only to tickets without an execution profile. |
| `harness/roles/procedures/orchestrator/recovery.md` | The run is failed, stopped, or interrupted; the caller asks to continue a failed or stopped ticket; a merge is pending or conflicted; WIP checkpoint recovery is requested; or a role dispatch fails. | Failed, stopped, interrupted, merge-conflict, and WIP recovery, and role-dispatch failure handling. |
| `harness/roles/procedures/orchestrator/human-acceptance.md` | An `awaiting-human` verdict or pause, a human-acceptance record, a verification-only continuation, a human-decision amendment, or an owner requirement change. | Awaiting-human pauses, human-acceptance records, verification-only continuation, human-decision amendments, and owner requirement changes. |
| `harness/roles/procedures/orchestrator/blocking-child.md` | A blocking child is discovered, proposed, or active, or a suspended parent is resumed. | Blocking-child discovery, parent suspension and checkpoints, child execution, and parent resumption. |
| `harness/roles/procedures/orchestrator/audit.md` | The supplied ID resolves to a check under `harness/checks/`. | The complete Compliance audit run procedure and its return and closeout behavior. |
| `harness/roles/procedures/orchestrator/gate-exceptions.md` | The ticket has a `Ticket-assigned gate extensions` list, the ticket authorizes a plan-content exception, or a closeout-only allowance refinement is needed. | Ticket-assigned gate extensions, the authorized plan-content exception and its snapshots, and closeout-only allowance refinement. |

### Procedure selector in the core

The core in `harness/roles/orchestrator.md` must contain the procedure table above, with each file's trigger and a link that resolves from the core. It must state that the procedures are role-owned conditional parts of the Orchestrator contract. The selector must work as follows:

- Load all matching procedures and only those. When several triggers match, load the union.
- Evaluate triggers from the ticket, its execution profile, the check ID, the run state, and any explicit caller instruction. Evaluate them after resolving the ID and again whenever the run state changes (for example, a verdict, pause, stop, failure, continuation request, blocking-child discovery, merge conflict, or owner instruction). Load a newly matching procedure before acting on that event.
- A ticket with an explicit execution profile loads `tool-run.md`. A ticket without a profile loads `manual-run.md`. A check ID loads `audit.md`. Recovery states load `recovery.md`. An awaiting-human pause, human acceptance, verification-only continuation, or owner requirement change loads `human-acceptance.md`. Blocking-child work loads `blocking-child.md`. A gate extension, plan-content exception, or closeout-only allowance refinement loads `gate-exceptions.md`.
- When a loaded procedure or an explicit owner instruction requires mechanics that live in another procedure, load that procedure too. For example, an owner-authorized manual recovery of a stopped tool-managed run uses the manual merge checks. A loaded procedure must not depend on text in a procedure that was not loaded.
- Fail closed. An unknown, ambiguous, or missing trigger state, or a missing or unreadable procedure file, stops the run or requests owner disposition. Never skip a procedure silently.
- Procedures add detail. They cannot weaken the core's safety, ownership, evidence, or acceptance rules; the core governs.
- Keep the existing route behavior: a lightweight route still uses only the lightweight contract, and a routing failure still stops.

### Mandatory core content

The core must keep every rule that applies to every full-lane ticket or audit run. This includes at least:

- Role identity, authority, and non-goals: the Orchestrator never implements and never judges.
- Ticket and check resolution, including the plan groups and ID classification.
- Preflight rules, including captured timestamps and the active-ticket preflight mode, and the draft-marker check.
- Branch and ledger ownership, including the Orchestrator's sole ownership of `Status`, `Done on`, and lifecycle transitions.
- Separation of dispatch and evaluation, and the decision gate.
- Stop conditions, including routing failure and unsupported cases.
- Technical learning capture.
- Learner dispatch and proposal status.
- Evidence and closeout safety boundaries, including the run log, metrics footer, run artifacts, SPEC CHANGE flag, commit-message and merge rules, and "never infer approval from successful checks".
- The exact return block format.
- Every other rule that applies to all Orchestrator runs.
- A named pointer for each rule that other tracked files reference by name through `harness/roles/orchestrator.md`, so the reference still leads to the rule. Examples are the ticket template's "staged readiness procedure" and "bounded closeout-only refinement", and the plan's "closeout and continuation rules".

Move only conditional detail to the procedure files. Place each rule where every situation in which it applies is guaranteed to load it. If no single procedure trigger covers every such situation, keep the rule in the core. Prefer moving text verbatim. Reword only when needed for the selector, links, or cross-references, and keep the meaning identical. Do not duplicate a rule with different wording. Rewrite relative links in moved text so they resolve from the new file.

### Size targets

Measure with `wc -w` from the repository root.

- The new `harness/roles/orchestrator.md` has at most 7,000 words. On 2026-12-14, during the Agent-T70 manual recovery, the owner raised this core cap from 5,000 to 7,000 words because of the Evaluator finding that shared rules belong in the core.
- `harness/roles/orchestrator.md` plus `harness/roles/procedures/orchestrator/tool-run.md` have at most 8,500 words together. This is at least 40% below both the measured 15,935-word baseline and the 15,226-word count in the request.
- Do not drop or weaken a rule to meet a target. If a target cannot be met without loss, keep the rules, do not claim the target, and stop for owner refinement. Report the measured counts and the specific rules that prevent the target in the handoff.

### Rule preservation

- Write a rule inventory at `harness/runs/<run-id>/rule-inventory.md` and reference it from the handoff. It is ignored run evidence, not an implementation path.
- Give one row for each nonblank line of the baseline `harness/roles/orchestrator.md` at the run's recorded baseline SHA. Treat the indented return block as one row. Each row gives the baseline line number, the first words, the destination file and heading, and one disposition: `moved verbatim`, `reworded` (with the reason and why the meaning is unchanged), or `split` (with every destination). No row may be dropped.
- For each row, list the situations in which the rule applies and confirm that the selector loads its destination in each of them.

### Other files

- `.github/agents/orchestrator.agent.md`: change only the sentence that names the complete contract. It must say that the contract is the core `harness/roles/orchestrator.md` plus the procedures that the core selects, and that both are read before execution. Keep the frontmatter byte-identical, including `tools`, `agents`, and the description. Keep the routing paragraph and the other sentences unchanged. Dispatch permissions do not change.
- `harness/README.md`: state briefly, where it names the Orchestrator contract, that the Orchestrator core selects conditional procedures under `roles/procedures/orchestrator/`. Make no other change.
- `harness/checks/Compliance-03.md`: add `harness/roles/procedures/orchestrator/*.md` to the inspection scope. Clarify that, for a role with a core and conditional procedures, the role core and its loaded procedures share ownership of the role contract and must agree, and the wrapper points to the core. Make no other change to its topics, fix rules, commands, report requirements, or cadence.
- `harness/gates/commit-scope.java`: add the seven exact procedure paths to `DECLARABLE_PATHS` in sorted position, and make no other change. Do not add a prefix, wildcard, pattern, built-in file, or other entry. Do not change `ALLOWED_PREFIXES`, `ALLOWED_FILES`, the path patterns, or the evaluation logic.
- `harness/gates/CommitScopeTest.java`: add the fixtures named under Mechanical checks. Keep every existing fixture and its expected result.
- `harness/token-usage-backlog.md`: in the item 3 rows of "Remaining original recommendations" and "Concrete gaps and safety conditions", record this Orchestrator pilot and its measured `wc -w` result: baseline, core, each procedure, core plus `tool-run.md`, and the total of all eight files. Keep item 3 `Partial`. Say that the other roles are not split. Do not change other rows or sections.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T70.md`
- `harness/tickets/done/Agent-T70.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `.github/agents/orchestrator.agent.md`
- `harness/README.md`
- `harness/checks/Compliance-03.md`
- `harness/gates/CommitScopeTest.java`
- `harness/roles/orchestrator.md`
- `harness/roles/procedures/orchestrator/audit.md`
- `harness/roles/procedures/orchestrator/blocking-child.md`
- `harness/roles/procedures/orchestrator/gate-exceptions.md`
- `harness/roles/procedures/orchestrator/human-acceptance.md`
- `harness/roles/procedures/orchestrator/manual-run.md`
- `harness/roles/procedures/orchestrator/recovery.md`
- `harness/roles/procedures/orchestrator/tool-run.md`
- `harness/token-usage-backlog.md`

The five paths before the procedure paths and `harness/token-usage-backlog.md` are already supported exact declarations. The change to `harness/gates/commit-scope.java` uses its existing built-in allowance and is in the profile because this ticket assigns gate extensions. The seven procedure paths are not declarable at authoring time: synthetic probes against the current gate returned `FAIL: out-of-scope path: <path>` when undeclared and `FAIL: unsupported ticket-declared allowance: <path>` when declared. They stay unsupported until this ticket's gate extension is implemented. The list below is the machine-readable record of the seven ticket-assigned gate extensions. The Orchestrator applies its ticket-assigned gate-extension staging procedure.

### Ticket-assigned gate extensions

- `harness/roles/procedures/orchestrator/audit.md`
- `harness/roles/procedures/orchestrator/blocking-child.md`
- `harness/roles/procedures/orchestrator/gate-exceptions.md`
- `harness/roles/procedures/orchestrator/human-acceptance.md`
- `harness/roles/procedures/orchestrator/manual-run.md`
- `harness/roles/procedures/orchestrator/recovery.md`
- `harness/roles/procedures/orchestrator/tool-run.md`

## Mechanical checks

For full execution, the Implementor runs these checks and the independent Evaluator reruns them. The profile checks add to the runner's automatic checks. They do not replace the required reviews or acceptance criteria.

Durable automated tests in `harness/gates/CommitScopeTest.java`:

- `Agent-T70 exact path declared: <path>` and `Agent-T70 exact path undeclared: <path>` for each of the seven procedure paths, using the existing exact-path fixture helper. Declared exits 0; undeclared exits 1.
- `Agent-T70 all procedure paths declared together`: all seven changed and declared exits 0.
- `Agent-T70 other procedure path not covered: <path>`: for each procedure path, changing it while only a different procedure path is declared exits 1.
- `Agent-T70 non-entry rejected: <path>` for `harness/roles/procedures/orchestrator`, `harness/roles/procedures/orchestrator/`, the sibling `harness/roles/procedures/orchestrator/other.md`, and the other-role path `harness/roles/procedures/evaluator/tool-run.md`. Each exits 1 as a changed path with all seven procedure paths declared, and exits 1 when declared as an allowance.
- All existing positive and negative fixtures keep their expected results.

Required commands, all from the repository root:

- `java harness/gates/commit-scope.java --self-test`: passes, including the new fixtures.
- `node --test harness/scripts/run-ticket.node-test.mjs`: the complete suite passes, not a filtered subset.
- Harness-only change: no backend or frontend builds or tests are required.
- Confirm `frontend/node_modules/.bin/prettier` is available. Run `make -o install format-markdown FILES="<exact repo-relative Markdown paths changed in the commit>"`, review the exact changed-file list, and run `git diff --check` and `git diff --cached --check`.
- Record `wc -w harness/roles/orchestrator.md harness/roles/procedures/orchestrator/*.md` and the core plus `tool-run.md` sum in the handoff. The Evaluator reruns the measurement.
- Check that every relative Markdown link in the changed Markdown files resolves from its file's directory, and record the result.
- Compare the gate diff with the baseline: only the seven exact entries are added to `DECLARABLE_PATHS`.
- Compare the wrapper diff with the baseline: frontmatter is byte-identical and only the contract-pointer sentence changes.
- Run `git diff --name-only <baseline>..<implementation>` and confirm it contains only the 14 profile paths.

Required review (manual; not automatable because procedure selection is prose that an agent interprets, and no executable selector exists). The Implementor records a walk-through of each scenario in the handoff. The Evaluator independently traces each scenario through the core's selector text:

- R1 ordinary tool-managed ticket: a full-lane profile with no other trigger loads the core plus `tool-run.md` only.
- R2 manual ticket: no profile loads the core plus `manual-run.md`.
- R3 audit: a check ID loads the core plus `audit.md`.
- R4 failed, stopped, or interrupted run: loads the core, the lane procedure, and `recovery.md`.
- R5 awaiting-human or human acceptance: loads the core, the lane procedure, and `human-acceptance.md`.
- R6 blocking child: loads the core, `blocking-child.md`, and each applicable lane or recovery procedure for the parent and the child.
- R7 gate extension, plan-content exception, or closeout-only refinement: loads the core, the lane procedure, and `gate-exceptions.md`. This ticket's own run is an example: core, `tool-run.md`, and `gate-exceptions.md`.
- R8 combined triggers: for example, a verification-only continuation of a failed manual ticket with a gate extension loads the union of the core, `manual-run.md`, `recovery.md`, `human-acceptance.md`, and `gate-exceptions.md`.
- R9 ambiguous or unknown trigger: an ID that resolves to both a ticket and a check, a malformed profile, an unclassifiable run state, or a missing procedure file stops or requests disposition.
- R10 revise verdict (named in the backlog's item 3 safety boundary): for both the manual and the tool-managed lane, the loaded set contains every baseline rule that applies to a revise verdict.
- R11 rule preservation: section by section, using the rule inventory, every baseline Orchestrator obligation is present. No authority, ownership, evidence, or stop condition is weakened. Each moved rule's destination is loaded in every situation where it applies, and no loaded procedure depends on an unloaded one.
- R12 references: the wrapper, README, and Compliance-03 changes match the new structure. Each named external reference to an Orchestrator rule still leads from `harness/roles/orchestrator.md` to that rule.

## One-time manual verification

None that requires a human. The required review above is performed by the Implementor and independently by the Evaluator from the repository text.

## Acceptance criteria

The Evaluator judges the complete declared scope, not only passing commands.

- `harness/roles/orchestrator.md` is a core that contains the procedure table, the selector rules, and all mandatory core content listed above. The seven procedure files exist with the listed content and resolve from the core (R1–R12).
- The selector loads all and only the matching procedures, loads the union for combined triggers, re-evaluates when the run state changes, and fails closed on unknown, ambiguous, or missing state (R1–R10).
- The rule inventory accounts for every nonblank baseline line with no dropped rule, and the Evaluator confirms no weakening of authority, ownership, evidence, acceptance, or stop conditions (R11).
- Measured with `wc -w`, the core has at most 7,000 words, and the core plus `tool-run.md` have at most 8,500 words. If a target cannot be met without losing a rule, the handoff reports the measured counterexample and the run stops for owner refinement; the target is not claimed as met.
- The gate accepts each new procedure path only when it is exactly declared. It rejects each path when undeclared, the directory with and without a trailing slash, a sibling procedure path, and an other-role procedure path. Existing gate behavior is unchanged (`Agent-T70` fixtures and the full self-test).
- The wrapper's frontmatter and dispatch permissions are unchanged. The wrapper, README, and Compliance-03 describe the core and its selected procedures (R12).
- The backlog's item 3 records the Orchestrator pilot and its measured result, stays `Partial`, and does not claim that other roles are split.
- The complete runner test suite passes. Changed Markdown is formatted, links resolve, and the whitespace checks pass. Only the 14 profile paths change. Other role contracts, wrappers, application code, product behavior, API contracts, dependencies, ticket status rules, manual workflow policy, and acceptance policy are unchanged.

## Optional: Specification changes

None.
