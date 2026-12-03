# Browser Dot Segment Normalization

Browser URL resolution treats percent-encoded dot segments as navigation rather than ordinary path-segment data.

## What Happened

In FlightLog Feature-T20 runs `Feature-T20-20261123-2020` and `Feature-T20-20261123-2154`, Evaluator 1 reproduced URL resolution of `%2E` and `%2E%2E` with Node, and the subsequent Implementor observed resolved Chrome anchors leaving the intended airfield path. The earlier implementation is retained in commit `8a769a90f8adc9196b179f1b77eecd2161c03af4`; the owner subsequently excluded those inputs.

## Takeaway

When identifiers can be path segments, test resolved browser `href` and `pathname`, not only the raw attribute. Do not infer server decoding behavior or assume double encoding is safe; apply the actual product input policy.

## History

- 2026-11-24 (FlightLog/Feature-T20, runs `Feature-T20-20261123-2020` and `Feature-T20-20261123-2154`, Evaluator 1 and Implementor): initial.
