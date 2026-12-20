# Dev-T43. Repair stale relative links in completed ticket specifications

Draft from Compliance-03-20261220-1956: needs Ticket Author refinement before implementation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/tickets/done/Agent-T44.md",
    "harness/tickets/done/Agent-T47.md",
    "harness/tickets/done/Agent-T51.md",
    "harness/tickets/done/Agent-T53.md",
    "harness/tickets/done/Agent-T61.md",
    "harness/tickets/done/Agent-T70.md",
    "harness/tickets/done/Agent-T81.md",
    "harness/tickets/done/Agent-T83.md",
    "harness/tickets/done/Bug-T14.md",
    "harness/tickets/done/Bug-T16.md",
    "harness/tickets/done/Dev-T28.md"
  ],
  "checks": []
}
```

## Intent

Completed ticket specifications contain 24 relative Markdown links that do not resolve from `harness/tickets/done/`. Thirteen links use a stale path after the target ticket moved to `harness/tickets/done/`, or the wrong relative depth. One quoted historical sentence contains a live link at the wrong depth. Ten links point to run logs or lesson files that now exist only under ignored, untracked `harness/archive/` locations. Repair these links without changing any requirement, acceptance criterion, status, or other ticket content.

### Source

Source: Run `Compliance-03-20261220-1956`, report `## Findings` entry 2, at revision `8a5ba80514296a2311a574cb16be35b0089fe5ac`: a bounded link check over tracked ticket specifications reports 24 missing targets. Stale paths with tracked replacement targets: `harness/tickets/done/Agent-T47.md:9` contains `[Agent-T1](../Agent-T63.md)` (target is `harness/tickets/done/Agent-T63.md`); `harness/tickets/done/Agent-T53.md:13` contains `[Dev-T14](../Dev-T14.md)` and `[Agent-T56](../Agent-T56.md)` (targets are in `harness/tickets/done/`); `harness/tickets/done/Agent-T61.md:14` contains `[Agent-T59](../Agent-T59.md)`; `harness/tickets/done/Agent-T70.md:56` contains `[Agent-T45](../Agent-T45.md)`, `[Agent-T63](../Agent-T63.md)`, `[Agent-T66](../Agent-T66.md)`, and `[Agent-T69](../Agent-T69.md)`; `harness/tickets/done/Bug-T14.md:15` contains `[Bug-T11](../Bug-T11.md)`; `harness/tickets/done/Bug-T16.md:28`, `:38`, and `:86` each contain `[Feature-T23](../Feature-T23.md)`; `harness/tickets/done/Dev-T28.md:26` contains `[backend development guide](../../backend/DEV-GUIDELINES.md)` (target is `backend/DEV-GUIDELINES.md` at the repository root). Quoted historical link: `harness/tickets/done/Agent-T51.md:7` contains `"Follow [technical learning capture](../../learnings/README.md) for every ticket and audit run"` (quoted immediately before a valid `learnings/README.md` citation). Links to ignored archive locations: `harness/tickets/done/Agent-T44.md:5` contains `[original run](../../runs/Feature-T20-20261123-2020/run.log)`, `[prior continuation](../../runs/Feature-T20-20261123-2145/run.log)`, and `[authorized continuation](../../runs/Feature-T20-20261123-2154/run.log)`; `harness/tickets/done/Agent-T81.md:127` contains `[lesson-Agent-T66-20261214-2205.md](../../lessons/lesson-Agent-T66-20261214-2205.md)`; `harness/tickets/done/Agent-T83.md:72` through `:77` contain `[lesson-Agent-T66-20261214-2205.md](../../lessons/lesson-Agent-T66-20261214-2205.md)`, `[lesson-Agent-T69-20261214-201818.md](../../lessons/lesson-Agent-T69-20261214-201818.md)`, `[lesson-Agent-T69-20261214-213025.md](../../lessons/lesson-Agent-T69-20261214-213025.md)`, `[lesson-Agent-T76-20261215-1430.md](../../lessons/lesson-Agent-T76-20261215-1430.md)`, `[lesson-Agent-T77-20261215-1440.md](../../lessons/lesson-Agent-T77-20261215-1440.md)`, and `[lesson-Agent-T78-20261215-150610.md](../../lessons/lesson-Agent-T78-20261215-150610.md)`. The corresponding archived files exist only under ignored, untracked `harness/archive/runs/` and `harness/archive/lessons/`; `.gitignore` ignores `/harness/archive/`. Owner decisions in `harness/tickets/done/Agent-T59.md` and `harness/tickets/done/Agent-T50.md` require links to ignored archive evidence to be removed while keeping useful plain-text context.

## Scope and contract

- Change only the 11 exact implementation paths. Do not change any requirement, acceptance criterion, status, plan row, historical source citation wording, or other ticket content.
- Repair the 13 stale link destinations with a tracked replacement target by changing only the destination: `Agent-T47.md:9` -> `Agent-T63.md`; `Agent-T53.md:13` -> `Dev-T14.md` and `Agent-T56.md`; `Agent-T61.md:14` -> `Agent-T59.md`; `Agent-T70.md:56` -> `Agent-T45.md`, `Agent-T63.md`, `Agent-T66.md`, and `Agent-T69.md`; `Bug-T14.md:15` -> `Bug-T11.md`; `Bug-T16.md:28`, `:38`, and `:86` -> `Feature-T23.md`; `Dev-T28.md:26` -> `../../../backend/DEV-GUIDELINES.md`.
- For `harness/tickets/done/Agent-T51.md:7`, keep the quoted sentence wording unchanged and stop Markdown from treating its historical link as a live broken link, for example by wrapping the quoted sentence in inline code. Do not change the quoted destination.
- For the 10 links into ignored, untracked `harness/archive/` locations (`Agent-T44.md:5`, `Agent-T81.md:127`, and `Agent-T83.md:72` through `:77`), remove the Markdown link syntax and keep a plain-text identifier or description, consistent with the owner decisions in Agent-T59 and Agent-T50. Do not link to ignored archive files, create replacement archive targets, or delete archive content.
- Keep every other link, including the valid `./Agent-T50.md` link in `Agent-T53.md:13` and links inside quoted source citations, unchanged.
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

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- None; this ticket changes ticket documentation links only and has no application behavior change.
- Verify by a bounded link check over the 11 changed files that every relative Markdown link resolves from its file's directory and that the 10 ignored archive targets no longer appear as Markdown links. Record the exact command and output in the handoff.

Standard project checks:

- Documentation-only change: no backend or frontend application builds or tests apply.
- Inspect each changed link against its current target path and confirm that only the destination path or link syntax changed.
- Before committing Markdown, confirm `frontend/node_modules/.bin/prettier` is available, run `make -o install format-markdown FILES="<the exact 11 paths in the commit>"` from the repository root, review the changed files, and run `git diff --check` with the same bounded paths.
- Do not inspect, format, or edit `docs/user-guide/` or `harness/archive/` content.

## One-time manual verification

None. Link targets and format checks are verified against the current repository tree.

## Acceptance criteria

- All 13 destinations listed in the scope resolve to existing tracked files from `harness/tickets/done/`.
- `harness/tickets/done/Agent-T51.md:7` keeps its quoted wording and contains no live broken link.
- The 10 links to ignored archive locations are no longer Markdown links and keep useful plain-text context; no link to an ignored archive path remains in the 11 files.
- Every relative link in the 11 changed files resolves from its file's directory.
- Markdown formatting and bounded whitespace checks pass, and only the 11 listed files change.
- No requirement, acceptance criterion, status, plan row, or other document changes.

## Optional: Specification changes

None.
