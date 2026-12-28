# Compliance-05. Authored documentation health

## Purpose

Project documentation can become stale, orphaned, contradictory, or detached from the code and workflow it describes. This check identifies those risks in authored documentation without modifying product policy or treating generated output as an authored source.

## Inspect

- `README.md`, `CLAUDE.md` when present, `docs/SPEC.md`, `backend/SPEC.md`, `frontend/SPEC.md`, `backend/DEV-GUIDELINES.md`, and `frontend/DEV-GUIDELINES.md`.
- `harness/plan.md`, open and completed ticket specifications, `harness/checks/`, `harness/roles/`, and `harness/templates/`.
- Every other tracked authored Markdown file outside the excluded `docs/user-guide/` subtree is in scope, including `docs/architecture.md`, `docs/user-guide-content/*.md`, `backend/README.md`, `frontend/README.md`, `tools/README.md`, `harness/README.md`, `harness/commit-messages.md`, and `harness/token-usage-backlog.md`.
- The source and build manifests needed to verify claims about named features, paths, commands, and generated artifacts; use version history only to support specific staleness comparisons.
- Exclude archived runs and lessons from broad marker, orphan, and staleness scans. Inspect an archived record only when needed to resolve a current link or an explicitly referenced decision.
- Exclude the exact generated-output subtree `docs/user-guide/` from this check. Do not search, read, validate, generate, stage, or commit its contents; Compliance-07 owns inspection of generated guides after Dev-T2 is accepted.

## Topics to check

1. Staleness: requirements, workflows, commands, or screenshots no longer match their owning source or current application behavior; compare relevant source and document history and report the evidence and uncertainty.
2. Removed or renamed features, endpoints, symbols, scripts, paths, configuration names, or accounts that authored documents still describe as current.
3. Unresolved `TODO`, `TBD`, `FIXME`, `XXX`, placeholder text, and commented-out material in in-scope authored documents.
4. Open tickets whose status disagrees with implemented work, or whose acceptance criteria and next action have remained unattended for 90 days or more; use the cutoff date and evidence in the report.
5. Orphaned authored Markdown, ticket specifications, and compliance definitions that are not discoverable from `README.md`, `harness/plan.md`, or an in-scope document that serves as an index.
6. Duplicated rules with unclear ownership or contradictory statements across specifications, developer guides, harness roles, templates, and checks.
7. Agent roles and templates that cite commands, gates, paths, or status terms that no longer exist or no longer match the implemented workflow.
8. Authored documents whose length or structure makes important requirements difficult to find; report the concrete navigation or maintenance risk rather than size alone. The scan covers every in-scope authored Markdown file from the bounded discovery list, not only the primary documents, and the report gives the measured source-line length and the rule groups mixed in each reported block.

## Finding and fix rules

- Report only reproducible stale claims, broken references, unresolved markers, or concrete ownership and navigation risks; distinguish findings from non-actionable observations.
- Fix only a trivial documentation defect with one objectively correct answer: an unambiguous typo, an empty leftover marker, Markdown formatting, a broken relative link or anchor with a verified target, or a command, path, script name, count, or name that you verified is stale against its owning manifest or the repository tree. Do not delete, archive, rewrite, or relocate documents, tickets, or requirements.
- Create one follow-up ticket per actionable theme, classified by its primary deliverable. Do not change product policy to make documentation match implementation.
- Keep generated user-guide output excluded even when it is absent or ignored; do not infer a finding from its presence or absence.

## Commands and verification

- Use bounded reads and searches over the in-scope paths. Use file-specific `git log` queries when comparing document and source history; state the exact paths, commands, and cutoff date used.
- To check whether a path cited in an inspected document exists in the tracked tree or history, query only the exact cited path: `git ls-files -- '<exact path>'`, `git log --all -- '<exact path>'`, and `test -e '<exact path>'`. Do not pipe an unfiltered `git ls-files` to `grep`, and do not use a name pattern in `git log --all`.
- Do not use unbounded content, inventory, diff, or filesystem commands that can traverse `docs/user-guide/` or archived run evidence. Record any excluded or unverified scope explicitly.
- Verify every reported feature, command, status, or link against its owning source. Documentation inspection alone does not establish runtime behavior.
- Record the bounded command and its complete result for the topic 8 scan.
- Do not run a user-guide generation command.

## Report requirements

List each topic as checked, finding, or not covered and cite the exact in-scope paths and supporting evidence. Include a table with columns `Document`, `Last changed`, `Code area last changed`, `Observation`, and `Classification`; use `not established` where history does not prove a comparison. Report the cutoff used for unattended tickets and the exact excluded generated-guide subtree.

## Cadence

Run quarterly and before each planning session.
