# Agent-T61. Decide whether to repair Markdown defects in tracked archived records

Draft from Compliance-04-20261202-0134: needs Ticket Author refinement before implementation

## Intent

Under the current wording of Compliance-04, the 300 tracked Markdown files under `harness/archive/` are in scope. Run Compliance-04-20261202-0134 found Markdown defects in them that the check treats as findings: Prettier mismatches, a missing final newline, trailing whitespace, a table row whose cell count does not match its header, manually hard-wrapped prose, and broken relative links. The same check and the archive's own rules say these records are retained historical evidence that should not be reformatted or silently rewritten. Auditors running Compliance-04 and readers of the archive indexes are affected.

Source: Compliance-04-20261202-0134, report `## Findings` entry 4, at revision `27264c8f243990213da6d6ddddc0932e7103317a`: `harness/checks/Compliance-04.md:9` scopes "Tracked Markdown files in the repository, excluding historical run and lesson records under `harness/runs/` and `harness/lessons/`."; `harness/checks/Compliance-04.md:25` states "A formatter mismatch, manually hard-wrapped prose, broken in-scope link, or objectively malformed Markdown is a finding."; `harness/checks/Compliance-04.md:13` states "Do not format generated or historical evidence as part of this check unless a specific ticket explicitly changes that evidence."; `harness/archive/README.md:3` states that "historical IDs, timestamps, outcomes, evidence, and exact lesson associations are retained."; `harness/roles/archiver.md:13` states "Existing tracked archive records and indexes remain tracked despite the ignore rule; preserve them, and do not untrack them or force-add or commit new archived records."; `harness/roles/archiver.md:15` states "Never delete, truncate, replace, or silently rewrite lesson or run content." and "Only repair relative Markdown links when a move would otherwise break them". Run evidence: `prettier --check --ignore-path .prettierignore` over the 300 tracked archive paths reported "Code style issues found in 12 files.", all under `harness/archive/runs/`; `harness/archive/runs/FL-T2-20261001-1513/run-log.md` has no final newline; `harness/archive/runs/Agent-T10-20261109-2035/human-acceptance.md:17` (`- Human response: `) ends in a trailing space; `harness/archive/audits/Compliance-03-20261108-1641/report.md:40` is a table row whose unescaped `| p |` pipes inside a code span produce 4 cells under a 2-cell header; `harness/archive/runs/Agent-T14-20261110-1719/archive-maintenance-handoff.md:5-8` is manually hard-wrapped prose; 669 relative links in 24 archive files do not resolve to tracked targets, for example `harness/archive/lessons/README.md:7` -> `lesson-Agent-T1-20261108-1653.md` (absent), `harness/archive/runs/README.md:7` -> `../lessons/lesson-Agent-T1-20261108-1653.md` (absent), `harness/archive/README.md:25` -> `runs/Feature-T18-20261121-1026/run.log` (untracked local only), `harness/archive/lessons/lesson-Bug-T1-20261108-1808.md:11` -> `../../tickets/done/Agent-T4.md` (absent), and `harness/archive/runs/README.md:128` -> `../README.md#retained-active-records` (anchor absent from `harness/archive/README.md`).

## Scope and contract

- Decision needed before implementation; this draft does not prescribe an answer. The Ticket Author records the owner's decision before the ticket is dispatched.
- Competing statements: Compliance-04 makes tracked archive Markdown in scope and treats each defect class above as a finding (`harness/checks/Compliance-04.md:9`, `:25`). The same check forbids formatting historical evidence unless a specific ticket changes it (`:13`), the archive overview promises that evidence is retained (`harness/archive/README.md:3`), and the Archiver forbids silently rewriting run content and limits link repair to moves (`harness/roles/archiver.md:13`, `:15`).
- Decision required: choose one of these, or another owner-stated outcome:
  - (a) Repair the listed defects under this ticket as an explicit, owner-authorized change to historical records, and state which defect classes and files it covers.
  - (b) Keep the records unchanged as retained evidence, and record how Compliance-04 reports them.
  - (c) Close as moot if Agent-T54 removes tracked `harness/archive/` records from Compliance-04 scope.
- The complete per-file defect inventory is in the ignored Compliance-04-20261202-0134 run evidence, and it can be regenerated from tracked files at the cited revision with the Compliance-04 commands. The Ticket Author copies into this ticket the exact items that the recorded decision requires.
- Preserve historical IDs, timestamps, outcomes, evidence content, and lesson associations under every option.
- Related: depends on Agent-T54 (archive scope wording). Agent-T60 addresses the separate problem that the prescribed root-level Prettier check skipped these files without reporting it. Agent-T59 covers links from tracked documents outside `harness/archive/`.
- Out of scope: untracked or ignored archive content, records under `harness/runs/` and `harness/lessons/`, the root `bugs-and-ideas.md`, and the `docs/user-guide/` subtree; do not inspect or derive work from the last two.
- Prerequisites: owner decision; Agent-T54 decision.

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

- None requested by this draft. Every candidate path depends on the owner decision; the Ticket Author lists the exact declarable paths that the recorded decision requires.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: harness-documentation or archive-record change with no executable behavior; state that explicitly. The Evaluator verifies the acceptance criteria by reading the exact changed lines and rerunning the Compliance-04 commands on the affected paths.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- For each file the decision covers, compare its committed content before and after the change, and confirm that only the authorized defect classes changed and that historical facts are unchanged.

## Acceptance criteria (the Evaluator judges)

- The recorded owner decision is implemented, and Compliance-04 reports the archive defects in the way that decision requires.
- Historical IDs, timestamps, outcomes, evidence content, and lesson associations are unchanged.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
