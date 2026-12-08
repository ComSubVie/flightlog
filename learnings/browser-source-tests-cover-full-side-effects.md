# Browser Source Tests Cover Full Side Effects

A source-text test can miss a regression when its extracted block ends before the behavior under test.

## What Happened

In FlightLog Dev-T24 run `Dev-T24-20261208-1717`, a Node test extracted the keyboard-revoke block only through its input-state assertion. A later completion wait sat outside that boundary, and a single-line expression did not match a multiline predicate. Evaluation 3 identified both gaps. Pass 4 extended the extracted block through the correlated DELETE response, required status, and rendered-row removal, and added a multiline negative control. Evaluator 4 verified that the control rejects both a `complete` event wait and a `Network.loadingFinished` wait.

## Takeaway

When a source-text test protects an asynchronous flow, make its extraction boundary include the side effect and completion behavior the test is meant to guard. Make negative assertions handle multiline source, and include a control that proves the forbidden pattern is detected. Prefer runtime behavior tests when they are practical; a source-text test only checks the text inside its extracted boundary.

## History

- 2026-12-08 (FlightLog/Dev-T24, run `Dev-T24-20261208-1717`, Evaluator 3 and Implementor 4): initial; the earlier test boundary and multiline assertion gap were found, corrected, and independently verified.
