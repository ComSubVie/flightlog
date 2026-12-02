# Agent-T54. Align the Compliance-04 exclusion with the tracked archive location

Draft from Compliance-03-20261202-0004; owner decision incorporated.

## Intent

Compliance-04 excludes historical run and lesson records by naming `harness/runs/` and `harness/lessons/`, but historical records and indexes now live under `harness/archive/`. The owner decided that the entire archive tree is local-only and outside Compliance-04 content-inspection and formatting scope, including while its existing files remain tracked pending the separate untracking work.

Source: Compliance-03-20261202-0004, report `## Findings` entry 10, at revision `72601c2f939a08c1ccee8f833e89f9cc83dd0361` (pass-2 correction; first drafted at `a13ee79a4eaa490dd984dd29d8e190562cf067e3`, where the same lines hold the same text): `harness/checks/Compliance-04.md:9` states "Tracked Markdown files in the repository, excluding historical run and lesson records under `harness/runs/` and `harness/lessons/`."; `harness/checks/Compliance-04.md:31` states "excluding `harness/runs/` and `harness/lessons/` from content inspection and formatting"; `.gitignore:54` ignores `/harness/archive/`, while `git ls-files harness/archive` lists tracked records under `harness/archive/runs` (647 paths of all types, 275 of them `.md`), `harness/archive/lessons` (15), and `harness/archive/audits` (9).

## Scope and contract

- Update both the `Inspect` scope and `Commands and verification` instructions in `harness/checks/Compliance-04.md` to exclude the entire `harness/archive/` subtree from content inspection and formatting. This includes archive indexes and the `audits/`, `runs/`, and `lessons/` contents, regardless of whether an archive file is still tracked. Retain the existing `harness/runs/` and `harness/lessons/` exclusions.
- Preserve Compliance-04's cadence, remaining inspection scope, and evidence requirements. Links in in-scope tracked documents remain subject to the existing link checks; this ticket does not exempt links whose targets are under `harness/archive/` or resolve the affected source links assigned to [Agent-T59](./Agent-T59.md).
- This ticket changes only `harness/checks/Compliance-04.md`. Do not inspect, format, edit, untrack, or otherwise change archive files, the Git index, or `.gitignore`; [Agent-T50](./Agent-T50.md) owns the separate archive-untracking work. No prerequisite is required because the Compliance-04 exclusion applies before and after that migration.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T54.md`
- `harness/tickets/done/Agent-T54.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/checks/Compliance-04.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: harness-documentation change with no executable behavior; state that explicitly. The Evaluator verifies the acceptance criteria by reading the exact changed lines.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Read the changed `Inspect` and `Commands and verification` sections and confirm both exclude all of `harness/archive/` from content inspection and formatting while retaining the `harness/runs/` and `harness/lessons/` exclusions.
- Confirm that archive indexes and all archive subtrees are covered by the exclusion, that links from in-scope tracked documents remain subject to the existing link checks, and that no archive content, `.gitignore`, or Git index change is part of this ticket.

## Acceptance criteria (the Evaluator judges)

- Compliance-04 explicitly excludes all of `harness/archive/`, including indexes and audit, run, and lesson records, from content inspection and formatting, whether or not those files remain tracked.
- The existing exclusions for `harness/runs/` and `harness/lessons/`, the link checks for in-scope documents, the check cadence, and evidence requirements remain unchanged.
- No archive file, Git-index entry, or `.gitignore` rule is changed by this ticket.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
