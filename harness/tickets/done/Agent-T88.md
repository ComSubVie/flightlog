# Agent-T88. Decide the nonexistent rubric-assessment document path in the Auditor contract

Draft from Compliance-05-20261220-2045; refined to incorporate the owner's decision.

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": ["harness/roles/auditor.md"],
  "checks": [
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/commit-scope.java", "--self-test"]
    },
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/preflight.java", "--self-test"]
    }
  ]
}
```

## Intent

The Auditor core contract names `docs/Entwurf Rubrikenbewertung.docx` as a protected file that the Auditor must not edit. The repository tree has no file at that path, and the sentence came from another project. Remove that stale path from the protected-file sentence so the contract names only files that belong to this repository, while keeping every other protected path and role rule unchanged.

### Source

Source: Run `Compliance-05-20261220-2045`, report `## Findings` entry 2, at revision `b71baf5b3e4133a352ff3f50e080b682bcc62bd1`: `harness/roles/auditor.md:51` says "Do not edit `contracts/openapi.yaml`, generated types, application code, tests, or `docs/Entwurf Rubrikenbewertung.docx`." Repository facts: `git ls-files | grep -i entwurf` returns no path, `git log --all -- '*Entwurf*'` returns no commits, and `test -e "docs/Entwurf Rubrikenbewertung.docx"` returns a nonzero status.

## Scope and contract

- Owner decision recorded for this ticket: remove the path. Owner statement: "1 - remove the path. It is from a different project and doesn't belong to flightlog."
- Edit only `harness/roles/auditor.md`. In the protected-file sentence at line 51, remove `docs/Entwurf Rubrikenbewertung.docx` from the list so the sentence reads "Do not edit `contracts/openapi.yaml`, generated types, application code, or tests." Keep the rest of the paragraph unchanged.
- Keep every other protected path, role permission, lifecycle rule, and policy wording unchanged. Do not edit other role contracts, role procedures, wrappers, or checks.
- Do not add a placeholder or replacement document at `docs/Entwurf Rubrikenbewertung.docx`, and do not create that path.
- The Auditor contract is split into the core and its selected procedures. No selected Auditor procedure names the removed path or changes its rules, so the core and those procedures agree after this edit.
- Prerequisites: None. The owner decision is recorded above.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T88.md`
- `harness/tickets/done/Agent-T88.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/roles/auditor.md`

`harness/roles/auditor.md` is an exact declarable path in the current `harness/gates/commit-scope.java`; no gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None; this ticket changes role-contract documentation only and has no application behavior change.

Standard project checks:

- Bounded search over tracked non-ticket files: `git grep -n -F 'Entwurf Rubrikenbewertung.docx' -- . ':!harness/tickets/' ':!harness/tickets/done/'` returns no match after the change. Ticket specifications are excluded because they quote the old path.
- Documentation-only or harness-only change: no backend or frontend application build or test checks are required; state that explicitly.
- Harness role change: run `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test`; each must exit 0.
- Markdown change: run `git diff --check` and inspect the changed text for malformed structure. Before committing Markdown, confirm `frontend/node_modules/.bin/prettier` is available, run `make -o install format-markdown FILES="harness/roles/auditor.md"` from the repository root, review the exact changed file, and run `git diff --check`.

## One-time manual verification

None.

## Acceptance criteria

- The protected-file sentence at `harness/roles/auditor.md:51` no longer names `docs/Entwurf Rubrikenbewertung.docx`.
- The sentence still protects `contracts/openapi.yaml`, generated types, application code, and tests, and the rest of the paragraph keeps its current meaning and wording.
- The bounded search `git grep -n -F 'Entwurf Rubrikenbewertung.docx' -- . ':!harness/tickets/' ':!harness/tickets/done/'` returns no match.
- No other tracked file changes, no document or placeholder is added at the removed path, and the Auditor procedures and selection table keep their current rules.
- Applicable checks pass, and behavior outside the declared scope remains unchanged.

## Optional: Specification changes

None.
