# Check new text contrast against its surface

New text colors need a contrast check against their actual background, even when they resemble existing colors.

## What Happened

In Feature-T24 run `Feature-T24-20261212-193244`, the Evaluator found that a new sidebar label used `#7c8d80` on `#24352d`, with a 3.69:1 contrast ratio. The small text did not meet the 4.5:1 WCAG AA threshold. The revision in `frontend/src/layouts/AppLayout.vue` reused `#9aab9e` on the same background, giving 5.36:1; `frontend/src/layouts/AppLayout.test.ts` checks that the label and value share that color.

In FlightLog Feature-T58 run `Feature-T58-20261230-1848`, Evaluator pass 1 finding F1 (`harness/runs/Feature-T58-20261230-1848/evaluation-1.md`) found that `.search-result-context` in [SearchView.vue:191](../frontend/src/features/search/SearchView.vue) used `#7d8980` at 11 px inside a white result card (`background: #fff`). Every existing `#7d8980` use was on the paper background `#f5f6f2` (for example [style.css:85](../frontend/src/style.css)), so this was a new text/background color pair at about 3.64:1 even though the color value already existed in the palette. Pass 2 commit `157211b13994442eb242250a8ac697a3ccd0c79d` changed the context color to `#8b978d`, matching the existing white-card pair `.detail-cell span` ([style.css:156-157](../frontend/src/style.css)) and `.statistics-cell span` ([ResourceStatisticsSection.vue:302](../frontend/src/features/resources/ResourceStatisticsSection.vue)). Evaluator pass 2 verified the rendered pair in `harness/runs/Feature-T58-20261230-1848/evidence/evaluator-2/global-search-desktop-1280x900.png` and the passing check in `harness/runs/Feature-T58-20261230-1848/evaluation-2.md`. This was a source observation, not a run failure.

## Takeaway

Check the contrast of new text against the surface where it renders. Do not infer sufficient contrast from nearby styling or existing muted colors. Reusing an existing palette color on a different surface creates a new text/background color pair, so find an existing pair for the rendered surface (such as a white card) and reuse both values; a color value that already exists on another background is not an existing pair.

## History

- 2026-12-12 (Feature-T24, run `Feature-T24-20261212-193244`, Evaluator pass 1): initial addition.
- 2026-12-30 (FlightLog/Feature-T58, run `Feature-T58-20261230-1848`, Evaluator pass 1 finding F1, Implementor pass 2 fix verified by Evaluator pass 2, Orchestrator persistence): added the pair-not-value check for reused palette colors on a new surface.
