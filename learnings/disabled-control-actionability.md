# Disabled Control Geometry Is Not Actionability

Visible geometry does not establish that a disabled dependent control is reachable or actionable.

## What Happened

In FlightLog Bug-T10 run `Bug-T10-20261130-1543`, Evaluator pass 2 found that the flight connection-mode control was measured while disabled because its battery prerequisites were absent. Implementor pass 3 added two uniquely selected synthetic batteries and assertions for enabledness and browser keyboard reachability in `frontend/tools/browser-check.mjs:7755-7757, 7800-7803`; Evaluator pass 3 independently verified the dependent-control journey and its rendered geometry.

## Takeaway

Before counting a control's bounds or hit-test as actionable coverage, establish its prerequisites, verify the expected option is uniquely available and the control is enabled, then exercise actual keyboard focus. A layout box alone does not prove availability.

## History

- 2026-12-01 (FlightLog/Bug-T10, run `Bug-T10-20261130-1543`, discovered by Evaluator pass 2, implemented by Implementor pass 3, independently verified by Evaluator pass 3): initial.
