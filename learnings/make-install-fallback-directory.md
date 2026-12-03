# Make Install Fallback Directory

An install fallback in the same recipe shell can inherit a directory change from the failed first command.

## What Happened

In FlightLog Feature-T20 run `Feature-T20-20261123-2154`, the Implementor's extra `make check` failed at `npm ci`; Evaluator 2 inspected the unchanged `Makefile` install recipe and established that its fallback `cd frontend` starts after the preceding `cd frontend`, causing a nested-directory failure. The original npm error's root cause was not established.

## Takeaway

When an aggregate install fails, distinguish the original package-manager diagnostic from a secondary fallback failure and check the recipe shell's current directory. Passing separately prescribed module checks does not make the aggregate command successful.

## History

- 2026-11-24 (FlightLog/Feature-T20, run `Feature-T20-20261123-2154`, Implementor and Evaluator 2): initial.
