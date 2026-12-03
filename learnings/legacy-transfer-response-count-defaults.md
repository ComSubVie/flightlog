# Legacy Transfer Response Count Defaults

Client summaries should tolerate collection counts omitted by older transfer responses while preserving explicit counts from newer responses.

## What Happened

In FlightLog Feature-T13 run `Feature-T13-20261118-1620`, the Implementor and Evaluators 1–4 verified that `DataTransferView.vue` defaults missing collection counts to zero. `DataTransferView.test.ts`'s “moves focus to the authoritative summary after a successful merge” case supplies the six legacy counts only and asserts that the missing `charges` count renders as zero.

## Takeaway

When a transfer response adds per-collection counts, normalize absent legacy counts at the UI boundary and preserve every explicit count. Test the older response shape through the rendered summary instead of requiring a server-side legacy response change.

## History

- 2026-11-18 (FlightLog/Feature-T13, run `Feature-T13-20261118-1620`, Implementor and Evaluators 1–4): initial.
