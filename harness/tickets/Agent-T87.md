# Agent-T87. Decide who repairs relative links in completed ticket specifications

Draft from Compliance-03-20261220-1956; refined to incorporate the owner's decision.

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

For a tool-managed full-lane Agent ticket, use this exact execution profile.

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "harness/README.md",
    "harness/roles/orchestrator.md",
    "harness/roles/procedures/orchestrator/manual-run.md",
    "harness/roles/procedures/orchestrator/tool-run.md",
    "harness/roles/procedures/ticket-author/execution-profile-and-paths.md",
    "harness/scripts/run-ticket.mjs",
    "harness/scripts/run-ticket.node-test.mjs"
  ],
  "checks": [
    {
      "cwd": ".",
      "argv": ["node", "--test", "harness/scripts/run-ticket.node-test.mjs"]
    },
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/commit-scope.java", "--self-test"]
    },
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/preflight.java", "--self-test"]
    }
  ]
}
```

## Intent

Moving a ticket specification to `harness/tickets/done/` can leave stale relative links in other completed specifications under `harness/tickets/done/`, and no role or command currently repairs them. Maintain these links at closeout: the Ticket Author lists exact referring paths, and the Orchestrator repairs only those relative link targets in the closeout commit.

### Source

Source: Run `Compliance-03-20261220-1956`, report `## Findings` entry 3, at revision `8a5ba80514296a2311a574cb16be35b0089fe5ac`: `harness/roles/orchestrator.md:109` states "Rewrite the moved ticket's relative links so they resolve from `harness/tickets/done/`, in that same commit." and "Also repair the current run log's ticket link and other retained run artifact links that point to the moved specification"; `harness/roles/procedures/ticket-author/execution-profile-and-paths.md:29` states "Before finalizing or refining a ticket, scan open files in `harness/tickets/` for relative links to `<ticket-id>.md`. List each exact referring path under `Additional Orchestrator-closeout-only paths` as a relative-link-only repair." and "This check only lists exact known paths in the current open set; it does not edit those tickets, grant implementation permission, or search historical and archived records."; `harness/scripts/run-ticket.mjs:5119-5137` scans only entries under `harness/tickets/` and fails with "open ticket ... links to ...; its link repair is not automated. Use the manual full lane." No scan covers `harness/tickets/done/`. Observed result: links in completed specifications such as `harness/tickets/done/Agent-T47.md:9` (`[Agent-T1](../Agent-T63.md)`), `harness/tickets/done/Agent-T70.md:56` (four `../Agent-*.md` links), `harness/tickets/done/Bug-T16.md:28`, `:38`, and `:86` (`[Feature-T23](../Feature-T23.md)`) became stale when the target specifications moved to `harness/tickets/done/`. The owner decisions in `harness/tickets/done/Agent-T59.md` and `harness/tickets/done/Agent-T50.md` call for removal of links to ignored archive evidence, and `harness/tickets/Dev-T43.md` records a later documentation repair of the currently broken links. The competing statements leave the ownership of inbound relative-link maintenance in completed ticket specifications unresolved.

## Scope and contract

- Owner decision recorded for this ticket: maintain at closeout. Owner selected: "Maintain at closeout (recommended): extend the moving ticket's closeout repair to scan completed specifications, with the Ticket Author listing exact referring paths under closeout-only allowances and the Orchestrator repairing them in the closeout commit."
- When a ticket closes and its specification moves to `harness/tickets/done/<ticket-id>.md`, repair relative Markdown links that point to that moved specification in open ticket specifications under `harness/tickets/` and completed ticket specifications under `harness/tickets/done/`. Change only the relative link destination so it resolves to the moved file. Keep link text, requirements, acceptance criteria, status text, historical facts, and all other content unchanged. Do not edit links in fenced code, inline code, absolute URLs, or anchors.
- Ticket Author procedure (`harness/roles/procedures/ticket-author/execution-profile-and-paths.md`): scan both `harness/tickets/` and `harness/tickets/done/` for relative links to `<ticket-id>.md`. List each exact referring path under `Additional Orchestrator-closeout-only paths` as a relative-link-only repair. Keep `None` when no path matches. Continue to exclude archived records (`harness/archive/`, run folders, and lesson artifacts).
- Orchestrator contract (`harness/roles/orchestrator.md`) and the manual closeout procedure (`harness/roles/procedures/orchestrator/manual-run.md`): at closeout, repair the relative links in the referring ticket specifications listed under `Additional Orchestrator-closeout-only paths`, including completed specifications under `harness/tickets/done/`, in the same closeout commit that moves the ticket and updates the plan row. Keep the current moved-ticket and run-log repairs.
- Tool-managed closeout (`harness/scripts/run-ticket.mjs`): before closing out, scan open and completed ticket specifications for relative links to the moving ticket's old path `harness/tickets/<ticket-id>.md`. Every referring path must appear as an exact entry under the moving ticket's `Additional Orchestrator-closeout-only paths`. If any is missing or a relative link cannot be repaired safely (for example an HTML `href`/`src` or an indented block), fail closeout before any mutation and keep the current stop behavior. Repair declared referring paths, format them with Prettier, include them in the closeout paths, scope-check them, and commit them in the closeout commit. Leave undeclared or unrelated paths untouched.
- Orchestrator tool-run procedure (`harness/roles/procedures/orchestrator/tool-run.md`): replace the current unconditional stop for any open ticket link. Before `start` or Implementor dispatch, scan open and completed ticket specifications. Stop for owner disposition when a referring path is not listed under the ticket's `Additional Orchestrator-closeout-only paths`. Do not stop for a listed path, because the runner repairs it at closeout. Do not edit referring tickets or infer allowances.
- Documentation (`harness/README.md`): update the link-maintenance statement to describe declared closeout-only repair and the remaining stop cases. Keep other command documentation unchanged unless it states the old restriction.
- Keep the existing `repairLinks` behavior for the moved ticket, the run-log link rules, the run-folder link rules, and historical run and lesson records unchanged.
- Prerequisites: None. Owner decision recorded above.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Agent-T87.md`
- `harness/tickets/done/Agent-T87.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `harness/README.md`
- `harness/roles/orchestrator.md`
- `harness/roles/procedures/orchestrator/manual-run.md`
- `harness/roles/procedures/orchestrator/tool-run.md`
- `harness/roles/procedures/ticket-author/execution-profile-and-paths.md`
- `harness/scripts/run-ticket.mjs`
- `harness/scripts/run-ticket.node-test.mjs`

All listed implementation paths are exact declarable paths in the current `harness/gates/commit-scope.java`; no gate extension is needed.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `node --test harness/scripts/run-ticket.node-test.mjs` includes these new durable cases:
  - A full-lane closeout with declared `Additional Orchestrator-closeout-only paths` for an open referring ticket and a completed referring ticket rewrites only the link destinations to the moved ticket (`done/<ticket-id>.md` from the open ticket and `<ticket-id>.md` from the completed ticket), preserves other links, link text, code spans, fenced blocks, and unrelated content, and includes both repaired files in the closeout commit.
  - A completed ticket specification under `harness/tickets/done/` that links to the moving ticket without a matching closeout-only entry fails closeout before mutation, names the referring path, and leaves HEAD, state, and both ticket paths unchanged.
  - A declared referring path with an unrepairable relative link (for example a relative HTML `href`) fails closeout before mutation with the manual full lane message.
- Existing `run-ticket.node-test.mjs` cases continue to pass, including the undeclared open-ticket refusal case.

Standard project checks:

- Documentation-only or harness-only change: no backend or frontend application build or test checks are required; state that explicitly.
- Harness role and lifecycle script change: run `node --test harness/scripts/run-ticket.node-test.mjs`, `java harness/gates/commit-scope.java --self-test`, and `java harness/gates/preflight.java --self-test`; each must exit 0.
- Markdown changes: run `git diff --check` and inspect the changed text for malformed structure. Before committing Markdown, confirm `frontend/node_modules/.bin/prettier` is available, run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root, review the exact changed-file list, and run `git diff --check`.

## One-time manual verification

- Review the changed role contracts in `harness/roles/orchestrator.md`, the two selected procedures, and the ticket-author scan procedure together. Confirm they agree that both open and completed ticket specifications are scanned, exact referring paths are listed under `Additional Orchestrator-closeout-only paths`, and only relative link destinations change in the closeout commit.
- Confirm `git grep -n "Additional Orchestrator-closeout-only paths" -- harness/roles` and the runner agree on the section name and entries.

## Acceptance criteria

- Ticket Author guidance scans open files in `harness/tickets/` and completed specifications in `harness/tickets/done/` for relative links to `<ticket-id>.md` and lists exact referring paths under `Additional Orchestrator-closeout-only paths`.
- The Orchestrator closeout contract and manual procedure require repairing those listed relative links in open and completed specifications in the same closeout commit, changing only link destinations.
- The tool-managed runner repairs declared closeout-only referring links in open and completed ticket specifications during closeout, includes them in the closeout commit, and fails before mutation for undeclared or unrepairable referring links.
- A completed specification no longer keeps a stale relative link to a ticket that moved to `harness/tickets/done/`, and no other ticket content, link text, code, policy, or permission changes.
- All named tests and checks pass, and behavior outside the declared scope remains unchanged.

## Optional: Specification changes

None.
