# Volar Mapped Diagnostic Offsets

Declaration-resolved diagnostics in Vue virtual snapshots need the source-length prefix for Volar to map offsets.

## What Happened

In FlightLog Bug-T15 run `Bug-T15-20261205-2103`, the Implementor and Evaluator used a synthetic deprecated Vue call for a declaration-resolved diagnostic check. Raw TypeScript returned TS6385 and TS6387, but Volar mapped no suggestions until the virtual snapshot added the source-length prefix. The locked Volar packages are `@volar/typescript` 2.4.28 and `@vue/language-core` 3.3.11 in `frontend/package-lock.json`; the snapshot padding and offset mapping are in `frontend/node_modules/@volar/typescript/lib/node/decorateLanguageServiceHost.js` and `transform.js`.

## Takeaway

For a Vue declaration-resolved diagnostic probe, mirror Volar's padded virtual snapshot and mapping offset rather than comparing raw offsets directly. Keep the synthetic control bounded and report actual mapped diagnostics, including unavailable mapped suggestions separately.

## History

- 2026-12-05 (FlightLog/Bug-T15, run `Bug-T15-20261205-2103`, Implementor candidate, Evaluator 1 verification): initial.
