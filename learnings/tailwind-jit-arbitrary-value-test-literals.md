# Tailwind JIT arbitrary-value test literals

Tailwind JIT can retain a CSS rule for an arbitrary-value class string found in tests, even when the application template never applies that class.

## What Happened

Feature-T24 in run `Feature-T24-20261212-193244` added a contrast regression test that checked an element did not contain `text-[#7c8d80]`. A fresh frontend build generated a CSS rule for `text-[#7c8d80]` because Tailwind scanned the test source. The rule was not present in the application JavaScript chunk and no Vue template applied the class. The discovery came from the Evaluator in pass 2, and the ticket's component and test are in `frontend/src/layouts/AppLayout.vue` and `frontend/src/layouts/AppLayout.test.ts`.

## Takeaway

Do not treat a Tailwind-generated CSS match for an old arbitrary-value class as proof that the application renders that class. Verify the relevant Vue template or compiled JavaScript in addition to the CSS output. This applies only to Tailwind JIT arbitrary-value names that appear in scanned test literals.

## History

- 2026-12-12 (Feature-T24, run `Feature-T24-20261212-193244`, Evaluator pass 2): initial addition.
