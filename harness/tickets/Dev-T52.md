# Dev-T52. Include the synthetic disposable setup account in guide capture account allowlists

Draft from Compliance-07-20261227-2211: needs Ticket Author refinement before implementation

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

- Include every synthetic account created by `createSyntheticSetup` in the scenario-level capture allowlist, including the disposable account, so legitimate synthetic accounts pass while any other account identity is still rejected.
- Keep the existing privacy rejection for unknown, non-synthetic, credential, and forbidden identity text unchanged.
- Do not edit application code, the privacy guard behavior, or the capture inventory names and routes.
- Do not change guide content in `docs/user-guide-content/` for this repair.
- Prerequisites: None.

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

- Add a `frontend/tools/user-guide.node-test.mjs` test that passes the actual synthetic setup account set, including the disposable account, through the capture account assertion, and a negative case that still rejects an account outside that set with the current error message.
- Run `cd frontend && node --test tools/user-guide.node-test.mjs`; all tests must pass.
- Run `FLIGHTLOG_BROWSER_EVIDENCE_DIR=<fresh access-controlled directory> make user-guide` from the repository root with the local bootstrap admin configuration; `ADMIN: change account role` and `ADMIN: assign pilot manager` must pass and the two `/users` captures must be created.
- Before committing Markdown, confirm `frontend/node_modules/.bin/prettier` is available, run `make -o install format-markdown FILES="<exact changed Markdown paths>"` from the repository root, review the changed files, and run `git diff --check` and `git diff --cached --check`.

## One-time manual verification

Inspect the regenerated `admin-users-access-desktop.png` and `admin-manager-assignments-desktop.png` in a fresh guide run: the synthetic member account rows and the Mara Feldner manager assignment must be readable and must show no real account identity or credentials.

## Acceptance criteria

- `make user-guide` no longer fails the `admin-users-access-desktop` and `admin-manager-assignments-desktop` captures for the synthetic account identity assertion.
- The capture account assertion still rejects an account identity outside the synthetic setup set.
- The privacy checks and generated guide content are unchanged except for the repaired captures.
- Markdown formatting and whitespace checks pass, and the implementation diff changes only the declared paths.

## Optional: Specification changes

None.
