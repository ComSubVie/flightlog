# Bug-T32. Update the stale battery-import override assertion in the user-guide node test

Draft from Compliance-07-20261228-2315: needs Ticket Author refinement before implementation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": ["frontend/tools/user-guide.node-test.mjs"],
  "checks": []
}
```

## Intent

The user-guide node test still requires the guide sources to name a removed battery-import section. The test `role guidance and browser checks document battery import, overrides, and the legacy converter` in `frontend/tools/user-guide.node-test.mjs` asserts that `docs/user-guide-content/admin.md` and `docs/user-guide-content/pilot.md` contain `Per-battery pilot overrides`. The current specification and UI have no such section: the preview table shows an `Override pilots` selector inside the `Current pilots` cell. The guide sources were corrected, so `cd frontend && node --test tools/user-guide.node-test.mjs` now exits 1 with 92 passing tests and 1 failing test on the current tree. Update the stale assertion so the test checks the current UI wording and passes.

### Source

Source: Run `Compliance-07-20261228-2315`, report `## Findings` entry 1, at revision `a097ef1e5de7460e5d699ed4d44c6c0e6fb34c9d`: `frontend/SPEC.md:107` says "the separate **Per-battery pilot overrides** section is gone" and describes the `Current pilots` cell beside a visible per-battery **Override pilots** multi-select; `frontend/src/features/dataTransfer/DataTransferView.vue:206` renders the `Current pilots` column and `frontend/src/features/dataTransfer/DataTransferView.vue:215` renders the `Override pilots` label; `docs/user-guide-content/admin.md:183` and `docs/user-guide-content/pilot.md:111` name `Override pilots` and not the removed section; `frontend/tools/user-guide.node-test.mjs:3036` still asserts `assert.match(sources[role], /Per-battery pilot overrides/u, ...)` in the test defined at `frontend/tools/user-guide.node-test.mjs:3020`; `cd frontend && node --test tools/user-guide.node-test.mjs` exits 1 with `AssertionError [ERR_ASSERTION]: admin names overrides` and `expected: /Per-battery pilot overrides/u`.

## Scope and contract

- Change the stale assertion in the test `role guidance and browser checks document battery import, overrides, and the legacy converter` so it requires the current UI wording in the ADMIN and PILOT guide sources: the `Current pilots` cell and the `Override pilots` selector.
- Keep the other assertions and scenarios in the test unchanged: `Import batteries`, `Default pilots`, `Preview merge`, `Import merge`, the add-only association wording, the legacy converter checks, the viewer checks, and the browser-runner markers.
- Do not weaken the test into an assertion that accepts the removed `Per-battery pilot overrides` section wording.
- Do not change `frontend/SPEC.md`, `docs/SPEC.md`, the guide sources, application code, or the browser runner.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T32.md`
- `harness/tickets/done/Bug-T32.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `frontend/tools/user-guide.node-test.mjs`

## Mechanical checks

Durable automated tests:

- `cd frontend && node --test tools/user-guide.node-test.mjs` exits 0 and passes every test, including the updated `role guidance and browser checks document battery import, overrides, and the legacy converter` test.
- The updated test fails against a guide source that omits `Current pilots` or `Override pilots`.
- The updated test does not require the removed `Per-battery pilot overrides` wording.

Standard project checks:

- From `frontend/`, run `npm test`; it includes `tools/user-guide.node-test.mjs`.
- No Markdown files change, so Markdown formatting does not apply. Run `git diff --check`.

## One-time manual verification

- None.

## Acceptance criteria

- `cd frontend && node --test tools/user-guide.node-test.mjs` exits 0 with the current guide sources.
- The test requires the current `Current pilots` and `Override pilots` wording and keeps the other battery-import, converter, viewer, and browser-runner assertions.
- No tracked file other than `frontend/tools/user-guide.node-test.mjs` changes during implementation.
