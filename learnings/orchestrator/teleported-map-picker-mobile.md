# Teleported Map Picker Mobile Layout

A nested fixed map picker can be clipped by transformed modal ancestors; portal it and verify controls at narrow and short viewports without changing other maps.

## What Happened

In FlightLog Feature-T9 run `Feature-T9-20261120-1359`, Implementor pass 1 and Evaluator 1 verified that `ResourceEditor.vue` teleports the nested picker to `body`; the fresh Chrome journey at 390×844 CSS pixels and DPR 3 showed usable controls without a document-wide scroll lock. Evaluator 3 reconfirmed the mobile behavior in `frontend/tools/browser-check.mjs` and `evidence/evaluator-pass3-chrome/feature-t9-picker-mobile-controls-390x844.png`. Touch input was synthetic, not a physical-device observation.

In FlightLog Bug-T10 run `Bug-T10-20261130-1543`, Evaluator 2 found that a short-height rule on the shared map viewport also changed overview and detail maps. Implementor pass 3 scoped the rule to `.map-viewport-picker` in `frontend/src/features/resources/AirfieldMap.vue:310-311`; Evaluator 3 verified the picker at 640×360 while overview and detail maps retained their 300px baseline sizing, with rendered visibility and hit-testing in `harness/runs/Bug-T10-20261130-1543/evaluation-3.md`.

## Takeaway

Portal nested fixed map dialogs outside transformed modal ancestors, then verify control visibility and scroll behavior at narrow and short viewports. Test height independently of width and scope short-height rules to the picker so shared map sizing remains unchanged. This layout check does not establish physical touchscreen behavior.

## History

- 2026-11-20 (FlightLog/Feature-T9, run `Feature-T9-20261120-1359`, discovered by Implementor pass 1 and independently verified by Evaluators 1 and 3): initial.
- 2026-12-01 (FlightLog/Bug-T10, run `Bug-T10-20261130-1543`, Evaluator 2 finding, Implementor pass 3 correction, independently verified by Evaluator 3): added short-height and shared-map regression guidance.
