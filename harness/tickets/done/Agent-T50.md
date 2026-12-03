# Agent-T50. Assign ownership of Learner dispatch, lesson status, and learner topics

## Intent

The Learner and Archiver roles exist, but the contracts do not clearly assign the post-run Learner dispatch or the lesson proposal lifecycle. Process proposals in `harness/lessons/` are distinct from shared technical topics in `learnings/`, yet the technical topics are split into role-named directories even though the Implementor, Evaluator, and Orchestrator consume them and the Orchestrator persists them. Archive records and indexes are ignored for new files, but previously tracked files under `harness/archive/` still create version-control changes.

Source: Compliance-03-20261202-0004, report `## Findings` entry 6, at revision `976b3755650becfe40199a982cf5b9d41ea8440b` (pass-4 correction; pass-2 correction at `72601c2f939a08c1ccee8f833e89f9cc83dd0361`, where the plan lines were `harness/plan.md:132` and `harness/plan.md:134` and the Archiver citation was `harness/roles/archiver.md:24` alone; first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the plan lines were `harness/plan.md:119` and `harness/plan.md:121`): `.github/agents/orchestrator.agent.md:6` lists `agents: [implementor, evaluator, auditor, ticket-author]`; `harness/plan.md:133` names only the Ticket Author and Orchestrator and `harness/plan.md:135` the Archiver; `harness/roles/orchestrator.md:204` calls the return block "the boundary another coordinator and the Learner consume"; `harness/roles/learner.md:17` states "nothing you write is weighed, applied, or promoted by anything else in the harness"; `harness/templates/lesson.md:30-32` defines `## Application Status` with "Proposal 1: pending; not applied"; `harness/templates/ticket.md:16` uses "`tracked, not applied`"; `harness/roles/archiver.md:24-25` lets a lesson with proposals be archived when every proposal "has either been applied or has an explicit, authoritative disposition" and keeps a mixed lesson active "if even one proposal remains unresolved"; `harness/roles/archiver.md:52` states "Do not commit."; `learnings/README.md:7` names only "The Implementor, Evaluator, and Orchestrator"; `learnings/README.md:17` states that the Orchestrator "consolidates verified candidates and its own discoveries into `learnings/orchestrator/<kebab-case-topic>.md`"; tracked `learnings/learner/isolation-for-local-test-runtimes.md`, `learnings/learner/privacy-guard-dom-collection.md`, and `learnings/learner/trace-rendered-ui-observations.md` exist; `harness/gates/commit-scope.java:82-84` permits only `learnings/orchestrator/<topic>.md`, and the gate rejects `learnings/learner/topic.md` (exit 1).

## Scope and contract

- Learner proposals are advisory only: a proposal does not authorize implementation, promotion, or an outcome change. An owner may separately authorize work based on a proposal; the Orchestrator records the resulting status but does not decide whether a proposal should be adopted.
- After a full-lane ticket run has a finalized run folder and outcome (`done`, `failed`, `stopped`, or `awaiting-human`), or an audit run has a finalized run folder and outcome (`done`, `failed`, or `stopped`), the Orchestrator dispatches the Learner with the exact ID and run-folder path. Lightweight runs keep their existing optional Learner policy. Audit runs do not pause as `awaiting-human`; ambiguous policy findings are documented and ticketed before the audit continues through evaluation and closeout. Do not dispatch the Learner when preflight stops before a run folder exists. Learner work is post-run and non-blocking: it must not change the recorded outcome, ledger, or closeout, and a missing or failed Learner artifact does not reopen the run. Add `learner` to the Orchestrator wrapper's dispatch allowlist without broadening the Learner's tools.
- Use one Application Status lifecycle in `harness/templates/lesson.md` and `harness/templates/ticket.md`: each new proposal starts `pending; not applied`; when a linked follow-up ticket is opened and indexed, the Orchestrator records `tracked, not applied` and the ticket link; only after independent Evaluator pass and verification in the current owning document does the Orchestrator record `applied` with that evidence. If the owner or owning-document owner explicitly declines the proposal, the Orchestrator records `not applied` with the decision source and reason. The Orchestrator records decisions and evidence but does not make the adoption or decline decision. Failed, stopped, awaiting-human, partial, or unresolved work must not be marked `applied`; leave it pending or tracked unless an owner separately declines it, in which case record the explicit `not applied` disposition. The Archiver may archive a lesson only when every proposal is applied or has an explicit authoritative not-applied disposition; it does not update proposal statuses.
- Store shared technical topics as flat `learnings/<kebab-case-topic>.md` files, with no role-named subdirectories. The Implementor, Evaluator, and Orchestrator consume relevant topics; the Orchestrator remains the curator and committer. Move every tracked topic file from `learnings/orchestrator/` and `learnings/learner/` to the root, preserving substantive content. Retarget relative links only as needed to resolve to the same destination after the move. Replace any Markdown links from tracked topics into `harness/archive/` with concise plain-text historical citations and summaries that retain the run ID and relevant evidence; do not leave tracked topics linking to local-only archive records.
- Remove every currently tracked path under `harness/archive/` from the Git index without deleting or changing its working-tree contents and without rewriting Git history. The existing `.gitignore` rule already ignores this subtree. All archive records and index files remain local and ignored; the Archiver continues updating its local indexes and does not commit them.
- The persistent scope-gate rule accepts only flat lowercase kebab-case topic files directly under `learnings/`; the existing exact `learnings/README.md` rule remains separate. For the migration only, use an immutable exact-path manifest captured at the implementation baseline, kept as run-local evidence and not committed. The owner accepted the current dirty worktree as this baseline; preserve unrelated pending changes. The manifest authorizes index-only removal of tracked baseline archive paths and the exact baseline topic source/destination pairs for the flat move; it does not authorize archive additions or worktree changes. Record the tracked archive inventory separately from SHA-256 hashes for every existing archive file so the migration can prove local bytes were preserved. Verify topic content is unchanged except for the approved link updates and archive-citation summaries. Do not add a permanent `harness/archive/` allowance or permit nested learning topics; normal post-migration checks must reject archive paths and non-flat topic paths.
- Preserve existing lesson and technical-learning content apart from the explicitly allowed path and citation changes. Prerequisite: [Agent-T53](./Agent-T53.md) must complete its owner decision and make the exact path `harness/templates/lesson.md` declarable before this ticket is dispatched; consume that accepted gate change without duplicating, contradicting, or weakening it.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T50.md`
- `harness/tickets/done/Agent-T50.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `.github/agents/orchestrator.agent.md`
- `harness/gates/commit-scope.java`
- `harness/roles/learner.md`
- `harness/roles/archiver.md`
- `harness/roles/orchestrator.md`
- `harness/templates/lesson.md`
- `harness/templates/ticket.md`
- `learnings/README.md`
- The flat-root destinations and exact old-path/new-path pairs for every topic file in the implementation-baseline migration manifest.
- The exact baseline inventory under `harness/archive/` for the one-time index-only untracking migration; this is not a standing directory allowance.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- `java harness/gates/commit-scope.java --self-test`: accept a flat lowercase kebab-case `learnings/<topic>.md`; preserve the exact `learnings/README.md` rule; reject nested and role-named topic paths, malformed topic names, and archive paths during normal checks. In a temporary index/worktree fixture, allow only index-only removals for exact manifest-listed archive paths while preserving their worktree bytes, plus exact manifest-listed topic source/destination moves; reject changed archive bytes, archive additions, an unlisted archive path, an invalid topic move, and an unrelated path.
- Role-prompt dispatch and status behavior have no executable test harness; the Evaluator verifies the named manual scenarios below.

Standard project checks (retain only those that apply):

- Gate changes: run `java harness/gates/commit-scope.java --self-test`, `java harness/gates/handoff-complete.java --self-test`, and `java harness/gates/preflight.java --self-test`; each must exit 0.
- No application build or test checks are required; this is a harness-documentation and gate change.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Trace a full-lane ticket run through each finalized outcome (`done`, `failed`, `stopped`, `awaiting-human`) and an audit run through (`done`, `failed`, `stopped`): confirm the Orchestrator dispatches Learner with the exact run folder only after closeout, an ambiguous audit finding is ticketed and proceeds through evaluation and closeout without `awaiting-human`, no Learner dispatch occurs for a preflight stop without a folder, and Learner failure or proposals do not change the run outcome or ledger.
- Use a lesson with multiple proposals to verify the status sequence: `pending; not applied`, then `tracked, not applied` with its ticket link, then `applied` only after Evaluator pass and owning-document verification; separately verify an explicit owner decline records `not applied`, its source, and its reason. Confirm unresolved or failed work stays unsettled and the Archiver does not infer a disposition or change statuses.
- Capture the exact baseline path manifests. After migration, confirm every topic source has one root destination with no collision, substantive content is preserved, all remaining relative Markdown links resolve, and no tracked topic contains a Markdown link into `harness/archive/`. Confirm archive-evaluation references are concise plain-text summaries retaining their run IDs and findings.
- Before and after archive untracking, compare the exact `git ls-files -- harness/archive/` inventory and per-file hashes. Confirm every baseline file remains in the working tree with identical bytes, no path under `harness/archive/` remains tracked, and the existing ignore rule covers the local files. Confirm the Git history was not rewritten and normal scope checks reject future archive-path changes.

## Acceptance criteria (the Evaluator judges)

- The Orchestrator dispatches Learner after every finalized full-lane ticket run (`done`, `failed`, `stopped`, or `awaiting-human`) and audit run (`done`, `failed`, or `stopped`) that has a run folder, but not after a preflight stop without a folder. Lightweight runs keep their existing optional Learner policy. An ambiguous audit finding is documented and ticketed rather than pausing the audit as `awaiting-human`; Learner remains advisory and non-blocking.
- The lesson and ticket templates and role contracts agree on the status lifecycle and ownership. The Orchestrator records ticket links, verified application, and explicit owner dispositions without making adoption or decline decisions; unresolved work is never labeled applied or archived as settled.
- All technical topics are in the flat `learnings/` root, are shared by the Implementor, Evaluator, and Orchestrator, and remain curated and committed by the Orchestrator. Existing substantive content is preserved, relative links resolve, and archived-evidence references are plain-text summaries rather than links into the ignored archive.
- No file under `harness/archive/` is tracked after the migration; local archive files and bytes remain intact and ignored. The Archiver continues to update local indexes without committing them, and no Git history is rewritten.
- The scope gate grants only the approved flat learning-topic path and the exact one-time migration operations; it rejects nested topic paths and all archive paths outside the one-time migration.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
