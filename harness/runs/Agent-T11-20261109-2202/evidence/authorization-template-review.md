# Authorization ticket-template review

Reviewed `harness/templates/ticket.md` after the change against the two scenarios required by Agent-T11. These are review scenarios for ticket guidance, not application requests or durable tests.

## Authentication-only operation

Scenario: a ticket changes authorization behavior for `GET /api/pilots`, which requires authentication but has no role restriction. Source context: `backend/SPEC.md`, “Pilots and managers,” and the Agent-T11 ticket's Bug-T8 case.

Expected ticket guidance: name an authenticated non-admin caller for the successful request, such as a `PILOT`; do not accept an admin-only success as proof of this rule. The new template bullet requires that exact positive-caller distinction. It does not impose unrelated role tests.

Result: satisfied.

## Role-restricted operation

Scenario: a ticket changes authorization behavior for `GET /api/users`, which returns a paginated user list for `ADMIN`. Source context: `backend/SPEC.md`, “Authentication and users.”

Expected ticket guidance: name an `ADMIN` allowed caller and a non-admin denied caller, such as a `PILOT`, so the test exercises the role rule rather than an unspecified authenticated user. The new template bullet requires allowed and denied callers that exercise applicable role rules.

Result: satisfied.

## Conditional scope

The new instruction applies to API authorization behavior affected by a ticket and explicitly limits test cases to that behavior. It does not require these identities for unrelated changes or prescribe authorization policy.

Result: satisfied.
