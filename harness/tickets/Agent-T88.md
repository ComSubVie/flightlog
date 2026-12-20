# Agent-T88. Decide the nonexistent rubric-assessment document path in the Auditor contract

Draft from Compliance-05-20261220-2045: needs Ticket Author refinement before implementation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Intent

The Auditor core contract names `docs/Entwurf Rubrikenbewertung.docx` as a protected file that the Auditor must not edit. The repository tree has no file at that path, and no commit history contains such a file. The contract therefore presents a nonexistent path as a current protected input. The owner must decide whether this document should be provided at that path or whether the Auditor contract should stop naming it.

### Source

Source: Run `Compliance-05-20261220-2045`, report `## Findings` entry 2, at revision `b71baf5b3e4133a352ff3f50e080b682bcc62bd1`: `harness/roles/auditor.md:51` says "Do not edit `contracts/openapi.yaml`, generated types, application code, tests, or `docs/Entwurf Rubrikenbewertung.docx`." Repository facts: `git ls-files | grep -i entwurf` returns no path, `git log --all -- '*Entwurf*'` returns no commits, and `test -e "docs/Entwurf Rubrikenbewertung.docx"` returns a nonzero status.

## Scope and contract

- Decision needed: state the competing statements exactly. `harness/roles/auditor.md:51` lists `docs/Entwurf Rubrikenbewertung.docx` among files the Auditor must not edit, while the repository tree and history contain no such path.
- Do not choose an answer in this ticket. The owner must decide whether the rubric-assessment document should exist at `docs/Entwurf Rubrikenbewertung.docx` and be provided to the repository, or whether the Auditor core contract should remove that path from its protected-file sentence.
- Do not edit role contracts, add a placeholder document, or change other protected paths in this decision ticket until the owner answers and the Ticket Author refines the scope.
- Prerequisites: The owner decision on the missing rubric-assessment document path.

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

- None. The owner's decision determines whether later implementation is needed; if the decision keeps the protected-file wording in the Auditor contract, no document or role-contract change follows, and if it authorizes the contract edit, the path is the declarable `harness/roles/auditor.md`.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None yet. This is a decision-needed ticket; the Ticket Author defines the exact checks after the owner's decision fixes the scope.

Standard project checks:

- None yet. This decision ticket changes no code or documentation before the owner's decision and Ticket Author refinement.

## One-time manual verification

None.

## Acceptance criteria

- The owner records a decision on the missing `docs/Entwurf Rubrikenbewertung.docx` path named by `harness/roles/auditor.md:51`.
- The decision states whether the document must be provided at that path or the path reference must be removed from the Auditor core contract.
- After an authorized follow-up change, a bounded search confirms the chosen state: either the file exists and remains named once in the Auditor contract, or no protected-file reference names the missing path.
- No other protected path, role permission, lifecycle rule, or policy wording changes without an explicit owner decision.

## Optional: Specification changes

None.
