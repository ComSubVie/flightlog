# Email-Shaped Bootstrap Usernames Need `@` in the JWT Subject Pattern

A JWT parser pattern that excludes `@` rejects tokens for legacy usernames that contain `@`, so login succeeds but later protected requests return 401.

## What Happened

In FlightLog Feature-T25 run `Feature-T25-20261214-1731`, Implementor pass 1 found that `JwtService` parsed the `sub` claim with `[A-Za-z0-9._-]+`. That pattern rejected tokens for pre-existing bootstrap or migrated usernames shaped like email addresses, such as `legacy@example.org`, even though authentication itself succeeded. The claim pattern in [JwtService.java](../backend/src/main/java/com/flightlog/backend/security/JwtService.java) now includes `@`, and [EmailShapedBootstrapLoginApiTest.java](../backend/src/test/java/com/flightlog/backend/EmailShapedBootstrapLoginApiTest.java) verifies that an email-shaped bootstrap username receives `name = username`, `email = null`, and a token that authenticates a protected route. Evaluators 1 and 2 verified the fix and its regression test.

## Takeaway

When legacy or bootstrap usernames may contain `@`, allow `@` in the JWT subject pattern and test the complete login-to-protected-route flow with such a username. A login-only assertion does not prove the issued token survives claim parsing on the next request. Keep the pattern aligned with the accepted username characters rather than silently narrowing token subjects.

## History

- 2026-12-14 (FlightLog/Feature-T25, run `Feature-T25-20261214-1731`, Implementor pass 1 discovery, Evaluators 1 and 2 verification): initial.
