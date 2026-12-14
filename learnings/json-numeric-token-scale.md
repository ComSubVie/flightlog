# JSON Numeric Token Scale

Parsing JSON numbers into JavaScript `Number` can erase decimal scale required by a different runtime's validation contract.

## What Happened

In FlightLog Dev-T9 run `Dev-T9-20261121-1925`, Evaluator 2 demonstrated that a synthetic JSON decimal with a trailing-zero third fractional digit was normalized before the guide projector could enforce the Java seed validator's `BigDecimal` scale rule. The revised parser in `frontend/tools/browser-check.mjs` retains number lexemes, and raw-file regressions in `frontend/tools/user-guide.node-test.mjs` cover scale and integer-range failures.

In FlightLog Feature-T23 run `Feature-T23-20261214-0820`, Evaluator 1 found that Python wrote `NaN` into a Merge file. Evaluator 4 confirmed strict JSON output after the revision. The same evaluator found that a long valid port raised `ValueError` when the Python integer-string digit limit was lowered.

## Takeaway

When validating cross-runtime JSON contracts sensitive to decimal token scale, preserve and validate the raw numeric representation before conversion. Include trailing-zero, exponent, range, valid-control, and sanitized-error cases appropriate to the authoritative contract.

Reject non-finite numbers when producing strict JSON. A format length limit does not guarantee that Python `int()` can parse a digit string. For a bounded decimal comparison, remove leading zeros and compare lengths and digits.

## History

- 2026-11-21 (FlightLog/Dev-T9, run `Dev-T9-20261121-1925`, Evaluator and Implementor): initial.
- 2026-12-14 (FlightLog/Feature-T23, run `Feature-T23-20261214-0820`, Evaluators 1 and 4): added strict JSON and Python integer-limit evidence.
