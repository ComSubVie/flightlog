# Split-Role Hex Token Dark Override

A hex-named CSS custom property that serves two semantic roles cannot give both roles different dark-theme values, and a light-preservation invariant keyed on `--c-<hex>` names does not cover a new semantic token.

## What Happened

In FlightLog Feature-T60 run `Feature-T60-20261231-1717`, Evaluator pass 1 finding F1 (`harness/runs/Feature-T60-20261231-1717/evaluation-1.md`) found that `.status-chip.status-neutral` in [style.css](../frontend/src/style.css:609) used `var(--c-edf0ec)` for its background, and the dark block mapped `--c-edf0ec` to `#35473c` (the table-row and activity divider border value), so the neutral status-chip background rendered `#35473c` instead of the ticket-required exact dark value `#27332c`. One light color had served two semantic roles: the divider border and the neutral chip background. Pass 2 commit `23c14097754899ee5aec605768096ebc7fa0eb89` added the semantic token `--status-neutral-background` with light value `#edf0ec` ([style.css](../frontend/src/style.css:25)) and dark value `#27332c` ([style.css](../frontend/src/style.css:277)), switched `.status-chip.status-neutral` to it, and kept `--c-edf0ec` at `#35473c` for borders and dividers ([style.css](../frontend/src/style.css:462)). Evaluator pass 2 verified the fix in `harness/runs/Feature-T60-20261231-1717/evaluation-2.md`.

Evaluator pass 2 also observed that a light-theme preservation invariant based on `--c-<hex>` token names (the token name equals its light hex) does not cover a new non-hex semantic token such as `--status-neutral-background`, so its light value `#edf0ec` had to be checked directly against the token it replaced. The source-level test `theme neutral status-chip token` -> `uses the exact required dark neutral values while preserving the light background` in [theme.test.ts](../frontend/src/theme.test.ts:126) asserts both exact values and the unchanged divider token; `harness/runs/Feature-T60-20261231-1717/check-6/07-frontend-test.log` exited 0.

## Takeaway

When one light color is reused for two semantic roles, give each role its own semantic custom property with explicit light and dark values instead of keying both on the shared `--c-<hex>` token; a single dark override cannot produce two dark values. Keep the original hex-named token for the role that owns it and verify its dark value stays unchanged. When a theme implementation's light-preservation check is derived from `--c-<hex>` names, extend it for each new non-hex semantic token and assert its light value directly against the value it replaces. See [check-new-text-contrast-against-surface.md](check-new-text-contrast-against-surface.md) for contrast pairs and [exact-theme-core-value-source-assertion.md](exact-theme-core-value-source-assertion.md) for the exact-value assertion rule.

## History

- 2026-12-31 (FlightLog/Feature-T60, run `Feature-T60-20261231-1717`, Evaluator pass 1 finding F1, Implementor pass 2 candidate, Evaluator pass 2 candidate and verification, Orchestrator persistence): initial.
