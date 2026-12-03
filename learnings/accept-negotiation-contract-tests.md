# Accept Negotiation Contract Tests

Custom response negotiation needs tests for authorization precedence, media-range parameters, and status/body contracts bound to their triggers.

## What Happened

In FlightLog Feature-T11 run `Feature-T11-20261117-1702`, Evaluator 3 demonstrated that an unacceptable `Accept` could preempt service authorization and change a non-admin `403` into `406`. After a revision, Evaluator 4's synthetic public-endpoint probe showed that `BackupAcceptNegotiator` ignored an unmatched `profile` parameter and returned parameter-free JSON even when the matching JSON range had quality zero. The remaining parameter defect left the ticket unaccepted.

The same Feature-T11 run also established that matching route status sets is insufficient if documented response details diverge from their triggers. `BackupExportApiTest#exportsCompleteSnapshotAndEnforcesLiteralAcceptMatrixAndSecurityPrecedence` compares independent test-owned triggers with documented statuses and checks each response's description, body presence, media type, and schema; `BackupExportOpenApiCustomizer` supplies endpoint-specific response metadata.

## Takeaway

Test missing and invalid credentials, authorized and unauthorized roles, and acceptable and unacceptable media ranges through the actual endpoint. For custom negotiation, verify that parameters and specificity match the emitted representation and cannot incorrectly override a matching zero-quality range. Independently bind every documented status to its trigger, response description, media/schema, and actual body; status-set equality alone does not establish a correct response contract.

## History

- 2026-11-17 (FlightLog/Feature-T11, run `Feature-T11-20261117-1702`, Evaluators 3 and 4): initial.
- 2026-11-18 (FlightLog/Feature-T11, run `Feature-T11-20261118-1221`, Orchestrator persistence of the Evaluator-verified finding from run `Feature-T11-20261117-1702`): added trigger-to-response contract guidance.
