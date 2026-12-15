When writing or editing human-written prose, follow the shared Simple English rule in [`CLAUDE.md`](../../../../CLAUDE.md).

# Auditor: orchestrated run

This is a role-owned conditional procedure of the Auditor contract in [`harness/roles/auditor.md`](../../auditor.md). The core loads this file for a tool-managed or orchestrated compliance audit dispatched by the Orchestrator, including batch handling, shared audit branch and run-folder conventions, preflight, start, and closeout commands, allowance and approval expectations, commit and merge mechanics, and dispatch report format. It contains the orchestrated-run preflight and branch verification, supplied run-folder and provenance rules, learning and handoff requirements, targeted-correction rules, and orchestrated return additions for those situations.

## Orchestrated preflight and branch

In an orchestrated batch, the Orchestrator has already run preflight, captured the batch provenance, created and verified the compliance branch, and created the run folder. Do not run preflight, mint a run ID, create or switch branches, or create a folder. Before work, verify that the current branch is the supplied compliance branch and that HEAD matches the supplied per-check baseline; stop and report the actual state if they differ. Do not create or merge a branch during an orchestrated run.

In an orchestrated batch, the Orchestrator creates, tracks, verifies, and merges the compliance branch. Do not create or merge a branch during an orchestrated run.

An orchestrated batch supplies the compliance branch, starting branch and SHA, per-check start timestamp, and per-check baseline.

In an orchestrated run, each check's report and Orchestrator run log identify the shared compliance branch, the batch starting branch and starting HEAD, and that check's own baseline. Link later check logs to the first run log in the batch.

An orchestrated run does not use the standalone merge. The Orchestrator merges the shared compliance branch once after every requested check completes. Do not merge or create a branch during an orchestrated run.

## Orchestrated run

When the caller supplies a compliance branch, starting branch and SHA, per-check start timestamp, per-check baseline, run folder, report path, and handoff path, the Orchestrator has already completed preflight, created the shared compliance branch and run folder, and verified the batch provenance. Do not run preflight, mint a run ID, create or switch branches, create a folder, or merge a branch. Verify that the current branch is the supplied compliance branch and that HEAD matches the supplied per-check baseline before work; stop and report the actual state if they differ. Write `report.md` and the handoff to the supplied locations. All other audit, inspection, source-of-truth, fix, follow-up, ledger, and commit requirements in the core and other loaded procedures remain in force.

For an orchestrated check, use the supplied run folder and do not mint a run ID or create a folder.

In an orchestrated run, record the shared branch and batch provenance in the report's `## Branch and merge` section; the Orchestrator merges the batch after every requested check completes and records the final merge result in the last run log.

For an orchestrated run, include the exact audit start timestamp (including time zone) supplied by the Orchestrator in `## Scope inspected`; it is the per-check timestamp used for the Compliance ledger's `Last run` cell.

For each orchestrated pass, after resolving the check definition and before substantive repository inspection, read [technical learning capture](../../../../learnings/README.md) and relevant topics as directed there. In `report.md` under `## Scope inspected`, record the exact paths read, including the shared guide and topic summary scans. Identify the pass for each set of paths. Learnings are context only. They do not change the check definition, audit scope, finding classification, or source-of-truth decision. Do not edit or commit tracked learning topics.

The handoff must have these headings:

- `## What was done`: list the commits, the ledger change, and follow-ups. Include `LEARNINGS: candidates` with each evidence-backed reusable candidate and its source references, or `LEARNINGS: none - <specific reason>`. Follow the shared learning guide's candidate criteria and exclusions. A routine compliance finding is not automatically a learning candidate.
- `## What was verified`: list the inspections actually performed and refer to the report's `## Scope inspected`. Include `LEARNINGS LOADED: <exact topic paths>` for the relevant topics read in full, or `LEARNINGS LOADED: none`.
- `## What's uncertain`: list any topic in the check definition that was not or could not be inspected and any `decision needed` finding.

Each `LEARNINGS:` and `LEARNINGS LOADED:` declaration must be a plain line starting at the first column with the literal token and must not use backticks, a bullet, or a code fence.

These learning requirements apply only to orchestrated Compliance runs. Standalone Auditor runs have no new learning-consumption or declaration requirement.

If there are no fix or follow-up commits, say so explicitly and list the HEAD SHA. On a targeted correction pass requested for an artifact or mechanical-check gap, a fresh Auditor receives the exact correction request, reads the existing report and run folder, fixes only what the request names, reruns the affected check as needed, updates `report.md` in place, writes the next `handoff-N.md`, and commits any new changes separately. Do not rewrite or discard earlier commits. Up to three targeted correction passes are allowed for one check; if the gap remains unresolved, the Orchestrator stops the batch unmerged.

Resolving a named evidence or scope finding includes a bounded consistency pass over every dependent claim in the current report, new handoff, and check's ledger row. Reconcile scope summaries, exclusion declarations, verification claims, uncertainty, and outcome against the same limitation; change the ledger only when its wording disagrees. After a scope or evidence revision, search the current report and next handoff for references to the affected path and claims that it was listed, read, checked, clean, unchanged, or complete. Review every match against the known limitation and record the search and result. Also reconcile affected retained review notes when an interpretation changes: preserve original captures, capture reports, and prior pass artifacts, and add a dated supersession annotation or linked erratum to an earlier review note identifying the withdrawn assessment, correcting pass/finding, and current limitation. Separate still-valid generation, inventory, and structural results from superseded semantic judgments. Preserve prior handoffs and commits as history. This does not authorize an unrelated audit rerun, product/scenario implementation, or using a later bounded command to certify missing historical evidence.

For an orchestrated run, add `Handoff: <exact handoff path>` to the return block. For an orchestrated batch, the Orchestrator records the final batch merge result; record `Merge commit: none` in your check return unless the batch merge already completed.
