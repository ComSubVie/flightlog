# Agent-T45. Resolve references to the undefined Compliance-06 check

## Intent

The Orchestrator and Auditor contracts refer to an undefined `Compliance-06`. The existing role-consistency audit is `Compliance-03`, so the Orchestrator's scope-manifest procedure belongs there, and the Auditor's generated-guide exclusion range should end at `Compliance-05`. A review of the current checks found no separate mandatory audit domain that requires a new `Compliance-06`.

Source: Compliance-03-20261202-0004, report `## Findings` entry 1, at revision `72601c2f939a08c1ccee8f833e89f9cc83dd0361` (pass-2 correction; first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the same lines hold the same text): `harness/roles/orchestrator.md:214` states "For Compliance-06, resolve the check's bounded scope manifest of current role contracts, wrappers, and referenced templates before dispatch and pass it to the Auditor"; `harness/roles/auditor.md:5` states "For Compliance-01 through Compliance-06, before any content read ... exclude the exact repository-root subtree `docs/user-guide/`"; `harness/checks/` contains only `Compliance-01`, `-02`, `-03`, `-04`, `-05`, and `-07`, and `git log --all -- harness/checks/Compliance-06.md` returns no history; both references were introduced by commit `b3f5198` ("Agent roles from da-db.").

## Scope and contract

- Owner decision: do not create a new Compliance check. Retarget the Orchestrator's existing scope-manifest procedure from `Compliance-06` to the existing role-consistency check, `Compliance-03`, and change the Auditor's generated-guide exclusion range from `Compliance-01 through Compliance-06` to `Compliance-01 through Compliance-05`. Keep Compliance-07's separately stated exception unchanged.
- The current Compliance definitions cover specification/guideline consistency (01), API and generated types (02), agent roles and harness (03), Markdown links and formatting (04), authored-document health (05), and generated user-guide completeness/privacy (07). The neighboring `da-db` Compliance-06 sample is a broad role-consistency audit; its core role, wrapper, ownership, and hand-off subjects overlap Compliance-03. No separate mandatory audit domain was identified in the FlightLog check set. Do not import the sample's broader checklist or create a Compliance-06 definition or ledger row.
- In `harness/roles/orchestrator.md`, retarget only the existing manifest instruction to Compliance-03. Preserve its dynamic scope manifest, bidirectional role/wrapper reconciliation, referenced template-body comparison, and owner-limited-scope reporting requirements.
- In `harness/roles/auditor.md`, change only the upper bound of the `docs/user-guide/` exclusion range to Compliance-05. Preserve the exact excluded subtree and all exclusion behavior; Compliance-07 remains the separately documented exception.
- Do not edit `harness/plan.md`, create a Compliance-06 definition, or change any other check definition, wrapper, template, or role behavior beyond the two reference corrections above. The Agent-T45 plan title may continue to mention Compliance-06 as the subject of this repair; that descriptive title is not an instruction to run the check.
- [Dev-T14](./Dev-T14.md) rewrites both affected role files while preserving identifiers. [Agent-T50](./done/Agent-T50.md) also changes `orchestrator.md`; preserve its other changes and limit this ticket to the Compliance-ID reference.
- Out of scope: the `docs/user-guide/` subtree; do not inspect or derive work from it.
- Prerequisite: accept Dev-T14 before these reference edits because it includes both role files and preserves their identifiers.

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

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: this is a bounded role-documentation repair with no executable behavior. The Evaluator verifies the exact references and preserved boundaries with the manual checks below.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Review the accepted Dev-T14 changes first. Then confirm the Orchestrator's scope-manifest instruction names Compliance-03 and retains its full manifest and comparison requirements.
- Confirm the Auditor's exclusion names Compliance-01 through Compliance-05, keeps the exact `docs/user-guide/` boundary and behavior, and leaves the separate Compliance-07 exception unchanged.
- Search `harness/roles/`, `.github/agents/`, `harness/templates/`, and `harness/checks/` for the operational reference `Compliance-06`; confirm none remains. The unchanged Agent-T45 ticket and its plan title may mention the ID descriptively. Confirm no Compliance-06 check definition or ledger row was created.
- Review the changed-path list and diff to confirm only the two stated role-contract references changed, Dev-T14 and Agent-T50 changes were preserved, and no plan row or other policy was modified.

## Acceptance criteria (the Evaluator judges)

- The Orchestrator's scope-manifest procedure applies to Compliance-03 and retains the dynamic scope, bidirectional role/wrapper reconciliation, template-body comparison, and explicit handling of owner-limited scope.
- The Auditor's `docs/user-guide/` exclusion covers Compliance-01 through Compliance-05; its boundary and behavior are unchanged, and Compliance-07 retains its separately stated exception.
- No operational role, wrapper, template, or check instruction refers to an undefined Compliance-06. The Agent-T45 ticket and its unchanged plan title may retain descriptive mentions; no new check definition or ledger row is added.
- The existing Compliance-01 through Compliance-05 and Compliance-07 definitions and ledger entries remain unchanged. No separate mandatory audit topic was added based on the reviewed check inventory.
- Only the two authorized role references change. The Dev-T14 rewrite and Agent-T50 Learner-dispatch changes remain intact; no unrelated workflow, permission, plan, or check behavior changes.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
