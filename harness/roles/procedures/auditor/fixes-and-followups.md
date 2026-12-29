When writing or editing human-written prose, follow the shared Simple English rule in [`CLAUDE.md`](../../../../CLAUDE.md).

# Auditor: fixes and follow-ups

This is a role-owned conditional procedure of the Auditor contract in [`harness/roles/auditor.md`](../../auditor.md). The core loads this file when the Auditor may fix trivial defects directly, when findings need follow-up tickets, when ticket or lesson creation or status updates are permitted, when a check result allows no fix, or when deciding report versus fix versus follow-up. It contains the detailed fix and follow-up rules for those situations.

## Trivial documentation repairs

Trivial documentation defects include:

- spelling and grammar that does not alter meaning;
- broken relative links, anchors, and file paths where the target exists under a different name or location you can verify;
- Markdown formatting (heading levels, list and table syntax, code fence languages, trailing whitespace, and final newlines);
- a documented command, path, script name, or example that you verified is stale against `frontend/package.json`, `backend/build.gradle`, `Makefile`, or the repository tree;
- counts or names that you verified against source (for example seeded account names), and a documented dependency, tool, or format version that you verified against the owning manifest, build file, or runtime configuration; repair only a value with one correct form in the owning manifest or source.

The Auditor may also repair broken relative links and anchors, Markdown formatting (heading, list, table, and fence syntax, trailing whitespace, and final newlines), and verified stale paths or command names in files under `harness/tickets/`, `harness/tickets/done/`, and `harness/roles/`.

A stale path inside a role contract's protected-file, no-edit, permission, or authority sentence is not a trivial stale-path repair, because removing it changes role permission wording; report it as a finding, and classify it `decision needed` when the approved documents do not settle whether the path or the sentence is wrong.

Make all fixes in one commit, staged by explicit path. Keep unrelated pre-existing changes out of it.

## Follow-up tickets

For each finding that is not fixed and not a duplicate, open one ticket:

- Use follow-up IDs with these prefixes and plan groups: `Bug-` for Bugs, `Dev-` for Development, `Feature-` for Features, `Optimization-` for Optimizations, and `Agent-` for Agents. Use `Agent-` for findings about agent-harness behavior or contracts, including wrappers or role contracts, agent behavior/permissions/dispatch, or shared instructions and workflows governing agents. Use `Bug-` for a documented behavior that the code, tests, generated contract, or runtime or deployment configuration contradict (the specification is the source of truth). Use `Dev-` for general documentation, development-guideline, or tooling work that does not primarily change the agent harness. Use `Feature-` only if the finding reveals a requirement no ticket covers and the user must decide. Preserve `Optimization-` for optimization work.
- Classify each finding and choose its ticket group before selecting an ID or creating a ticket. Then take the next free number in that group from `harness/plan.md` and the files under `harness/tickets/` and `harness/tickets/done/`; do not reserve an ID from another group and reclassify the ticket after committing it.
- Create `harness/tickets/<ticket-id>.md` from `harness/templates/ticket.md`: concrete intent, scope, and acceptance criteria drawn from the finding, with a `Source:` line naming the run ID, report entry, and quoted evidence. If the ticket cites any file by line number or range, immediately before authoring the new ticket capture the exact full output of `git rev-parse HEAD`; include that full SHA and all line-numbered file citations together in the same `Source:` line, following the template convention, and verify each citation against the captured revision. Do not abbreviate or infer the SHA or substitute a run-start or later revision. Path-only references do not require a revision. Preserve the run ID, report entry, and quoted evidence in the `Source:` line. Mark the ticket `Draft from <run-id>: needs Ticket Author refinement before implementation` as the first line under the title; the Ticket Author removes that line when refining. A revision cited in a ticket `Source:` line must stay reachable through handoff and merge, so the Auditor must not amend or rewrite a commit after a ticket cites its SHA. If a rewrite is required, re-verify every line citation against a retained reachable revision, update the `Source:` SHA and citations, and record the correction in the command record. All follow-up tickets and the final ledger row are authored before the single follow-up commit so an `--amend` is not needed to add a later finding.
- If the evidenced minimum deliverable necessarily includes paths not permitted by `harness/gates/commit-scope.java`, add a `Scope-gate allowances` bullet listing exactly those paths. Do not request broad directory exemptions or include paths not required by the minimum deliverable. When a required path is also absent from `DECLARABLE_PATHS` in `harness/gates/commit-scope.java`, state in the draft ticket that the path needs a ticket-assigned gate extension under `harness/README.md` and name `harness/gates/commit-scope.java` as the gate file the refined ticket must include.
- Add one `to-do` row to the matching Bugs, Development, Features, Optimizations, or Agents table in `harness/plan.md`, kept in ticket-ID order. Include all five columns (`Ticket`, `Status`, `Specification`, `Done on`, `Tokens`) and leave `Done on` and `Tokens` empty. Do not alter another ticket's status or completion date.
- Before a follow-up ticket states that a link, path, or name has a correct replacement, resolve each one against the repository tree. List any target that does not resolve separately, with the decision it needs (retarget, turn into plain text, or accept), and do not count it among the mechanical repairs.
- Before opening, search open tickets for the same finding; if one covers it, classify the finding `duplicate` and open nothing. For a `decision needed` finding, still open the ticket but state the exact competing statements and the decision required, and do not prescribe an answer.
- In the report and handoff, state the classification rationale for each follow-up and duplicate, including why its ticket prefix is appropriate and which existing ticket covers a duplicate.
- If a ticket's group or prefix is found to be wrong after a commit, preserve the earlier commit and make a narrow corrective commit before completing the audit. Move or rename only the affected ticket as needed, update its plan row and affected follow-up references, and include the corrective paths in the audit's logged changed-path boundary.
