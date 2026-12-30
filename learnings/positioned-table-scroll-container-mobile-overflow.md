# Positioned Table Scroll Containers Prevent Mobile Document Overflow

An absolutely positioned `.sr-only` label inside a wide horizontal-scroll table can increase `document.documentElement.scrollWidth` beyond the viewport unless the scroll container establishes a positioned containing block.

## What Happened

In FlightLog Feature-T36 run `Feature-T36-20261219-2226`, the 390x844 battery register browser check reported `documentElement.scrollWidth` 592 against `innerWidth` 390 after the register added a `CAPACITY` column. The `Open record` header contains a Tailwind `.sr-only` (`position: absolute`) span whose static position extended past the scroll container. Adding `position: relative` to the battery table scroll container (`battery-register-scroll` in `ResourceListView.vue`) clipped the absolute label to the scroll container, and the mobile check passed at the same viewport. The Implementor candidate was verified by the Evaluator pass in `harness/runs/Feature-T36-20261219-2226/evaluation-1.md`; the retained screenshot `harness/runs/Feature-T36-20261219-2226/evidence/battery-register-mobile-390x844.png` shows the search controls and structured health cell without page-level horizontal overflow.

In FlightLog Feature-T48 run `Feature-T48-20261227-1421`, the pilots register at `/pilots?page=3` at 390x844 reported `document 544, body 544, innerWidth 390`. The pilots `.table-scroll` had no positioned containing block, unlike the battery and model scroll containers that already had `position: relative` in `frontend/src/features/resources/ResourceListView.vue:1095-1096`. The ticket allowed changes only in the shared `frontend/src/components/PaginationBar.vue` and forbade changes to callers and `frontend/src/style.css`, so the shared pager added `:global(.table-scroll:has(~ .pager)) { position: relative; }` in its scoped style block. This limits the containing block to `.table-scroll` elements with a following `.pager` sibling. The failure is retained in `harness/runs/Feature-T48-20261227-1421/check-1/01-profile-1.log` (exit 1); the fix passed in `harness/runs/Feature-T48-20261227-1421/check-2/01-profile-1.log` and `check-3/01-profile-1.log` (both exit 0), verified by Evaluator pass 1 in `harness/runs/Feature-T48-20261227-1421/evaluation-1.md`.

## Takeaway

When a mobile table scrolls horizontally inside its page layout, give its scroll container `position: relative` if it contains absolutely positioned accessibility text such as Tailwind `sr-only`, and assert `document.documentElement.scrollWidth` rather than only visible clipping or child geometry. When the scroll container is in a caller outside the allowed change scope and only a shared pagination component may change, a context selector inside the shared component's scoped style such as `:global(.table-scroll:has(~ .pager)) { position: relative; }` applies the containing-block fix only to paginated surfaces; check in the source which `.table-scroll` elements exist and that each is paginated before relying on it.

## History

- 2026-12-19 (FlightLog/Feature-T36, run `Feature-T36-20261219-2226`, Implementor candidate verified by Evaluator pass 1): initial.
- 2026-12-27 (FlightLog/Feature-T48, run `Feature-T48-20261227-1421`, Implementor candidate verified by Evaluator pass 1): added the shared pagination-component context-selector form for callers outside the change scope.
