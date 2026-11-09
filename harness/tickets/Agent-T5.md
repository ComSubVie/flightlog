# Agent-T5. Simplify commit-scope path declarations without broadening access

## Intent

`harness/gates/commit-scope.java` maintains a long hardcoded file list, especially for ticket-declarable paths. This makes the gate noisy to maintain and encourages repetitive edits as harness artifacts are added. The distinction between always-allowed `DEV-GUIDELINES.md` files and ticket-declarable `SPEC.md` files is also unexplained and makes documentation scope inconsistent.

## Scope and contract

- Refactor `harness/gates/commit-scope.java` to reduce repetitive path entries, using narrowly bounded full-path patterns or equivalent logic for regular numbered ticket, compliance-check, and lesson filenames. Keep singleton sensitive paths explicit where patterns would broaden access.
- Preserve the gate’s exact-path security contract: paths must match a supported built-in path or a supported declaration pattern and, for declarable paths, must also be present as an exact ticket allowance. Reject child paths, malformed names, unsupported file categories, undeclared paths, and lookalike names.
- Retain support for existing ticket and lesson filenames and the current source prefixes; test representative current and legacy identifiers without introducing directory-wide harness allowances.
- Resolve and document one consistent scope policy for SPEC and developer-guideline files. Prefer requiring both categories to be explicitly declared by the ticket, rather than always allowing developer guides while SPEC edits require declarations. If repository history or an authoritative rule establishes a different intended distinction, retain it and document that rationale in the gate or its owning workflow contract.
- Ensure newly authored ticket paths matching the supported ticket convention can be declared without adding another per-ticket hardcoded gate entry; do not make all files under `harness/tickets/` or other harness directories implicitly allowed.
- Update only the gate and the directly relevant workflow documentation needed to define the resulting policy. Do not change application code or unrelated ticket/check behavior.
- Prerequisites or dependencies: None.

### Scope-gate allowances

- `harness/gates/commit-scope.java`
- `harness/roles/orchestrator.md`
- `harness/plan.md`
- `harness/tickets/Agent-T5.md`
- `harness/tickets/done/Agent-T5.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- Exercise existing built-in source prefixes and exact built-in files; each remains accepted.
- For each supported declarable category, a valid exact path passes when declared and fails when undeclared. Cover current and legacy ticket IDs, open and done ticket locations, compliance-check numbering, and lesson filenames.
- Reject child paths under declared files, near-match names, malformed or unsupported ticket categories, unrelated harness files, arbitrary `SPEC.md`-like files, and unsupported allowance entries.
- Verify `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `backend/DEV-GUIDELINES.md`, and `frontend/DEV-GUIDELINES.md` follow the resolved consistent policy, including both declared and undeclared cases.
- Verify each previously supported exact role, plan, template, check, lesson, ticket, and generated-contract path remains supported only when its allowance is declared, except where the new narrow filename patterns intentionally subsume it.
- Test that a newly named valid ticket path can be declared without editing the gate again, while a nonconforming ticket filename remains rejected.

Standard project checks:

- Harness-only Java and documentation changes: no application builds, tests, Checkstyle, or API generation are required.
- Run all gate fixtures using disposable path and allowance files outside the worktree; record exact commands and expected exit status.
- For Markdown changes, inspect changed structure and run `git diff --check`.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; format the exact changed Markdown paths with `make -o install format-markdown FILES="<paths>"` from the repository root and run `git diff --check`.

## One-time manual verification

- Implementor and Evaluator independently review the final path patterns for accidental directory-prefix semantics, confirm the declarable check remains conditional on explicit ticket allowance, and verify the chosen SPEC/developer-guide policy against the updated workflow instructions.
- Human-only verification: None.

## Acceptance criteria (the Evaluator judges)

- The gate has materially fewer repetitive entries while preserving exact allow/deny behavior for existing paths and categories.
- Valid ticket, check, and lesson files can be explicitly declared using narrowly scoped full-path patterns; unrelated files and child paths remain rejected.
- SPEC and developer-guideline files have one documented, tested declaration policy, with any deliberate difference justified by an authoritative workflow requirement.
- Gate fixtures pass for both positive and negative cases, and no application behavior or unrelated harness workflow changes.

## Optional: Specification changes

None.
