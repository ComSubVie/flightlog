# Ticket execution

When writing or editing human-written prose, follow the shared Simple English rule in [`CLAUDE.md`](../CLAUDE.md).

The harness has two execution lanes. The lightweight lane uses one agent for low-risk work. The full lane keeps independent implementation and evaluation. Both lanes can use the same lifecycle tool.

The tool automates mechanical work, not judgment. An agent still decides whether the ticket is eligible and whether the change meets its acceptance criteria. The tool does not launch models, infer acceptance, or claim that a declaration proves safety.

The commit-scope and preflight self-tests are in [CommitScopeTest.java](gates/CommitScopeTest.java) and [PreflightTest.java](gates/PreflightTest.java). Run them from the repository root with `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test`. Each command compiles its gate and tests into a temporary directory.

The [Ticket Author wrapper test](gates/TicketAuthorWrapperTest.java) checks the wrapper's static configuration. Run it from the repository root with `java harness/gates/TicketAuthorWrapperTest.java`. It does not test the wrapper in a VS Code session.

## Route a ticket

From the repository root, run:

```sh
node harness/scripts/run-ticket.mjs route <ticket-id>
```

Replace `<ticket-id>` with the selected open ticket ID. The command reports a `lane` and a `mode`. A missing profile reports `lane: full` and `mode: manual`. A valid profile reports `mode: automated`. A malformed profile stops routing. Compliance audits run as shared-branch batches without an Evaluator; see [Run a Compliance audit batch](#run-a-compliance-audit-batch).

For a lightweight ticket, read [the lightweight contract](roles/lightweight.md). Do not load the full role contracts. For a full ticket or Compliance audit batch, read [the Orchestrator contract](roles/orchestrator.md); its core selects conditional procedures under `roles/procedures/orchestrator/`. For a full-lane ticket evaluation, read [the Evaluator contract](roles/evaluator.md); its core selects conditional procedures under `roles/procedures/evaluator/`. For a full-lane ticket implementation, read [the Implementor contract](roles/implementor.md); its core selects conditional procedures under `roles/procedures/implementor/`. For ticket authoring, read [the Ticket Author contract](roles/ticket-author.md); its core selects conditional procedures under `roles/procedures/ticket-author/`. For recurring compliance audits, read [the Auditor contract](roles/auditor.md); its core selects conditional procedures under `roles/procedures/auditor/`. Agent wrappers perform this routing before loading detailed role instructions.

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

Replace the example paths and checks with actual ticket requirements. Every path is exact and relative to the repository root. Profile paths must match the tracked casing exactly; `start` rejects a case-only mismatch with a tracked path or directory. Directories, traversal, glob patterns, and symlinks are not implementation allowances. The existing commit-scope gate remains authoritative. A profile does not make an unsupported path declarable.

Each check contains a working directory and an argument array. The tool executes the array directly, without a shell. List all additional ticket-required commands. Keep explicit manual or generated-contract review requirements in the ticket. An empty `checks` array does not remove automatic module checks or semantic acceptance criteria.

The lightweight lane excludes behavior, security, API, dependency, and workflow-policy changes. It also excludes policy files, harness files, agent definitions, generated contracts, build configuration, and dependency manifests. It cannot waive required independent review or human-only acceptance. If any condition is uncertain, select the full lane.

## Run shared lifecycle commands

The tool needs the repository's existing Node.js runtime, Java 25, Git, and the backend and frontend toolchains. Markdown formatting needs the installed repository-local Prettier executable. The tool never installs dependencies.

Start from a clean checkout on the intended merge target:

```sh
node harness/scripts/run-ticket.mjs start <ticket-id> [--session <session-log> --interaction <interaction-id> ...]
```

The command runs preflight, checks scope support, creates the ticket branch, and creates a unique ignored run folder. It records the target branch, baseline, ticket identity, profile, timestamps, and heartbeat. It changes only the ticket's ledger status to `in-progress`.

Tool-managed runs in both lanes can pass explicit token-usage metadata with `--session <path>` once and one or more `--interaction <id>` values. With metadata options, `start` writes `harness/runs/<run-folder>/token-usage.start.json`. Metadata options are optional at the script interface so runs without session logs keep working. Partial options (`--session` without `--interaction` or the reverse), duplicate or empty values, unknown options, and malformed values fail before any branch, run folder, or ledger change.

A ticket can assign a commit-scope gate extension that its own implementation adds. List each path in a `### Ticket-assigned gate extensions` section of the ticket, not in the execution profile. Each nonblank line in the section must be exactly ``- `<path>` `` with one backticked path and nothing else. The runner treats a list as malformed if it has other text, other bullet styles, nested bullets, duplicates, or no entries, or if the ticket has more than one heading that starts with "ticket-assigned gate extension". Each entry must pass the normal profile path check and be an exact profile path. It must not be a directory, a prefix of another profile path, or a path with a symlink component. `harness/gates/commit-scope.java` must also be a profile path.

Before `start` creates a branch, run folder, or ledger change, it runs the current gate twice for each entry. An entry is pending only when the gate rejects it as an undeclared out-of-scope path and also rejects it as an unsupported declaration. If the gate already permits the entry (it is built in) or already supports declaring it, `start` fails, names the entry, and asks the owner to refine the ticket. Any other gate result also stops `start`. When every entry is pending, `start` runs the normal scope check on the other profile paths. It records the entries in list order as `pendingGateExtensions` in the run state and names them in one `run.log` line. Tickets without a list behave as before.

For a run with pending entries, `check`, `commit`, and `closeout` each first run the run-binding check. They then require the ticket list to equal the recorded `pendingGateExtensions`, and they require the gate in the current worktree to accept each entry as an exact declaration and still reject it when undeclared. These checks run before the existing scope, freshness, and closeout checks, and before any check command, staging, or closeout change. If one fails, the command fails and names the entry or the mismatch. The list never makes a path declarable by itself; only the implemented gate change does.

Use the exact run folder returned by `start` in every subsequent command. The example folder below is illustrative:

```sh
node harness/scripts/run-ticket.mjs check harness/runs/<ticket-id>-<timestamp>
node harness/scripts/run-ticket.mjs commit harness/runs/<ticket-id>-<timestamp> "Correct the README command"
```

Run `check` after implementation and before `commit`. The command runs scope checks, declared profile checks in their listed order before the automatic module checks, Markdown formatting, and whitespace checks. Backend changes require Checkstyle before the tests. Frontend changes require typechecking, tests, and a production build. Documentation-only and harness-only changes do not require unrelated application builds.

The tool retains command arguments, working directories, exit statuses, and output in the run folder. A failed command returns a nonzero status. A new check attempt cannot reuse an earlier success after failure or changed repository inputs. These freshness rules do not implement cross-run result caching. They do not prove that arbitrary external services or ignored inputs remain unchanged. For full-lane artifacts, cite this retained output as described in [Canonical command evidence](#canonical-command-evidence).

The tool compiles the Java gates it invokes and caches the compiled classes outside the repository, keyed by the exact gate source bytes and the active Java runtime identity and version. Each gate still runs on every invocation. The cache stores bytecode only; gate results, output, exit codes, and decisions are never cached, so the freshness rules above remain true.

The `commit` command requires fresh successful checks and no unrelated staged changes. It stages only implementation changes within the declared paths. It leaves the tool-owned ledger change for closeout. It adds the required Copilot coauthor trailer.

Write `handoff-N.md` in the run folder, where `N` is the pass number starting at 1. Use the existing headings `## What was done`, `## What was verified`, and `## What's uncertain`. Under `## What was done`, record `LEARNINGS: candidates` with at least one candidate entry, or `LEARNINGS: none - <specific reason>`. Under `## What was verified`, record `LEARNINGS LOADED: <paths>` or `LEARNINGS LOADED: none`. Write each path bare as `learnings/<topic>.md`, separate the paths with commas, and do not add a trailing period or other punctuation. Each `LEARNINGS:` and `LEARNINGS LOADED:` declaration must be a plain line starting at the first column with the literal token and must not use backticks, a bullet, or a code fence. A bare `LEARNINGS: candidates` line must be followed by one or more list items (`- `, `* `, or `1. `); one entry may instead follow on the same line after a dash. The plain-line and no-bullet rule applies only to the declaration line itself. State the actual acceptance review and reference command evidence by exact retained path and exit status under [Canonical command evidence](#canonical-command-evidence) rather than copying all output. For lightweight execution, include the exact line `Acceptance criteria reviewed: yes` after completing that review.

A tool-managed full-lane run supports bounded same-run revision passes. Pass 1 consumes no revision. Each Evaluator `revise` verdict may open one next pass with the runner command:

```sh
node harness/scripts/run-ticket.mjs revise <run-folder> <run-folder>/evaluation-N.md
```

A run may record at most three revision passes, for at most four Implementor passes in total with `handoff-1.md` through `handoff-4.md`, `changed-paths-1.txt` through `changed-paths-4.txt`, and `evaluation-1.md` through `evaluation-4.md`. Each implementation commit is one pass. The pass 1 implementation commit has the run baseline as its only parent. Each later pass implementation commit has the previous pass implementation commit as its only parent and contains exactly that pass's changed paths. `revise` records the preceding pass's `revise` verdict, increments the revision tally, clears stale failure and check state, preserves prior pass evidence, and opens the next pass with its entry HEAD equal to the previous implementation commit. It does not create a commit, move a branch, edit the ticket, or edit the ledger. It fails closed without changing state, Git, the ledger, the run log, or artifacts when the run is not a committed full-lane run, the previous pass implementation commit is not HEAD, the worktree or index has unexpected changes, the evaluation artifact is missing or invalid, numbered for another pass, outside the run folder, or already used, a next pass artifact exists, a pass artifact is missing, unexpected, or invalid, or the revision tally is already three. It applies only to a `revise` verdict and does not infer a verdict from evaluation prose. Lightweight runs remain single-pass and reject `revise`.

`check` and `commit` compute per-pass changed paths from the pass entry HEAD and cumulative changed paths from the run baseline. Both path sets must stay inside the exact execution profile and pass the change-class, symlink, and commit-scope rules with verified allowances. Automatic module checks, Markdown formatting, whitespace checks, profile checks, and the scope gate cover the cumulative changed set, so a later pass cannot hide or remove an earlier scope violation. A fresh successful check binds to the active ticket hash, the current pass implementation commit, and the current HEAD. Approval, closeout, learning-topic closeout, `check-topics`, `amend`, and `human-acceptance-sha-check` bind to the final implementation commit from the last recorded pass. The final closeout uses the final pass `handoff-N.md` and records the final implementation SHA. `tool-record-check` validates the recorded pass chain, contiguous numbered pass artifacts, per-pass implementation-commit log entries, the final-commit check and approval binding, and the `Implementor passes`, `Revise cycles`, and `Evaluator passes` metrics. For every recorded pass it also requires, in chronological order, an `Implementor dispatched pass N` bullet, an `Implementor returned pass N commit <sha>` bullet, passing `handoff-completeness gate pass N` and `commit-scope gate pass N` bullets with exit code 0, an `Evaluator dispatched` bullet naming the pass and evaluation artifact, and an `Evaluator verdict` bullet naming the verdict and artifact; a later correction bullet does not repair missing or out-of-order events. Each `Implementor dispatched pass N` bullet must appear before the pass's `implementation committed <sha>` bullet in log order and have an earlier or equal timestamp.

After the third revision's evaluation, do not dispatch a fourth Implementor. Apply the existing Orchestrator outcome: close as failed when an actionable implementation gap remains, or pause as `awaiting-human` when only human-exercisable acceptance checks remain. The runner keeps the final implementation commit, verdict, and evidence for that closeout and rejects any attempt to open a fourth revision. When the runner rejects a revision or the state is unsupported, preserve the implementation commit and verdict and stop for owner disposition or use the existing owner-authorized manual recovery path. Do not add a stop command, automatic manual recovery, automatic replacement, or automatic failed or `awaiting-human` closeout.

Remaining unsupported tool-managed cases include blocking-child orchestration, human acceptance and human-acceptance closeout, failed-run continuation, protected dirty-file exceptions, undeclared dependent-ticket repairs, malformed or legacy state, missing evaluation evidence, out-of-sequence or unexpected artifacts, an unsupported verdict, and an intervening ticket amendment or unrelated commit between passes. Keep the existing owner-authorized manual recovery and replacement paths and the unchanged manual full-lane revision loop, bookkeeping helpers, and manual record checks for those cases.

For lightweight work, the executing agent reviews the complete diff against the ticket and runs:

```sh
node harness/scripts/run-ticket.mjs closeout harness/runs/<ticket-id>-<timestamp> [--session <session-log> --interaction <interaction-id> ...]
```

For full-lane ticket work, the Orchestrator dispatches an independent Evaluator before closeout. The Evaluator can rerun `check` against the committed implementation. After a substantive passing verdict, the Orchestrator writes an approval record in the same run folder:

```json
{
  "ticket": "<ticket-id>",
  "ticketHash": "<active ticket SHA-256>",
  "sha": "<full accepted implementation SHA>",
  "verdict": "pass",
  "reviewer": "evaluator"
}
```

The Orchestrator then runs:

```sh
node harness/scripts/run-ticket.mjs closeout <run-folder> <run-folder>/approval.json [--session <session-log> --interaction <interaction-id> ...]
```

The approval records a real independent verdict. Do not generate it from passing commands alone. The tool checks the ticket, the active ticket hash, the exact final implementation revision from the last recorded pass, the verdict, and the reviewer label. A stale approval bound to an earlier pass is rejected. The active ticket hash is the original hash after no amendment, or the final proposed hash of the validated amendment chain after recorded amendments. It cannot prove the identity or independence of the author. Recorded owner authorization also checks the recorded response; it is not cryptographic proof of a person's identity.

For full-lane learning capture, the Orchestrator persists verified topics only after the final implementation commit and independent acceptance. Topic files are separate closeout output, not implementation paths. The supported paths are new or updated regular files directly under `learnings/` that match `learnings/<lowercase-kebab-case-name>.md`; the runner checks the exact path form. Deletions, renames, nested files, other extensions, symlinks, and `learnings/README.md` are not supported. Lightweight runs do not support learning-topic closeout.

After the Orchestrator writes and verifies the final topic files, run `check-topics` on the run folder when a fresh successful committed check and independent acceptance already exist. `check-topics <run-folder>` applies only when the only changed paths since that successful check are new or updated topic files. It verifies the exact topic paths and bytes, Prettier formatting, and that every non-topic input is unchanged. It records the exact topic paths and bytes in the run state and `learning-topics.json` without running automatic or profile check commands. It requires the acceptance `approval.json` in the run folder bound to the active ticket hash and the final implementation SHA, and leaves that approval unchanged. A `check-topics` rejection for a missing, malformed, or mismatched `approval.json` or a record-binding mismatch leaves the previous successful check and the check-attempt count unchanged in the run state, so the Orchestrator can correct the approval file or record and run `check-topics` again; the Orchestrator must write and validate the bound `approval.json` before the first `check-topics` attempt. A rejection found after that validation, such as changed non-topic paths, implementation drift, an invalid topic path, a changed topic byte, or an unformatted topic, clears the previous successful check in the run state, so a retry needs a full `check` rerun. Then close out with that approval. If a topic changes afterward, run `check-topics` again or run `check`. Run the full `check` for any non-topic change, implementation drift, failed check, registered ticket amendment, missing previous successful committed check, or unknown or ambiguous state. The default `check` command still reruns every automatic and profile command. Passing checks do not replace independent acceptance or the Orchestrator's review of learning evidence, attribution, references, and duplicates. Runs without learning topics keep the existing full-lane flow and need no learning evidence.

Closeout checks the final pass handoff, implementation freshness, active ticket hash, final implementation SHA, current HEAD, target revision, ledger boundary, and scope. It moves the ticket, records the completion date, and creates a separate closeout commit whose parent is the current validated HEAD. It merges into the recorded target with a merge commit and verifies the result. It reports `done` only after successful merge verification.

### Canonical command evidence

For a full-lane run, the run folder's retained command result is the single canonical command evidence for a command result. For a tool-managed run, that evidence is the runner's log file in the `check-<attempt>` directory, referenced by its exact path including the check attempt number and command log filename in the form `<run-folder>/check-<attempt>/<command-log-file>`. For a manual run, that evidence is the named run-local retained artifact under the run folder when one exists. Do not treat copied or condensed output as equivalent to the required retained log.

The full-lane consumers are the Implementor handoff `## What was verified` section for every full-lane run, the Evaluator evaluation artifact (`evaluation-N.md`), and the Orchestrator run log and closeout or merge notes where they report command results. Each consumer references exact retained paths and exit statuses instead of copying command output. The convention changes only how command evidence is cited. Each artifact keeps its own content: analysis, criterion mapping, findings, verdict, learning candidate dispositions, unresolved findings, uncertainty notes, and required declarations.

A reference names an exact existing retained file under the same run folder, or another named run folder and retained artifact when evidence is explicitly reused; it includes the check attempt number and command log filename where applicable. Never invent a path, cite a missing file, or treat a reference as proof without checking that the file exists and supports the claim. Keep every original retained log and artifact unchanged: do not move, rename, delete, overwrite, or truncate them. Do not substitute copied or condensed output for a required retained log.

When evidence has no retained command log, such as a manual check, an observation, a generated report, a screenshot, external state, or an out-of-scope note, preserve the existing named artifact or a concise inline observation with its provenance. Do not present that evidence as a command log, and do not reproduce a retained command log as a fallback when that log exists. Existing role-specific rules that require retaining failed-attempt evidence or browser, trace, screenshot, probe, and generated-report artifacts remain unchanged.

### Declaration-only correction records

A declaration-only correction fixes one missing or malformed required declaration or handoff metadata line in an existing full-lane pass artifact without an implementation cycle. The path applies only when that gap is the sole gap in the pass artifact: `LEARNINGS:`, `LEARNINGS LOADED:`, `SPEC CHANGE:`, or another required handoff metadata item. It may correct `handoff-<pass>.md` or `evaluation-<pass>.md` before acceptance or before a tool-managed `revise` record binds that evaluation artifact. It does not apply to missing or contradictory technical evidence; missing manual, browser, scenario, or generated-report evidence; changed implementation; changed requirements or scope; changed technical claims; failed checks; a required check that was not run or is unknown; a failed-ticket continuation; or an unknown or ambiguous state. Missing technical evidence remains technical work. Those cases use the existing Implementor revision or Evaluator `revise` path, or owner disposition when the state cannot be resolved.

The corrected artifact is the exact existing run-local pass artifact path `harness/runs/<run-folder>/handoff-<pass>.md` or `harness/runs/<run-folder>/evaluation-<pass>.md`. Correct only the missing or malformed declaration or handoff metadata line. Keep every implementation claim, technical conclusion, finding, criterion mapping, cited evidence, retained command log, earlier pass artifact, gate-failure record, and technical verdict intact. For this rule, `prior artifacts` means earlier pass artifacts, retained command logs, evaluation artifacts, and failure evidence; it does not mean the current handoff line corrected in place. Do not create an implementation commit, change the implementation SHA, change the authoritative ticket or its hash, open another pass, consume a revision, or change the technical verdict. Do not modify a tool-managed evaluation artifact whose bytes are already bound in `state.json` for a recorded `revise` verdict; stop for owner disposition or use the existing supported path before that binding exists.

Write one record for one correction as an immutable regular non-symlink JSON file directly inside the run folder at `harness/runs/<run-folder>/declaration-correction-<K>.json`. `K` is a positive integer starting at 1, contiguous in the run folder with no gaps or duplicates. The Orchestrator writes the record after the corrected artifact returns, after equivalence verification, and after the required gate reruns succeed, and before any Evaluator dispatch or acceptance step.

The record object has exactly these keys with these meanings and allowed values: `version` is `1`; `sequence` is the positive integer `K` matching the filename; `ticketId` is the run ticket ID; `pass` is the positive integer pass number whose artifact is corrected; `correctionClass` is `declaration-only`; `sourceArtifact` is the exact repository-root-relative path `harness/runs/<run-folder>/handoff-<pass>.md` or `harness/runs/<run-folder>/evaluation-<pass>.md`; `correctedArtifact` must equal `sourceArtifact`; `declaration` is one of `LEARNINGS:`, `LEARNINGS LOADED:`, `SPEC CHANGE:`, or `handoff-metadata`; `gapKind` is `missing` or `malformed`; `requiredForm` is a nonempty string that states the exact required declaration or metadata form; `failureEvidence` is an exact existing repository-root-relative path to the retained failure evidence, such as `harness/runs/<run-folder>/run.log`; `technicalVerdict` is `none`, `pass`, `revise`, or `awaiting-human`; `technicalVerdictArtifact` is `none` when `technicalVerdict` is `none`, otherwise it is the exact repository-root-relative path `harness/runs/<run-folder>/evaluation-<pass>.md`; `implementationSha` is the unchanged full implementation commit SHA; `originalArtifactSha256` is the 64-character lowercase hexadecimal SHA-256 of the artifact before correction; and `correctedArtifactSha256` is the 64-character lowercase hexadecimal SHA-256 of the corrected artifact. When `sourceArtifact` is `evaluation-<pass>.md`, `technicalVerdictArtifact` must equal `sourceArtifact` and `technicalVerdict` must be `pass`, `revise`, or `awaiting-human`. For repeated corrections of one artifact, each later `originalArtifactSha256` must equal the previous `correctedArtifactSha256` for that artifact, and the latest `correctedArtifactSha256` must equal the current file SHA-256. The record must name the exact `handoff-<pass>.md` artifact for its `pass`, and `technicalVerdict` must retain any recorded technical verdict.

The Orchestrator writes deterministic timestamped run-log bullets for this path. A handoff correction uses `Implementor dispatched pass <N> declaration-only correction; ticket <ticket-path>; source artifact <path>; declaration <token>; gap <missing|malformed>; required form <text>; record <record-path>` before dispatch and `Implementor returned pass <N> commit <SHA>; handoff <path>; declaration-only correction; record <record-path>` on return. An evaluation correction uses `Evaluator dispatched pass <N> declaration-only correction; source artifact <path>; declaration <token>; gap <missing|malformed>; required form <text>; record <record-path>` and `Evaluator returned pass <N>; artifact <path>; declaration-only correction; record <record-path>`. Keep the existing original dispatch, return, and gate bullets unchanged and in order. The record filename must appear in a run-log bullet containing `declaration-only correction`.

Rerun the applicable gates after the corrected artifact returns and before Evaluator dispatch or acceptance: `java harness/gates/handoff-complete.java <run-folder>/handoff-<pass>.md` and `java harness/gates/commit-scope.java <run-folder>/changed-paths-<pass>.txt <run-folder>/allowances.txt`. Record both commands and exit 0 in the run log. A failed gate rerun, a missing gate result, or failed equivalence verification rejects the correction; keep the retained failure evidence and use the technical work or owner-disposition path. Do not mark the correction complete or write a passing record while any required gate fails or is unknown.

`harness/scripts/run-ticket.mjs` validates declaration-correction records in one shared read-only validator called from both `toolRecordCheck` and `manualRecordCheck`. When no `declaration-correction-*` file exists, both record checks behave exactly as before. When such a file exists, the validator rejects any name that is not `declaration-correction-<positive-integer>.json`; any sequence gap or duplicate; any symlink or non-regular file; any missing or extra key; any wrong type or unsupported value; any `ticketId` mismatch; any `pass` without its exact `handoff-<pass>.md` artifact; any `sourceArtifact` that differs from `correctedArtifact` or is missing or outside the run folder; any unsupported `declaration` value; any `failureEvidence` that is missing or outside the run folder; any `correctionClass` other than `declaration-only`; any `technicalVerdict` and `technicalVerdictArtifact` mismatch; any implementation SHA that differs from the recorded pass SHA or, in a manual run, the `Implementor returned pass <pass> commit <SHA>` bullet; any equal original and corrected hashes; any chain or current-file hash mismatch; any tool-bound revise evaluation artifact modification; and any record filename absent from a run-log `declaration-only correction` bullet. Each failure names the record filename and the rejected condition. The validator must not change state, records, Git, or run counts.

Tool-managed and manual full-lane runs use the same record path, schema, reject conditions, gate reruns, and run-log bullet forms. The tool-managed Orchestrator appends run-log bullets under the existing append-only rule and writes the record without editing tool state. The manual Orchestrator uses the existing manual bookkeeping helpers or a supported editing tool to write the record and append the bullets. The record adds no new command and changes no pass count, revision tally, approval binding, closeout binding, or token-usage record. Existing record-check compatibility and behavior for runs without declaration-correction records stay unchanged.

### Run token-usage metadata records

Tool-managed runs in both lanes record explicit token-usage metadata for `harness/scripts/token-usage.mjs` through `run-ticket.mjs start` and `closeout`. Manual full-lane runs with a session log record the same explicit metadata through `manual-token-usage-start` and `manual-token-usage-complete`. Manual full-lane runs without a session log stay on the existing manual workflow and write no token-usage records.

Pass `--session <session-log>` once and one or more `--interaction <interaction-id>` values after the ticket ID in `start`, and after the run folder and optional approval file in `closeout`. For manual full-lane runs, run the helpers from the repository root:

```sh
node harness/scripts/run-ticket.mjs manual-token-usage-start <run-folder> --session <session-log> --interaction <interaction-id> [--interaction <interaction-id> ...]
node harness/scripts/run-ticket.mjs manual-token-usage-complete <run-folder> --session <session-log> --interaction <interaction-id> [--interaction <interaction-id> ...]
```

Each command requires exactly one `--session` value and one or more `--interaction` values. The values must be explicit. The agent can find its own session log path from `COPILOT_AGENT_SESSION_ID` and select top-level main-agent interaction IDs from `assistant.turn_start` events. Do not guess ambiguous boundaries or infer attribution from prompt content, timestamps, model names, working directories, plan text, session history, or run-folder names beyond the validated run-folder ticket ID. The manual helpers store the supplied values, use the validated run-folder ticket ID, do not read or parse the session log, and do not change `run.log` or `heartbeat`.

Each record is one JSON object with exactly three keys: `ticketId` (a valid ticket ID matching the run ticket), `sessionLogPath` (a nonempty string stored exactly as supplied), and `interactionIds` (a nonempty array of unique nonempty strings in supplied order). `start` writes `harness/runs/<run-folder>/token-usage.start.json` when metadata options are supplied. `closeout` writes `harness/runs/<run-folder>/token-usage.json` only after closeout and merge succeed. `manual-token-usage-start` writes `harness/runs/<run-folder>/token-usage.start.json` at the start of a manual run when the session log and interaction boundaries are explicit. `manual-token-usage-complete` writes `harness/runs/<run-folder>/token-usage.json` only after the manual closeout commit and merge verification succeed, and before the final `## SPEC CHANGE` and `## Metrics` sections are added to the run log.

A recorded run must have both records. Start and completion must agree on `ticketId` and `sessionLogPath`. The completion `interactionIds` must contain every start interaction ID and may add continuation interaction IDs for the run. When a start record exists, `closeout` requires metadata options and validates them against the start record and run state before any closeout change. Closeout metadata options without a start record fail. Runs without a start record and without metadata options keep the existing behavior and write no completion record. The manual helpers follow the same consistency rules: completion requires a valid start record, and a missing, unreadable, non-regular, malformed, wrong-ticket, conflicting, or schema-invalid start record fails completion. The manual helpers fail closed before writing on missing, partial, duplicate, empty, unknown, unexpected, or malformed options, a missing or invalid manual run folder, `state.json` presence, an invalid run log or heartbeat, a final footer, or a held `.lifecycle.lock`. Existing record files are never overwritten, including through symlinks or non-regular files. A failed write leaves no misleading record and cleans its temporary file. A failed start or closeout writes no misleading record. A failed closeout leaves no completion record. A failed completion leaves no completion record and preserves the start record. If writing the completion record fails after a successful merge, `closeout` reports the failure and does not report a successful closeout.

`harness/scripts/token-usage.mjs --run` consumes records from tool-managed and manual full-lane runs with the same validation, fail-closed behavior, report shape, plan updates, byte preservation, and idempotence. `manual-record-check` does not require token-usage records.

## Run a Compliance audit batch

Ask the Orchestrator to run one or more Compliance check IDs in the supplied order on a starting branch, for example `Compliance-02 Compliance-04 main`. The Orchestrator wrapper hint accepts that form. A direct standalone Auditor run is a one-check batch. A separate request starts a new batch unless it explicitly continues a stopped batch. Compliance audits do not use the ticket lifecycle commands above, create no ticket branch, set no ticket status, and use no independent Evaluator.

After clean preflight, capture the exact batch start timestamp, starting branch, and starting HEAD. For an orchestrated batch the Orchestrator names the shared branch `compliance-<yyyymmdd-hhmm>` from the batch start time, creates it from that HEAD, and verifies the branch before creating a run folder or dispatching an Auditor; a direct standalone Auditor does the same for its one-check batch. If the branch name already exists, stop without reusing it. A preflight failure creates no branch or run folder. If branch creation or validation fails, stop, preserve any branch and run artifacts, report the actual state, and request disposition.

Run every requested check in order on that same compliance branch. Keep each check's run ID `<check-id>-<yyyymmdd-hhmm>`, distinct run folder and report, per-check start timestamp, per-check baseline, and Compliance ledger `Last run`. The branch timestamp identifies the batch and does not replace a check's own timestamp. Each check starts from the compliance branch HEAD left by the preceding check. Each report and run log identifies the shared branch, batch starting branch and SHA, and per-check baseline. Later check logs link to the first run log in the batch. Per-check run folders and reports stay distinct.

The Orchestrator creates, tracks, verifies, and merges the compliance branch. The Auditor commits audit fixes, the check's ledger row, and follow-up tickets and their plan rows on the branch, and must not create or merge a branch during an orchestrated run. A direct standalone Auditor creates and merges its one-check branch and records the starting branch, starting HEAD, compliance branch, and merge result in its report. Only the Auditor edits the Compliance ledger; the Orchestrator does not edit it or set ticket status for an audit.

Recurring Compliance audits never dispatch or require an independent Evaluator and create no evaluation artifacts. An audit is complete when the Auditor returns `clean` or `findings` and all required reports, handoffs, commits, and mechanical boundary checks are complete. Findings do not block a completed batch from merging. After every requested check completes, the Orchestrator merges the compliance branch once into the recorded starting branch, verifies the merge commit and clean tree, and follows the [commit message contract](commit-messages.md). Record the batch branch, starting branch and SHA, merge target, and merge SHA or `none` in each run log and the Orchestrator return block; append the final merge result to the last check log.

Do not merge when branch creation or validation fails, an audit stops, a required artifact or mechanical check remains incomplete, a correctable artifact gap stays unresolved under the retry limit, or the starting branch has advanced before merge. Preserve any branch and run artifacts, report the actual state, and request disposition; do not reset, rebase, or overwrite a branch. A correctable artifact gap gets a targeted Auditor correction and a rerun of the affected check. An explicitly authorized continuation uses the same compliance branch and a new linked run with a fresh per-check timestamp and baseline, never reuses the stopped run ID or artifacts, and is not started by an unrelated request. An unresolved compliance branch stops for disposition.

## Amend a paused tool-managed full run

For a tool-managed full run paused at status `committed`, the Orchestrator can register an owner-approved ticket amendment from the repository root:

```sh
node harness/scripts/run-ticket.mjs amend <run-folder> <ticket-commit-sha> <authorization-record>
```

This is a full-lane paused-run path only. The run must stay at status `committed` with no closeout, merge, or outcome, on the ticket branch, with the target still at the recorded baseline, the open ticket present, the done ticket absent, and the ledger valid against the recorded start state and validated lifecycle commits. The ticket commit must be a single-parent commit on the run branch after the final implementation commit, and the recorded pass chain must validate. Its actual Git diff may change only the open ticket path and, optionally, `harness/plan.md` only for a validated lifecycle row-status change. A separately committed pause ledger change that changes only the `harness/plan.md` ticket row status is also accepted before registration. The current ledger must match the recorded expected in-progress ledger when no validated ledger commit exists, or the validated `HEAD` ledger after such a commit. Unrelated plan changes, `done` status transitions, wrong rows, and unrecorded plan edits are rejected. A ticket commit or ledger commit is not an implementation commit. The command rejects commits that contain unrelated paths, are outside the run branch history, or equal the final implementation commit. A ticket amendment commit that intervenes between pass implementation commits is outside the supported same-run revision chain; stop for owner disposition and use the existing owner-authorized manual recovery path.

The owner decision uses the existing `human-acceptance.md` template structure and a run-local regular non-symlink `human-acceptance.md` or numbered `human-acceptance-N.md` file. Preserve its bytes unchanged. The record must have exactly one checked Part D disposition, `Decisions given, continue`, and a completed Part B decision table with a nonblank Human decision in every data row. Each Part B Human decision must positively approve the amendment. The combined owner decision text from the Part B Human decision and Rationale cells and the Part D `Scope or rationale for my decision` value must name the exact run ID and ticket ID, cite exactly the current prior SHA-256 ticket hash and the proposed SHA-256 ticket hash, include no other 64-hex SHA-256 value, and explicitly approve the amendment. General continuation, contracted or other negations, bare negative or refusal answers such as `No`, `Decline`, `Reject`, or `Not approved`, contradictions across the Part B decision, Part B rationale, and Part D rationale, a non-empty Part C row marked `Blocking?` yes, conflicting marks, an unanswered row, another run or ticket, or wrong or stale hashes fail. The committed ticket blob must be a regular file whose SHA-256 equals the approved proposed hash. The gate checks the recorded authorization only; it does not prove a person's identity cryptographically.

The runner stores an append-only JSON Lines journal at `harness/runs/<run-id>/ticket-amendments.jsonl`. Each entry records the version, sequence, run ID, ticket ID, prior hash, proposed hash, ticket commit, authorization record filename, and authorization record SHA-256. The start-time `ticket.snapshot.md` bytes and original `state.ticketHash` stay immutable. The active ticket hash is derived by validating the snapshot hash and following the ordered prior-hash and proposed-hash links; the tool never installs it by replacing the original hash. Every later command re-validates the whole chain: sequence, run and ticket identity, links, unique commits and proposals, single-parent commits, branch history order, actual diffs, ticket blob hashes, parent ticket hashes, authorization record bytes and decision, and protected boundaries. Repeating registration of the exact latest entry returns OK without appending another entry. Replaying an earlier or duplicate entry, or registering a conflicting entry, fails. A failed `amend` does not change state, the run log, the journal, the snapshot, or the authorization record.

The protected boundaries are the execution profile (canonical parsed `lane`, `changeClass`, `paths`, `checks`, and flags), the `Scope-gate allowances` section, the `Ticket-assigned gate extensions` list, the `Mechanical checks` section, and the `One-time manual verification` section. Changes to any of these are rejected even with an owner decision for the exact hash. Heading presence changes and malformed or ambiguous sections fail closed. Ordinary requirement text outside these boundaries may change. The Orchestrator also reviews the complete amended text for scope or check changes before seeking authorization.

A successful amendment appends the entry, keeps `state.ticketHash` unchanged, clears the prior successful check, and updates the recorded lifecycle fingerprint for the validated code and ledger state. All earlier checks and approvals remain historical evidence, not acceptance for the amended ticket. After an amendment, run `check` again and obtain a fresh independent Evaluator verdict. The approval must bind to the active ticket hash and exact final implementation SHA, and closeout requires a fresh successful check bound to the active ticket hash, final implementation SHA, and current HEAD. The amendment path does not bypass the final implementation SHA binding. Check and closeout work with the validated ledger lifecycle state, including a committed `awaiting-human` row status. Closeout uses the amended ticket bytes and creates its commit on the validated HEAD.

## Check a human-acceptance SHA

Before explicit human-acceptance closeout of a tool-managed run, the Orchestrator can compare the completed record's implementation SHA with the current implementation SHA:

```sh
node harness/scripts/run-ticket.mjs human-acceptance-sha-check <run-folder> <record-file>
```

This read-only command accepts a run-local regular non-symlink `human-acceptance.md` or numbered `human-acceptance-N.md` record with exactly one checked Part D disposition, `Explicitly accept this implementation`, matching ticket and run identity, no conflicting decision or blocking requested change, and one valid full `Current implementation commit` SHA equal to the final implementation commit from the last recorded pass in `state.implementation.sha`. It rejects missing, blank, placeholder, ambiguous, invalid, or stale values without changing state, Git, the ledger, or the record. On success it prints OK with the ticket, run, and implementation SHA and notes that the gate does not grant acceptance, create an Evaluator pass, or automate human-acceptance closeout. The gate alone does not produce an approval or done outcome. A later implementation change needs a new numbered explicit confirmation tied to the new SHA; preserve the earlier completed record unchanged. Failed and `awaiting-human` outcomes keep their existing behavior.

## Failures and existing workflows

A preflight failure leaves the ledger unchanged. Later failures preserve the actual branch, files, commits, and evidence. The tool does not reset, stash, amend, discard files, force a merge, or rewrite history.

Do not edit recorded state to bypass a failure. Do not start another run over an existing ticket branch. If the target advances or a merge fails, report the exact state and obtain disposition. Do not report the ticket done because its branch contains a closeout commit.

The runner supports bounded same-run multi-pass implementation, its closeout, and the owner-authorized paused-run ticket amendment path above. Bounded same-run revisions within the three-revision limit use the tool-managed revision loop. It does not automate blocking-child orchestration, human acceptance, human-acceptance closeout, failed-run continuation, protected dirty-file exceptions, or undeclared dependent-ticket repairs. The human-acceptance SHA gate is read-only and does not grant acceptance or create an Evaluator pass. Unsupported cases stop explicitly. Preserve evidence and use the existing full workflow with owner disposition.

For a tool-managed full run with an Evaluator `awaiting-human` verdict, preserve the final implementation commit and the run evidence, set the plan row to `awaiting-human`, and prepare `human-acceptance.md` in the run folder. Record `Outcome: awaiting-human`; do not close out, merge, or change the run state to done. Commit only the tracked ledger update. The ignored run record and human checklist do not make the tracked worktree dirty. Keep the existing Orchestrator continuation procedure and the manual workflow unchanged. The runner still does not automate human acceptance; use `human-acceptance-sha-check` only as the narrow Orchestrator validation before an explicit human-acceptance closeout in the existing workflow.

For a tool-managed full run with an Evaluator `revise` verdict, record the revision with `revise` and open the next pass while the revision tally is below three. After the third revision's evaluation, do not dispatch a fourth Implementor; apply the existing Orchestrator failed or `awaiting-human` outcome and preserve the final implementation commit, verdict, and evidence. When the runner rejects a revision or the state is unsupported, preserve the commit and verdict and stop for owner disposition or use the existing owner-authorized manual recovery path. Do not edit the committed implementation outside a supported pass. An owner-approved ticket amendment on the paused committed run can use the `amend` command above without replacing the final implementation commit. Manual full runs keep their existing revision loop and same-run amendment instructions; the tool-managed revision command does not change that manual workflow.

After a tool-managed run stops before closeout, owner-authorized manual recovery uses a new timestamped run folder. Keep the stopped run unchanged, link it and the retained owner authorization in the recovery record, and reuse only the stopped run's existing independent verdict and verified check evidence. Run `manual-merge-message-check` and `manual-merge-check` against the recovery record. Stop if the authorization or acceptance evidence is missing.

The bounded learning closeout above does not support other learning paths or file operations. Keep required topics within its limits; otherwise stop for manual full-workflow disposition. Do not omit a required learning write to obtain an automated closeout.

The tool repairs relative Markdown links to the moved ticket in open and completed ticket specifications that are listed exactly under the ticket's `Additional Orchestrator-closeout-only paths`, and includes those repaired files in the closeout commit. It stops before mutation when a referring ticket specification is not listed there or when a declared referring file has a relative link it cannot repair safely, such as a relative HTML `href` or `src` or a link in an indented block. Do not widen scope or ignore a broken link to complete closeout. Historical run and lesson records remain unchanged.

## Manual workflow bookkeeping

For an established manual ticket run, the Orchestrator can use these helpers from the repository root:

```sh
node harness/scripts/run-ticket.mjs manual-event <run-folder> "Evaluator dispatched pass 1; revision tally 0/3; artifact <run-folder>/evaluation-1.md"
node harness/scripts/run-ticket.mjs manual-manifest <run-folder> 1 <pass-entry-sha> <pass-final-sha>
node harness/scripts/run-ticket.mjs manual-status <run-folder> in-progress
node harness/scripts/run-ticket.mjs manual-token-usage-start <run-folder> --session <session-log> --interaction <interaction-id>
node harness/scripts/run-ticket.mjs manual-token-usage-complete <run-folder> --session <session-log> --interaction <interaction-id>
```

`manual-event` appends one current-time log bullet and updates the heartbeat. It does not create the run or its log and refuses a final footer. `manual-manifest` creates `changed-paths-N.txt` from the exact pass commit range, includes both sides of renames, reads it back, and runs the scope gate using the existing run-local `allowances.txt`. It retains the manifest and logs a failed gate; it never replaces an existing manifest or infers allowances. Use the pass-entry SHA after any intervening child or checkpoint, and use the same SHA for an intentional no-op. `manual-token-usage-start` and `manual-token-usage-complete` record explicit token-usage metadata in `token-usage.start.json` and `token-usage.json` for a manual full-lane run with a session log. They validate the manual run folder, use the run-folder ticket ID, fail closed before writing, never overwrite existing records, and do not change `run.log` or `heartbeat`. See [Run token-usage metadata records](#run-token-usage-metadata-records) for the schema, consistency, placement, and no-inference rules.

Run-scoped state-changing commands acquire `.lifecycle.lock` before reading mutable run state. A concurrent or leftover lock makes the command stop without changing the lock. Check its recorded process, host, command, and the run state before recovery. Remove the lock only after you confirm that no lifecycle command still owns it; if you cannot confirm that, stop and ask the owner.

`manual-status` changes only the existing ticket row to `in-progress`, `failed`, or `awaiting-human`, after checking its branch, specification, table, staged state, and plan boundary. It does not insert missing rows or perform a `done` closeout. The Orchestrator must first establish that the transition is authorized, complete scope readiness and decision checks, and retain responsibility for formatting, committing, moving the ticket, merging, and final outcome. These helpers do not dispatch roles, establish a verdict, or replace independent evaluation. If their bounded checks do not apply, preserve the existing manual procedure and evidence.

`tool-record-check <run-folder>` reads a tool-managed full-lane run record without changing Git state or run state. It validates recorded amendment chain evidence and the recorded pass chain, checks the run log against each pass implementation commit and the successful check bound to the final implementation commit, and requires every operational timestamp line to be a single Markdown `- ` bullet with a valid timestamp and every operational timestamp to be the same as or later than the preceding one, matching `manual-record-check`. For every recorded pass it requires, in chronological order, an `Implementor dispatched pass N` bullet, an `Implementor returned pass N commit <sha>` bullet, passing `handoff-completeness gate pass N` and `commit-scope gate pass N` bullets with exit code 0, an `Evaluator dispatched` bullet naming the pass and evaluation artifact, and an `Evaluator verdict` bullet naming the verdict and artifact; a later correction bullet does not repair missing or out-of-order events. Each `Implementor dispatched pass N` bullet must appear before the pass's `implementation committed <sha>` bullet in log order and have an earlier or equal timestamp; a dispatch recorded after that commit fails `tool-record-check`. It requires contiguous numbered regular `handoff-N.md`, `changed-paths-N.txt`, and `evaluation-N.md` pass artifacts matching the recorded passes, rejects missing, extra, wrong-numbered, non-regular, or symlinked artifacts, validates human-acceptance or approval files as regular files, checks that an approval uses the active ticket hash and final implementation SHA, validates the final `Implementor passes`, `Revise cycles`, and `Evaluator passes` metrics against the recorded passes, and rejects conflicting approval, outcome, malformed, or legacy single-pass state.

Three read-only commands check manual records and manual merge messages:

```sh
node harness/scripts/run-ticket.mjs manual-record-check <run-folder>
node harness/scripts/run-ticket.mjs manual-merge-message-check <run-folder> merge-message.txt
node harness/scripts/run-ticket.mjs manual-merge-check <run-folder> <target-branch> <baseline-sha> <closeout-sha> <merge-sha> merge-message.txt
```

`manual-record-check` reads the run log and inventories numbered handoffs and evaluations without reading their contents. It checks ordered timestamp bullets, dispatch and return records, pass-labelled gate exit codes, artifact counts, and the final outcome marker. It also checks the final SPEC CHANGE and Metrics sections, their timestamps, required counts, and the estimate label. The Metrics counts match the handoff and evaluation artifacts in that run folder, so a closeout-only recovery reports 0 for all three counts; preserved counts from a linked stopped run belong in a separate note line naming the stopped run folder, outside the counted fields. A `done` record requires ticket-branch preflight evidence before closeout-readiness and allowance-probe evidence, with those two in either order, then ordered closeout commit-scope, closeout-commit, and merge-message-check evidence. For a manual continuation, the active-ticket preflight recorded at run start satisfies the ticket-branch preflight evidence requirement when the log records it as a ticket-branch preflight with its command and exit 0, or when a current-time correction cites that original timestamp, command, and exit 0. Do not run a fresh active-ticket preflight after writing untracked learning topics before the closeout commit, because active mode rejects untracked paths. Dispatch bullets must name the pass and artifact. Return bullets use `Implementor returned pass N commit <full-sha>` or identify the Evaluator verdict artifact. Gate bullets must name the pass, gate, and exit code. Evaluation for a handoff requires preceding successful handoff-completeness and commit-scope gate records. A return bullet appended after its gate bullets fails the check, and a later correction bullet cannot repair that ordering.

Use the `manual-handoff-gate` helper to record a handoff gate in its canonical form: `handoff-completeness gate pass N: java ...; exit 0; output: ...`. Record Evaluator results as `Evaluator verdict for pass N: <verdict>; artifact <run-folder>/evaluation-N.md`. Free-form gate or verdict wording does not satisfy the record check.

The record command supports single-segment manual ticket logs and same-folder paused-footer continuations without code fences. For a continuation, preserve the earlier pause footer and `SPEC CHANGE` section, append the human decision and later dispatch, return, gate and Evaluator bullets, and add one final `SPEC CHANGE` immediately before the final `Metrics` footer. Each pause needs its own numbered human-acceptance record, and each continuation pass is checked against dispatches after that pause's human response. It rejects malformed continuations and unsupported structures rather than rewriting history. It does not prove that commands ran, artifacts are truthful, revision budgets are correct, or heartbeat updates occurred at every event. Keep those checks and semantic acceptance with the Orchestrator. A recorded `done` outcome is not proof of a successful merge.

For a merge after a pause in the same run folder, preserve the prior paused `Metrics` section and `SPEC CHANGE` section. When the continued run has not written its final `Metrics` footer yet, the merge helpers validate the reviewed message structure and the paused sections only; final outcome and footer checks remain with `manual-record-check` after finalization. Once the final `Metrics` footer is present, the merge subject and release-note structure must match the final ticket record, and the final operational outcome must be `done`. Reject a malformed final record or paused section instead of reconstructing missing events or weakening merge checks.

Before merging, save the reviewed merge message as a regular file directly inside the run folder and run `manual-merge-message-check` with its filename. The command checks the exact `Merge <ticket-id>` subject, requires `## What's changed` to be the first heading, and requires the final trailer. It does not change Git state, the run log, or the heartbeat. Record its invocation and result with `manual-event`.

For `manual-merge-check`, supply the original target baseline, accepted closeout SHA, and resulting merge SHA from retained run evidence. Each SHA must be complete. Supply only the reviewed message's filename as the last argument. The command repeats the structure check and compares that message with the actual merge message, ignoring trailing whitespace.

The merge command requires a clean checkout on the target, both pinned branch tips, the exact two merge parents, baseline ancestry, matching merge and closeout trees, and required commit trailers throughout the range. It reads Git objects, runs Git status, and reads the run log and named message file. Use it only when those reads are authorized. It does not switch branches, stage, commit, merge, or modify records. It does not prove acceptance, ledger correctness, scope, or the accuracy of release-note claims.

If either command fails, preserve the files and Git state. Record the actual failure and resolve it through the existing workflow. Never reconstruct missing historical events to obtain a pass. Use `manual-event` to retain the merge command and its result before finalizing the log. After finalization, the record command leaves the log and heartbeat unchanged. The Orchestrator runs the final `manual-record-check` after finalization and reports its command and result in the return block to the caller. It may save the output to a run-local ignored file such as `manual-record-check.txt` that the return block names. Do not append the check to the finalized log.

The remaining optimization ideas are in [the deferred-work note](token-usage-backlog.md). Token usage recording uses explicit session logs and explicit interaction or agent boundaries. Tool-managed runs and manual full-lane runs with session logs can record interaction metadata for the script, as described in the next section.

## Token-usage recording

The `harness/scripts/token-usage.mjs` script produces a read-only usage report and updates the plan table with measured ticket token totals. It accepts explicit inputs or consumes lifecycle records created by `run-ticket.mjs` for tool-managed runs and by the manual helpers for manual full-lane runs.

Prerequisites:

- An existing Node.js runtime only.
- Readable local Copilot session JSONL logs that the operator explicitly supplies.
- No dependencies, credentials, new role, watcher, launcher, automatic Orchestrator registration, or network service.

Timing: run the script after a finished run. The script never runs automatically from inside a response. Final-response usage is included only after that response is persisted. Rerun the script after the final response if needed. A live snapshot is not a complete total.

The read-only sanitized report command is:

```sh
node harness/scripts/token-usage.mjs report --session <session-log> [--session <session-log> ...] [--interaction <interaction-id> ...] [--agent <agent-id> ...] [--ticket <ticket-id>]
node harness/scripts/token-usage.mjs report --run <run-folder>
node harness/scripts/token-usage.mjs report --ticket <ticket-id>
```

Supply explicit session-log paths and at least one explicit boundary per ticket: a top-level interaction boundary ID or an agent boundary ID. Use multiple `--interaction` values for continuations. An `--agent <agent-id>` boundary selects that terminal subagent (completed or failed) and all its descendant subagents, but excludes the main agent and unrelated subagents. The command deduplicates stably by `(accounting.sourceSessionId, accounting.usageId)`, so re-read or overlapping logs and parent plus subagent logs count each request once. Conflicting records fail. The report is read-only and never edits the plan. It prints deterministic sanitized JSON to stdout with `version`, `ticket`, `interactions`, `agents`, `requestCount`, `totalTokens`, `models` (a per-model breakdown with `model`, `requests`, `inputTokens`, `outputTokens`, `cacheReadTokens`, `cacheWriteTokens`, `reasoningTokens`, `totalTokens`), and per-request provenance (`sourceSessionId`, `usageId`, `sequence`, `model`, `interactionId`, `agentId` (`main` or subagent id), `turnId`, `inputTokens`, `outputTokens`, `cacheReadTokens`, `cacheWriteTokens`, `reasoningTokens`, `totalTokens`). It prints no prompt, response, reasoning, tool-output, or credential content.

`report --run <run-folder>` reads the exact files `<run-folder>/token-usage.start.json` and `<run-folder>/token-usage.json` as regular files. The same files and validation apply to tool-managed records written by `start` and `closeout` and to manual full-lane records written by `manual-token-usage-start` and `manual-token-usage-complete`. It validates both records, their exact schema, and their agreement on `ticketId`, `sessionLogPath`, and the start-to-completion interaction inclusion rule. It uses the record ticket, session log path, and completion interaction IDs and produces the same report shape as explicit inputs. Reject more than one `--run` and reject combining `--run` with `--session`, `--interaction`, `--agent`, or `--ticket`.

`report --ticket <ticket-id>` discovers direct child run folders under `harness/runs/` and `harness/archive/runs/` whose names start with `<ticket-id>-`. It skips matching folders that contain neither record file, validates complete start and completion pairs with the same rules as `--run`, and uses the start record for a stopped run that has only `token-usage.start.json`. Every matched record must have the requested ticket ID. It combines the matched session log paths and interaction IDs, deduplicates interactions, and produces the same report shape as explicit inputs. It fails closed when no matching record exists, a record is malformed, conflicting, or for another ticket, or another ticket's run record maps a selected interaction. Do not combine `--ticket` lookup mode with `--session`, `--interaction`, `--agent`, or `--run`; the explicit `--session`/`--interaction`/`--agent` form keeps `--ticket` as its label.

Token measure: the sum of `inputTokens` + `outputTokens` per unique attributed request. Cache and reasoning counters are separate only. Do not add checkpoints, shutdown snapshots, context-size counters, estimates, costs, multipliers, or AIU. Shutdown or file inactivity is not completion.

The plan update command is:

```sh
node harness/scripts/token-usage.mjs update-plan --plan <plan-file> --session <session-log> [--session <session-log> ...] --map <ticket-id>=<boundary>[,<boundary>...] [--map ...]
node harness/scripts/token-usage.mjs update-plan --plan <plan-file> --run <run-folder> [--run <run-folder> ...]
node harness/scripts/token-usage.mjs update-plan [--plan <plan-file>] --ticket <ticket-id> [--ticket <ticket-id> ...]
```

The command updates one or more explicit ticket mappings. Each `<boundary>` is an interaction ID or `agent:<agent-id>`. Multiple `--map` values are allowed. It adds a trailing `Tokens` column after `Done on` to all five one-off tables (Bugs, Development, Features, Optimizations, Agents) if absent. It fills only explicitly mapped ticket cells with integer totals. It supports explicit historical backfill of existing completed rows. It preserves blank or unmapped valid cells and all other plan bytes. It is idempotent. It adds the summary section at the end of the plan file when absent, or updates it in place when present:

`update-plan --plan <plan-file> --run <run-folder> [--run <run-folder> ...]` takes one ticket mapping and session log path from each completed run record. It rejects duplicate `ticketId` values across records, conflicting interaction ownership between tickets, and records whose ticket is missing from the plan tables. Reject combining `--run` with `--session` or `--map`. It keeps the existing plan update, summary recomputation, byte preservation, idempotence, and sorting behavior. The explicit `--session`, `--interaction`, `--agent`, `--ticket`, and `--map` forms remain supported for runs without records.

`update-plan --ticket <ticket-id> [--ticket <ticket-id> ...]` discovers and combines the matching run records exactly as `report --ticket` does, one plan mapping per ticket. When `--plan` is omitted, it uses `harness/plan.md` from the current working directory. Reject combining `--ticket` with `--session`, `--map`, or `--run`, duplicate `--ticket` values, conflicting interaction ownership between requested tickets, and requested tickets missing from the plan tables.

```text
## Ticket token usage

| Group         | Recorded tickets | Tokens |
| ------------- | ---------------- | ------ |
| Bugs          | ...              | ...    |
| Development   | ...              | ...    |
| Features      | ...              | ...    |
| Optimizations | ...              | ...    |
| Agents        | ...              | ...    |
| Total         | ...              | ...    |
```

`Recorded tickets` counts nonblank integer `Tokens` cells per table. `Tokens` sums them. `Total` sums both. The command recomputes both on every update. It refuses malformed, duplicate, or ambiguous tables or summary, a non-trailing `Tokens` column, or invalid existing token values without writing.

Exit codes: exit 0 on success. Exit 1 for input, schema, attribution, completeness, conflict, or write failures, with `FAIL: ...` on stderr, no success-shaped stdout, and no plan write. `--run` record mode fails closed for missing either record file, a start-only run, unreadable or non-regular records, malformed JSON, missing or extra keys, wrong types, invalid ticket IDs, empty or duplicate interaction IDs, missing or invalid session logs, start and completion conflicts, duplicate ticket IDs across records, conflicting interaction ownership, or missing plan tickets. `--ticket` lookup mode uses the same validation except that a stopped run folder with only its start record contributes that explicit start record. It also fails closed when no matching run record exists, a matched record names another ticket, or another ticket's run record maps a selected interaction. Explicit agent boundaries fail closed when the agent is missing, incomplete, has no attributed requests, or overlaps another selected boundary. A successful report prints JSON on stdout. A successful update-plan prints one `OK: <ticket-id> <totalTokens> tokens (<requestCount> requests)` line per mapped ticket, sorted by ticket ID, then `OK: plan updated: <plan-path>` or `OK: plan unchanged: <plan-path>`. CLI usage errors exit 2 with `FAIL: usage: ...`. The report and update-plan commands print no prompt or response content.

Explicit boundary and mapping workflow: the operator supplies local session-log path(s) and explicit boundary IDs per ticket. A boundary is a top-level interaction ID or an `agent:<agent-id>` subagent subtree. One interaction can contain multiple tool or model turns. A ticket run can span multiple explicit boundary IDs or continuations. Include all selected boundaries. Exclude unrelated turns, audits, other tickets, ticket-authoring or refinement conversations, and pre-existing usage in a reused host session unless you explicitly record it as the boundary. Blocking-child ticket usage stays with the child. Never infer boundaries or mappings from prompt content, timestamps, model names, working directories, plan text, session content, or history. Completed boundaries can be reported while another unrelated interaction is still open; an incomplete selected boundary fails closed.

Record mode consumes only the explicit record fields. It does not infer or repair ticket attribution from prompt content, timestamps, model names, working directories, plan text, session history, or the run-folder name. A missing or invalid record fails closed and never falls back to scanning logs, other records, plan text, or history.

Shared-interaction limitation: when one interaction covers multiple tickets, require separate per-ticket sessions or agents, or another unambiguous explicit boundary. Use explicit `agent:<agent-id>` boundaries to attribute each ticket to its own subagent subtree, for example `--map Dev-T41=agent:<orchestrator-agent-id>`. `update-plan` refuses the same interaction ID or agent boundary mapped to two tickets, rejects overlapping boundaries, and `--ticket` lookup fails closed when another ticket's run record maps a selected interaction. Do not guess attribution.

Incomplete-source recovery: these conditions fail closed with nonzero diagnostics and no success-shaped report or zero substitution: missing or unreadable logs, malformed middle records, final unterminated or truncated records, unsupported schemas, invalid token values, uncorrelated or ambiguous attribution, missing terminal subagent evidence (neither `subagent.completed` nor `subagent.failed`), mismatched subagent totals, or incomplete final-response, continuation, compaction, or hook evidence. Recover by completing the run or response, or by supplying the correct explicit complete logs or boundaries. Do not trim or edit records. A `session.usage_record` that omits individual token counters records each omitted counter as 0 when at least one token counter is present, because the SDK omits counters it did not receive for an interrupted response; a record with no token counters, or with an invalid present value, still fails closed.

Subagent continuation after completion: a completed subagent can receive a later `user.message` and run more turns with the same agent ID and parent tool call. The `subagent.completed` `totalTokens` value covers only usage before that event. Continuation turns and their usage stay attributed to the same interaction and agent boundaries, and they fail closed unless every continuation turn is closed, the last continuation turn has a persisted final response, and no unanswered continuation message follows it. A `subagent.failed` terminal event is also accepted: every turn must be closed, a missing persisted final response is expected, an open direct child subagent fails closed, and a reported `totalTokens` value must still equal the parsed usage sum.

Historical backfill: backfill only through explicit `--map` mappings to existing completed ticket rows. Do not use automatic global backfill or inference.

## Check recommendation report

The check recommendation report is a manually invoked, read-only, advisory step. It maps changed paths and affected contracts or surfaces to recommended checks. No script, lifecycle command, hook, gate, or automatic workflow produces or runs it, and no run requires it to proceed.

The report uses only explicit ticket and repository records and does not infer paths, scope, or results. Its inputs are:

- The changed paths: the ticket's exact execution profile paths or the run's changed-path manifest.
- The affected contracts or surfaces, for example API contracts, generated contracts or types, `SPEC.md` or developer guides, browser or UI behavior, validation or persisted data, or harness roles, templates, and checks.
- The existing ticket execution profile and ticket-required checks.
- The standard project checks and the scheduled Compliance check definitions and cadence.

When an active run folder exists, the report output location is `<run-folder>/check-recommendation.md`, an ignored, uncommitted Markdown file. When no run folder exists, give the requester a named read-only note. The report is never a tracked deliverable and never enters an implementation commit. State the inputs used and the advisory status of the report. Use a Markdown table with one row per changed path or change group. Its columns are the changed path, the affected contract or surface, the recommended check, the existing ticket-required, automatic, or scheduled Compliance check that already covers it or `none`, and any gap or follow-up.

The Ticket Author, Orchestrator, or Implementor may prepare the report manually on request. The Ticket Author uses it as advisory input when selecting checks. The Implementor uses it when planning completion checks. The Evaluator uses it when reviewing check coverage. The Orchestrator uses it when dispatching or closing out. None of these roles is required to produce the report unless the ticket or owner requests one.

The report is advisory only. It never replaces, removes, waives, or weakens any ticket-required check, automatic project check, or scheduled Compliance audit or its cadence. It never changes a check obligation or claims that a check was run. It never authorizes path changes, scope changes, allowances, or gate changes. A recommended check that is not already required stays a recommendation or follow-up and becomes required only through normal ticket authoring and owner decision. The existing ticket profile, standard project checks, and Compliance check definitions and cadence remain the authority.

## Compare equivalent tickets

The equivalent-ticket comparison report is a manually invoked, read-only procedure and required-fields template for comparing equivalent tickets. The owner or Orchestrator invokes it manually on owner request. It adds no automatic model selection or routing, network service, dependency, new role, watcher, launcher, or script command.

The report uses only existing retained records and explicit inputs: [the plan](plan.md) `Tokens` totals, `harness/runs/<run-id>/run.log` and `state.json` timestamps, passes, revise cycles, verdicts, and outcome, evaluation artifacts and their findings, learning records, and explicit `token-usage.mjs report` output from explicit session logs and explicit interaction or agent boundaries, as described under [Token-usage recording](#token-usage-recording). It does not scan session logs automatically, infer attribution, infer a model from command success, or read protected data. It does not treat token counts as money or infer cost from them.

The report includes these required fields:

```text
## Equivalent-ticket comparison

Status: manual advisory report

### Compared tickets
<one or more ticket IDs and their run folders>

### Equivalence criteria and differences
<change class and scope, comparable check set, comparable role and model assignment, ticket size or risk, differences, and whether the tickets are equivalent>

### Per-ticket token measures
| Ticket | Uncached input | Cached input (read / write) | Output | Reasoning | Total | Provenance |
| <ticket-id> | <token-usage.mjs inputTokens> | <cacheReadTokens / cacheWriteTokens> | <outputTokens> | <reasoningTokens> | <totalTokens> | <exact token-usage.mjs report or plan provenance> |
<Show uncached input, cached input, output, reasoning, and total separately. Do not merge cached tokens into uncached input or total tokens.>

### Elapsed time
<Ticket: elapsed time from recorded run timestamps only where explicit timestamps exist; otherwise not recorded>

### Cost
<Ticket: cost only where an explicit source supplies it; otherwise not supplied; never inferred from tokens>

### Defects found
<Ticket: defects found and the exact source artifacts, for example evaluation findings, fix commits, Compliance findings, or learning records>

### Provenance
<Exact run-folder paths, record paths, session log paths, interaction or agent boundaries, and plan revision>

### Limitations
<Small samples, non-equivalent tickets, missing elapsed time or cost data, partial session coverage, and attribution limits>
```

All current role and model assignments and model-tier guidance remain unchanged. No routing policy is approved or implied by a comparison report. Automatic model selection and routing are not implemented. Do not infer a model from command success. Do not bypass an explicitly requested model. Token counts are not money and must not be converted to cost or inferred as money. A routing change needs a separate explicit owner decision and regression evidence.

The report is a manual read-only report. The owner or Orchestrator names its output path under the ignored `harness/runs/` tree, for example `<run-folder>/model-comparison-report.md`, or returns it in the response. The report is never a tracked deliverable, implementation path, lifecycle record, or plan update, and it never changes run state, ledger, or routing. This procedure needs no new read-only script command. It does not change `harness/scripts/token-usage.mjs` or its Node test.
