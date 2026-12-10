# Dev-T33. Publish FlightLog images and releases to GHCR

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    ".github/dependabot.yml",
    ".github/workflows/release.yml",
    "scripts/generate_release_notes.py",
    "scripts/test_generate_release_notes.py",
    "harness/gates/commit-scope.java",
    "harness/gates/CommitScopeTest.java",
    "compose.yaml",
    "README.md",
    "harness/scripts/run-ticket.mjs",
    "harness/scripts/run-ticket.node-test.mjs",
    "harness/README.md"
  ],
  "checks": [
    {
      "cwd": "backend",
      "argv": ["./gradlew", "test"]
    },
    {
      "cwd": "backend",
      "argv": ["./gradlew", "checkstyleMain"]
    },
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
      "argv": ["python3", "scripts/test_generate_release_notes.py"]
    },
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/commit-scope.java", "--self-test"]
    },
    {
      "cwd": ".",
      "argv": ["node", "--test", "harness/scripts/run-ticket.node-test.mjs"]
    },
    {
      "cwd": ".",
      "argv": [
        "ruby",
        "-e",
        "require 'yaml'; ARGV.each { |path| YAML.parse_file(path) }",
        ".github/dependabot.yml",
        ".github/workflows/release.yml"
      ]
    },
    {
      "cwd": ".",
      "argv": ["docker", "compose", "config", "--quiet"]
    },
    {
      "cwd": ".",
      "argv": [
        "make",
        "-o",
        "install",
        "format-markdown",
        "FILES=README.md harness/README.md"
      ]
    },
    {
      "cwd": ".",
      "argv": ["git", "diff", "--check"]
    }
  ]
}
```

## Intent

FlightLog can build and run its backend and frontend with local Docker Compose, but it has no automated dependency update or image release workflow. Add maintainer-friendly automation to validate changes, publish the two application images to GitHub Container Registry (GHCR), and create GitHub Releases for version tags without changing local builds or application behavior.

This ticket also adds narrow lifecycle-runner support for a ticket that assigns its own gate extension, like this one. On 2026-12-09, strict preflight passed on `main` at `300c29f0155558c851072086fa2fe8954152312a`. Then `node harness/scripts/run-ticket.mjs start Dev-T33` failed before it created a branch, run folder, or ledger change, with `FAIL: commit-scope gate: FAIL: unsupported ticket-declared allowance: .github/dependabot.yml`. The cause: `start` runs the scope gate on every profile path, and the four paths that this ticket adds to the gate are not declarable yet. The owner chose: "Amend Dev-T33 and update the lifecycle runner/tests."

## Scope and contract

- Add `.github/dependabot.yml` with weekly updates for the `github-actions` ecosystem at `/`, Gradle at `/backend`, npm at `/frontend`, and Docker at `/`, `/backend`, and `/frontend`. Group minor and patch updates; keep major updates separate. The three Docker locations cover the root Compose file, both application Dockerfiles, and `frontend/Dockerfile.browser-check`. Do not add other ecosystems or locations.
- Add one workflow, `.github/workflows/release.yml`. Pull requests and pushes to branches or version tags run validation; validation never publishes. Pull requests never create releases. Pushes to the repository's default branch publish development tags `edge` and `sha-<short-commit>`. Other branch pushes may validate but must not publish.
- Treat stable tags matching `vMAJOR.MINOR.PATCH` and semantic-version prerelease tags matching `vMAJOR.MINOR.PATCH-<prerelease>` as release tags. Publish backend and frontend images for `linux/amd64` and `linux/arm64` under each version tag. Add `latest` only for stable tags; neither branch pushes nor prerelease tags may create or move `latest`. Do not publish for other tag names.
- Use the exact image names `ghcr.io/<lowercase-github-owner>/flightlog-backend` and `ghcr.io/<lowercase-github-owner>/flightlog-frontend`; replace the owner marker with the lower-case `github.repository_owner` value. Publish no PostgreSQL or browser-check image. Use `GITHUB_TOKEN` with job-scoped least-privilege permissions: read-only access for validation, `packages: write` only for image publishing, and `contents: write` only for GitHub Release creation. Do not expose publishing permissions or secrets to pull-request jobs.
- Run backend tests and Checkstyle, frontend typecheck, tests and production build, and local backend/frontend Compose image builds successfully before publishing. Release creation must depend on both image publishing jobs succeeding. Serialize runs for a version tag. If a GitHub Release for that tag already exists, preserve its body and image digests: skip republishing that version's images and do not edit or replace the release. Create a release only for a valid version tag after both image jobs succeed.
- Publish one multi-platform manifest for each application image. On branch pushes, publish only `edge` and `sha-<short-commit>` tags; on prerelease version tags, publish only the prerelease version tag; on stable version tags, publish the version tag and `latest`. Do not treat either application package version as a separate version-update policy. The Git tag is the release version; do not edit application version fields or dependency manifests.
- Update `compose.yaml` so `FLIGHTLOG_BACKEND_IMAGE` and `FLIGHTLOG_FRONTEND_IMAGE` select image references and default to local tags `flightlog-backend:local` and `flightlog-frontend:local`. Keep both existing root build contexts and Dockerfile paths. `docker compose up --build` must continue to build the local application images. A maintainer can set the variables to GHCR refs, pull them, and use `docker compose up -d --no-build` without a local application build. Keep the PostgreSQL service and `postgres:19-alpine` image; do not add a custom database image.
- Update `README.md` with local-build and published-image instructions, the two exact GHCR image names, the stable and prerelease tag behavior, package visibility and login assumptions, and the maintainer settings below. Keep the existing sentences asserted by the `README documents the runner and guide evidence configuration` test in `frontend/tools/user-guide.node-test.mjs`.
- Add `scripts/generate_release_notes.py` and `scripts/test_generate_release_notes.py`. Use only the Python standard library. The helper reads structured release metadata and writes the release body; keep the API key out of command arguments and metadata files.
- On a valid version tag, call DeepSeek only when the repository Actions secret `DEEPSEEK_API_KEY` is present. Read the key from the helper's environment. Keep the request limited to the tag, up to 50 commit subjects (each at most 200 characters), a diffstat capped at 8 KiB, and GitHub-generated notes capped at 16 KiB; cap the complete request at 32 KiB. Do not send source diffs, source files, secrets, environment dumps, or full logs. Use a constrained prompt that asks for a factual, concise user-facing summary and does not invite invented changes.
- If the key is absent, the request fails, or the response is empty, malformed, too long, or otherwise unusable, use GitHub-generated notes as the fallback and continue release creation. If those notes are absent, use a deterministic summary from the bounded commit subjects and diffstat. Do not log the key, request headers, response body, or raw exception details. The helper must return a usable fallback without making a network request when the key is absent. DeepSeek is optional; it is not a workflow permission or a project dependency.
- Use a stable Markdown release-body structure with the version in the heading and sections for `Summary`, `What's changed`, `Upgrade and migration notes`, `Verification`, `Images`, and `Compare`. Include the generated or fallback summary, relevant migration notes (or state that none were supplied by the release metadata), the checks and both platform builds that succeeded, a compare link, both versioned image refs, and each image's published `sha256` digest. Normalize line endings and whitespace and keep the section order fixed, even when the optional summary varies. Build the image refs and digests from workflow outputs, not from DeepSeek text.
- Generate GitHub release notes and the compare URL from GitHub metadata. The compare URL must compare the previous version tag with the current tag; when no previous version tag exists, compare the current tag's parent commit with the tag.
- Extend `harness/gates/commit-scope.java` and `harness/gates/CommitScopeTest.java` only as needed to support declarations for these four exact paths: `.github/dependabot.yml`, `.github/workflows/release.yml`, `scripts/generate_release_notes.py`, and `scripts/test_generate_release_notes.py`. Add only those exact entries to the declarable-path set. Do not add `.github/` or `scripts/` prefixes, wildcards, or unrelated paths; do not weaken path validation or existing protections.
- Update `harness/scripts/run-ticket.mjs` so `start` can begin a ticket that assigns a staged gate extension, without weakening scope protections. Keep all other runner behavior unchanged, including `route`, the execution-profile keys and their validation, the existing `gateScope` check, freshness checks, closeout checks, and the manual helpers. Do not add a profile key: the current runner rejects unknown profile keys, and the Implementor and Evaluator wrappers route this ticket with the current runner.
- List format. A ticket declares its gate extensions in a Markdown section, not in the execution profile. The runner finds ATX headings outside fenced code blocks with its existing Markdown scan. A heading is a candidate when its text, without the leading `#` marks and outer whitespace, starts with `ticket-assigned gate extension` (any letter case, any run of whitespace between words). With no candidate, the ticket has no list. With more than one candidate, or when the one candidate line is not exactly `### Ticket-assigned gate extensions`, the list is malformed. The section runs from the line after the heading to the next heading outside fenced code, or to the end of the file. Each nonblank line in the section must be exactly `- ` followed by one backticked path that contains no whitespace or backtick, and nothing else (regular expression ``^- `([^`\s]+)`$``). Any other nonblank line, such as prose, `*` or numbered bullets, indented or nested bullets, a fence, a comment, or `None`, makes the list malformed. The list must have at least one entry and no exact duplicates.
- Entry rules. Each entry must pass the runner's existing profile path check for the ticket's lane and change class, and must be an exact member of the profile `paths`. It must not name an existing directory or have a symlink component in the checkout, and no profile path may start with the entry followed by `/`. So directories, prefixes, wildcard characters, a trailing `/`, and `.` or `..` segments are rejected. When the list is present, `harness/gates/commit-scope.java` must also be a profile path.
- Support probes. For each entry, the runner runs `harness/gates/commit-scope.java` from the current checkout twice. It uses temporary files under the ignored `harness/runs/` folder and removes them afterwards, like `gateScope`. Probe A uses a changed-path file with only the entry and an empty allowance file. Probe B uses the same changed-path file and an allowance file with only the entry. Compare gate output after trimming outer whitespace.
- Pending rule. At `start`, an entry is pending only when Probe A fails with exactly `FAIL: out-of-scope path: <entry>` and Probe B fails with exactly `FAIL: unsupported ticket-declared allowance: <entry>`. Already-supported rule: if Probe A passes (the path is built in) or Probe B passes (the path is already declarable), `start` fails closed and names the entry; the owner must refine the ticket. `start` never drops such an entry and continues. Any other gate result also fails closed. After this ticket's extension is merged, its own four entries are supported, so a new `start Dev-T33` would fail by this rule. That is intended.
- `start` with a list. `start` parses, validates, and probes the list before it creates the ticket branch, a run folder, or the ledger change. A malformed, empty, ambiguous, or duplicate list, an invalid entry, or an entry that is not pending stops `start` there with a message that names the entry or the list problem. The current branch, the absence of a ticket branch and run folder, and `harness/plan.md` stay unchanged. When every entry is pending, `start` runs the existing `gateScope` check on all other profile paths plus `harness/plan.md`, `harness/tickets/<ticket-id>.md`, and `harness/tickets/done/<ticket-id>.md`. An unlisted unsupported path still fails with the existing gate message. The run state records the entries in list order in a `pendingGateExtensions` array, and `run.log` gets one line that names them.
- Tickets without a list. `start`, `check`, `commit`, and `closeout` behave exactly as today. An unsupported profile path still fails with the existing `commit-scope gate: FAIL: unsupported ticket-declared allowance: <path>` message, and the run state has no `pendingGateExtensions` field.
- Support before `check`, `commit`, and `closeout`. For a run with pending entries, each of these commands first runs the existing run-binding check. Then it requires the list parsed from the bound ticket to equal the recorded `pendingGateExtensions`. Then it requires each entry to be supported as an exact declaration by the gate in the current worktree: Probe A still fails with exactly `FAIL: out-of-scope path: <entry>`, and Probe B passes with `OK: commit scope clean`. This runs before the existing changed-path and scope checks, before `check` runs any command, before `commit` compares freshness or stages files, and before `closeout` reads the handoff or approval or changes any file. On failure, the command fails, names the entry or the mismatch, and records the failure like other runner failures. Keep all existing scope, freshness, and closeout checks after it unchanged.
- Update `harness/README.md` briefly in "Run shared lifecycle commands". Describe the list format, the `start` conditions, the already-supported rule, the recorded pending entries, and the support check in `check`, `commit`, and `closeout`. State that the list does not make a path declarable; only the implemented gate does.
- The runner work does not authorize changes to role contracts, agent wrappers, other gates (`harness/gates/preflight.java`, `harness/gates/handoff-complete.java`), the manual helpers, the ticket template, or `harness/plan.md`. The only gate change remains the four-path extension above.
- This ticket's own run: the pre-implementation runner cannot start it (see Intent). With owner authorization, the Orchestrator runs it with the documented manual full-lane procedure and applies the ticket-assigned gate-extension staging procedure in `harness/roles/orchestrator.md` to the four entries. Do not start this ticket with the amended runner, before or after implementation. The execution profile stays valid, so `route` still reports the full lane.
- Do not change application source, API annotations, generated contracts, application behavior, build configuration, or dependency manifests. Do not regenerate OpenAPI. Keep the existing Compose local build path and Dockerfile build contexts intact.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T33.md`
- `harness/tickets/done/Dev-T33.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `.github/dependabot.yml`
- `.github/workflows/release.yml`
- `scripts/generate_release_notes.py`
- `scripts/test_generate_release_notes.py`
- `harness/gates/CommitScopeTest.java`
- `compose.yaml`
- `README.md`
- `harness/scripts/run-ticket.mjs`
- `harness/scripts/run-ticket.node-test.mjs`
- `harness/README.md`

The change to `harness/gates/commit-scope.java` uses its existing built-in allowance. The gate extension must add only the four exact paths listed in Scope and contract. The list below is the machine-readable record of those four ticket-assigned gate extensions, in the format defined in Scope and contract. They remain unsupported until the gate extension is implemented.

### Ticket-assigned gate extensions

- `.github/dependabot.yml`
- `.github/workflows/release.yml`
- `scripts/generate_release_notes.py`
- `scripts/test_generate_release_notes.py`

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks. A repository maintainer performs the one-time GitHub settings and tag smoke check below.

Durable automated tests:

- In `scripts/test_generate_release_notes.py`, mock the API transport and prove that a missing key uses GitHub-generated notes without calling the API; a request failure and an unusable response each use fallback notes and do not fail release generation; a successful response produces the fixed section order, normalized Markdown, version, compare link, verification summary, both image refs, and digests. Assert that the test key is absent from the request prompt, output, and captured logs. Tests must never call a real external service.
- In `harness/gates/CommitScopeTest.java`, for each of the four exact new paths, prove that an exact declaration is accepted and the same changed path without a declaration is rejected. Prove that unrelated `.github` and `scripts` paths remain rejected even when declared, and that `.github/`, `scripts/`, and other broad declarations remain rejected. Keep existing positive and negative gate tests passing.
- In the workflow validation job, exercise pull-request validation without publishing permissions or publish steps, and check that publish jobs run only for default-branch pushes or valid version-tag pushes. Run backend and frontend tests and builds before either image is pushed. Require the GitHub Release job to depend on both image jobs and verify that an existing release is left unchanged on reruns.
- In the workflow validation job, run `docker compose config` with synthetic required environment values for both default image variables and explicit GHCR overrides. Assert that defaults remain `flightlog-backend:local` and `flightlog-frontend:local`, overrides select the supplied refs, the backend and frontend retain context `.` and their existing Dockerfile paths, and the database remains `postgres:19-alpine`. Build the local Compose backend and frontend services without publishing them.
- In the workflow validation job, parse both new YAML files and verify their declared update locations and weekly cadence. The Dependabot configuration must contain only the requested ecosystems and directories, with minor and patch grouped and major updates separate.
- On a stable-tag publishing path, verify both published image manifests contain `linux/amd64` and `linux/arm64`, the version tag and `latest` point to each published image, and release creation waits for both image jobs. On a prerelease-tag path, verify the prerelease tag is published, the release is marked prerelease, and `latest` is not created or moved. Never publish PostgreSQL or the browser-check image.
- The frontend `npm test` run must keep the existing README evidence-configuration assertions passing.
- In `harness/scripts/run-ticket.node-test.mjs`, add public-CLI tests that use temporary-repository fixtures and never real run data. Use synthetic entries that the real gate never declares (for example `tools/fixture-extension-a.txt`), or a fixture gate override, because this ticket makes the four Dev-T33 paths supported in the real gate. Each failing `start` case asserts a nonzero exit, a message that names the entry or list problem, the current branch is still `main`, no `Dev-T1` branch, no `harness/runs/Dev-T1-*` folder, unchanged `harness/plan.md` bytes, and a clean tree. Add these named tests:
  - `start records pending ticket-assigned gate extensions`: a full-lane ticket lists two pending entries that are profile paths, with `harness/gates/commit-scope.java` also in the profile. `start` succeeds, sets the row to `in-progress`, records `pendingGateExtensions` in list order, and writes one `run.log` line that names both entries.
  - `start still rejects unlisted unsupported paths`: a ticket without a list and an unsupported profile path fails with the existing `commit-scope gate: FAIL: unsupported ticket-declared allowance: <path>` message. A ticket with a valid list plus a different unlisted unsupported profile path fails with the same existing message for that path. A ticket without a list that starts successfully has no `pendingGateExtensions` field.
  - `start rejects a gate-extension entry that is not a profile path`.
  - `start rejects gate extensions when commit-scope.java is not a profile path`.
  - `start rejects directory, prefix, wildcard and dot-segment gate-extension entries`: separate cases for an existing directory, an entry that is a prefix of another profile path, a trailing `/`, a `*` wildcard, and a `.` or `..` segment.
  - `start rejects duplicate gate-extension entries`.
  - `start rejects malformed or ambiguous gate-extension lists`: separate cases for an empty section, a prose line, a `*` bullet, an indented bullet, a bullet without backticks, text after the path, two paths on one line, a fenced block, a wrong heading level, wrong heading wording or case, and two candidate headings.
  - `start fails closed for gate-extension entries that are already permitted`: one entry the gate already declares (for example `README.md`) and one built-in entry (for example `Makefile`).
  - `check, commit and closeout require the gate to support pending extensions`: after a successful `start`, the implementation creates the entry files. `check` fails, names the entry, and runs no check command while the fixture gate is unchanged. `check`, and later `commit` and `closeout` at their own stages, each fail when `pendingGateExtensions` in the state no longer matches the ticket list; restore the state after each case. After the worktree gate adds exactly the entries to its declarable paths, `check` passes. If the gate is then reverted, `commit` fails and names the entry, with nothing staged and `HEAD` unchanged. After the gate is restored, `commit` succeeds. If the gate is then reverted, `closeout` fails and names the entry, with the ticket not moved and no closeout commit. After the gate is restored, `closeout` with a valid approval reports done.
- All existing tests in `harness/scripts/run-ticket.node-test.mjs` keep passing.

Standard project checks:

- From `backend/`, run `./gradlew test` and `./gradlew checkstyleMain`.
- From `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`.
- From the repository root, run `python3 scripts/test_generate_release_notes.py`, `java harness/gates/commit-scope.java --self-test`, and `node --test harness/scripts/run-ticket.node-test.mjs`.
- Validate YAML syntax from the repository root with `ruby -e "require 'yaml'; ARGV.each { |path| YAML.parse_file(path) }" .github/dependabot.yml .github/workflows/release.yml`. Also run `actionlint .github/workflows/release.yml` if `actionlint` is available; do not add a project dependency for it.
- From the repository root, run `docker compose config --quiet`, format both READMEs with `make -o install format-markdown FILES="README.md harness/README.md"`, and run `git diff --check`.
- From the repository root, run `node harness/scripts/run-ticket.mjs route Dev-T33` with the implemented runner and confirm it reports `lane: full`, `mode: automated`, and `profile: valid`.
- The Evaluator compares the new `harness/README.md` text with the behavior that the named runner tests prove.
- Do not regenerate OpenAPI or frontend API types.

## One-time manual verification

A maintainer must confirm GitHub Actions can publish packages and create releases, set each GHCR package to the intended public or private visibility, and confirm the repository's package access is correct. Public packages allow anonymous pulls. Private packages require an authorized user to log in to `ghcr.io` with a token that has `read:packages`; use an interactive prompt or a secure secret manager with `--password-stdin`. Never put a token in the README, `.env`, a command argument, or a release note. The workflow publishes with its scoped `GITHUB_TOKEN` and does not need a maintainer PAT.

The maintainer may add `DEEPSEEK_API_KEY` as a repository Actions secret. It is optional; without it, release creation must use GitHub-generated notes or the deterministic fallback. Do not require a live DeepSeek call for this check.

A maintainer must also confirm a test pull request runs validation without starting a publish job or exposing the optional secret.

For a safe end-to-end publishing check, select a reviewed commit and push a new, unused semantic-version prerelease tag such as `v0.1.1-rc.1` (use a later unused version if needed). Do not move or reuse the tag, and do not use a stable tag for the smoke check. Confirm both GHCR packages contain the prerelease image for `linux/amd64` and `linux/arm64`, the GitHub Release is marked as a prerelease and contains both refs and digests, and `latest` was not created or moved. Use private-package login if the packages are private. This maintainer-only check uses real GitHub settings and tag events; no automated test needs live GitHub or DeepSeek access.

## Acceptance criteria

- Dependabot checks the six specified locations weekly, groups minor and patch updates, leaves major updates separate, and adds no unrelated ecosystem or directory.
- Pull requests validate but do not publish. Only default-branch pushes publish `edge` and `sha-<short-commit>` tags. Valid stable and prerelease version tags publish both application images for `linux/amd64` and `linux/arm64`; only stable tags publish or move `latest`.
- Both image jobs pass before a version-tag release is created. The release contains the required summary, migration note status, verification summary, compare link, image refs, and exact image digests. A rerun preserves an existing release and its image digests without rewriting its notes or version image refs.
- Publishing permissions are least-privilege. The workflow publishes only the backend and frontend images and never publishes PostgreSQL or the browser-check tooling image.
- Compose selects published image refs when configured and retains the current local root build contexts and Dockerfiles. The default local `docker compose up --build` path still builds both application services.
- The README explains local builds, published-image selection, exact package names, tag behavior, package visibility and login, and the optional Actions secret without exposing credentials. Existing README evidence-configuration assertions remain true.
- Release notes use the standard-library helper, send DeepSeek only bounded approved metadata when the optional secret exists, never expose the key, and fall back without blocking release creation for a missing key, request failure, or unusable response. The body has stable Markdown structure and includes version, summary, migration notes when relevant, verification, compare link, and both image refs and digests.
- The four new exact paths are declarable only by exact path. Each is rejected when undeclared; unrelated `.github` and `scripts` paths and broad declarations remain rejected. Existing gate protections and tests remain intact.
- With a well-formed `### Ticket-assigned gate extensions` list whose entries are exact profile paths and pending under the two-probe rule, and with `harness/gates/commit-scope.java` in the profile, `start` creates the branch and run, records the entries in `pendingGateExtensions` and `run.log`, and checks all other profile, plan, and ticket paths with the unchanged `gateScope` check.
- `start` stops before any branch, run folder, or ledger change for a malformed, empty, ambiguous, or duplicate list; a directory, prefix, wildcard, or dot-segment entry; an entry missing from the profile paths; a profile without `harness/gates/commit-scope.java`; and an entry that the gate already permits or declares. An unlisted unsupported path still fails with the existing gate message.
- Tickets without the list keep today's `start`, `check`, `commit`, and `closeout` behavior and messages, and existing runner tests pass. `route`, the profile keys, and the manual helpers are unchanged. `route Dev-T33` reports `lane: full`, `mode: automated`, and `profile: valid`.
- For a run with pending entries, `check`, `commit`, and `closeout` fail and name the entry while the worktree gate does not support it as an exact declaration, and fail when the recorded entries differ from the ticket list. They succeed after the gate supports every entry. Existing scope, freshness, and closeout checks still apply.
- `harness/README.md` describes the list format, the `start` conditions, the already-supported rule, the recorded entries, and the later support check, and matches the tested behavior.
- All listed project and ticket checks pass. No application source, API contract, generated contract, application behavior, dependency manifest, or separate app-version policy changes.

## Optional: Specification changes

None.
