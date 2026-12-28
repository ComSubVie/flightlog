# Dev-T52. Include the synthetic disposable setup account in guide capture account allowlists

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "frontend/tools/browser-check.mjs",
    "frontend/tools/user-guide.node-test.mjs"
  ],
  "checks": []
}
```

## Intent

`make user-guide` fails two ADMIN guide scenarios. The synthetic setup creates a disposable account (`flightlog-check-<nonce>-delete-user`) that the Member accounts table lists on `/users`. The scenario-level guide capture helper passes an expected account list that omits that account, so the synthetic-account assertion in `captureGuideState` rejects the capture. Make the guide capture account allowlist cover all synthetic accounts the isolated setup creates, without weakening the privacy rejection of unknown identities.

### Source

Source: Run `Compliance-07-20261227-2211`, report `## Findings` entry 1, at revision `610c2cb2d0b8af59cdb0ff866aad283246d25d66`: the documented command `FLIGHTLOG_BROWSER_EVIDENCE_DIR=... make user-guide` failed with `ADMIN: change account role: FAIL — The admin-users-access-desktop application viewport contained an unexpected or non-synthetic account identity.` and `ADMIN: assign pilot manager: FAIL — The admin-manager-assignments-desktop application viewport contained an unexpected or non-synthetic account identity.`. `frontend/tools/browser-check.mjs:19982-19987` passes `syntheticUsernames: [setup.admin.username, setup.pilot.username, setup.viewer.username, setup.guideAdmin.username]` from the scenario-level capture helper; `frontend/tools/browser-check.mjs:10122-10131` registers the disposable account and `frontend/tools/browser-check.mjs:10489-10492` exposes it as `setup.disposable`; `frontend/tools/browser-check.mjs:11117-11127` collects `listedUsernames` and `assignmentUsernames` on `/users`; `frontend/tools/browser-check.mjs:1842-1853` rejects any observed username outside the allowed set with the quoted error; `frontend/src/features/users/UserManagementView.vue:19` renders `user.name` in the `.table-primary` cell that the probe reads.

## Scope and contract

- In `frontend/tools/browser-check.mjs`, make the scenario-level `capture` helper pass the complete synthetic account set to `captureGuideState`: the configured bootstrap administrator and every account created by `createSyntheticSetup`, namely `setup.pilot.username`, `setup.viewer.username`, `setup.guideAdmin.username`, and `setup.disposable.username`. The complete set must include the disposable `flightlog-check-<nonce>-delete-user` account.
- Keep the existing synthetic-account assertion behavior: a complete `/users` capture accepts exactly the isolated synthetic set, while any unknown, non-synthetic, credential, or forbidden identity is still rejected. Do not weaken or bypass the privacy guards.
- Do not change account creation in `createSyntheticSetup`, `CAPTURE_INVENTORY`, `GUIDE_CAPTURE_MAP`, capture names, routes, crops, or `docs/user-guide-content/`. Do not edit application code or tests outside the declared paths.
- Dev-T52 shares `frontend/tools/browser-check.mjs` and `frontend/tools/user-guide.node-test.mjs` with open Dev-T53, Dev-T54, and Dev-T55. Implement this ticket before or after that cluster without overlapping uncommitted edits. Until those three tickets are resolved, `make user-guide` can still fail on their separately ticketed scenarios; this ticket's acceptance covers the two ADMIN `/users` scenarios and not a complete guide-set replacement.
- Prerequisites: None for the allowlist repair. A local `.env` bootstrap administrator configuration and local Chrome are needed for the `make user-guide` integration check, as documented in `README.md`.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T52.md`
- `harness/tickets/done/Dev-T52.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `frontend/tools/browser-check.mjs`
- `frontend/tools/user-guide.node-test.mjs`

Both paths are exact declarable paths in `harness/gates/commit-scope.java:65-67`.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- Update the existing `full application captures allow only isolated synthetic accounts and exclude private data` test in `frontend/tools/user-guide.node-test.mjs` so its synthetic account set includes the bootstrap administrator and all four `createSyntheticSetup` accounts, including the guide-admin and disposable accounts (`flightlog-check-abc-role-user` and `flightlog-check-abc-delete-user`). Assert that a complete `/users` account list with that set passes `assertSyntheticApplicationAccounts`, while keeping the existing negative cases for an unknown account, an unverified bootstrap account, and an incomplete account list.
- Add a regression assertion in `frontend/tools/user-guide.node-test.mjs` that fails when the scenario-level `capture` allowlist in `frontend/tools/browser-check.mjs` omits `setup.disposable.username` or any other synthetic account from `createSyntheticSetup`. The assertion must fail against the pre-fix four-account allowlist.
- From `frontend/`, run `node --test tools/user-guide.node-test.mjs`; all tests must pass.

Standard project checks:

- Frontend change: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`; all must pass. `npm test` includes `tools/user-guide.node-test.mjs`.
- Guide-generation integration check: from the repository root, run `make user-guide` with no prestarted services and the local `.env` bootstrap administrator configuration. Confirm the output reports `ADMIN: change account role: PASS` and `ADMIN: assign pilot manager: PASS` and reports no `unexpected or non-synthetic account identity` error for either scenario. While Dev-T53, Dev-T54, or Dev-T55 remains open, the command can still exit nonzero on their separately ticketed scenarios and leave `docs/user-guide/` unchanged; record those failures separately and do not attribute them to this ticket. `make user-guide` is not listed in `Execution profile.checks` while those related tickets remain open because it can still exit nonzero for their scenarios; the automatic frontend test run covers the new node regression. After those tickets are resolved, rerun `make user-guide` and confirm it exits 0 and produces the complete guide set. Do not stage or commit `docs/user-guide/`.
- If retained browser diagnostics are needed, use `FLIGHTLOG_BROWSER_EVIDENCE_DIR=<fresh access-controlled absolute directory> make user-guide` as documented in `README.md`; that variable is optional and cannot replace the required `make user-guide` run.
- Confirm only `frontend/tools/browser-check.mjs` and `frontend/tools/user-guide.node-test.mjs` change with `git diff --name-only`. Run `git diff --check` and `git diff --cached --check`. No Markdown files change, so Markdown formatting does not apply.

## One-time manual verification

After Dev-T53, Dev-T54, and Dev-T55 are resolved and `make user-guide` completes, inspect `docs/user-guide/admin-users-access-desktop.png` and `docs/user-guide/admin-manager-assignments-desktop.png`: the synthetic member account rows and Mara Feldner's manager assignment must be readable, and the images must show no real account identity or credentials. These are ignored generated paths, not implementation-commit paths.

## Acceptance criteria

- The scenario-level capture allowlist includes the configured bootstrap administrator and every account created by `createSyntheticSetup`, including `setup.guideAdmin.username` and `setup.disposable.username`.
- The updated `frontend/tools/user-guide.node-test.mjs` tests pass, including a regression that fails against the pre-fix four-account allowlist, while still rejecting an account identity outside the synthetic setup set.
- `make user-guide` reports `ADMIN: change account role: PASS` and `ADMIN: assign pilot manager: PASS` without the synthetic-account identity error. When the related guide-capture tickets are still open, failures limited to their scenarios are recorded separately and are not attributed to this change.
- Privacy guards, capture inventory and mapping, routes, roles, guide content, and application behavior outside the declared paths remain unchanged.
- Frontend typecheck, tests, build, and whitespace checks pass, and the implementation diff changes only the declared paths.

## Optional: Specification changes

None.
