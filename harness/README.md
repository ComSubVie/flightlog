# Ticket execution

The harness has two execution lanes. The lightweight lane uses one agent for low-risk work. The full lane keeps independent implementation and evaluation. Both lanes can use the same lifecycle tool.

The tool automates mechanical work, not judgment. An agent still decides whether the ticket is eligible and whether the change meets its acceptance criteria. The tool does not launch models, infer acceptance, or claim that a declaration proves safety.

## Route a ticket

From the repository root, run:

```sh
node harness/scripts/run-ticket.mjs route Dev-T26
```

Replace `Dev-T26` with the selected ticket ID. The command reports a `lane` and a `mode`. A missing profile reports `lane: full` and `mode: manual`. A valid profile reports `mode: automated`. A malformed profile stops routing. Compliance checks retain their existing audit workflow.

For a lightweight ticket, read [the lightweight contract](roles/lightweight.md). Do not load the full role contracts. For a full ticket, read [the Orchestrator contract](roles/orchestrator.md). Agent wrappers perform this routing before loading detailed role instructions.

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

The tool needs the repository's existing Node.js runtime, Java 23, Git, and the backend and frontend toolchains. Markdown formatting needs the installed repository-local Prettier executable. The tool never installs dependencies.

Start from a clean checkout on the intended merge target:

```sh
node harness/scripts/run-ticket.mjs start Dev-T26
```

The command runs preflight, checks scope support, creates the ticket branch, and creates a unique ignored run folder. It records the target branch, baseline, ticket identity, profile, timestamps, and heartbeat. It changes only the ticket's ledger status to `in-progress`.

Use the exact run folder returned by `start` in every subsequent command. The example folder below is illustrative:

```sh
node harness/scripts/run-ticket.mjs check harness/runs/Dev-T26-<timestamp>
node harness/scripts/run-ticket.mjs commit harness/runs/Dev-T26-<timestamp> "Correct the README command"
```

Run `check` after implementation and before `commit`. The command runs scope checks, automatic module checks, Markdown formatting, whitespace checks, and declared additional commands. Backend changes require tests and Checkstyle. Frontend changes require typechecking, tests, and a production build. Documentation-only and harness-only changes do not require unrelated application builds.

The tool retains command arguments, working directories, exit statuses, and output in the run folder. A failed command returns a nonzero status. A new check attempt cannot reuse an earlier success after failure or changed repository inputs. These freshness rules do not implement cross-run result caching. They do not prove that arbitrary external services or ignored inputs remain unchanged.

The `commit` command requires fresh successful checks and no unrelated staged changes. It stages only implementation changes within the declared paths. It leaves the tool-owned ledger change for closeout. It adds the required Copilot coauthor trailer.

Write `handoff-1.md` in the run folder. Use the existing headings `## What was done`, `## What was verified`, and `## What's uncertain`. State the actual acceptance review and reference command evidence rather than copying all output. For lightweight execution, include the exact line `Acceptance criteria reviewed: yes` after completing that review.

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

Closeout checks the handoff, implementation freshness, target revision, ledger boundary, and scope. It moves the ticket, records the completion date, and creates a separate closeout commit. It merges into the recorded target with a merge commit and verifies the result. It reports `done` only after successful merge verification.

## Failures and existing workflows

A preflight failure leaves the ledger unchanged. Later failures preserve the actual branch, files, commits, and evidence. The tool does not reset, stash, amend, discard files, force a merge, or rewrite history.

Do not edit recorded state to bypass a failure. Do not start another run over an existing ticket branch. If the target advances or a merge fails, report the exact state and obtain disposition. Do not report the ticket done because its branch contains a closeout commit.

The runner supports one implementation commit and its closeout. It does not automate revision cycles, blocking-child orchestration, human acceptance, failed-run continuation, protected dirty-file exceptions, or undeclared dependent-ticket repairs. Unsupported cases stop explicitly. Preserve evidence and use the existing full workflow with owner disposition.

Full-lane learning requirements remain in force. If they require tracked closeout files that the tool does not support, stop for manual full-workflow disposition. Do not omit a required learning write to obtain an automated closeout.

The tool stops when it cannot safely maintain links during the ticket move. Do not widen scope or ignore a broken link to complete closeout. Historical run and lesson records remain unchanged.

The remaining optimization ideas are in [the deferred-work note](token-usage-backlog.md). Existing usage-collection tickets retain their readiness conditions.
