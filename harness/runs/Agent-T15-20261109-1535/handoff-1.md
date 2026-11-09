## What was done

Enabled `execute` in the Ticket Author wrapper and declared only its exact path in the commit-scope gate, with commit `745c03c`.

## What was verified

The scope-gate self-tests, current-change scope gate, wrapper capability check, exact-path Markdown formatter, Prettier availability check, and `git diff --check` passed.

## What's uncertain

The available session tools do not expose a fresh Ticket Author session, so its session-specific command availability and manual verification remain untested. The ticket remains open; the pre-existing Orchestrator plan status change was left untouched.
