# Backup Snapshot Test Evidence

Backup regressions must prove the serialized producer-to-consumer boundary, complete snapshot preservation and idempotence, and explicit JSON node types, not merely absence of late writes or a limiter's internals.

## What Happened

In FlightLog Feature-T11 run `Feature-T11-20261117-1702`, independent evaluation identified that a concurrent snapshot test checking only absent late writes could accept an empty success, and a stream-only limit test did not establish the full JSON boundary. `BackupSnapshotConcurrencyTest` was strengthened to assert the pre-write baseline and associations; Evaluator 4 observed its successful `200` branch. `BackupJsonSerializerTest` also exercises an actual complete document at the exact limit and the next byte. The ticket remained unaccepted for a separate negotiation defect.

The same Feature-T11 evaluation found that coercive JSON value assertions can conceal malformed types, especially in nonempty nested records. `BackupExportApiTest#assertCompleteInventory` and `assertRecordTypes` check types across populated records, while `BackupJsonSerializerTest#assemblesAndSerializesAProvidedRetainedTargetUsingItsStableKey` asserts that `historicalTargets[].removed` is a boolean before checking its value.

In FlightLog Feature-T13 run `Feature-T13-20261118-1620`, Evaluator 4 verified `BackupMergeProducerConsumerRoundtripTest#publicExportRoundTripsEveryCollectionIntoAnIsolatedDestinationAndIsIdempotent`: it uploads the public export response body to a distinct H2 destination, compares all source records and each full destination-only record after the first merge, and accounts separately for the locally generated merge audit. The test then verifies a no-op reimport. Its earlier inventory union and second-import equality alone did not prove that destination-only fields and relationships survived the first merge. The same test preserves the exact exporter response bytes; a separately observed count difference from reconstructed JSON was not isolated and is not asserted as a cause.

In FlightLog Bug-T12 run `Bug-T12-20261206-1601`, Evaluator 1 found that Spring Test 7.0.8 can unwrap a singleton JSON array before a MockMvc `JsonPathExpectationsHelper.value(...)` comparison. `FlightLogApiIntegrationTest#duplicateUsernameRegistrationReturnsConflictApiError` and `#wrongPasswordLoginReturnsUnauthorizedApiError` now check number or string node types before checking their values.

## Takeaway

For a successful concurrent snapshot, assert all expected pre-write records and relationships in addition to excluding post-read writes; separately verify explicit failure without a partial payload. For a byte limit on serialized output, exercise the complete valid output at the boundary, the next byte, and the public error response. Validate JSON node types on populated and nonempty nested records before coercive value reads; empty arrays or `asBoolean()`-style conversions do not establish the type contract.

For a backup merge round-trip, obtain the exact response body from the public exporter and send it to a separate isolated destination. Compare all source records plus every pre-import destination-only record's complete fields and relationships after the first merge; typed-key unions and a later no-op reimport do not prove absent destination-state preservation. Count locally generated merge-audit evidence separately from imported source history.

When a MockMvc test compares a JSON status or text field, assert the node type first. A scalar value assertion can pass if Spring unwraps a singleton JSON array before the comparison.

## History

- 2026-11-17 (FlightLog/Feature-T11, run `Feature-T11-20261117-1702`, Evaluators 1, 3 and 4): initial.
- 2026-11-18 (FlightLog/Feature-T11, run `Feature-T11-20261118-1221`, Orchestrator persistence of the Evaluator-verified finding from run `Feature-T11-20261117-1702`): added populated and nested JSON node-type guidance.
- 2026-11-18 (FlightLog/Feature-T13, run `Feature-T13-20261118-1620`, Evaluator 4): added isolated producer-consumer, full destination-only preservation, and separate local-audit evidence guidance.
- 2026-12-06 (FlightLog/Bug-T12, run `Bug-T12-20261206-1601`, Evaluators 1 and 2): added MockMvc singleton-array scalar-type guidance.
