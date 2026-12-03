# Agent-T61. Keep archived Markdown defects outside Compliance-04 scope

## Intent

Compliance-04-20261202-0134 found formatting, structure, and link defects in tracked Markdown records under `harness/archive/`. The owner later decided through [Agent-T54](./Agent-T54.md) that archive content is outside Compliance-04's inspection and formatting scope, whether tracked or not. This resolves the ticket's decision as moot: do not repair or reformat archived evidence. The archived records remain historical evidence; Compliance-04 continues to check links from documents that remain in scope.

Source: Compliance-04-20261202-0134, report `## Findings` entry 4, at revision `27264c8f243990213da6d6ddddc0932e7103317a`: `harness/checks/Compliance-04.md:9` scopes "Tracked Markdown files in the repository, excluding historical run and lesson records under `harness/runs/` and `harness/lessons/`."; `harness/checks/Compliance-04.md:25` states "A formatter mismatch, manually hard-wrapped prose, broken in-scope link, or objectively malformed Markdown is a finding."; `harness/checks/Compliance-04.md:13` states "Do not format generated or historical evidence as part of this check unless a specific ticket explicitly changes that evidence."; `harness/archive/README.md:3` states that "historical IDs, timestamps, outcomes, evidence, and exact lesson associations are retained."; `harness/roles/archiver.md:13` states "Existing tracked archive records and indexes remain tracked despite the ignore rule; preserve them, and do not untrack them or force-add or commit new archived records."; `harness/roles/archiver.md:15` states "Never delete, truncate, replace, or silently rewrite lesson or run content." and "Only repair relative Markdown links when a move would otherwise break them". Run evidence: `prettier --check --ignore-path .prettierignore` over the 300 tracked archive paths reported "Code style issues found in 12 files.", all under `harness/archive/runs/`; `harness/archive/runs/FL-T2-20261001-1513/run-log.md` has no final newline; `harness/archive/runs/Agent-T10-20261109-2035/human-acceptance.md:17` (`- Human response: `) ends in a trailing space; `harness/archive/audits/Compliance-03-20261108-1641/report.md:40` is a table row whose unescaped `| p |` pipes inside a code span produce 4 cells under a 2-cell header; `harness/archive/runs/Agent-T14-20261110-1719/archive-maintenance-handoff.md:5-8` is manually hard-wrapped prose; 669 relative links in 24 archive files do not resolve to tracked targets, for example `harness/archive/lessons/README.md:7` -> `lesson-Agent-T1-20261108-1653.md` (absent), `harness/archive/runs/README.md:7` -> `../lessons/lesson-Agent-T1-20261108-1653.md` (absent), `harness/archive/README.md:25` -> `runs/Feature-T18-20261121-1026/run.log` (untracked local only), `harness/archive/lessons/lesson-Bug-T1-20261108-1808.md:11` -> `../../tickets/done/Agent-T4.md` (absent), and `harness/archive/runs/README.md:128` -> `../README.md#retained-active-records` (anchor absent from `harness/archive/README.md`).

## Scope and contract

- Owner decision: the entire `harness/archive/` subtree is outside Compliance-04 content-inspection and formatting scope, including while its existing files remain tracked. Treat the archived defects listed in the Source evidence as out of scope, not as findings that require repair.
- Do not inspect, reformat, edit, delete, or otherwise change archived files. Do not regenerate the per-file archive defect inventory or require remediation of any cited defect class. Preserve the audit report citation as historical evidence of why the decision was made.
- Keep Compliance-04 link checks for in-scope documents, including links whose targets are under `harness/archive/`, as specified by [Agent-T54](./Agent-T54.md). This ticket does not change Compliance-04, its report format, or the Archiver contract.
- [Agent-T60](./Agent-T60.md) separately addresses reporting Prettier-skipped in-scope paths. [Agent-T59](../Agent-T59.md) addresses archive links in documents outside `harness/archive/`; neither ticket authorizes archive-content repair.
- Out of scope: index-only untracking of archive files, which is handled separately by [Agent-T50](./Agent-T50.md); records under `harness/runs/` and `harness/lessons/`; the root `bugs-and-ideas.md`; and the `docs/user-guide/` subtree. Do not inspect or derive work from the last two.
- Prerequisite: Agent-T54's Compliance-04 scope update must be implemented and accepted before this ticket is evaluated as moot. This ticket does not depend on Agent-T50's separate index migration.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T61.md`
- `harness/tickets/done/Agent-T61.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None. This ticket authorizes no archive-content, archive Git-index, Compliance-04, or other implementation changes.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: the accepted outcome is no archive-content change and this ticket adds no executable behavior. The Evaluator verifies the prerequisite and scope by reviewing the accepted Agent-T54 specification and its Compliance-04 change; no archive files are read or checked.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- After Agent-T54 is accepted, review only its changed `Inspect` and `Commands and verification` text. Confirm the whole `harness/archive/` subtree is excluded from Compliance-04 content inspection and formatting regardless of tracking status, while the link checks for in-scope documents remain.
- Confirm this ticket makes no implementation changes and requires no archive-content inspection, formatting, link checking, or defect repair. Do not read the archived files or rerun the archive-wide checks.

## Acceptance criteria (the Evaluator judges)

- Agent-T54's accepted Compliance-04 scope excludes the entire archive subtree from content inspection and formatting regardless of whether its files are tracked. The defects listed in this ticket's Source are therefore out of scope and require no remediation.
- Links from in-scope documents to archive targets remain subject to Compliance-04's existing link checks.
- This ticket makes no changes to archived files or archive Git-index entries, Compliance-04, or the Archiver contract. The Evaluator may accept it as a no-op once the Agent-T54 prerequisite is met.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
