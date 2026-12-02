# Agent-T51. Decide the Auditor's role in audit learning capture

## Intent

Orchestrated Compliance runs follow the shared technical-learning process, but the Auditor is not included in its consumption or candidate declarations. The owner has decided that the Auditor participates in learning capture for orchestrated audits, while standalone Auditor runs remain unchanged.

Source: Compliance-03-20261202-0004, report `## Findings` entry 7, at revision `72601c2f939a08c1ccee8f833e89f9cc83dd0361` (pass-2 correction; first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the same lines hold the same text): `harness/roles/orchestrator.md:21` states "Follow [technical learning capture](../../learnings/README.md) for every ticket and audit run" and "Include the shared document and required learning declarations in each Implementor/Evaluator dispatch"; `learnings/README.md:7` states "The Implementor, Evaluator, and Orchestrator read this document"; `learnings/README.md:11` assigns candidate capture to "The Implementor" and "The Evaluator"; `learnings/README.md:17` states "The Orchestrator owns persistence"; `learnings/README.md:21` states "For an audit, use a separate learning-only commit"; `grep -n -i learning harness/roles/auditor.md` returns nothing.

## Scope and contract

- For each pass of an orchestrated Compliance run, the Orchestrator includes `learnings/README.md` and the learning declaration requirements in the Auditor dispatch. After resolving the check definition and before substantive repository inspection, the Auditor reads the shared document and relevant topics, records the exact read paths in `report.md` under `## Scope inspected`, and records `LEARNINGS LOADED:` followed by the exact topic paths, or `LEARNINGS LOADED: none`, under `## What was verified` in that pass's handoff.
- In every Auditor pass handoff, under `## What was done`, declare either `LEARNINGS: candidates` with each evidence-backed reusable candidate and its source references, or the `LEARNINGS: none` form followed by a specific reason. Candidate criteria and exclusions follow `learnings/README.md`; routine compliance findings are not automatically learning candidates. Learnings are context only and must not change the check definition, audit scope, finding classification, or source-of-truth decision.
- The Orchestrator reconciles Auditor candidates from every pass, including revised passes, in the same closeout review as other learning candidates. The Orchestrator independently verifies each Auditor candidate against the audited sources and retained run evidence, logs its disposition as persisted, already covered (exact topic path), or not promoted (specific reason), and alone persists verified topics using the location and commit rules in `learnings/README.md`. The Auditor does not edit or commit tracked topics. Persist audit-run learning topics only after the Evaluator has completed its review, in the existing separate learning-only commit, without changing the Auditor-owned Compliance ledger.
- A missing or malformed Auditor learning declaration is an incomplete handoff, not an implicit `none`; request a metadata-only correction from the Auditor before evaluation, without repeating the completed audit inspection or changing its findings. A missing Auditor artifact remains a reported limitation, not a fabricated `none`.
- These duties apply only when the Orchestrator dispatches the Auditor for a Compliance run. Standalone Auditor runs have no new learning-consumption or declaration requirement. Preserve their existing behavior, and do not change audit outcomes, pause/stop handling, or Compliance-ledger ownership.
- Affected roles and documents: Auditor, Orchestrator, and `learnings/README.md`. Prerequisite: [Agent-T50](./Agent-T50.md) must complete its shared learning-layout and Orchestrator-contract changes first; integrate with the resulting topic layout without reverting or duplicating that work.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T51.md`
- `harness/tickets/done/Agent-T51.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/roles/auditor.md`
- `harness/roles/orchestrator.md`
- `learnings/README.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: the repository has no executable role-prompt workflow test for Auditor learning declarations. The Evaluator verifies the behavior from the exact per-pass report and handoff artifacts using the manual scenarios below.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Trace an orchestrated Compliance run with multiple Auditor passes. For each pass, confirm that the dispatch carries the learning requirements, the report lists the exact inspected learning paths, and its handoff includes both the loaded declaration and either evidence-backed candidates or a specific `none` reason. Confirm the Orchestrator reconciles candidates from earlier as well as final passes and independently checks them against the report, cited sources, and retained run evidence.
- Verify that the Orchestrator records every candidate disposition and persists only supported, reusable candidates after evaluation in the separate learning-only commit; confirm this does not change the Compliance ledger, finding set, audit outcome, or existing pause/stop handling. Verify a missing declaration triggers metadata-only correction rather than an implicit `none` or repeated audit inspection.
- Trace a standalone Auditor invocation and confirm the new learning requirements do not apply. Read the changed Auditor, Orchestrator, and learning-guide text together to confirm the boundary is explicit and consistent.

## Acceptance criteria (the Evaluator judges)

- In every pass of an orchestrated Compliance run, the Auditor consumes relevant shared topics and provides an explicit learning declaration; standalone Auditor behavior remains unchanged.
- The Orchestrator independently reviews Auditor candidates from every pass, records each disposition, and persists only verified candidates after evaluation. The Auditor never edits or commits tracked learning topics.
- The Auditor, Orchestrator, and `learnings/README.md` consistently describe the orchestrated-audit boundary, artifact locations, candidate rules, and persistence ownership. Learning capture does not alter audit findings, outcomes, or Compliance-ledger ownership.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
