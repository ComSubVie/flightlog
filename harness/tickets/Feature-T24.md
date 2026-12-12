# Feature-T24. Show the release version or build timestamp in the UI

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    ".github/workflows/release.yml",
    "frontend/Dockerfile",
    "frontend/SPEC.md",
    "frontend/src/buildMetadata.ts",
    "frontend/src/buildMetadata.test.ts",
    "frontend/src/layouts/AppLayout.vue",
    "frontend/src/layouts/AppLayout.test.ts",
    "frontend/vite.config.ts",
    "harness/gates/commit-scope.java",
    "harness/gates/CommitScopeTest.java"
  ],
  "checks": [
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "typecheck"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "test"]
    },
    {
      "cwd": "frontend",
      "argv": ["npm", "run", "build"]
    },
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/commit-scope.java", "--self-test"]
    }
  ]
}
```

## Intent

The UI does not identify which release or build is running. Show the version for tagged releases so users can identify a released build, and show a build timestamp for builds that do not have a release version.

## Scope and contract

- Show the metadata in the signed-in application's shared sidebar footer so it is available across authenticated routes. Keep it readable and accessible, including when a mobile user opens the navigation.
- Use the release workflow's existing tag classification as the source for release versions. For stable and prerelease version tags, display the exact version tag. Do not present `edge`, a commit tag, or another unversioned build as a release version.
- For every build without a release version, display a build-time timestamp in UTC using an ISO-8601 format. Do not use the visitor's current time or timezone.
- Pass build metadata through the Vite production build and the frontend Docker build. The release workflow must pass the classified version for tagged releases and a timestamp for non-tagged image builds; keep the timestamp consistent across both platform builds in one workflow run. Local development and production builds without release metadata must still receive a build timestamp.
- Document the displayed metadata and tagged-release/fallback behavior in `frontend/SPEC.md`.
- The owner authorized adding only `frontend/vite.config.ts` to the commit-scope gate's exact declarable paths. Add only this exact path to `DECLARABLE_PATHS`; do not add a prefix, wildcard, or other path.
- Do not add a backend endpoint, API contract, dependency, runtime network request, or user setting. Do not change release classification, image tags, or publishing policy.
- Prerequisites: None.

### Ticket-assigned gate extensions

- `frontend/vite.config.ts`

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Feature-T24.md`
- `harness/tickets/done/Feature-T24.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `frontend/vite.config.ts`
- `harness/gates/commit-scope.java`
- `harness/gates/CommitScopeTest.java`

The frontend source paths are covered by the built-in `frontend/src/` allowance. The workflow, Dockerfile, and specification are supported exact declarations. The owner-authorized gate extension makes only `frontend/vite.config.ts` declarable.

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `build-metadata-selection`: in `frontend/src/buildMetadata.test.ts`, verify a stable or prerelease version tag is selected over a supplied timestamp, and that absent release metadata selects the supplied UTC build timestamp rather than a runtime clock value or image alias.
- `shared-version-display`: in `frontend/src/layouts/AppLayout.test.ts`, verify the selected metadata is visibly and accessibly labeled in the shared sidebar footer and appears on the authenticated application shell.
- `production-metadata-build`: run the production Vite build with synthetic version-tag and timestamp inputs through the same metadata path used by the Docker build. Verify the output includes the selected value and does not expose an `edge` or commit tag as the release version.
- `release-build-metadata-review`: inspect `.github/workflows/release.yml` and `frontend/Dockerfile`. Confirm the existing release classifier supplies version tags to the frontend image build, non-tagged builds receive a timestamp, and both platform builds use the same timestamp. Do not change image tags or release conditions.
- `vite-config-exact-scope`: add commit-scope fixtures proving `frontend/vite.config.ts` passes only when declared, fails when undeclared, and does not authorize `frontend/vite.config.extra.ts`, directory declarations, or wildcard declarations. Preserve the existing allowed and denied fixtures. Run `java harness/gates/commit-scope.java --self-test` from the repository root.

Standard project checks:

- From `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- No API type generation is required because the API contract does not change.
- Run the commit-scope self-test and verify the gate adds only the owner-authorized exact path, with no prefix or wildcard.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available; format exactly the Markdown paths in that commit and run `git diff --check`.

## One-time manual verification

No separate browser check is needed; the UI display and metadata selection are covered by automated tests. The release workflow review is source-based because executing a real version-tag publishing event would publish images or create a release outside the scope of this ticket.

## Acceptance criteria

- A stable or prerelease tagged build shows its exact tag in the signed-in application sidebar; an untagged build shows its UTC build timestamp instead. `build-metadata-selection`, `shared-version-display`, and `production-metadata-build` cover these outcomes.
- The displayed value comes from build metadata, remains available across authenticated routes, and is documented in `frontend/SPEC.md`.
- The release workflow passes the correct metadata into the frontend image build without changing release or publishing policy, as confirmed by `release-build-metadata-review`.
- The commit-scope gate declares only the owner-authorized exact path `frontend/vite.config.ts`, rejects it when undeclared, and retains existing allowed and denied controls, as verified by `vite-config-exact-scope`.
- Frontend typecheck, tests, and production build pass. No API, backend, dependency, or runtime network behavior changes.

## Optional: Specification changes

Update only `frontend/SPEC.md` to document the shared sidebar metadata and its release-version or build-timestamp selection.
