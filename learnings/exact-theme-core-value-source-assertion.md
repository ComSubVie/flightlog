# Exact Theme Core Value Source Assertion

A ticket that requires exact dark-theme core values needs a source-level exact-value assertion, not only contrast-ratio sampling.

## What Happened

In FlightLog Feature-T60 run `Feature-T60-20261231-1717`, Evaluator pass 1 own candidate in `harness/runs/Feature-T60-20261231-1717/evaluation-1.md` found (as finding F1) that the `preferences-admin` scenario's real-browser contrast samples and light-theme baselines all passed while the neutral status-chip background was `#35473c` instead of the ticket-required `#27332c`. The substitute color still met the contrast targets (6.01:1 on the neutral text `#c2ccc4`, versus 7.97:1 for the required pair), so a contrast-ratio check could not detect the wrong value. Implementor pass 2 commit `23c14097754899ee5aec605768096ebc7fa0eb89` added the source-level test `theme neutral status-chip token` -> `uses the exact required dark neutral values while preserving the light background` in [theme.test.ts](../frontend/src/theme.test.ts:126), which asserts the exact dark `#27332c`, the light `#edf0ec`, the dark neutral text `#c2ccc4`, the dark `--c-edf0ec` `#35473c`, and the table-row divider rule. `harness/runs/Feature-T60-20261231-1717/check-6/07-frontend-test.log` exited 0, and Evaluator pass 2 verified the value match in `harness/runs/Feature-T60-20261231-1717/evaluation-2.md`.

## Takeaway

When a ticket names exact theme hex values for a surface, text, or chip, assert each required value in a durable source-level test in addition to real-browser contrast-ratio checks. A representative contrast sample can pass with a different color that still satisfies the ratio, so contrast sampling does not prove the exact required value. Keep the contrast check for rendered-surface coverage and the source-level check for exact value matching.

## History

- 2026-12-31 (FlightLog/Feature-T60, run `Feature-T60-20261231-1717`, Evaluator pass 1 own candidate, implementor pass 2 fix verified by Evaluator pass 2, Orchestrator persistence): initial.
