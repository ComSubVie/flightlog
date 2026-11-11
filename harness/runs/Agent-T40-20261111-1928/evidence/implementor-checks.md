# Implementor checks

- Command: `java harness/gates/commit-scope.java --self-test`
- Result: exit 0; `OK: 187 commit-scope fixtures`; `OK: 17 Ticket Author wrapper fixtures (static configuration, not runtime validation)`.
- Ticket-specific fixtures: exact declared `harness/gates/handoff-complete.java` accepted (expected/got exit 0); same path undeclared rejected (1); neighboring `harness/gates/handoff-complete-neighbor.java` not covered by the exact declaration and rejected (1).
- `git diff --check`: passed.
- Scope review: the implementation diff adds only the exact declarable path and three self-test fixtures in `harness/gates/commit-scope.java`; no prefix or other scope rule changed.
