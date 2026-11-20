# Teleported Map Picker Mobile Layout

A nested fixed map picker can be clipped by transformed modal ancestors, so portal it and verify controls at narrow viewports.

## What Happened

In FlightLog Feature-T9 run `Feature-T9-20261120-1359`, Implementor pass 1 and Evaluator 1 verified that `ResourceEditor.vue` teleports the nested picker to `body`; the fresh Chrome journey at 390×844 CSS pixels and DPR 3 showed usable controls without a document-wide scroll lock. Evaluator 3 reconfirmed the mobile behavior in `frontend/tools/browser-check.mjs` and `evidence/evaluator-pass3-chrome/feature-t9-picker-mobile-controls-390x844.png`. Touch input was synthetic, not a physical-device observation.

## Takeaway

Portal nested fixed map dialogs outside transformed modal ancestors, then verify control visibility and scroll behavior at narrow viewports. This layout check does not establish physical touchscreen behavior.

## History

- 2026-11-20 (FlightLog/Feature-T9, run `Feature-T9-20261120-1359`, discovered by Implementor pass 1 and independently verified by Evaluators 1 and 3): initial.
