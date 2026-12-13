# Dev-T38. Validate the frontend toolchain and update vulnerable dependencies

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "frontend/package.json",
    "frontend/package-lock.json",
    "frontend/vite.config.ts"
  ],
  "checks": []
}
```

## Intent

Keep the frontend build on Vite 8 and Vitest 5. Check the remaining npm packages for useful updates, known security issues, and deprecated dependencies.

The current manifest and lockfile already select Vite 8.4.1 and Vitest 5.1.2. The upgrade work must start from the implementation branch's actual dependency state, not assume that those packages still need a major-version upgrade.

## Scope and contract

- Preserve Vite major version 8 and Vitest major version 5 in the manifest and lockfile. Update their compatible releases when useful and make any necessary Vite, Vue plugin, and Vitest configuration changes. Do not claim a major-version upgrade if the baseline already has it.
- Assess current direct and transitive dependencies with `npm outdated`, `npm audit`, and lockfile deprecation metadata. Record exact package versions, dependency paths, advisory identifiers, proposed updates, and reasons for any unresolved findings in the run report.
- Investigate the deprecated `whatwg-encoding@3.1.1`. The current lockfile includes it through `jsdom@26.1.0` and `html-encoding-sniffer`. Assess a compatible `jsdom` update that removes this dependency. Do not add a direct `@exodus/bytes` dependency as a substitute without proving that the existing dependent packages use it.
- Investigate the current moderate audit findings through `@vue/test-utils`, `js-beautify`, `editorconfig`, `glob`, and `minimatch`. The current `glob@13.0.7` is also marked deprecated. Check available upstream fixes and their compatibility. Do not blindly apply `npm audit fix --force` or downgrade test utilities solely to produce a clean report.
- Update dependencies where the assessment shows that an available compatible release resolves a finding or is needed for Vite 8 and Vitest 5. Preserve Vue 3, Node 26 support, the existing test runner behavior, and the production application. Do not change TypeScript, Pinia, or other packages to a new major solely because a newer release exists. Report such candidates with compatibility evidence instead.
- Keep the manifest and tracked lockfile consistent. Use the existing package manager and do not add packages merely to run the assessment. Do not suppress advisories or deprecation messages. If no compatible fix is available, document the affected dependency path, advisory or deprecation, attempted options, and remaining risk. Do not report the audit as clean.
- Preserve the development server's `/api` proxy, release-version and build-timestamp metadata, the Vitest `jsdom` environment, browser-check and guide test scripts, and production build behavior. Update configuration or tests only when a dependency change requires it.
- Keep API contracts, backend behavior, product features, and unrelated application code unchanged. Update developer guidance only if an actual tooling command or prerequisite changes.
- Dev-T37 also changes frontend tooling tests. Neither ticket is a functional prerequisite. Coordinate their order and preserve the other ticket's changes.
- Prerequisites: None.

### Lesson provenance

None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths:

- `harness/plan.md`
- `harness/tickets/Dev-T38.md`
- `harness/tickets/done/Dev-T38.md`

Additional Orchestrator-closeout-only paths: None.

Additional implementation paths:

- `frontend/package-lock.json`
- `frontend/vite.config.ts`
- `frontend/README.md`
- `frontend/DEV-GUIDELINES.md`

## Mechanical checks

- `dependency-inventory`: From `frontend/`, run `npm outdated`, `npm audit`, and inspect the lockfile's `deprecated` entries before and after the change. Use `npm explain` on each remaining affected dependency. Record commands, versions, advisory IDs, paths, and unresolved findings in the run report. Treat a nonzero audit result as a finding, not a successful clean audit.
- `locked-install`: In an isolated checkout with Node 26, run `npm ci` from `frontend/`. Run `npm ls --depth=0` and confirm that Vite 8, Vitest 5, and their plugins resolve without invalid or missing dependencies. Review both manifest and lockfile diffs.
- `frontend-regression`: From `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`. The existing component and service tests must pass. `src/buildMetadata.test.ts` must still cover release-version selection and timestamp selection. The Node tests in `tools/browser-check.lifecycle.mjs` and `tools/user-guide.node-test.mjs` must still run as part of `npm test`.
- `configuration-preservation`: Review `vite.config.ts` against the pre-change baseline. Confirm the `/api` proxy, environment-based backend target, release metadata definitions, Vue and Tailwind plugins, and Vitest `jsdom` environment remain in effect. If a changed tool requires new behavior, add a focused regression through an existing public test surface.
- `documentation`: If tooling commands or prerequisites change, update `frontend/README.md` or `frontend/DEV-GUIDELINES.md` and compare the guidance with the actual scripts and Node engine. Format each changed Markdown path with the repository formatter and run `git diff --check`.
- No backend code, API annotations, or generated API contracts are in scope.

## One-time manual verification

None. The frontend scripts and existing tests cover the toolchain behavior.

## Acceptance criteria

- A clean Node 26 installation resolves Vite 8 and Vitest 5. Typecheck, tests, and the production build pass.
- The run report explains the outcome for `whatwg-encoding`, deprecated `glob`, and every current `npm audit` finding. It lists any remaining findings and their dependency paths without claiming a clean audit.
- Compatible updates address findings where available. The project keeps its existing app behavior, test scripts, proxy, build metadata, and API contract.
- The manifest and lockfile agree. Any changed setup guidance matches the resulting commands.

## Optional: Specification changes

None.
