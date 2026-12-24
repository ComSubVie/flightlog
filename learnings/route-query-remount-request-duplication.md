# Route-Query Remounts Duplicate Loads

A layout that keys route components by `route.fullPath` remounts a filter view on every query change, reloading on-mount data and making request count depend on timing.

## What Happened

In FlightLog Feature-T45 continuation run `Feature-T45-20261224-2133`, `StatisticsView.vue` calls `router.replace({ query })` on Apply and Reset while `AppLayout.vue` rendered `<component :is="Component" :key="route.fullPath" />`. Each changed-query action remounted `StatisticsView`, so `onMounted` loaded the four reference lists again and often sent a second `GET /api/flight-statistics`. Pass 2 commit `29ba2db05b8b9570c513a2270b2d48b0f196bcea` suppressed the route watcher duplicate and shared the in-flight request; Evaluator pass 2 then proved with a real-router probe that reference lists still reloaded on every Apply and Reset and that one Apply sent two statistics requests when the first response settled before the remount (`harness/runs/Feature-T45-20261224-2133/evidence/evaluator2-remount-reference-probe.log`, `.json`, and `-timing.json`, exit 0). Pass 3 commit `ff39da65a952070391a21d15bf773117d84d23eb` keyed only the statistics route by `route.path`, kept `route.fullPath` remounts for other routes, and drove the single statistics load from the route query (direct load only when the applied query matches the route). Component tests had missed the duplication because the mocked `router.replace` spy never updated `route.query`; new tests use a real memory router or an updating route query plus a keyed `AppLayout`, and `browser-check.mjs` asserts one statistics request and zero reference-list requests after Apply, Enter, and Reset (`cmd3-browser-check.log`, exit 0; `evaluator3-browser-check.log`, exit 0).

## Takeaway

For a view whose filters live in the route query, key its route by a stable path or avoid remounting, and make the route query the single data-load trigger instead of depending on in-flight deduplication. Test route-driven loads with a router whose `replace` updates the reactive route, and assert exact observed request counts in the browser instead of a quiet window.

## History

- 2026-12-24 (FlightLog/Feature-T45, run `Feature-T45-20261224-2133`, Implementor passes 2 and 3 and Evaluator passes 1, 2, and 3 candidates merged and verified, persisted by Orchestrator closeout): initial.
