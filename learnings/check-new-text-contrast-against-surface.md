# Check new text contrast against its surface

New text colors need a contrast check against their actual background, even when they resemble existing colors.

## What Happened

In Feature-T24 run `Feature-T24-20261212-193244`, the Evaluator found that a new sidebar label used `#7c8d80` on `#24352d`, with a 3.69:1 contrast ratio. The small text did not meet the 4.5:1 WCAG AA threshold. The revision in `frontend/src/layouts/AppLayout.vue` reused `#9aab9e` on the same background, giving 5.36:1; `frontend/src/layouts/AppLayout.test.ts` checks that the label and value share that color.

## Takeaway

Check the contrast of new text against the surface where it renders. Do not infer sufficient contrast from nearby styling or existing muted colors.

## History

- 2026-12-12 (Feature-T24, run `Feature-T24-20261212-193244`, Evaluator pass 1): initial addition.
