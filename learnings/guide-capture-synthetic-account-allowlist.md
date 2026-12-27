# Guide Capture Account Allowlists Must Include Every Synthetic Setup Account

A scenario capture allowlist must include every synthetic account created by the isolated setup, and only a real guide-generation run exercises it.

## What Happened

In FlightLog Compliance-07 run `Compliance-07-20261227-2211`, `make user-guide` failed the `ADMIN: change account role` and `ADMIN: assign pilot manager` scenarios with `The ... application viewport contained an unexpected or non-synthetic account identity.` Feature-T25 added a disposable setup account at `frontend/tools/browser-check.mjs:10122-10128` and exposed it at `frontend/tools/browser-check.mjs:10489-10492`, while the scenario capture helper at `frontend/tools/browser-check.mjs:19982-19987` passed only the admin, pilot, viewer, and guide-admin usernames in `syntheticUsernames`. The `/users` probe collects every member row and manager option at `frontend/tools/browser-check.mjs:11117-11127`, `frontend/src/features/users/UserManagementView.vue:19` renders `user.name` in the cell the probe reads, and `frontend/tools/browser-check.mjs:1842-1853` rejects any observed name outside the allowed set. Evidence: `harness/runs/Compliance-07-20261227-2211/report.md` Finding 1, `harness/runs/Compliance-07-20261227-2211/commands.md` C23, and the retained browser evidence under `harness/runs/Compliance-07-20261227-2211/browser-evidence/`. The Orchestrator independently checked the source lines, and the existing topic `learnings/user-guide-capture-inventory-tests.md` does not cover account allowlists.

## Takeaway

When adding an account to the synthetic guide setup or changing what the `/users` view renders, update every scenario capture's `syntheticUsernames` allowlist and rerun `make user-guide`. A passing unit or node inventory test does not exercise the real capture path that enforces the allowlist.

## History

- 2026-12-27 (FlightLog/Compliance-07, run `Compliance-07-20261227-2211`, Auditor pass 1 candidate verified by Orchestrator): initial.
