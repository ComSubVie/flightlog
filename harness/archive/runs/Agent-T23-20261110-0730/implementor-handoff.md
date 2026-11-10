## What was done

Implemented exact lesson/proposal provenance, tracked-versus-applied handling, verified closeout and safe retry guidance across Ticket Author, Learner, Orchestrator, the ticket template, and the narrowly scoped Archiver exception; added exact archived-lesson filename declarations and the durable synthetic regression. Committed as `c6d1f5debf21235c558e5a1977d3a83fae99f0e9`. Test and gate context: [implementation checks](evidence/implementation-checks.md).

## What was verified

`python3 harness/gates/lesson-application-test.py`, `java harness/gates/commit-scope.java --self-test`, the post-commit exact-path scope gate, Markdown formatter, and `git diff --check` all passed; see [implementation checks](evidence/implementation-checks.md) for fixtures, exact paths, and commands.

## What's uncertain

Static contract checks and synthetic fixtures do not establish agent runtime compliance; the ticket's Evaluator source review remains. No human-only blocker or unresolved implementation decision was encountered.
