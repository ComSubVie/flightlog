# Agent-T25. Keep run-log ticket links valid at closeout

## Intent

Accepted closeout moves a ticket specification to `harness/tickets/done/`, so a run log that links to its former open location can be left with a broken link. Ensure future run-log ticket links resolve to the canonical specification for the resulting ticket state.

## Scope and contract

- Source: `harness/lessons/lesson-Agent-T23-20261110-0730.md`, Proposal 1; prompting evidence is `harness/runs/Agent-T23-20261110-0730/run.log`, whose link to the open specification became stale after accepted closeout.
- Update `harness/roles/orchestrator.md` to require checking ticket links in the active one-off run log and, when needed, updating those links during accepted closeout so they resolve to the completed canonical specification. Include the corrected run log in the existing separate closeout commit and verify its ticket links from the committed state.
- For failed, stopped, or awaiting-human outcomes, preserve links to the still-open canonical specification and do not move the ticket. Preserve the existing failure and corrective-closeout rules if a required link cannot be made or verified; do not claim a successful closeout.
- Change only the active run's relevant ticket-link targets as needed; retain the run's other evidence, evaluator records, and historical statements. Do not repair historical run records, evaluator responses, completed ticket specifications, or unrelated links.
- Extend the existing durable contract regression `harness/gates/evaluator-evidence-test.py` with the scenarios below. Contract checks and synthetic examples are not proof of live agent behavior.
- Keep the source lesson tracked, not applied until independent evaluation passes and the current owning document verifies application. Prerequisites or dependencies: None.

### Lesson provenance

- Source: `harness/lessons/lesson-Agent-T23-20261110-0730.md`, Proposal 1.

### Scope-gate allowances

- `harness/gates/evaluator-evidence-test.py`
- `harness/lessons/lesson-Agent-T23-20261110-0730.md`
- `harness/plan.md`
- `harness/roles/orchestrator.md`
- `harness/tickets/Agent-T25.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Extend `python3 harness/gates/evaluator-evidence-test.py` with named static contract scenarios asserting that accepted closeout checks and updates active run-log links to the done specification, commits the corrected log, and verifies links from the committed state.
- Add named static contract scenarios for failed, stopped, and awaiting-human outcomes retaining links to open specifications, and for link-update or verification failure following existing failure and correction rules without claiming success.
- Add named negative controls that remove each new requirement from the tested contract and demonstrate the corresponding assertion fails. Assert the limits on changing only relevant active-run links and preserving historical records; make the output or test documentation explicit that static assertions do not prove runtime compliance.

Standard project checks:

- This harness-only change requires no application build, project test suite, Checkstyle, or API generation.
- Inspect changed Markdown structure and run `git diff --check`. Before each Markdown commit, confirm `frontend/node_modules/.bin/prettier` is executable, run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, and review the exact changed-file list.

## One-time manual verification

- The Evaluator traces the updated Orchestrator contract for an accepted run with an open-specification link and for failed, stopped, and awaiting-human runs. Confirm the required link destination and failure handling, preserving unrelated evidence. This direct source/contract review is feasible without dispatching agents and does not establish live agent behavior.

## Acceptance criteria (the Evaluator judges)

- The named durable contract scenarios require accepted run-log ticket links to resolve to the done specification at committed closeout, and failed, stopped, and awaiting-human links to remain directed to the open specification.
- The named failure and preservation scenarios require explicit failure handling rather than a success claim when a required link cannot be corrected or verified, without altering unrelated or historical evidence.
- The exact source lesson association is reconciled only after independent passing evaluation and verified application in the current owning document; both ticket and owning-document links must resolve. Preserve tracked or unresolved status for failed, stopped, awaiting-human, partial, ambiguous, or unverified work, and make retries idempotent.
- The durable regression passes, source/contract review is complete, and neither is presented as proof of live agent behavior.

## Optional: Specification changes

None.
