# Ticket execution

When writing or editing human-written prose, follow the shared Simple English rule in [`CLAUDE.md`](../CLAUDE.md).

The harness has two execution lanes. The lightweight lane uses one agent for low-risk work. The full lane keeps independent implementation and evaluation. Both lanes can use the same lifecycle tool.

The tool automates mechanical work, not judgment. An agent still decides whether the ticket is eligible and whether the change meets its acceptance criteria. The tool does not launch models, infer acceptance, or claim that a declaration proves safety.

The commit-scope and preflight self-tests are in [CommitScopeTest.java](gates/CommitScopeTest.java) and [PreflightTest.java](gates/PreflightTest.java). Run them from the repository root with `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test`. Each command compiles its gate and tests into a temporary directory.

The [Ticket Author wrapper test](gates/TicketAuthorWrapperTest.java) checks the wrapper's static configuration. Run it from the repository root with `java harness/gates/TicketAuthorWrapperTest.java`. It does not test the wrapper in a VS Code session.

## Route a ticket

From the repository root, run:

```sh
node harness/scripts/run-ticket.mjs route Dev-T26
```

Replace `Dev-T26` with the selected ticket ID. The command reports a `lane` and a `mode`. A missing profile reports `lane: full` and `mode: manual`. A valid profile reports `mode: automated`. A malformed profile stops routing. Compliance checks retain their existing audit workflow.

For a lightweight ticket, read [the lightweight contract](roles/lightweight.md). Do not load the full role contracts. For a full ticket, read [the Orchestrator contract](roles/orchestrator.md); its core selects conditional procedures under `roles/procedures/orchestrator/`. Agent wrappers perform this routing before loading detailed role instructions.

## Declare an execution profile

An execution profile is a JSON block in the authoritative ticket. The Ticket Author owns its requirements and exact paths. Add the block under an `## Execution profile` heading. Keep only one profile.

This example qualifies only when the actual README edit preserves meaning and meets every eligibility condition:

````markdown
## Execution profile

```json
{
  "lane": "lightweight",
  "changeClass": "documentation",
  "paths": ["README.md"],
  "checks": [],
  "noBehaviorChange": true,
  "noSecurityChange": true,
  "noApiChange": true,
  "noDependencyChange": true,
  "noPolicyChange": true
}
```
````

Use `mechanical` for a representation-only source change. Use `full` with `changeClass` set to `standard` for other work. Full profiles do not require the five lightweight declarations. An example full profile is:

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": ["backend/src/main/java/example/OwnedFile.java"],
  "checks": [
    {
      "cwd": "backend",
      "argv": ["./gradlew", "test", "--tests", "example.OwnedBehaviorTest"]
    }
  ]
}
```

Replace the example paths and checks with actual ticket requirements. Every path is exact and relative to the repository root. Directories, traversal, glob patterns, and symlinks are not implementation allowances. The existing commit-scope gate remains authoritative. A profile does not make an unsupported path declarable.

Each check contains a working directory and an argument array. The tool executes the array directly, without a shell. List all additional ticket-required commands. Keep explicit manual or generated-contract review requirements in the ticket. An empty `checks` array does not remove automatic module checks or semantic acceptance criteria.

The lightweight lane excludes behavior, security, API, dependency, and workflow-policy changes. It also excludes policy files, harness files, agent definitions, generated contracts, build configuration, and dependency manifests. It cannot waive required independent review or human-only acceptance. If any condition is uncertain, select the full lane.

## Run shared lifecycle commands

The tool needs the repository's existing Node.js runtime, Java 25, Git, and the backend and frontend toolchains. Markdown formatting needs the installed repository-local Prettier executable. The tool never installs dependencies.

Start from a clean checkout on the intended merge target:

```sh
node harness/scripts/run-ticket.mjs start Dev-T26
```

The command runs preflight, checks scope support, creates the ticket branch, and creates a unique ignored run folder. It records the target branch, baseline, ticket identity, profile, timestamps, and heartbeat. It changes only the ticket's ledger status to `in-progress`.

A ticket can assign a commit-scope gate extension that its own implementation adds. List each path in a `### Ticket-assigned gate extensions` section of the ticket, not in the execution profile. Each nonblank line in the section must be exactly ``- `<path>` `` with one backticked path and nothing else. The runner treats a list as malformed if it has other text, other bullet styles, nested bullets, duplicates, or no entries, or if the ticket has more than one heading that starts with "ticket-assigned gate extension". Each entry must pass the normal profile path check and be an exact profile path. It must not be a directory, a prefix of another profile path, or a path with a symlink component. `harness/gates/commit-scope.java` must also be a profile path.

Before `start` creates a branch, run folder, or ledger change, it runs the current gate twice for each entry. An entry is pending only when the gate rejects it as an undeclared out-of-scope path and also rejects it as an unsupported declaration. If the gate already permits the entry (it is built in) or already supports declaring it, `start` fails, names the entry, and asks the owner to refine the ticket. Any other gate result also stops `start`. When every entry is pending, `start` runs the normal scope check on the other profile paths. It records the entries in list order as `pendingGateExtensions` in the run state and names them in one `run.log` line. Tickets without a list behave as before.

For a run with pending entries, `check`, `commit`, and `closeout` each first run the run-binding check. They then require the ticket list to equal the recorded `pendingGateExtensions`, and they require the gate in the current worktree to accept each entry as an exact declaration and still reject it when undeclared. These checks run before the existing scope, freshness, and closeout checks, and before any check command, staging, or closeout change. If one fails, the command fails and names the entry or the mismatch. The list never makes a path declarable by itself; only the implemented gate change does.

Use the exact run folder returned by `start` in every subsequent command. The example folder below is illustrative:

```sh
node harness/scripts/run-ticket.mjs check harness/runs/Dev-T26-<timestamp>
node harness/scripts/run-ticket.mjs commit harness/runs/Dev-T26-<timestamp> "Correct the README command"
```

Run `check` after implementation and before `commit`. The command runs scope checks, automatic module checks, Markdown formatting, whitespace checks, and declared additional commands. Backend changes require tests and Checkstyle. Frontend changes require typechecking, tests, and a production build. Documentation-only and harness-only changes do not require unrelated application builds.

The tool retains command arguments, working directories, exit statuses, and output in the run folder. A failed command returns a nonzero status. A new check attempt cannot reuse an earlier success after failure or changed repository inputs. These freshness rules do not implement cross-run result caching. They do not prove that arbitrary external services or ignored inputs remain unchanged.

The `commit` command requires fresh successful checks and no unrelated staged changes. It stages only implementation changes within the declared paths. It leaves the tool-owned ledger change for closeout. It adds the required Copilot coauthor trailer.

Write `handoff-1.md` in the run folder. Use the existing headings `## What was done`, `## What was verified`, and `## What's uncertain`. Under `## What was done`, record `LEARNINGS: candidates` with at least one candidate entry, or `LEARNINGS: none - <specific reason>`. Under `## What was verified`, record `LEARNINGS LOADED: <paths>` or `LEARNINGS LOADED: none`. State the actual acceptance review and reference command evidence rather than copying all output. For lightweight execution, include the exact line `Acceptance criteria reviewed: yes` after completing that review.

For lightweight work, the executing agent reviews the complete diff against the ticket and runs:

```sh
node harness/scripts/run-ticket.mjs closeout harness/runs/Dev-T26-<timestamp>
```

For full work, the Orchestrator dispatches an independent Evaluator before closeout. The Evaluator can rerun `check` against the committed implementation. After a substantive passing verdict, the Orchestrator writes an approval record in the same run folder:

```json
{
  "ticket": "Dev-T26",
  "sha": "<full accepted implementation SHA>",
  "verdict": "pass",
  "reviewer": "evaluator"
}
```

The Orchestrator then runs:

```sh
node harness/scripts/run-ticket.mjs closeout harness/runs/Dev-T26-<timestamp> harness/runs/Dev-T26-<timestamp>/approval.json
```

The approval records a real independent verdict. Do not generate it from passing commands alone. The tool checks its ticket, revision, and verdict. It cannot prove the identity or independence of the author.

For full-lane learning capture, the Orchestrator persists verified topics only after the implementation commit and independent acceptance. Topic files are separate closeout output, not implementation paths. The supported paths are new or updated regular files directly under `learnings/` that match `learnings/<lowercase-kebab-case-name>.md`; the runner checks the exact path form. Deletions, renames, nested files, other extensions, symlinks, and `learnings/README.md` are not supported. Lightweight runs do not support learning-topic closeout.

After the Orchestrator writes and verifies the final topic files, run `check` again on those final inputs. This check records the exact topic paths and bytes. If a topic changes afterward, run `check` again. Then close out with approval bound to the unchanged implementation SHA. Passing checks do not replace independent acceptance or the Orchestrator's review of learning evidence, attribution, references, and duplicates. Runs without learning topics keep the existing full-lane flow and need no learning evidence.

Closeout checks the handoff, implementation freshness, target revision, ledger boundary, and scope. It moves the ticket, records the completion date, and creates a separate closeout commit. It merges into the recorded target with a merge commit and verifies the result. It reports `done` only after successful merge verification.

## Failures and existing workflows

A preflight failure leaves the ledger unchanged. Later failures preserve the actual branch, files, commits, and evidence. The tool does not reset, stash, amend, discard files, force a merge, or rewrite history.

Do not edit recorded state to bypass a failure. Do not start another run over an existing ticket branch. If the target advances or a merge fails, report the exact state and obtain disposition. Do not report the ticket done because its branch contains a closeout commit.

The runner supports one implementation commit and its closeout. It does not automate revision cycles, blocking-child orchestration, human acceptance, failed-run continuation, protected dirty-file exceptions, or undeclared dependent-ticket repairs. Unsupported cases stop explicitly. Preserve evidence and use the existing full workflow with owner disposition.

For a tool-managed full run with an Evaluator `awaiting-human` verdict, preserve the implementation commit and the run evidence, set the plan row to `awaiting-human`, and prepare `human-acceptance.md` in the run folder. Record `Outcome: awaiting-human`; do not close out, merge, or change the run state to done. Commit only the tracked ledger update. The ignored run record and human checklist do not make the tracked worktree dirty. Keep the existing Orchestrator continuation procedure and the manual workflow unchanged.

For a tool-managed full run with an Evaluator `revise` verdict after the single implementation commit, preserve the commit and verdict and stop for owner disposition. Do not edit the committed implementation or dispatch another pass in that run folder. Manual full runs keep their existing revision loop.

After a tool-managed run stops before closeout, owner-authorized manual recovery uses a new timestamped run folder. Keep the stopped run unchanged, link it and the retained owner authorization in the recovery record, and reuse only the stopped run's existing independent verdict and verified check evidence. Run `manual-merge-message-check` and `manual-merge-check` against the recovery record. Stop if the authorization or acceptance evidence is missing.

The bounded learning closeout above does not support other learning paths or file operations. Keep required topics within its limits; otherwise stop for manual full-workflow disposition. Do not omit a required learning write to obtain an automated closeout.

The tool stops when it cannot safely maintain links during the ticket move. Do not widen scope or ignore a broken link to complete closeout. Historical run and lesson records remain unchanged.

## Manual workflow bookkeeping

For an established manual ticket run, the Orchestrator can use these helpers from the repository root:

```sh
node harness/scripts/run-ticket.mjs manual-event <run-folder> "Evaluator dispatched pass 1; revision tally 0/3; artifact <run-folder>/evaluation-1.md"
node harness/scripts/run-ticket.mjs manual-manifest <run-folder> 1 <pass-entry-sha> <pass-final-sha>
node harness/scripts/run-ticket.mjs manual-status <run-folder> in-progress
```

`manual-event` appends one current-time log bullet and updates the heartbeat. It does not create the run or its log and refuses a final footer. `manual-manifest` creates `changed-paths-N.txt` from the exact pass commit range, includes both sides of renames, reads it back, and runs the scope gate using the existing run-local `allowances.txt`. It retains the manifest and logs a failed gate; it never replaces an existing manifest or infers allowances. Use the pass-entry SHA after any intervening child or checkpoint, and use the same SHA for an intentional no-op.

Run-scoped state-changing commands acquire `.lifecycle.lock` before reading mutable run state. A concurrent or leftover lock makes the command stop without changing the lock. Check its recorded process, host, command, and the run state before recovery. Remove the lock only after you confirm that no lifecycle command still owns it; if you cannot confirm that, stop and ask the owner.

`manual-status` changes only the existing ticket row to `in-progress`, `failed`, or `awaiting-human`, after checking its branch, specification, table, staged state, and plan boundary. It does not insert missing rows or perform a `done` closeout. The Orchestrator must first establish that the transition is authorized, complete scope readiness and decision checks, and retain responsibility for formatting, committing, moving the ticket, merging, and final outcome. These helpers do not dispatch roles, establish a verdict, or replace independent evaluation. If their bounded checks do not apply, preserve the existing manual procedure and evidence.

`tool-record-check <run-folder>` reads a tool-managed full-lane run record without changing Git state or run state. It checks the run log against the implementation SHA and successful check state, requires the implementation handoff, validates pass artifacts and human-acceptance or approval files as regular files, and rejects conflicting approval or done outcomes.

Three read-only commands check manual records and manual merge messages:

```sh
node harness/scripts/run-ticket.mjs manual-record-check <run-folder>
node harness/scripts/run-ticket.mjs manual-merge-message-check <run-folder> merge-message.txt
node harness/scripts/run-ticket.mjs manual-merge-check <run-folder> <target-branch> <baseline-sha> <closeout-sha> <merge-sha> merge-message.txt
```

`manual-record-check` reads the run log and inventories numbered handoffs and evaluations without reading their contents. It checks ordered timestamp bullets, dispatch and return records, pass-labelled gate exit codes, artifact counts, and the final outcome marker. It also checks the final SPEC CHANGE and Metrics sections, their timestamps, required counts, and the estimate label. A `done` record requires ordered ticket-branch preflight, closeout-readiness, allowance-probe, closeout commit-scope, closeout-commit, and merge-message-check evidence. Dispatch bullets must name the pass and artifact. Return bullets use `Implementor returned pass N commit <full-sha>` or identify the Evaluator verdict artifact. Gate bullets must name the pass, gate, and exit code. Evaluation for a handoff requires preceding successful handoff-completeness and commit-scope gate records. A return bullet appended after its gate bullets fails the check, and a later correction bullet cannot repair that ordering.

Use the `manual-handoff-gate` helper to record a handoff gate in its canonical form: `handoff-completeness gate pass N: java ...; exit 0; output: ...`. Record Evaluator results as `Evaluator verdict for pass N: <verdict>; artifact <run-folder>/evaluation-N.md`. Free-form gate or verdict wording does not satisfy the record check.

The record command supports single-segment manual ticket logs and same-folder paused-footer continuations without code fences. For a continuation, preserve the earlier pause footer and `SPEC CHANGE` section, append the human decision and later dispatch, return, gate and Evaluator bullets, and add one final `SPEC CHANGE` immediately before the final `Metrics` footer. Each pause needs its own numbered human-acceptance record, and each continuation pass is checked against dispatches after that pause's human response. It rejects malformed continuations and unsupported structures rather than rewriting history. It does not prove that commands ran, artifacts are truthful, revision budgets are correct, or heartbeat updates occurred at every event. Keep those checks and semantic acceptance with the Orchestrator. A recorded `done` outcome is not proof of a successful merge.

For a merge after a pause in the same run folder, validate merge messages only from the continued run's final reviewed record. Preserve the prior paused `Metrics` section and `SPEC CHANGE` section. The merge subject and release-note structure must still match the final ticket record, and the final operational outcome must be `done`. Reject a final or malformed record instead of reconstructing missing events or weakening merge checks.

Before merging, save the reviewed merge message as a regular file directly inside the run folder and run `manual-merge-message-check` with its filename. The command checks the exact `Merge <ticket-id>` subject, requires `## What's changed` to be the first heading, and requires the final trailer. It does not change Git state, the run log, or the heartbeat. Record its invocation and result with `manual-event`.

For `manual-merge-check`, supply the original target baseline, accepted closeout SHA, and resulting merge SHA from retained run evidence. Each SHA must be complete. Supply only the reviewed message's filename as the last argument. The command repeats the structure check and compares that message with the actual merge message, ignoring trailing whitespace.

The merge command requires a clean checkout on the target, both pinned branch tips, the exact two merge parents, baseline ancestry, matching merge and closeout trees, and required commit trailers throughout the range. It reads Git objects, runs Git status, and reads the run log and named message file. Use it only when those reads are authorized. It does not switch branches, stage, commit, merge, or modify records. It does not prove acceptance, ledger correctness, scope, or the accuracy of release-note claims.

If either command fails, preserve the files and Git state. Record the actual failure and resolve it through the existing workflow. Never reconstruct missing historical events to obtain a pass. Use `manual-event` to retain the merge command and its result before finalizing the log. After finalization, the record command leaves the log and heartbeat unchanged.

The remaining optimization ideas are in [the deferred-work note](token-usage-backlog.md). Existing usage-collection tickets retain their readiness conditions.
