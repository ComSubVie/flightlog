# CDP Parsed Response Readiness

A published browser response event does not imply asynchronous response-body parsing has completed.

## What Happened

In FlightLog Feature-T7, run `Feature-T7-20261116-0915`, the Implementor identified that [browser-check.mjs](../../frontend/tools/browser-check.mjs) records a `Network.responseReceived` event before its asynchronous `Network.getResponseBody` work populates the parsed response summary. Scenario assertions therefore wait boundedly for the required parsed fields. The Evaluators independently verified that source ordering and the successful configured Chrome journeys; the final disposition is in [evaluation 3](../../harness/archive/runs/Feature-T7-20261116-0915/evaluation-3.md).

## Takeaway

Distinguish response-event readiness from parsed-body readiness in CDP automation. Wait for the specific parsed summary needed by an assertion with a bounded condition, rather than an arbitrary delay or an assumption that observing the event makes its body available. This finding does not establish ordering between paused Fetch requests and later Network events; that separate empirical claim lacked an event-order trace.

## History

- 2026-11-16 (FlightLog/Feature-T7, run `Feature-T7-20261116-0915`, discovered by Implementor passes 1/2, independently verified by Evaluators 1-3): initial.
