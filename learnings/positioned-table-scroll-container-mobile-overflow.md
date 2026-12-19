# Positioned Table Scroll Containers Prevent Mobile Document Overflow

An absolutely positioned `.sr-only` label inside a wide horizontal-scroll table can increase `document.documentElement.scrollWidth` beyond the viewport unless the scroll container establishes a positioned containing block.

## What Happened

In FlightLog Feature-T36 run `Feature-T36-20261219-2226`, the 390x844 battery register browser check reported `documentElement.scrollWidth` 592 against `innerWidth` 390 after the register added a `CAPACITY` column. The `Open record` header contains a Tailwind `.sr-only` (`position: absolute`) span whose static position extended past the scroll container. Adding `position: relative` to the battery table scroll container (`battery-register-scroll` in `ResourceListView.vue`) clipped the absolute label to the scroll container, and the mobile check passed at the same viewport. The Implementor candidate was verified by the Evaluator pass in `harness/runs/Feature-T36-20261219-2226/evaluation-1.md`; the retained screenshot `harness/runs/Feature-T36-20261219-2226/evidence/battery-register-mobile-390x844.png` shows the search controls and structured health cell without page-level horizontal overflow.

## Takeaway

When a mobile table scrolls horizontally inside its page layout, give its scroll container `position: relative` if it contains absolutely positioned accessibility text such as Tailwind `sr-only`, and assert `document.documentElement.scrollWidth` rather than only visible clipping or child geometry.

## History

- 2026-12-19 (FlightLog/Feature-T36, run `Feature-T36-20261219-2226`, Implementor candidate verified by Evaluator pass 1): initial.
