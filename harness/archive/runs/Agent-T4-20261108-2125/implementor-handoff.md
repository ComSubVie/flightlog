## What was done

Updated the ticket template and Orchestrator role, added only the six named lesson paths to the exact-path scope-gate set, and recorded each proposal's applied/already-covered/pending disposition in those lessons' Application Status sections. Implementation commit: `36899a33cdd2c0c1bee52ad77e3ceff3a39e4b48` (`Ticket: Agent-T4`, `Run: Agent-T4-20261108-2125`). Its nine changed paths are `harness/templates/ticket.md`, `harness/roles/orchestrator.md`, `harness/gates/commit-scope.java`, and the six Bug-T1, Bug-T2, Bug-T4, Bug-T5, FL-T1, and FL-T2 lesson files.

## What was verified

Repository-local Prettier exists; `make -o install format-markdown` passed for the exact eight changed Markdown paths; `git diff --check` passed. Baseline comparison confirmed only the six Application Status sections changed, their original proposal text is byte-identical, and the other eight lessons plus 68 tracked historical run files are unchanged. Outside-repository fixtures confirmed each exact lesson allowance passes only when declared; undeclared exact paths, child paths, unsupported allowances, and an unrelated lesson are rejected. Existing source-prefix and declared-path behavior passed, as did the full implementation path set. Reviewed the template against missing/wrong parameter shape, overlooked persistence error paths, and persisted-legacy public reads versus invalid new requests; no application tests, builds, or API generation were run.

## What's uncertain

The password-length/BCrypt issue remains unresolved: Bug-T2 evidence documents that a 100-character ASCII password can exceed BCrypt's 72-byte input limit. Markus Schabel must decide the public password policy; no runtime or policy change was made. This pending decision is recorded in the Bug-T2 and Bug-T4 Application Statuses, while the run log and heartbeat were left untouched as directed. The lesson statuses refer to this handoff for the implementation commit SHA because embedding that SHA in its own commit would be self-referential.
