# Agent-T31 exact scope-path check

The check used temporary synthetic changed-path and allowance lists outside the repository. No gate source or repository path was changed by the probe. For each of the five exact paths declared by Agent-T31, the path was supplied as the changed path with the ticket's exact allowance list. A second probe supplied both actual implementation paths with only those two allowances. Undeclared neighboring paths were tested with the two-path implementation allowance list.

Command context: a Python 3 `-c` script used `tempfile.TemporaryDirectory`, wrote only temporary path-list inputs, and invoked `java harness/gates/commit-scope.java <paths.txt> <allowances.txt>` for each case.

Results:

```text
PASS: declared harness/roles/ticket-author.md: exit 0
PASS: declared harness/gates/ticket-verification-contract-test.py: exit 0
PASS: declared harness/plan.md: exit 0
PASS: declared harness/tickets/Agent-T31.md: exit 0
PASS: declared harness/tickets/done/Agent-T31.md: exit 0
PASS: exact implementation paths: exit 0
PASS: undeclared control harness/roles/implementor.md: exit 1
PASS: undeclared control harness/gates/ticket-type-contract-test.py: exit 1
```

An initial launcher invocation had a Python f-string quoting syntax error before any gate case ran; the corrected invocation above completed all cases with the expected exit statuses.
