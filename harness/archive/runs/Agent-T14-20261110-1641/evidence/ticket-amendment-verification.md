# Agent-T14 ticket amendment verification

- Formatter: `make -o install format-markdown FILES="harness/tickets/Agent-T14.md"` completed successfully; Prettier reported the ticket unchanged after formatting.
- Whitespace check: `git diff --check` completed successfully with no diagnostics.
- Staged paths: `harness/tickets/Agent-T14.md` only.
- Exact ticket-declared allowance: `harness/tickets/Agent-T14.md`.
- Scope gate: `java harness/gates/commit-scope.java <staged-path-list> <ticket-allowance-list>` returned `OK: commit scope clean`.
- Inspected staged diff: one line added under `Scope and contract`, specifying only the four explicitly authorized Compliance `Run` href targets and byte-identical preservation of all other cells and rows. No plan, archive, or other ticket file was staged.
- Separate implementation commit: `804f23c81c2ff6fa52e9112f112cd03d8ca7dd72`; `git diff-tree --no-commit-id --name-only -r HEAD` listed only `harness/tickets/Agent-T14.md`.
