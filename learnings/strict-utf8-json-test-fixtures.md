# Strict UTF-8 JSON Test Fixtures

To test strict UTF-8 decoding, place an invalid byte inside a JSON string that is otherwise well formed.

## What Happened

In FlightLog Bug-T16 run `Bug-T16-20261213-224522`, Evaluator 1 removed `fatal: true` from the decoder in `frontend/tools/browser-check.mjs`. The invalid-byte case in `frontend/tools/browser-check.lifecycle.mjs` still passed because its bytes also failed JSON parsing. Evaluator 1 repeated the probe in run `Bug-T16-20261214-0814` and verified that an invalid byte inside a JSON string exercises the strict decoder.

## Takeaway

Use bytes that form valid JSON except for the invalid UTF-8 sequence. Check that the decoder reports the error, not only that the full parsing operation fails.

## History

- 2026-12-14 (FlightLog/Bug-T16, runs `Bug-T16-20261213-224522` and `Bug-T16-20261214-0814`, Evaluator 1): initial.
