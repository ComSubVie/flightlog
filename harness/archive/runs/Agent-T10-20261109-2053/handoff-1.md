## What was done

Amended `harness/tickets/Agent-T10.md` to authorize the durable test and exact scope paths, added `harness/gates/implementor-guidance-test.py`, and extended exact-path declarations and self-tests in `harness/gates/commit-scope.java`. Commit: `7231528254a0128414f17462a073891317c5660a` (`Add durable Agent-T10 guidance contract test`), with the requested Co-authored-by trailer. Verification outputs are retained in [evidence/verification-results.md](evidence/verification-results.md).

## What was verified

`python3 harness/gates/implementor-guidance-test.py` passed all three contract cases; `java harness/gates/commit-scope.java --self-test` passed 128 fixtures, including declared, undeclared, and neighboring-path cases; the exact committed paths passed the commit-scope gate with ticket allowances. The specified Markdown formatter ran on the ticket, and `git diff --check` passed.

## What's uncertain

The static regression verifies the written contract and Bug-T7's actual backend guidance, but cannot prove an agent reads the documents or complies at runtime. No application behavior or unrelated project specifications were changed.
