# Agent-T50. Assign ownership of Learner dispatch, lesson status, and learner topics

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

The Learner and Archiver roles exist, but no role or plan instruction dispatches the Learner, lesson application statuses use two different vocabularies with no named updater, the Learner contract says nothing it writes is ever weighed or applied while the Archiver and ticket template do exactly that, tracked `learnings/learner/` topics exist that no role may write or commit, and Archiver index changes are left uncommitted with no committing role.

Source: Compliance-03-20261202-0004, report `## Findings` entry 6, at revision `a13ee79a4eaa490dd984dd29d8e190562cf067e3`: `.github/agents/orchestrator.agent.md:6` lists `agents: [implementor, evaluator, auditor, ticket-author]`; `harness/plan.md:119` names only the Ticket Author and Orchestrator and `harness/plan.md:121` the Archiver; `harness/roles/orchestrator.md:204` calls the return block "the boundary another coordinator and the Learner consume"; `harness/roles/learner.md:17` states "nothing you write is weighed, applied, or promoted by anything else in the harness"; `harness/templates/lesson.md:30-32` defines `## Application Status` with "Proposal 1: pending; not applied"; `harness/templates/ticket.md:16` uses "`tracked, not applied`"; `harness/roles/archiver.md:24` archives lessons only when each proposal "has either been applied or has an explicit, authoritative disposition"; `harness/roles/archiver.md:52` states "Do not commit."; `learnings/README.md:7` names only "The Implementor, Evaluator, and Orchestrator"; tracked `learnings/learner/isolation-for-local-test-runtimes.md`, `learnings/learner/privacy-guard-dom-collection.md`, and `learnings/learner/trace-rendered-ui-observations.md` exist; `harness/gates/commit-scope.java:82-84` permits only `learnings/orchestrator/<topic>.md`, and the gate rejects `learnings/learner/topic.md` (exit 1).

## Scope and contract

- Decision needed before implementation; this draft does not prescribe an answer. The Ticket Author records the owner's decision before the ticket is dispatched. Competing states and decisions required: (a) who dispatches the Learner and when; (b) one lesson-status vocabulary and the role that updates it; (c) whether `harness/roles/learner.md:17` or the Archiver/ticket-template application path is authoritative; (d) whether `learnings/learner/` is a supported topic directory and which role writes and commits it; (e) which role commits tracked Archiver index changes.
- After the decisions, each of those five workflow states has exactly one named owning role, and the Learner, Archiver, Orchestrator, lesson template, ticket template, and `learnings/README.md` state the same vocabulary and ownership.
- Preserve existing lesson and learning content. Prerequisites: owner decisions; Agent-T53 if new paths must become declarable.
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

- `harness/roles/learner.md`
- `harness/roles/archiver.md`
- `harness/roles/orchestrator.md`
- `harness/templates/ticket.md`
- `learnings/README.md`
- Changes to `.github/agents/orchestrator.agent.md` are declarable; changes to `harness/templates/lesson.md` or `.github/agents/learner.agent.md` need an owner-authorized declarable-path extension (see Agent-T53); the Ticket Author lists the exact paths the decision requires.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: harness-documentation change with no executable behavior; state that explicitly. The Evaluator verifies the acceptance criteria by reading the exact changed lines.
- If the commit-scope gate changes, its self-test must cover each newly permitted learning path and reject a sibling unsupported path.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- For each of the five decisions, trace the owning role from the plan or dispatching role to the lesson or learning artifact and confirm there is no conflicting statement.

## Acceptance criteria (the Evaluator judges)

- The recorded owner decisions are implemented.
- Learner dispatch, lesson-status updates, learner-topic writes and commits, and Archiver index commits each have one named owner.
- Lesson status vocabulary is identical in the lesson template, ticket template, and owning role contracts.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
