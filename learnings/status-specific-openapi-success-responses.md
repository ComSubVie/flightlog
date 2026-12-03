# Status-Specific OpenAPI Success Responses

Use status-accurate response declarations for operations whose successful HTTP status is not 200, and verify runtime and generated contracts together.

## What Happened

In FlightLog Feature-T22 run `Feature-T22-20261124-1620`, Evaluator 1 found that the share-delete controller returned 204 while a generic `@SuccessfulResponse` declaration generated 200. Implementor pass 2 introduced `NoContentResponse`; Evaluator 4 verified the runtime 204, generated OpenAPI response and error schemas, and contract assertions. This learning records that route-specific contract pattern only; it does not imply acceptance of the entire ticket.

## Takeaway

For a no-content or otherwise non-200 success, use a status-specific response annotation that preserves the applicable error schemas. Test the actual HTTP status and inspect the combined generated OpenAPI and client contract so runtime and documentation cannot silently disagree.

## History

- 2026-11-24 (FlightLog/Feature-T22, run `Feature-T22-20261124-1620`, Evaluator 1 finding, Implementor pass 2, Evaluator 4 verification): initial.
