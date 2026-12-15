# Agent-T76. Align lightweight handoff with required learning declarations

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Intent

The lightweight role contract tells the executing agent that no learning declaration is required and shows a handoff without one. The shared lifecycle tool runs `handoff-complete.java` before branching by lane, and that gate rejects any handoff without `LEARNINGS:` and `LEARNINGS LOADED:` declarations. A lightweight handoff written from the role contract therefore fails closeout.

### Source

Source: Compliance-03-20261215-1334, report `## Findings` entry 1, at revision `dd79278b81456b126935774db4f47a78587ad360`: `harness/roles/lightweight.md:49` states "No separate learning declaration or Learner run is required." and the lightweight handoff template at `harness/roles/lightweight.md:35-47` contains no `LEARNINGS:` or `LEARNINGS LOADED:` lines; `harness/README.md:102` states "Under `## What was done`, record `LEARNINGS: candidates` with at least one candidate entry, or `LEARNINGS: none - <specific reason>`. Under `## What was verified`, record `LEARNINGS LOADED: <paths>` or `LEARNINGS LOADED: none`" and "For lightweight execution, include the exact line `Acceptance criteria reviewed: yes`"; `harness/gates/handoff-complete.java:78-85` fails when either learning declaration is missing; `harness/scripts/run-ticket.mjs:4168-4175` runs that gate on `handoff-1.md` before the lightweight lane branch at `harness/scripts/run-ticket.mjs:4176-4188`; and the lightweight end-to-end test uses the fixture with both declarations at `harness/scripts/run-ticket.node-test.mjs:53-62` and `harness/scripts/run-ticket.node-test.mjs:1346-1379`.

## Scope and contract

- Reconcile `harness/roles/lightweight.md` with the required handoff declarations enforced by `harness/gates/handoff-complete.java` and described by `harness/README.md:102`, without changing `run-ticket.mjs`, the handoff gate, or other role contracts.
- Update the lightweight handoff instructions and template to require `LEARNINGS: candidates` with a candidate entry or `LEARNINGS: none - <specific reason>` under `## What was done`, and `LEARNINGS LOADED: <paths>` or `LEARNINGS LOADED: none` under `## What was verified`, while preserving the existing `Acceptance criteria reviewed: yes` requirement and the three exact level-two headings.
- Replace the statement `No separate learning declaration or Learner run is required.` so it no longer contradicts the handoff gate; keep the rule that no separate Learner run is required for a lightweight ticket, and do not require learning-topic files or closeout learning topics for this lane.
- Prerequisites or dependencies: None.
- Out of scope: the `docs/user-guide/` subtree; do not inspect or derive work from it.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T76.md`
- `harness/tickets/done/Agent-T76.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/roles/lightweight.md` (exact declarable path already supported by the current scope gate; no gate extension is assigned).

## Mechanical checks

Durable automated tests:

- Existing test `lightweight lane runs end to end with a verified no-ff merge` in `harness/scripts/run-ticket.node-test.mjs` exercises the handoff-completeness gate and the lightweight acceptance line; this role-documentation repair adds no executable behavior. The Evaluator verifies that the updated role contract and template require both learning declarations and still match the gate.
- The documentation-content acceptance criteria are manual-only (Evaluator source inspection against `harness/roles/lightweight.md`, `harness/README.md:102`, and `harness/gates/handoff-complete.java:78-85`). Automation is inappropriate because the ticket changes role prose only and adds no executable behavior; a wording-matching test would duplicate the contract text without testing real handoffs.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no application build or test checks are required; state that explicitly.
- Because the change touches `harness/roles/`, run from the repository root `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test`; both must exit 0.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Compare the updated `harness/roles/lightweight.md` handoff template and surrounding instructions with `harness/README.md:102` and `harness/gates/handoff-complete.java:78-85`; confirm `LEARNINGS: candidates` or `LEARNINGS: none - <specific reason>` is required under `## What was done`, exactly one `LEARNINGS LOADED: <paths>` or `LEARNINGS LOADED: none` is required under `## What was verified`, the three level-two headings remain exact, `Acceptance criteria reviewed: yes` is retained, the contradictory sentence is removed, and the lightweight lane still requires no separate Learner run or learning-topic closeout.

## Acceptance criteria

- `harness/roles/lightweight.md` requires the same `LEARNINGS:` and `LEARNINGS LOADED:` declarations as the shared handoff gate and README for lightweight handoffs.
- The lightweight handoff template includes both learning declarations and the `Acceptance criteria reviewed: yes` line under the exact three headings.
- The lightweight role contract no longer states that no learning declaration is required.
- The no-separate-Learner-run rule remains, no learning-topic file is required for lightweight closeout, and `harness/gates/handoff-complete.java`, `harness/scripts/run-ticket.mjs`, other role contracts, and application behavior remain unchanged.
- Behavior outside the declared scope remains unchanged; applicable checks (harness gate self-tests, `git diff --check`, and Markdown formatting) pass.

## Optional: Specification changes

None.
