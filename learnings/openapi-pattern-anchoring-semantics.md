# OpenAPI Pattern Anchoring Semantics

Generated OpenAPI `pattern` values that mirror Bean Validation `@Pattern` must express the full-string match that Java enforces.

## What Happened

In FlightLog Compliance-02 run `Compliance-02-20261220-1933`, the Auditor found that `backend/src/main/java/com/flightlog/backend/auth/RegisterRequest.java:14` and `backend/src/main/java/com/flightlog/backend/user/UserUpdateRequest.java:15` use unanchored Bean Validation `@Pattern` expressions for `username`, and that `backend/src/main/java/com/flightlog/backend/user/EmailRules.java:5` defines an unanchored email pattern. Java `@Pattern` requires a full-string match, but the regenerated OpenAPI contract includes the same expressions as `pattern` values. JSON Schema and ECMAScript pattern consumers search for a match instead, so the retained validator `harness/runs/Compliance-02-20261220-1933/validate-contract-differences.cjs` reported that generated `RegisterRequest` and `UserUpdateRequest` schemas accept `bad name`, `abc `, ` abc`, and `junk a@b.co junk` while the backend rejects them with `400`. The finding is recorded in `harness/runs/Compliance-02-20261220-1933/report.md` (`## Findings` entry 1) and ticketed as `Bug-T21`; the owning rules are `backend/SPEC.md:19` and `backend/SPEC.md:145`.

In FlightLog Bug-T21 run `Bug-T21-20261221-0808`, the Implementor anchored the patterns and found that swagger-core emitted the `@Pattern` expression for `RegisterRequest.username` in the baseline (`harness/runs/Bug-T21-20261221-0808/evidence/openapi-before.json` shows `[A-Za-z0-9._-]+` although the baseline source used `RequestSchemas.NONBLANK` in `@Schema(pattern = ...)`). Anchoring only `@Schema(pattern = ...)` would not change the generated username pattern. The fix defines one shared anchored constant, `RequestSchemas.USERNAME_PATTERN`, and uses it for both `@Pattern` and `@Schema(pattern = ...)` in `backend/src/main/java/com/flightlog/backend/auth/RegisterRequest.java` and `backend/src/main/java/com/flightlog/backend/user/UserUpdateRequest.java`; the Evaluator verified the four-value contract diff and the runtime behavior in `harness/runs/Bug-T21-20261221-0808/evaluation-1.md`.

## Takeaway

When an OpenAPI `pattern` mirrors a Bean Validation `@Pattern` that requires a full-string match, anchor the generated pattern (for example with `^(?:...)$`) or otherwise express full-string matching, and test generated patterns with ECMAScript and JSON Schema validator semantics in addition to runtime tests. Do not assume the same regex string has the same acceptance semantics in Java and JSON Schema consumers.

When a field carries both `@Pattern` and `@Schema(pattern = ...)`, use one shared anchored constant for both annotations. swagger-core takes the generated pattern from the Bean Validation `@Pattern` expression when both are present, so changing only `@Schema(pattern = ...)` can leave the generated contract unanchored.

## History

- 2026-12-20 (FlightLog/Compliance-02, run `Compliance-02-20261220-1933`, Auditor discovery, Orchestrator verification and persistence): initial.
- 2026-12-21 (FlightLog/Bug-T21, run `Bug-T21-20261221-0808`, Implementor discovery and Evaluator verification): added the shared-constant annotation-precedence detail.
