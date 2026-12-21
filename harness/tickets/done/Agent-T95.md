# Agent-T95. Run declared profile checks before automatic module checks

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/README.md",
    "harness/scripts/run-ticket.mjs",
    "harness/scripts/run-ticket.node-test.mjs"
  ],
  "checks": [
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

Two lesson proposals record the same defect in the shared lifecycle runner. `harness/lessons/lesson-Bug-T22-20261221-0725.md`, Proposal 2 reports that both check attempts in run `Bug-T22-20261221-0725` ran `frontend-test` before `profile-1` (`generateOpenApi`) and `profile-2` (`npm run api:types`); its ticket snapshot told the run to run `./gradlew generateOpenApi` before the frontend tests because `frontend/src/api/schema.test.ts` reads the ignored generated `contracts/openapi.yaml`. `harness/lessons/lesson-Bug-T23-20261221-0745.md`, Proposal 2 reports that both check attempts in run `Bug-T23-20261221-0745` ran `frontend-test` before `profile-1` (`generateOpenApi`), and that `frontend/src/api/schema.test.ts` reads the ignored `contracts/openapi.yaml` directly.

In `harness/scripts/run-ticket.mjs`, the `check` command appends the `profile-${i + 1}` commands after the automatic backend and frontend module commands. A declared generation step therefore cannot supply a generated file to the automatic test step on a clean checkout or after a stale generation.

This ticket reconciles both duplicate proposals into one requirement. It changes the runner command order, updates the matching `harness/README.md` command reference, and adds a durable runner fixture. This is not a role-contract split change. No report source exists for this ticket.

## Scope and contract

- This is a full-lane, tool-managed Agent ticket with `changeClass: standard`. Change only the three exact implementation paths in the execution profile. Do not change any other file during implementation. Do not create a new role, procedure, script, template, gate, or test file. Do not add a dependency, network service, watcher, or launcher. Do not change backend or frontend application behavior, API contracts, generated contracts or types, or other tickets.
- This ticket is not a role-contract split change and does not change any role contract or role procedure. No selected procedure path changes, and no role or procedure path is listed under `Scope-gate allowances`.
- Scope-gate classification: all three exact implementation paths are exact declarable paths in the current `harness/gates/commit-scope.java`, not built-in paths. List all three under `Additional implementation paths` and in `Execution profile.paths`. No gate change, new declarable path, or ticket-assigned gate extension is requested. Do not edit the gate, allowances input, scope rules, or prefix rules.

### Runner command order

In `harness/scripts/run-ticket.mjs`, change the `check` command so it adds the `profile-${i + 1}` commands in their declared order before the automatic backend and frontend module commands. Place the profile commands at the start of the check command list, before the automatic `backend-test`, `backend-checkstyle`, `frontend-typecheck`, `frontend-test`, and `frontend-build` commands. Keep the existing relative order of all automatic module commands, the committed `format-markdown-check` command, and the `git-diff-check`, `git-diff-cached-check`, and `git-diff-baseline-check` commands unchanged.

Keep all of these behaviors unchanged:

- Markdown formatting: the working-tree `format-markdown` write before the fingerprint capture and the committed `format-markdown-check` command.
- Scope checks, path collection, pass and cumulative change checks, and repository fingerprint checks.
- Whitespace checks.
- Check-attempt numbering, log file names and command indexes, `run.log` bullets, and retention of command arguments, working directories, exit statuses, and output.
- Failure behavior: a failing profile command stops the check with its `profile-N` name and exit status, later commands do not run, earlier success is invalidated, and the failure is logged.
- The rule that a check fails when its commands change repository inputs. Profile commands remain part of the checked command set, and any repository input change still produces `check commands modified repository inputs; evidence rejected`.
- The `check-topics` command, which still does not rerun automatic or profile check commands.
- The commit-scope gate and its rules. Do not change `harness/gates/commit-scope.java`, the commit-scope command, or the gate's allowance behavior.

### README check command reference

In `harness/README.md`, in the paragraph beginning ``Run `check` after implementation and before `commit`.``, update the sentence `The command runs scope checks, automatic module checks, Markdown formatting, whitespace checks, and declared additional commands.` so it states that declared profile checks run in their listed order before the automatic module checks. Keep the description of scope checks, automatic module checks, Markdown formatting, whitespace checks, and declared profile checks, and keep the rest of the paragraph and document unchanged.

### Runner fixture

In `harness/scripts/run-ticket.node-test.mjs`, add a fixture that proves one profile check runs before an automatic frontend check. Use a temporary repository fixture with a changed path under `frontend/` so the automatic frontend checks include `frontend-test`, and with a declared profile check in the execution profile. Run `check` and assert from the retained `check-N` command logs that the `profile-1` command runs before the automatic `frontend-test` command, or use an equivalent observable dependency such as a marker that the profile check writes and the automatic frontend check requires. If the fixture declares more than one profile check, assert that they keep their declared order. Keep the existing profile-check, automatic module check, failure, fingerprint, formatting, and scope tests passing. Do not weaken automatic checks or remove a check from the runner.

### Lesson provenance

- `harness/lessons/lesson-Bug-T22-20261221-0725.md`, Proposal 2: pending; not applied.
- `harness/lessons/lesson-Bug-T23-20261221-0745.md`, Proposal 2: pending; not applied.

These two proposals are duplicate descriptions of one requirement and are reconciled into the single requirement above. Proposal 1 of each lesson is out of scope. No lesson file is edited or marked applied during implementation.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T95.md`
- `harness/tickets/done/Agent-T95.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/README.md`
- `harness/scripts/run-ticket.mjs`
- `harness/scripts/run-ticket.node-test.mjs`

All three paths are exact declarable paths in the current `harness/gates/commit-scope.java`. None is built in. Each path is listed in `Execution profile.paths` and here. No selected role procedure path changes. No ticket-assigned gate extension is requested.

## Mechanical checks

For full execution, the Implementor runs these checks and the independent Evaluator reruns them. The profile checks add to the runner's automatic checks. They do not replace the acceptance criteria.

Durable automated tests:

- `declared profile checks run before automatic frontend checks` in `harness/scripts/run-ticket.node-test.mjs`: the fixture has a changed `frontend/` path and one declared profile check. The test runs `check` and asserts that the retained `check-N` logs show the `profile-1` command before the automatic `frontend-test` command, either by the command index in the log file names or by an equivalent observable dependency. The test also confirms that the automatic frontend checks still run for a frontend change. If more than one profile check is declared, the logs must show their declared order. Existing `node --test harness/scripts/run-ticket.node-test.mjs` scenarios for check success, failure, invalidated state, fingerprint changes, formatting, scope, and profile checks continue to pass.
- Existing failure behavior remains covered: a failing profile check stops the check with `profile-N failed (exit ...)`, keeps the logs, invalidates the check state, and blocks `commit` until a fresh successful check.

Standard project checks (retain only those that apply):

- `node --test harness/scripts/run-ticket.node-test.mjs`: exits 0.
- `java harness/gates/commit-scope.java --self-test`: exits 0. Confirm the changed paths keep their exact declarable-path behavior and the gate is unchanged.
- `java harness/gates/preflight.java --self-test`: exits 0.
- This is harness-only work: no backend or frontend application build or test checks are required. State that explicitly. The changed paths are under `harness/`, so the runner does not add automatic backend or frontend module checks. Do not run unrelated application build or test commands for this ticket.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure, including paragraph boundaries at the named `harness/README.md` paragraph.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="harness/README.md"` from the repository root, review the exact changed-file list, and run `git diff --check`.
- Scope-gate classification check: confirm `harness/README.md`, `harness/scripts/run-ticket.mjs`, and `harness/scripts/run-ticket.node-test.mjs` are exact declarable paths in the current `harness/gates/commit-scope.java` and none is built in. Confirm no gate, allowance input, or scope source changes.
- Text review: inspect the `run-ticket.mjs` `check` command, the updated `harness/README.md` sentence, and the new node test fixture against every requirement in this ticket. Confirm the profile commands run in declared order before automatic backend and frontend module commands, all preserved checks and failure behavior are unchanged, the README sentence states the order, and neither lesson's Proposal 1 is implemented.
- Changed-path review: run `git diff --name-only` between the recorded baseline and the implementation commit and confirm it contains only `harness/README.md`, `harness/scripts/run-ticket.mjs`, and `harness/scripts/run-ticket.node-test.mjs`. At closeout, the ticket move and ledger update add only `harness/plan.md`, `harness/tickets/Agent-T95.md`, and `harness/tickets/done/Agent-T95.md`, plus standard verified learning-topic files when present. Confirm no other file changed.

## One-time manual verification

None. The Implementor and Evaluator verify the runner order, README sentence, and fixture with the named node test and source review. No human-only check applies.

## Acceptance criteria

- The `check` command runs declared `profile-1`, `profile-2`, and later profile commands in their declared order before the automatic backend and frontend module commands. Automatic module commands, committed Markdown check, whitespace checks, scope checks, fingerprint checks, attempt numbering, logging, and failure behavior keep their existing behavior. A check still fails when its commands change repository inputs, and the commit-scope gate is unchanged.
- The `harness/README.md` paragraph beginning ``Run `check` after implementation and before `commit`.`` states that declared profile checks run in their listed order before the automatic module checks. The rest of that paragraph and the document are unchanged.
- The new fixture in `harness/scripts/run-ticket.node-test.mjs` proves one declared profile check runs before an automatic frontend check, keeps declared profile order when multiple profile checks are declared, and the complete `node --test harness/scripts/run-ticket.node-test.mjs` suite passes.
- Only the three execution profile paths change during implementation. At closeout, the ticket move and ledger update add only `harness/plan.md`, `harness/tickets/Agent-T95.md`, and `harness/tickets/done/Agent-T95.md`, plus standard verified learning-topic files when present. No role contract, role procedure, other procedure, gate, wrapper, check, template, application code, API contract, generated file, dependency, lesson file, or other ticket changes. Proposal 1 of both source lessons is not implemented.
- Both gate self-tests exit 0, the named node test command exits 0, the changed `harness/README.md` is Prettier-formatted with no whitespace errors, and no unrelated application build or test checks are required.
- For lesson-provenance work, each exact proposal association is reconciled only after an independent passing evaluation and current owning-document verification. Verify both ticket and owning-document links resolve, preserve tracked or unresolved status for failed, stopped, awaiting-human, partial, ambiguous, or unverified work, and make retries idempotent. The Orchestrator records any follow-up ticket link or verified owning-document evidence and disposition; the Implementor does not edit lesson files or mark proposals applied.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
