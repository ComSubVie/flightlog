# Accept Negotiation Contract Tests

Custom response negotiation needs tests for authorization precedence and media-range parameters as well as type, subtype, and quality.

## What Happened

In FlightLog Feature-T11 run `Feature-T11-20261117-1702`, Evaluator 3 demonstrated that an unacceptable `Accept` could preempt service authorization and change a non-admin `403` into `406`. After a revision, Evaluator 4's synthetic public-endpoint probe showed that `BackupAcceptNegotiator` ignored an unmatched `profile` parameter and returned parameter-free JSON even when the matching JSON range had quality zero. The remaining parameter defect left the ticket unaccepted.

## Takeaway

Test missing and invalid credentials, authorized and unauthorized roles, and acceptable and unacceptable media ranges through the actual endpoint. For custom negotiation, verify that parameters and specificity match the emitted representation and cannot incorrectly override a matching zero-quality range; do not infer full negotiation compliance from a status-only matrix.

## History

- 2026-11-17 (FlightLog/Feature-T11, run `Feature-T11-20261117-1702`, Evaluators 3 and 4): initial.
