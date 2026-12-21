# Java Dollar Before Final Newline

Java `Pattern` `$` matches before a final line terminator, so an anchored `^...$` pattern checked with `find()` accepts a trailing newline while ECMAScript `RegExp` and Bean Validation `matches()` reject it.

## What Happened

In FlightLog Bug-T21 run `Bug-T21-20261221-0808`, the anchored username and email patterns were tested with Java `Pattern.find()` in `backend/src/test/java/com/flightlog/backend/FlightLogApiIntegrationTest.java` and with ECMAScript `RegExp` and Ajv in `frontend/src/api/schema.test.ts`. The Evaluator's retained Java 25 and Node v26 probe in `harness/runs/Bug-T21-20261221-0808/evidence/evaluator-regex-semantics-probe.txt` showed `^[A-Za-z0-9._-]+$` accepts `abc\n` and the anchored email pattern accepts `a@b.co\n` under Java `find()`, while `Pattern.matches()` and ECMAScript `RegExp` reject them. The Java `find()` assertions therefore omit trailing-newline values, and the ECMAScript, Ajv, and public HTTP tests cover that case; the Evaluator recorded this evidence in `harness/runs/Bug-T21-20261221-0808/evaluation-1.md`.

## Takeaway

Do not use Java `Pattern.find()` with a `$`-anchored pattern to claim that trailing-newline values are rejected. Java `$` without `MULTILINE` matches before a final line terminator, and `Matcher.matches()` accepts the whole string differently from `find()`. Keep trailing-newline rejection checks in the ECMAScript/JSON Schema consumer tests and public HTTP tests, and in Java tests use `matches()` or `find()` only for the semantics they actually prove.

## History

- 2026-12-21 (FlightLog/Bug-T21, run `Bug-T21-20261221-0808`, Evaluator discovery and verification): initial.
