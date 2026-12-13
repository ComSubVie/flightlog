# npm Transitive Audit Verification

Plain npm commands can hide transitive and optional packages that affect dependency security and maintenance decisions.

## What Happened

In FlightLog Dev-T38 run `Dev-T38-20261213-091612`, the evaluator found that plain `npm outdated` showed only direct major candidates, while `npm outdated --all` showed transitive updates and optional packages. The npm audit finding came from the path `@vue/test-utils -> js-beautify -> glob -> minimatch -> editorconfig`. The `npm audit fix --force` proposal would downgrade `@vue/test-utils`. Dev-T38 kept the current test utility and used scoped overrides for patched `glob` and `minimatch` releases. The evidence is in `harness/runs/Dev-T38-20261213-091612/evidence/dependency-assessment.md`, `frontend/package.json`, and `frontend/package-lock.json`.

## Takeaway

Use `npm audit`, `npm outdated`, `npm explain`, and lockfile deprecation metadata together. Use plain `npm outdated` for direct package updates and `npm outdated --all` for transitive context. Verify optional entries and invalid dependencies separately with `npm ls`.

Do not accept a forced downgrade or broad override without a compatible fix and an API or CLI check. Record unpatched or major-only findings, their paths, and the reason for no change.

## History

- 2026-12-13 (FlightLog/Dev-T38, run `Dev-T38-20261213-091612`, Implementor and Evaluator): initial.
