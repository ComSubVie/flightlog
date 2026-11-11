# Closeout verification

Recorded at 2026-11-11T09:35:17+0100. Verified that `harness/tickets/done/Agent-T34.md` exists, the open source path is absent, and the archived bytes equal `main:harness/tickets/Agent-T34.md`; the unique plan row is `done`, links to the destination, and retains token cost `not recorded`; lesson Proposal 1 is applied and both ticket and owning-document links resolve; and every Markdown link in the active run log resolves.

The first ad hoc Python assertion exited 1 because its selector matched the `## Proposal 1` heading instead of the Application Status list item. No repository files were changed by that probe. The corrected validator anchors the selector to `- Proposal 1:` and passed all closeout assertions.

The first staged-path assertion exited 1 because its expected set included both old and new ticket paths while `git diff --cached --name-only` reports only the destination for a detected rename. The corrected exact set passed, and `git diff --cached --name-status` confirmed `R100` from the open ticket to its archive destination; no unexpected staged paths were present.

The first final inventory assertion exited 1 because it counted the `evidence/` directory as an entry while expecting only files. The corrected `is_file()` count is 11 (5 run-root records and 6 evidence files), matching the inventory recorded in the run log.
