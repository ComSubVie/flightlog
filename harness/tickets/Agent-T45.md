# Agent-T45. Resolve references to the undefined Compliance-06 check

Draft from Compliance-03-20261202-0004: needs Ticket Author refinement before implementation

## Intent

Two role contracts give instructions for a `Compliance-06` check that does not exist. The Orchestrator has a role-consistency procedure keyed to that ID, so it is never applied, and the Auditor's exclusion range names it. The procedure's content matches the role-consistency topics now owned by `Compliance-03`, which suggests a numbering drift from an imported harness, but the owner must decide.

Source: Compliance-03-20261202-0004, report `## Findings` entry 1, at revision `72601c2f939a08c1ccee8f833e89f9cc83dd0361` (pass-2 correction; first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the same lines hold the same text): `harness/roles/orchestrator.md:214` states "For Compliance-06, resolve the check's bounded scope manifest of current role contracts, wrappers, and referenced templates before dispatch and pass it to the Auditor"; `harness/roles/auditor.md:5` states "For Compliance-01 through Compliance-06, before any content read ... exclude the exact repository-root subtree `docs/user-guide/`"; `harness/checks/` contains only `Compliance-01`, `-02`, `-03`, `-04`, `-05`, and `-07`, and `git log --all -- harness/checks/Compliance-06.md` returns no history; both references were introduced by commit `b3f5198` ("Agent roles from da-db.").

## Scope and contract

- Decision needed before implementation; this draft does not prescribe an answer. The Ticket Author records the owner's decision before the ticket is dispatched. Competing states: the orchestrator procedure targets `Compliance-06`, while the only role-consistency definition is `harness/checks/Compliance-03.md`. Options include retargeting the procedure to `Compliance-03`, defining a new `Compliance-06`, or removing the procedure; each changes which audit receives an Orchestrator-resolved scope manifest.
- After the decision, no role contract, wrapper, template, or plan text refers to a check ID that has no definition under `harness/checks/`, and the `docs/user-guide/` exclusion range in `harness/roles/auditor.md` names only defined checks. If the decision creates no new check, the range keeps covering exactly the existing `Compliance-01` through `Compliance-05` (`Compliance-07` keeps its own exception). If the decision creates a new check, the recorded decision states whether that check is covered by the exclusion, and the range implements that statement without changing coverage of the existing checks.
- This draft authorizes no `harness/plan.md` edit. If the decision needs a Compliance ledger row or any other plan change, refinement must cite an existing exact authorization (for example the row/cell rule in `harness/roles/implementor.md:35`) or name the authorized owner; otherwise that change stays outside this ticket.
- Affected roles: Orchestrator (audit dispatch) and Auditor. Prerequisites: owner decision. Coordinate wording with open Dev-T14, which rewrites role prose.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T45.md`
- `harness/tickets/done/Agent-T45.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/roles/orchestrator.md`
- `harness/roles/auditor.md`
- If the decision creates a new check definition, the Ticket Author adds its exact `harness/checks/Compliance-<nn>.md` path here before dispatch.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: harness-documentation change with no executable behavior; state that explicitly. The Evaluator verifies the acceptance criteria by reading the exact changed lines.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Search `harness/roles/`, `.github/agents/`, `harness/templates/`, `harness/checks/`, and `harness/plan.md` for `Compliance-0` and confirm each referenced ID resolves to a file under `harness/checks/`.

## Acceptance criteria (the Evaluator judges)

- The recorded owner decision is implemented.
- Every `Compliance-<nn>` reference in the role contracts, wrappers, templates, check definitions, and plan resolves to an existing check definition.
- If no new check is created, the set of checks covered by the Auditor's `docs/user-guide/` exclusion is unchanged; if a new check is created, its coverage matches the recorded decision and coverage of the existing checks is unchanged.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
