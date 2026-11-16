# Bug-T9. Read battery cycle counts correctly in browser checks

## Intent

Bug-T9 blocks Dev-T2's required PILOT battery journey, but the demonstrated defect is in the browser-check locator, not the production display. Correct the bounded browser-check behavior and add a durable regression; do not make a production change without separate evidence of a production defect.

### Demonstrated blocker and parent requirement

- [harness/runs/Bug-T9-20261112-1039/handoff-1.md](../../archive/runs/Bug-T9-20261112-1039/handoff-1.md), [evidence/browser-dom.md](../../archive/runs/Bug-T9-20261112-1039/evidence/browser-dom.md), and [evidence/checks.md](../../archive/runs/Bug-T9-20261112-1039/evidence/checks.md) document the unchanged real-Chrome journey and its limitations.
- In the captured same-record `/batteries/2` journey, the actual Cycles cell and subtitle changed from `0` to `1` after the charge. The completed UI detail GET and independent persisted read both returned `1`. The label's DOM `textContent` is `Cycles`, but CSS `text-transform: uppercase` makes its `innerText` `CYCLES`. The runner compares `innerText` with `Cycles`, selects no cell, and `detailCount()` converts the missing `null` value to `0`. The post-charge and reload polling expressions use the same case-sensitive locator and likewise miss the cell.
- The affected Dev-T2 requirement is its PILOT task **Add a battery, record a charge, and understand retired batteries**: read the same battery's rendered cycle count before and after one successful charge and verify exactly one increment. The related **Record a flight** task requires the selected battery's rendered cycle count to remain unchanged by recording a flight. Both journeys use the affected browser-check helper; `make user-guide` uses that runner too.
- This evidence disproves the demonstrated production-display premise only for the captured scenario. It does not establish that every browser scenario succeeds or rule out every possible product defect. The diagnostic runner failed; neither browser-check nor guide-generation success is claimed.

## Scope and contract

- Correct only the cycle-label lookup and displayed-value validation in `frontend/tools/browser-check.mjs`. Use one consistent lookup for cycle reads before and after flight, before and after charge, while waiting for the completed post-charge detail response, and after reload. Match the semantic label independently of CSS text transformation, and require exactly one matching detail cell and one present, unambiguous, non-empty integer value. Do not select the first of multiple matches, treat a missing value as zero, or let a missing/ambiguous label or value become an opaque polling timeout; fail clearly with the field and the observed problem.
- Keep the real rendered value authoritative for the browser assertion: compare it with the completed UI detail response and persisted count, verify the successful charge changes the same battery by exactly one, verify reload retains that count and charge history, and verify flight recording leaves the selected battery's count unchanged. Do not weaken or remove these checks, substitute API-only assertions, change the actual displayed value, or change its CSS.
- Add durable Node regression coverage in the existing `frontend/tools/user-guide.node-test.mjs`, following its `node:test` and `node:assert/strict` conventions and exercising the same lookup used by the runner. Name the test `browser battery cycle lookup handles CSS-uppercase labels and rejects invalid DOM values`. Include the observed detail-cell case (`textContent` `Cycles`, CSS-uppercase `innerText` `CYCLES`, displayed value `1`) and clear failures for missing or duplicate labels and missing, ambiguous, blank, or non-integer values. The test must check the rendered-value path, not only an API response.
- The existing `PILOT: battery charge and retirement` real-browser journey is also the end-to-end regression. Run that same journey with the exact pre-fix runner from `af6f777e2c1a467133ddc3756240773873fbe77e` (runner blob `c1cdbd21a73efe031aec91a68bfbe6a74e18e387`) and confirm it fails specifically at the rendered cycle assertion after the successful charge; then run the same journey with the correction and confirm it passes. Keep the setup, UI actions, and responses equivalent, varying only the browser-check implementation. A missing test export, import error, unrelated setup failure, or historical diagnostic alone is not a valid baseline failure.
- Implementation changes are limited to `frontend/tools/browser-check.mjs` and `frontend/tools/user-guide.node-test.mjs`. Do not change application/backend source, API contracts or generated types, CSS, browser fixtures or lifecycle helpers, guide source/generator/content/output tracking, package scripts, dependencies, configuration, specifications, `harness/plan.md`, Dev-T2, or any unrelated behavior. Preserve all original Dev-T2 requirements and exclusions except for these two explicitly bounded tooling/test paths.
- Dependency: Dev-T2 remains blocked until this child is independently evaluated, accepted, and merged into Dev-T2. Do not change Dev-T2 or its plan row/status, claim parent acceptance, or merge the child as part of this ticket.
- Prerequisites: use the existing isolated browser-check setup, local Chrome, and configured local bootstrap credentials without printing or copying credentials. No new dependency, fixture, or manual setup is required.

### Lesson provenance

None.

### Scope-gate allowances

- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`
- `harness/plan.md`
- `harness/tickets/Bug-T9.md`
- `harness/tickets/done/Bug-T9.md`

Both exact paths are already in the commit-scope gate's declarable-path set. No gate change or broader allowance is authorized.

## Mechanical checks (the Evaluator re-runs)

Durable automated tests:

- `browser battery cycle lookup handles CSS-uppercase labels and rejects invalid DOM values` in `frontend/tools/user-guide.node-test.mjs` exercises the runner's shared DOM lookup with the observed uppercase-label DOM case and asserts the exact displayed integer. It also verifies missing/duplicate labels and missing, duplicate, blank, or non-integer values fail clearly rather than being coerced or silently selected.
- Run the existing `PILOT: battery charge and retirement` journey against the exact pre-fix tool and the corrected tool as specified above. The baseline run must fail at the rendered cycle assertion for the demonstrated locator reason; the corrected run must pass. Preserve the existing `PILOT: flight and related histories` assertion and verify the same selected battery's displayed count is unchanged across the flight.
- From `frontend/`, run `npm test`; this executes the new Node regression along with existing frontend and browser-tool tests. No application typecheck, production build, backend test, API generation, or unrelated project check is required for these two JavaScript tooling/test paths.

Standard and real-browser checks:

- From `frontend/`, run the unmodified `npm run browser-check` with the normal isolated setup. Require successful completion, including `PILOT: battery charge and retirement` (one UI charge, completed detail refresh, exactly one rendered increment, reload retaining the count, saved history, retirement remaining listed and not chargeable or selectable for a flight) and `PILOT: flight and related histories` (the selected battery's rendered count unchanged by the flight).
- From the repository root, run the unmodified `make user-guide` and require successful completion of the same battery-charge/reload/history/retirement and flight-cycle journeys; a guide-generation failure is not a pass. Run it in a disposable checkout or equivalent isolated workspace so its normal ignored `docs/user-guide/` output cannot overwrite pre-existing local guide output. Do not stage or commit generated guides or images.
- Audit the implementation diff and final changed-path list: only `frontend/tools/browser-check.mjs` and `frontend/tools/user-guide.node-test.mjs` may change for implementation. Confirm the production view and CSS, all other exclusions, Dev-T2, its plan row/status, and the guide outputs/tracking are unchanged. Run `git diff --check`.

## One-time manual verification

No human-only review or separate ad hoc journey is required; the real-Chrome commands above are the completion checks. The existing runner creates its synthetic managing PILOT and related prerequisites, then uses `/batteries` → **Add Battery** and **Save battery** to create an ACTIVE synthetic three-cell battery through the UI. It opens that battery's detail route, uses **Record charge**, fills capacity and every cell voltage, and uses **Save charge**. The detail page's supporting pilot/model/airfield, related-flight, charge-history, comments, and audit requests must complete as in the existing journey. The runner verifies the actual cycle cell and subtitle, the single charge/history entry, a fresh reload, and retirement behavior using the existing visible retirement control. Its separate flight journey uses `/flights` → **Add Flight**, selects an active synthetic battery through the ready UI selector, submits the flight through the UI, and reads that same battery's rendered count before and after; the retired battery must remain unavailable in active-flight choices. Do not substitute hidden IDs, API setup for these UI actions, delays, or weakened assertions. If a prerequisite request or UI state fails, stop and report it rather than working around it.

## Acceptance criteria (the Evaluator judges)

- The runner locates the actual Cycles detail cell despite the observed CSS-uppercase `innerText`, reads its actual displayed integer, and clearly rejects missing or ambiguous labels/values without null or empty-string coercion. The named Node regression covers the real observed label/value case and each failure case.
- The same rendered-cycle browser regression fails against the exact pre-fix runner for the locator defect and passes with the bounded correction. Its failure and pass are attributable to the cycle assertion, not setup or test-harness errors.
- The unmodified normal browser-check and guide-generation commands both pass the required battery charge, completed refresh, exactly-one increment, reload retention, charge history, retirement, and flight-count invariance checks. Actual displayed values remain asserted; API state alone is insufficient.
- Only the two declared tooling/test paths change. There are no production, parent-ticket, plan, guide-output/tracking, or unrelated changes. Dev-T2's rendered-cycle requirements and blocked lifecycle remain intact until the child is independently accepted and merged.

## Product-owner decisions

- 2026-11-12: “Authorize temporary synthetic credentials through the existing configuration mechanism; rerun the unchanged command (recommended).” For this isolated verification only, use a unique synthetic temporary configuration in the isolated workspace; do not expose or log credential values; keep the guide's configured-account-data safety guard enabled; and run the exact unmodified `make user-guide`. Do not change tracked or local project configuration, copy existing credentials, change the guard or guide source/generator/content, or change dependencies. This does not waive the required check: the exact command must exit successfully.

## Specification changes

None.
