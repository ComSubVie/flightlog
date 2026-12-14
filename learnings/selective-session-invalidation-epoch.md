# Use an Explicit Session Epoch for Selective Invalidation

Do not tie token validity to a JPA `@Version` field when only some account updates should invalidate sessions.

## What Happened

In FlightLog Feature-T25 run `Feature-T25-20261214-1731`, account edits must invalidate sessions when username, email, password, or role changes, but a name-only edit must leave sessions valid. A JPA `@Version` increments on every persisted update, so comparing it in the authentication filter would also log users out on name-only changes. [JwtAuthenticationFilter.java](../backend/src/main/java/com/flightlog/backend/security/JwtAuthenticationFilter.java) compares only the explicit session epoch against the live account; `UserAccount.invalidateSessions` bumps the epoch for login-identifier, password, and role changes, not name-only edits. [AccountAdminOperationsApiTest.java](../backend/src/test/java/com/flightlog/backend/AccountAdminOperationsApiTest.java) verifies both invalidating and name-only preserving cases, and Evaluator 2 verified the design.

## Takeaway

For selective session invalidation, carry an explicit session epoch in the token and bump it only for the changes that must log the user out. Do not use the entity's JPA version as the session epoch because unrelated persisted updates also increment it. Test each must-invalidate change and a name-only change that must keep the session valid.

## History

- 2026-12-14 (FlightLog/Feature-T25, run `Feature-T25-20261214-1731`, Evaluator 2 discovery, verified against implementation and regression test): initial.
