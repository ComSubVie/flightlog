# Agent-T50. Assign ownership of Learner dispatch, lesson status, and learner topics

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

The Learner and Archiver roles exist, but several parts of their workflow are unclear:

- No role or plan instruction dispatches the Learner.
- The lesson template uses `pending; not applied` and the ticket template uses `tracked, not applied`. These may be successive states or competing vocabularies, and no role is named as the status updater.
- The Learner contract says nothing it writes is weighed or applied, while the Archiver and ticket template describe applying or disposing of lesson proposals.
- Tracked `learnings/learner/` topics exist, but the learning persistence rule names only `learnings/orchestrator/` and the commit-scope gate accepts only that directory.
- Archiver index changes are left uncommitted, and no role is named to commit them.

Source: Compliance-03-20261202-0004, report `## Findings` entry 6, at revision `976b3755650becfe40199a982cf5b9d41ea8440b` (pass-4 correction; pass-2 correction at `72601c2f939a08c1ccee8f833e89f9cc83dd0361`, where the plan lines were `harness/plan.md:132` and `harness/plan.md:134` and the Archiver citation was `harness/roles/archiver.md:24` alone; first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the plan lines were `harness/plan.md:119` and `harness/plan.md:121`): `.github/agents/orchestrator.agent.md:6` lists `agents: [implementor, evaluator, auditor, ticket-author]`; `harness/plan.md:133` names only the Ticket Author and Orchestrator and `harness/plan.md:135` the Archiver; `harness/roles/orchestrator.md:204` calls the return block "the boundary another coordinator and the Learner consume"; `harness/roles/learner.md:17` states "nothing you write is weighed, applied, or promoted by anything else in the harness"; `harness/templates/lesson.md:30-32` defines `## Application Status` with "Proposal 1: pending; not applied"; `harness/templates/ticket.md:16` uses "`tracked, not applied`"; `harness/roles/archiver.md:24-25` lets a lesson with proposals be archived when every proposal "has either been applied or has an explicit, authoritative disposition" and keeps a mixed lesson active "if even one proposal remains unresolved"; `harness/roles/archiver.md:52` states "Do not commit."; `learnings/README.md:7` names only "The Implementor, Evaluator, and Orchestrator"; `learnings/README.md:17` states that the Orchestrator "consolidates verified candidates and its own discoveries into `learnings/orchestrator/<kebab-case-topic>.md`"; tracked `learnings/learner/isolation-for-local-test-runtimes.md`, `learnings/learner/privacy-guard-dom-collection.md`, and `learnings/learner/trace-rendered-ui-observations.md` exist; `harness/gates/commit-scope.java:82-84` permits only `learnings/orchestrator/<topic>.md`, and the gate rejects `learnings/learner/topic.md` (exit 1).

## Scope and contract

- Decision needed before implementation; this draft does not prescribe an answer. The Ticket Author records the owner's decision before the ticket is dispatched. Competing states and decisions required: (a) who dispatches the Learner and when; (b) whether `pending; not applied` and `tracked, not applied` are successive states or competing vocabularies, and which role updates lesson status; (c) whether `harness/roles/learner.md:17` or the Archiver/ticket-template application path is authoritative; (d) whether `learnings/learner/` stays a supported topic directory (and if so, which role writes and commits it) or is retired or relocated; (e) which role commits tracked Archiver index changes.
- After the decisions, each workflow state the decisions keep has the owner the decisions name, and the affected role contracts, templates, and `learnings/README.md` do not contradict the decided status model and ownership. A state or directory the decisions retire is removed or relocated consistently.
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
- If the decisions change `harness/templates/lesson.md`, or retire or relocate `learnings/learner/` topics, the Ticket Author adds those exact paths before dispatch, subject to Agent-T53 where the gate rejects them.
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
- Each decided item that keeps a workflow state (Learner dispatch, lesson-status updates, any retained learner-topic writes and commits, Archiver index commits) has the owner the decisions name.
- Lesson status wording in the lesson template, ticket template, and owning role contracts matches the decided model, either one vocabulary or documented successive states.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
