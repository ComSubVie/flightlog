# Battery Detail Loads Two Page-0 Charge Reads

A battery detail load reads server-paginated charge history and complete chart history as separate `charges(id, page)` calls, so mocks and call counts must be page-aware.

## What Happened

In FlightLog Feature-T38 run `Feature-T38-20261220-1023`, [ResourceDetailView.vue](../frontend/src/features/resources/ResourceDetailView.vue) `load()` calls both the server-paginated `loadCharges` and the all-pages `loadBatteryHealthCharges`, and both read the existing `charges(id, page)` operation starting at page 0. Implementor pass 1 and Evaluator pass 1 verified the resulting test changes: [batteryVisit.test.ts](../frontend/src/features/resources/batteryVisit.test.ts) keys `charges` mocks on requested ID and page and asserts multi-page chart loading, and [modelTypeAndImage.test.ts](../frontend/src/features/resources/modelTypeAndImage.test.ts) now expects `mocks.charges` to be called 4 times on a detail load and last with `(12, 0)` for the complete chart read. `modelPilotSharing.test.ts` needed no mock change because its empty-page mock serves both reads.

## Takeaway

When a battery detail page reads both the paged charge list and the complete chart charge history through the same `charges` client call, key test mocks and assertions on the requested battery ID and page instead of sequential `mockResolvedValueOnce` order, and count the extra page-0 read in refresh and call-count expectations. Do not change the server pagination or add a page-size parameter for the charts.

## History

- 2026-12-20 (FlightLog/Feature-T38, run `Feature-T38-20261220-1023`, Implementor pass 1 candidate verified by Evaluator pass 1): initial.
