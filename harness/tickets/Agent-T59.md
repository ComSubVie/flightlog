# Agent-T59. Decide how tracked documents link to untracked archived run evidence

Draft from Compliance-04-20261202-0134: needs Ticket Author refinement before implementation

## Intent

Two done ticket specifications and two Orchestrator learning topics link to archived run evidence that Git does not track. In a fresh clone none of these seven links resolves, and three of the targets do not exist even in the audited local worktree. Compliance-04 treats a broken in-scope link as a finding, while the Archiver contract keeps new archived records ignored and untracked, and the learnings guide allows ignored run evidence as a supplementary reference. Readers of these documents and later Compliance-04 runs are affected.

Source: Compliance-04-20261202-0134, report `## Findings` entry 2, at revision `27264c8f243990213da6d6ddddc0932e7103317a`: `harness/tickets/done/Bug-T9.md:9` links `../../archive/runs/Bug-T9-20261112-1039/handoff-1.md` (present only as an ignored, untracked local file), `../../archive/runs/Bug-T9-20261112-1039/evidence/browser-dom.md` (absent), and `../../archive/runs/Bug-T9-20261112-1039/evidence/checks.md` (absent); `harness/tickets/done/Dev-T5.md:5` links `../../archive/runs/Feature-T7-20261116-0752/evidence/devseed-baseline-comparison.md` (absent) and `../../archive/runs/Feature-T7-20261116-0752/handoff-1.md` (untracked local only); `learnings/orchestrator/async-view-visit-generations.md:7` and `learnings/orchestrator/cdp-parsed-response-readiness.md:7` each link `../../harness/archive/runs/Feature-T7-20261116-0915/evaluation-3.md` (untracked local only); `harness/checks/Compliance-04.md:20` requires "Relative Markdown links and images resolve to the intended targets" and `harness/checks/Compliance-04.md:25` states "A formatter mismatch, manually hard-wrapped prose, broken in-scope link, or objectively malformed Markdown is a finding."; `harness/roles/archiver.md:13` states "New records in these locations are ignored by Git. Existing tracked archive records and indexes remain tracked despite the ignore rule; preserve them, and do not untrack them or force-add or commit new archived records."; `learnings/README.md:34` states "Ignored run evidence may supplement, but must not be the only reference future readers need."; `.gitignore:54` ignores `/harness/archive/`. No file in the three cited archived run folders is tracked.

## Scope and contract

- Decision needed before implementation; this draft does not prescribe an answer. The Ticket Author records the owner's decision before the ticket is dispatched.
- Competing statements: Compliance-04 requires in-scope relative links to resolve and treats a broken in-scope link as a finding (`harness/checks/Compliance-04.md:20`, `:25`). The Archiver keeps new archived records ignored and forbids force-adding them (`harness/roles/archiver.md:13`), and the learnings guide allows ignored run evidence as a supplementary reference (`learnings/README.md:34`). Together these allow tracked documents to link to records that never exist in a clone.
- Decision required: whether tracked documents may keep relative links to ignored, untracked archived run records and, if so, how Compliance-04 reports such links; or, if not, how each affected link is changed. The decision must also cover the three targets that are absent even locally.
- Unresolved targets (no verified replacement; each needs a decision to retarget, turn into plain text, or accept):
  - `harness/tickets/done/Bug-T9.md:9` -> `harness/archive/runs/Bug-T9-20261112-1039/handoff-1.md` (untracked local only).
  - `harness/tickets/done/Bug-T9.md:9` -> `harness/archive/runs/Bug-T9-20261112-1039/evidence/browser-dom.md` (absent).
  - `harness/tickets/done/Bug-T9.md:9` -> `harness/archive/runs/Bug-T9-20261112-1039/evidence/checks.md` (absent).
  - `harness/tickets/done/Dev-T5.md:5` -> `harness/archive/runs/Feature-T7-20261116-0752/evidence/devseed-baseline-comparison.md` (absent).
  - `harness/tickets/done/Dev-T5.md:5` -> `harness/archive/runs/Feature-T7-20261116-0752/handoff-1.md` (untracked local only).
  - `learnings/orchestrator/async-view-visit-generations.md:7` -> `harness/archive/runs/Feature-T7-20261116-0915/evaluation-3.md` (untracked local only).
  - `learnings/orchestrator/cdp-parsed-response-readiness.md:7` -> `harness/archive/runs/Feature-T7-20261116-0915/evaluation-3.md` (untracked local only).
- Preserve ticket requirement text, historical facts, and learning conclusions; the decision concerns link targets and link form only. Learning topics remain Orchestrator-owned under `learnings/README.md`.
- Related: Agent-T54 decides whether tracked `harness/archive/` records are in Compliance-04 scope. These source documents are outside `harness/archive/` and remain in scope whatever Agent-T54 decides.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them. Links to targets under `harness/runs/` or `harness/lessons/` were not checked by this run and are not part of this ticket.
- Prerequisites: owner decision.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T59.md`
- `harness/tickets/done/Agent-T59.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- None requested by this draft. Every candidate path depends on the owner decision; the Ticket Author lists the exact declarable paths that the recorded decision requires.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: harness-documentation change with no executable behavior; state that explicitly. The Evaluator verifies the acceptance criteria by reading the exact changed lines and checking each listed link.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- For each of the seven listed links, confirm that its final state matches the recorded decision, using the link review process in `harness/checks/Compliance-04.md`.

## Acceptance criteria (the Evaluator judges)

- The recorded owner decision is implemented.
- Each of the seven listed links has the final state the decision requires, and a Compliance-04 link review of the changed files reports no link that the decision does not accept.
- Ticket requirements, historical facts, and learning conclusions are unchanged; behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
