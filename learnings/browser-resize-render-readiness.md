# Browser Resize Render Readiness

Emulated viewport or DPR changes can precede the rendered geometry observed by a browser assertion.

## What Happened

In FlightLog Feature-T9 run `Feature-T9-20261120-1359`, the immediate geometry after an emulated resize remained stale in `evidence/revision-2-resize-fix/feature-t9-airfield-map-browser.json`; the bounded geometry check passed in `evidence/revision-2-frame/feature-t9-airfield-map-browser.json` after bringing Chrome forward and awaiting an animation frame. The current sequence in `frontend/tools/browser-check.mjs` passed the DPR 1/2/3 checks in the fresh Evaluator journey. The evidence supports the combined readiness sequence, not either step's independent causal effect.

## Takeaway

After emulating viewport or device-scale changes, distinguish the requested metrics from rendered layout readiness before measuring CSS geometry. Bring the page forward and wait for a rendered frame where needed; do not infer which readiness step caused a pass unless tested separately.

## History

- 2026-11-20 (FlightLog/Feature-T9, run `Feature-T9-20261120-1359`, discovered by Implementor pass 2 and independently verified with the causal limit by Evaluators 2 and 3): initial.
