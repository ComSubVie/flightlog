# Dev-T43. Repair stale relative links in completed ticket specifications

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Intent

Completed ticket specifications contain 24 relative Markdown links that do not resolve from `harness/tickets/done/`. Thirteen links have a stale destination because the target ticket moved to `harness/tickets/done/` or because the relative depth is wrong. One quoted historical sentence in `Agent-T51.md` contains a link that works in its source document `harness/roles/orchestrator.md` but is a broken live link from the completed ticket. Ten links point to ignored, untracked run or lesson paths whose files now exist only under `harness/archive/runs/` or `harness/archive/lessons/`. Repair these links without changing any requirement, acceptance criterion, status, or unrelated ticket content.

### Source

Source: Run `Compliance-03-20261220-1956`, report `## Findings` entry 2, at revision `8a5ba80514296a2311a574cb16be35b0089fe5ac`: "The bounded link check over tracked ticket specifications reports 24 missing targets." Stale paths with tracked replacement targets: `harness/tickets/done/Agent-T47.md:9` contains `[Agent-T1](../Agent-T63.md)` (target is `harness/tickets/done/Agent-T63.md`); `harness/tickets/done/Agent-T53.md:13` contains `[Dev-T14](../Dev-T14.md)` and `[Agent-T56](../Agent-T56.md)` (targets are in `harness/tickets/done/`); `harness/tickets/done/Agent-T61.md:14` contains `[Agent-T59](../Agent-T59.md)`; `harness/tickets/done/Agent-T70.md:56` contains `[Agent-T45](../Agent-T45.md)`, `[Agent-T63](../Agent-T63.md)`, `[Agent-T66](../Agent-T66.md)`, and `[Agent-T69](../Agent-T69.md)`; `harness/tickets/done/Bug-T14.md:15` contains `[Bug-T11](../Bug-T11.md)`; `harness/tickets/done/Bug-T16.md:28`, `:38`, and `:86` each contain `[Feature-T23](../Feature-T23.md)`; `harness/tickets/done/Dev-T28.md:26` contains `[backend development guide](../../backend/DEV-GUIDELINES.md)` (target is `backend/DEV-GUIDELINES.md` at the repository root). Quoted historical link: `harness/tickets/done/Agent-T51.md:7` contains `"Follow [technical learning capture](../../learnings/README.md) for every ticket and audit run"` (quoted immediately before a valid `learnings/README.md` citation). Links to ignored archive locations: `harness/tickets/done/Agent-T44.md:5` contains `[original run](../../runs/Feature-T20-20261123-2020/run.log)`, `[prior continuation](../../runs/Feature-T20-20261123-2145/run.log)`, and `[authorized continuation](../../runs/Feature-T20-20261123-2154/run.log)`; `harness/tickets/done/Agent-T81.md:127` contains `[lesson-Agent-T66-20261214-2205.md](../../lessons/lesson-Agent-T66-20261214-2205.md)`; `harness/tickets/done/Agent-T83.md:72` through `:77` contain `[lesson-Agent-T66-20261214-2205.md](../../lessons/lesson-Agent-T66-20261214-2205.md)`, `[lesson-Agent-T69-20261214-201818.md](../../lessons/lesson-Agent-T69-20261214-201818.md)`, `[lesson-Agent-T69-20261214-213025.md](../../lessons/lesson-Agent-T69-20261214-213025.md)`, `[lesson-Agent-T76-20261215-1430.md](../../lessons/lesson-Agent-T76-20261215-1430.md)`, `[lesson-Agent-T77-20261215-1440.md](../../lessons/lesson-Agent-T77-20261215-1440.md)`, and `[lesson-Agent-T78-20261215-150610.md](../../lessons/lesson-Agent-T78-20261215-150610.md)`. The linked `harness/runs/` and `harness/lessons/` paths are absent and ignored, and their files exist only under ignored, untracked `harness/archive/runs/` and `harness/archive/lessons/`; `.gitignore` ignores `/harness/runs/`, `/harness/lessons/`, and `/harness/archive/`. Owner decisions in `harness/tickets/done/Agent-T59.md` and `harness/tickets/done/Agent-T50.md` require links to ignored archive evidence to be removed while keeping useful plain-text context.

## Scope and contract

- Change only the 11 exact implementation paths listed under `Additional implementation paths`. Keep every requirement, acceptance criterion, status, plan row, and unaffected ticket text unchanged; the only edits are the listed link destination changes, the `Agent-T51.md:7` inline-code wrapping, and the listed link-syntax removals.
- Repair the 13 stale link destinations with a tracked replacement target by changing only the destination and keeping the link label and surrounding text unchanged:
  - `harness/tickets/done/Agent-T47.md:9`: `../Agent-T63.md` -> `Agent-T63.md`.
  - `harness/tickets/done/Agent-T53.md:13`: `../Dev-T14.md` -> `Dev-T14.md` and `../Agent-T56.md` -> `Agent-T56.md`.
  - `harness/tickets/done/Agent-T61.md:14`: `../Agent-T59.md` -> `Agent-T59.md`.
  - `harness/tickets/done/Agent-T70.md:56`: `../Agent-T45.md` -> `Agent-T45.md`, `../Agent-T63.md` -> `Agent-T63.md`, `../Agent-T66.md` -> `Agent-T66.md`, and `../Agent-T69.md` -> `Agent-T69.md`.
  - `harness/tickets/done/Bug-T14.md:15`: `../Bug-T11.md` -> `Bug-T11.md`.
  - `harness/tickets/done/Bug-T16.md:28`, `:38`, and `:86`: `../Feature-T23.md` -> `Feature-T23.md`.
  - `harness/tickets/done/Dev-T28.md:26`: `../../backend/DEV-GUIDELINES.md` -> `../../../backend/DEV-GUIDELINES.md`.
- For `harness/tickets/done/Agent-T51.md:7`, keep the quoted sentence `"Follow [technical learning capture](../../learnings/README.md) for every ticket and audit run"` and its destination text unchanged, and stop Markdown from treating the historical link as a live broken link by making the quoted sentence inline code (for example, putting backticks around the sentence text inside the existing double quotes). Do not retarget the quoted link or change the rest of the `Source:` line.
- For the 10 links into ignored, untracked run or lesson paths, remove the Markdown link syntax and destination, and keep the run or lesson identifier and surrounding context as plain text, consistent with the owner decisions in `harness/tickets/done/Agent-T59.md` and `harness/tickets/done/Agent-T50.md`:
  - `harness/tickets/done/Agent-T44.md:5`: remove the links labeled `original run`, `prior continuation`, and `authorized continuation`, and keep the labels and run IDs `Feature-T20-20261123-2020`, `Feature-T20-20261123-2145`, and `Feature-T20-20261123-2154` as plain text.
  - `harness/tickets/done/Agent-T81.md:127`: remove the link labeled `lesson-Agent-T66-20261214-2205.md`, and keep that lesson filename and its proposal text as plain text.
  - `harness/tickets/done/Agent-T83.md:72` through `:77`: remove the six links labeled `lesson-Agent-T66-20261214-2205.md`, `lesson-Agent-T69-20261214-201818.md`, `lesson-Agent-T69-20261214-213025.md`, `lesson-Agent-T76-20261215-1430.md`, `lesson-Agent-T77-20261215-1440.md`, and `lesson-Agent-T78-20261215-150610.md`, and keep each lesson filename and its proposal note as plain text.
- Keep useful surrounding facts and concise plain-text identifiers as the owner decisions require. Do not leave a dead archive path as a plain-text substitute, invent new summaries from archived material, create replacement archive targets, or inspect, edit, or delete archive content.
- Keep every other link unchanged, including the valid `[Feature-T20](Feature-T20.md)` link in `Agent-T44.md:5`, the `./Agent-T50.md` link in `Agent-T53.md:13`, the `./Agent-T60.md` link in `Agent-T61.md:14`, and links inside inline code or quoted source text other than the `Agent-T51.md:7` edit above.
- Keep all historical source citation wording and text unchanged except for the listed `Agent-T47.md:9` destination repair and the `Agent-T51.md:7` inline-code wrapping.
- Do not inspect, format, or edit `docs/user-guide/` content.
- The ticket has no execution profile, so it uses the manual full workflow. Its implementation paths are protected completed-ticket specifications under `harness/tickets/done/`, which the tool-managed runner rejects as profile paths; the Orchestrator uses the manual full-lane procedure in `harness/roles/procedures/orchestrator/manual-run.md`.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T43.md`
- `harness/tickets/done/Dev-T43.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/tickets/done/Agent-T44.md`
- `harness/tickets/done/Agent-T47.md`
- `harness/tickets/done/Agent-T51.md`
- `harness/tickets/done/Agent-T53.md`
- `harness/tickets/done/Agent-T61.md`
- `harness/tickets/done/Agent-T70.md`
- `harness/tickets/done/Agent-T81.md`
- `harness/tickets/done/Agent-T83.md`
- `harness/tickets/done/Bug-T14.md`
- `harness/tickets/done/Bug-T16.md`
- `harness/tickets/done/Dev-T28.md`

All 11 paths match the ticket-specification path in `harness/gates/commit-scope.java` and are exact declarable paths; no gate extension is needed. No open or completed ticket specification contains a relative link to `Dev-T43.md`, so `Additional Orchestrator-closeout-only paths` is `None`.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None; this ticket changes ticket documentation links only and has no application behavior change. No repository test checks Markdown link resolution, and adding a link-test harness is outside this ticket's scope, so the bounded link validation below is a manual check that the Implementor records in the handoff and the Evaluator reruns.

Standard project checks:

- Documentation-only change: no backend or frontend application builds or tests apply; state that explicitly.
- Run a bounded code-aware link check over the 11 changed files that ignores fenced code blocks and inline code. Confirm every relative Markdown link resolves from its file's directory, every one of the 13 repaired destinations exists as a tracked file (for example with `git ls-files --error-unmatch`), and no Markdown link destination in those files targets `harness/runs/`, `harness/lessons/`, or `harness/archive/`. Record the exact command and output in the handoff.
- Confirm the 10 archive-link targets are no longer Markdown links by inspecting the changed lines in `harness/tickets/done/Agent-T44.md:5`, `harness/tickets/done/Agent-T81.md:127`, and `harness/tickets/done/Agent-T83.md:72` through `:77`, and by confirming `grep -nF -e '../../runs/' -e '../../lessons/'` over the 11 changed files returns no match; do not include `harness/tickets/Dev-T43.md` or `harness/tickets/done/Dev-T43.md` in that grep, because this ticket quotes the removed paths.
- Inspect `harness/tickets/done/Agent-T51.md:7` and confirm the quoted sentence wording and destination text are unchanged, the sentence is inline code, and the file contains no live broken link.
- Inspect the diff of the 11 files against the run baseline revision: confirm exactly those 11 paths change, only the listed destinations, the `Agent-T51.md:7` inline-code markup, and the 10 link-syntax removals change, and all other links, quoted text, requirements, acceptance criteria, statuses, and plan rows are unchanged.
- Confirm no path under `docs/user-guide/` or `harness/archive/` changes, and do not inspect, format, or edit content under those paths.
- Before committing Markdown, confirm `frontend/node_modules/.bin/prettier` is available, run `make -o install format-markdown FILES="harness/tickets/done/Agent-T44.md harness/tickets/done/Agent-T47.md harness/tickets/done/Agent-T51.md harness/tickets/done/Agent-T53.md harness/tickets/done/Agent-T61.md harness/tickets/done/Agent-T70.md harness/tickets/done/Agent-T81.md harness/tickets/done/Agent-T83.md harness/tickets/done/Bug-T14.md harness/tickets/done/Bug-T16.md harness/tickets/done/Dev-T28.md"` from the repository root, review the changed files, and run `git diff --check` and `git diff --cached --check` with the same 11 paths.

## One-time manual verification

None. The bounded link check, grep check, diff review, and format checks above cover the ticket; no human-only check applies.

## Acceptance criteria

- The 13 listed link destinations are replaced with the listed destinations, link labels and surrounding text stay unchanged, and each destination resolves from its file's directory to an existing tracked file.
- `harness/tickets/done/Agent-T51.md:7` keeps the quoted sentence wording and destination text unchanged and contains no live broken link.
- The 10 links to ignored archive locations in `harness/tickets/done/Agent-T44.md:5`, `harness/tickets/done/Agent-T81.md:127`, and `harness/tickets/done/Agent-T83.md:72` through `:77` are no longer Markdown links; their run or lesson identifiers and surrounding context remain as plain text, no dead archive path remains as a plain-text substitute, and no archive target is added or changed.
- Every relative Markdown link in the 11 changed files resolves from its file's directory, and no relative Markdown link in those files targets `harness/runs/`, `harness/lessons/`, or `harness/archive/`.
- Compared with the run baseline revision, holding all other ticket text, links, requirements, acceptance criteria, statuses, and plan rows constant, only the listed link edits change; only the 11 implementation paths change, and no path under `harness/archive/` or `docs/user-guide/` changes or is formatted.
- Markdown formatting and bounded whitespace checks pass for the 11 changed files.
- No requirement, acceptance criterion, status, plan row, or other document changes.

## Optional: Specification changes

None.
