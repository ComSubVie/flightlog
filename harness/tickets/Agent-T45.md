# Agent-T45. Resolve references to the undefined Compliance-06 check

## Intent

The Orchestrator and Auditor contracts refer to an undefined `Compliance-06`. The existing role-consistency audit is `Compliance-03`, so the Orchestrator's scope-manifest procedure belongs there, and the Auditor's generated-guide exclusion range should end at `Compliance-05`. A review of the current checks found no separate mandatory audit domain that requires a new `Compliance-06`.

Source: Compliance-03-20261202-0004, report `## Findings` entry 1, at revision `72601c2f939a08c1ccee8f833e89f9cc83dd0361` (pass-2 correction; first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the same lines hold the same text): `harness/roles/orchestrator.md:214` states "For Compliance-06, resolve the check's bounded scope manifest of current role contracts, wrappers, and referenced templates before dispatch and pass it to the Auditor"; `harness/roles/auditor.md:5` states "For Compliance-01 through Compliance-06, before any content read ... exclude the exact repository-root subtree `docs/user-guide/`"; `harness/checks/` contains only `Compliance-01`, `-02`, `-03`, `-04`, `-05`, and `-07`, and `git log --all -- harness/checks/Compliance-06.md` returns no history; both references were introduced by commit `b3f5198` ("Agent roles from da-db.").

## Scope and contract

- Owner decision: do not create a new Compliance check. Retarget the Orchestrator's existing scope-manifest procedure from `Compliance-06` to the existing role-consistency check, `Compliance-03`, and change the Auditor's generated-guide exclusion range from `Compliance-01 through Compliance-06` to `Compliance-01 through Compliance-05`. Keep Compliance-07's separately stated exception unchanged.
- The current Compliance definitions cover specification/guideline consistency (01), API and generated types (02), agent roles and harness (03), Markdown links and formatting (04), authored-document health (05), and generated user-guide completeness/privacy (07). The neighboring `da-db` Compliance-06 sample is a broad role-consistency audit; its core role, wrapper, ownership, and hand-off subjects overlap Compliance-03. No separate mandatory audit domain was identified in the FlightLog check set. Do not import the sample's broader checklist or create a Compliance-06 definition or ledger row.
- The role contracts are split into a core and conditional procedures. The two rules in scope currently live in `harness/roles/procedures/orchestrator/audit.md` (manifest instruction) and `harness/roles/procedures/auditor/exclusions-and-scope.md` (`docs/user-guide/` exclusion). The `Source:` evidence cites their pre-split locations in the core files at revision `72601c2f939a08c1ccee8f833e89f9cc83dd0361`. Edit only those two procedure files; the Orchestrator core and `harness/roles/procedures/orchestrator/audit.md` must agree, and the Auditor core and `harness/roles/procedures/auditor/exclusions-and-scope.md` must agree. No precedence or override wording is added.
- In `harness/roles/procedures/orchestrator/audit.md`, retarget only the existing manifest instruction to Compliance-03. Preserve its dynamic scope manifest, bidirectional role/wrapper reconciliation, referenced template-body comparison, and owner-limited-scope reporting requirements.
- In `harness/roles/procedures/auditor/exclusions-and-scope.md`, change only the upper bound of the `docs/user-guide/` exclusion range to Compliance-05. Replace both occurrences of `Compliance-01 through Compliance-06` in that exclusion paragraph with `Compliance-01 through Compliance-05`. Preserve the exact excluded subtree and all exclusion behavior; Compliance-07 remains the separately documented exception.
- Do not edit `harness/roles/orchestrator.md`, `harness/roles/auditor.md`, or `harness/plan.md`, create a Compliance-06 definition, or change any other check definition, wrapper, template, or role behavior beyond the two procedure-file reference corrections above. The Agent-T45 plan title may continue to mention Compliance-06 as the subject of this repair; that descriptive title is not an instruction to run the check.
- The accepted [Dev-T14](./done/Dev-T14.md) Simple English prose rule and [Agent-T50](./done/Agent-T50.md) Learner-dispatch and lesson-status changes remain intact; preserve all other text in both procedure files and limit this ticket to the Compliance-ID references.
- Out of scope: the `docs/user-guide/` subtree; do not inspect or derive work from it.
- Prerequisite: None; [Dev-T14](./done/Dev-T14.md) is accepted and complete, and its identifier-preserving changes remain intact.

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

- `harness/roles/procedures/orchestrator/audit.md`
- `harness/roles/procedures/auditor/exclusions-and-scope.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: this is a bounded role-documentation repair with no executable behavior. The Evaluator verifies the exact references and preserved boundaries with the manual checks below.

Standard project checks (retain only those that apply):

- Harness-only changes: no application build or test checks are required; state that explicitly. Run the documented gate self-tests in `harness/README.md` that read the changed files: `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test`; each must exit 0.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Confirm the accepted Dev-T14 Simple English wording and Agent-T50 Learner-dispatch and lesson-status wording remain intact in both procedure files. Then confirm the Orchestrator's scope-manifest instruction in `harness/roles/procedures/orchestrator/audit.md` names Compliance-03 and retains its full manifest and comparison requirements, and that the Orchestrator core and this procedure agree.
- Confirm the Auditor's exclusion in `harness/roles/procedures/auditor/exclusions-and-scope.md` names Compliance-01 through Compliance-05 in both range occurrences, keeps the exact `docs/user-guide/` boundary and behavior, and leaves the separate Compliance-07 exception unchanged; confirm the Auditor core and this procedure agree.
- Search `harness/roles/`, `.github/agents/`, `harness/templates/`, and `harness/checks/` for the operational reference `Compliance-06`; confirm none remains. The unchanged Agent-T45 ticket and its plan title may mention the ID descriptively. Confirm no Compliance-06 check definition or ledger row was created.
- Review the changed-path list and diff to confirm only the Compliance-ID references in the two declared procedure files changed; the Orchestrator and Auditor core files, Dev-T14 and Agent-T50 changes, other role text, wrappers, plan rows, checks, and other policy remain unchanged.

## Acceptance criteria (the Evaluator judges)

- The Orchestrator's scope-manifest procedure in `harness/roles/procedures/orchestrator/audit.md` applies to Compliance-03 and retains the dynamic scope, bidirectional role/wrapper reconciliation, template-body comparison, and explicit handling of owner-limited scope; the Orchestrator core and that procedure agree.
- The Auditor's `docs/user-guide/` exclusion in `harness/roles/procedures/auditor/exclusions-and-scope.md` covers Compliance-01 through Compliance-05 in both range occurrences; its boundary and behavior are unchanged, Compliance-07 retains its separately stated exception, and the Auditor core and that procedure agree.
- No operational role, wrapper, template, or check instruction refers to an undefined Compliance-06. The Agent-T45 ticket and its unchanged plan title may retain descriptive mentions; no new check definition or ledger row is added.
- The existing Compliance-01 through Compliance-05 and Compliance-07 definitions and ledger entries remain unchanged. No separate mandatory audit topic was added based on the reviewed check inventory.
- Only the authorized Compliance-ID references in the two declared procedure files change. The Orchestrator and Auditor core files, the Dev-T14 Simple English wording, Agent-T50 Learner-dispatch changes, all other role text, and every unrelated workflow, permission, plan, or check behavior remain intact.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
