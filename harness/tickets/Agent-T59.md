# Agent-T59. Remove links to untracked archived run evidence

## Intent

Five Markdown links in two completed ticket specifications point to ignored, untracked archived run evidence. Three targets were absent even in the audited local worktree, and the other two were local-only. These links do not resolve in a fresh clone and are findings under Compliance-04's in-scope link check. The owner decided to remove these five links while retaining useful context and run IDs as plain text. The two learning-topic links from the same finding are handled separately by [Agent-T50](./Agent-T50.md).

Source: Compliance-04-20261202-0134, report `## Findings` entry 2, at revision `27264c8f243990213da6d6ddddc0932e7103317a`: `harness/tickets/done/Bug-T9.md:9` links `../../archive/runs/Bug-T9-20261112-1039/handoff-1.md` (present only as an ignored, untracked local file), `../../archive/runs/Bug-T9-20261112-1039/evidence/browser-dom.md` (absent), and `../../archive/runs/Bug-T9-20261112-1039/evidence/checks.md` (absent); `harness/tickets/done/Dev-T5.md:5` links `../../archive/runs/Feature-T7-20261116-0752/evidence/devseed-baseline-comparison.md` (absent) and `../../archive/runs/Feature-T7-20261116-0752/handoff-1.md` (untracked local only); `learnings/orchestrator/async-view-visit-generations.md:7` and `learnings/orchestrator/cdp-parsed-response-readiness.md:7` each link `../../harness/archive/runs/Feature-T7-20261116-0915/evaluation-3.md` (untracked local only); `harness/checks/Compliance-04.md:20` requires "Relative Markdown links and images resolve to the intended targets" and `harness/checks/Compliance-04.md:25` states "A formatter mismatch, manually hard-wrapped prose, broken in-scope link, or objectively malformed Markdown is a finding."; `harness/roles/archiver.md:13` states "New records in these locations are ignored by Git. Existing tracked archive records and indexes remain tracked despite the ignore rule; preserve them, and do not untrack them or force-add or commit new archived records."; `learnings/README.md:34` states "Ignored run evidence may supplement, but must not be the only reference future readers need."; `.gitignore:54` ignores `/harness/archive/`. No file in the three cited archived run folders is tracked.

## Scope and contract

- Owner decision: remove the five Markdown links into ignored archived evidence listed below. Remove each link destination and link syntax, retaining useful surrounding facts and concise plain-text run IDs and evidence descriptions. Do not leave dead archive paths as plain-text substitutes, invent new summaries from archived material, or create replacement evidence.
- In `harness/tickets/done/Bug-T9.md`, remove the links to the `Bug-T9-20261112-1039` handoff, browser-DOM evidence, and check evidence.
- In `harness/tickets/done/Dev-T5.md`, remove the links to the `Feature-T7-20261116-0752` baseline-comparison evidence and handoff.
- Do not inspect archived evidence, including locally available files. The targets absent locally need no recovery or replacement because their links are removed.
- The two learning-topic links to `Feature-T7-20261116-0915/evaluation-3.md` are owned by [Agent-T50](./Agent-T50.md), which requires plain-text historical citations and summaries. Do not edit those topics or duplicate that work in this ticket.
- Keep Compliance-04's link checks for these in-scope ticket documents; do not add an exception for archive targets or change Compliance-04 or the Archiver contract. [Agent-T54](./Agent-T54.md) excludes archive contents from inspection and formatting, but does not exempt links from in-scope documents.
- Preserve all other ticket requirements, historical facts, and links in the two completed specifications. This ticket changes only the five identified archive links and their immediate plain-text descriptions as needed to retain context.
- Out of scope: the root `bugs-and-ideas.md` and the `docs/user-guide/` subtree; do not inspect or derive work from them. Links to targets under `harness/runs/` or `harness/lessons/` were not checked by this run and are not part of this ticket.
- Prerequisites: None. Agent-T50 separately owns the two learning-topic links; this ticket does not depend on or modify that work.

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

- `harness/tickets/done/Bug-T9.md`
- `harness/tickets/done/Dev-T5.md`

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- None: this is a bounded documentation link repair with no executable behavior, and there is no automated link-test harness. The Evaluator verifies the exact source lines and runs the applicable Compliance-04 link review.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no project build/test checks are required; state that explicitly.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`. Do not format generated or historical run/lesson artifacts unless the ticket explicitly changes them.

## One-time manual verification

- Review the changed passages in `harness/tickets/done/Bug-T9.md` and `harness/tickets/done/Dev-T5.md`. Confirm all five identified archive links and their dead destinations are removed, useful context and run IDs remain as plain text, and unrelated requirements and links are unchanged.
- Apply Compliance-04's relative-link review to these two changed documents and confirm the repair introduces no broken link. Do not inspect archive evidence. Confirm the two learning-topic links remain assigned to Agent-T50 and are not changed by this ticket.

## Acceptance criteria (the Evaluator judges)

- The three identified links in `harness/tickets/done/Bug-T9.md` and the two identified links in `harness/tickets/done/Dev-T5.md` are removed. Their useful surrounding context and run IDs remain as plain text; no dead archive target or invented evidence summary replaces them.
- Compliance-04 link review of the two changed documents confirms that the repair introduces no broken link. The existing links and content outside the five identified archive references are unchanged.
- The two learning-topic links remain outside this ticket's scope and are handled by Agent-T50; Compliance-04 link checks and Archiver policy are unchanged.
- Behavior outside the declared scope remains unchanged; applicable checks pass.

## Optional: Specification changes

None.
