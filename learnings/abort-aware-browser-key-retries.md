# Abort-Aware Browser Key Retries

A browser automation fallback key must not run when its preceding wait was cancelled or failed for another reason.

## What Happened

In FlightLog Dev-T24 run `Dev-T24-20261208-1717`, the revoke journey first pressed Enter and then used a bounded click poll before falling back to Space. Evaluation 3 found that a broad catch treated aborts and other polling errors like a timeout, so cancellation could still send a second, mutating key. Pass 4 catches only the poll's own timeout, propagates aborts and other errors, then rechecks cancellation and the click before sending Space. The Node tests cover abort during polling and at the timeout boundary, a browser error, a late click, and a real timeout fallback. Evaluator 4 verified the normal browser journey and those simulated cases. The tests do not establish atomic exactly-once activation, and the earlier duplicate DELETE cause was not proven.

## Takeaway

For browser key fallbacks that can trigger mutations, retry only after an explicit timeout. Propagate cancellation and unrelated errors. Before sending the fallback key, check that the operation was not cancelled and that the expected click did not arrive during the final poll delay. Correlate the intended request with its response and the rendered result. Test aborts, errors, late events, and the actual timeout branch; do not claim exactly-once behavior from these checks alone.

## History

- 2026-12-08 (FlightLog/Dev-T24, run `Dev-T24-20261208-1717`, Evaluator 2): initial observable-polling candidate after a fixed-delay keyboard fallback failed in the slower container.
- 2026-12-08 (FlightLog/Dev-T24, run `Dev-T24-20261208-1717`, Evaluators 3–4 and Implementor 4): added the verified cancellation, error, and late-click constraints and their regression tests.
