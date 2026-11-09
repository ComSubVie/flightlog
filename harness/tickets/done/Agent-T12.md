# Agent-T12. Store ticket-run runtime artifacts in run-local evidence folders

## Intent

Runtime artifacts produced during ticket work need a consistent, discoverable location so the Orchestrator, Evaluator, Learner, and Archiver can find and retain the evidence supporting a run's claims.

## Scope and contract

- Update the Orchestrator, Implementor, Evaluator, Learner, and Archiver role contracts to use `harness/runs/<run-id>/evidence/` for runtime-produced supporting artifacts in one-off ticket runs, including continuation runs. The Orchestrator establishes the directory when it creates a ticket run.
- Distinguish supporting runtime evidence such as screenshots, browser traces, command output, API probe results, and run-specific diagnostic reports from canonical run records such as the run log, heartbeat, handoffs, evaluations, and changed-path manifests. Keep canonical records at the run-folder paths already defined by the role contracts. Keep implementation deliverables and durable reusable tests at their normal repository paths, not under `evidence/`.
- Require the Orchestrator and Implementor to place ticket-run supporting artifacts in the evidence directory and cite each artifact with an exact run-folder-relative link such as `evidence/<filename>` in the relevant handoff or run record, with enough command, fixture, viewport, or other context to interpret it. This keeps links valid when the entire run folder is archived. The Evaluator must inspect required cited artifacts and report missing, inaccessible, or inconsistent evidence. The Learner must follow relevant evidence references when analyzing a run without treating an unreferenced artifact as proof.
- Require the Archiver to preserve the evidence directory as part of the complete run folder and verify that its recursive contents remain intact when archiving. Do not rewrite evidence contents or links that remain valid relative to the run folder.
- Redact credentials, tokens, and private payload data before retaining runtime artifacts. Follow FlightLog's existing tracking, commit, and archive rules; creating an `evidence/` directory does not make its contents ignored or authorize changing ignore policy.
- Limit the change to one-off ticket runs. Do not change Compliance audit artifact organization, add agent roles or tooling, move historical evidence, or alter existing ticket-run records.
- Prerequisites or dependencies: None.

### Scope-gate allowances

- `harness/roles/orchestrator.md`
- `harness/roles/implementor.md`
- `harness/roles/evaluator.md`
- `harness/roles/learner.md`
- `harness/roles/archiver.md`
- `harness/plan.md`
- `harness/tickets/Agent-T12.md`
- `harness/tickets/done/Agent-T12.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None. This is a role-contract-only change; do not add scripts or test tooling.
- Inspect each changed role contract to confirm the assigned storage, reference, review, and retention responsibilities above are explicit and consistent.
- Review a representative ticket-run artifact set containing canonical records and runtime evidence; confirm the contracts place only supporting runtime artifacts under `evidence/`, cite run-folder-relative paths that resolve before and after the folder moves, and do not treat missing or unreferenced evidence as verified.
- Confirm the Archiver's existing whole-folder preservation rules cover `evidence/`, including its recursive contents and references, without weakening existing archive checks.
- Confirm the change does not add Compliance evidence requirements, modify ignore policy, or require historical run migration.

Standard project checks:

- Harness-only role-contract changes: no application builds, tests, Checkstyle, or API generation are required.
- For Markdown changes, inspect changed structure and run `git diff --check`.
- Before a commit containing Markdown, confirm `frontend/node_modules/.bin/prettier` is available; format the exact changed Markdown paths with `make -o install format-markdown FILES="<paths>"` from the repository root and run `git diff --check`.

## One-time manual verification

- None.

## Acceptance criteria (the Evaluator judges)

- Ticket-run runtime supporting artifacts have one canonical location at `harness/runs/<run-id>/evidence/`, while run control records, implementation deliverables, and durable tests remain at their established paths.
- Orchestrator and Implementor handoffs or run records cite exact run-folder-relative evidence paths; those links remain valid after archival, the Evaluator checks referenced evidence before accepting claims, and the Learner can locate relevant evidence from the run artifacts.
- Archiving retains evidence files and keeps their references resolvable without changing historical evidence contents.
- Evidence handling preserves existing FlightLog tracking and commit rules, redacts sensitive values, and does not change Compliance runs, ignore policy, or historical records.
- No application behavior or unrelated agent permissions change.

## Optional: Specification changes

None.
