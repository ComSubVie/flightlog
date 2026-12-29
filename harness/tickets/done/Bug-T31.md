# Bug-T31. Let the reverse proxy accept the documented 64 MiB transfer files

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": [
    "frontend/nginx.conf",
    "frontend/src/nginxConfig.test.ts",
    "harness/gates/commit-scope.java"
  ],
  "checks": [
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/commit-scope.java", "--self-test"]
    },
    {
      "cwd": ".",
      "argv": ["java", "harness/gates/preflight.java", "--self-test"]
    }
  ]
}
```

## Intent

The specifications accept transfer files up to 64 MiB inclusive. In the Docker Compose deployment, Nginx is the only published entry point and proxies `/api` to the backend. Its current `client_max_body_size 6m;` rejects larger request bodies with `413` before the backend sees them, so the documented flight import, battery import, and backup import sizes cannot be used through the deployed application.

### Source

Source: Run `Compliance-01-20261228-2230`, report `## Findings` entry 1, at revision `bd10b765842478ee205cc3a64f43a5b0678f5655`: `frontend/nginx.conf:5` sets `client_max_body_size 6m;` while `docs/SPEC.md:314` says "Files are limited to 64 MiB inclusive and are rejected before parsing above that limit.", `docs/SPEC.md:337` says "Enforce inclusive limits of 64 MiB for the data file", `backend/SPEC.md:160` says "Files larger than 64 MiB are rejected before parsing with `400`; exactly 64 MiB is accepted.", and `backend/SPEC.md:200` says "the inclusive 64 MiB file is accepted". `compose.yaml:49-50` publishes only the frontend port, so every deployed `/api` request passes that proxy; `docs/architecture.md:32` describes Nginx proxying `/api` requests to the backend.

## Scope and contract

- The existing defect: the deployed Nginx proxy rejects request bodies above 6 MB, so a transfer file between 6 MB and 64 MiB fails with `413` instead of reaching the documented `400`/`409` validation or a successful import.
- Correct the deployment configuration so the reverse proxy accepts every request body that the specifications allow. The largest documented request body is a 64 MiB transfer file plus multipart overhead, and the backend multipart limit in `backend/src/main/resources/application.yml` is `max-file-size: 64MB` and `max-request-size: 65MB`.
- In `frontend/nginx.conf`, set the effective `client_max_body_size` for requests under `location /api/` to at least 65 MiB (68,157,440 bytes), for example `client_max_body_size 65m;` in the `server` block. Keep the existing `location /api/` proxy target and headers, the `location /` fallback, and the `listen`, `root`, and `index` directives unchanged.
- Keep existing behavior for the 5 MiB model and pilot image uploads and for every smaller request unchanged. Do not change any product requirement, validation rule, status code, or limit stated in `docs/SPEC.md`, `backend/SPEC.md`, or `frontend/SPEC.md`.
- Do not weaken a specification to match the current configuration. The specifications are the source of truth.
- Do not change backend application code, API annotations, the generated contract, frontend application source other than the new test file `frontend/src/nginxConfig.test.ts`, specifications, documentation, `compose.yaml`, or Dockerfiles.
- The owner authorized the exact declarable-path extension for `frontend/nginx.conf`. Add only that exact path to `DECLARABLE_PATHS` in `harness/gates/commit-scope.java`. Do not add prefixes, wildcards, patterns, built-in allowlist entries, or evaluation-logic changes. Do not change `harness/gates/CommitScopeTest.java` or `harness/gates/preflight.java`; the existing self-test derives its exact-declaration fixtures from `DECLARABLE_PATHS`, so it automatically covers the new entry and keeps existing controls.
- Exact implementation path inventory and profile classification:
  - `frontend/nginx.conf` is edited. It is outside the built-in commit-scope allowlist and not declarable at the baseline. It needs the exact ticket-assigned gate extension, an entry under `Additional implementation paths`, and an `Execution profile.paths` entry.
  - `frontend/src/nginxConfig.test.ts` is created. It is inside the built-in `frontend/src/` prefix. It needs an `Execution profile.paths` entry because the runner restricts changes to profile paths, but it needs no scope-gate allowance or gate extension.
  - `harness/gates/commit-scope.java` is edited. It is a built-in file in `ALLOWED_FILES`. It needs an `Execution profile.paths` entry because this ticket assigns a gate extension, but it needs no scope-gate allowance.
- Bounded probes against the current gate before authoring: changed `frontend/nginx.conf` returned `FAIL: out-of-scope path: frontend/nginx.conf` without an allowance and `FAIL: unsupported ticket-declared allowance: frontend/nginx.conf` with itself as an allowance; changed `frontend/src/nginxConfig.test.ts` and `harness/gates/commit-scope.java` returned `OK: commit scope clean` without an allowance; changed `frontend/nginx.conf.bak` returned `FAIL: out-of-scope path: frontend/nginx.conf.bak`.
- Prerequisites: None.

### Lesson provenance

- None.

### Ticket-assigned gate extensions

- `frontend/nginx.conf`

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T31.md`
- `harness/tickets/done/Bug-T31.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `frontend/nginx.conf` has the owner-authorized exact declarable-path extension recorded under `Ticket-assigned gate extensions`. `frontend/src/nginxConfig.test.ts` and `harness/gates/commit-scope.java` are built-in paths and are not listed here.

## Mechanical checks

Durable automated tests:

- Add `frontend/src/nginxConfig.test.ts` with the test `frontend nginx client_max_body_size permits the documented 64 MiB transfer envelope`. The test reads `frontend/nginx.conf` from the `frontend/` working directory, resolves the effective `client_max_body_size` for requests under `location /api/` (a directive in that location overrides the `server` directive, an absent directive means the Nginx default `1m`, and `0` means unlimited), parses `k`, `m`, and `g` suffixes case-insensitively as binary 1024-based multiples, and asserts that the effective limit is `0` or at least `68157440` bytes (`65 * 1024 * 1024`, matching the backend `max-request-size: 65MB`). The same parse-and-assert helper has negative controls in the same test file: synthetic configs with `client_max_body_size 6m;`, `client_max_body_size 64m;`, and no directive must fail the assertion, and a synthetic config with `client_max_body_size 65m;` must pass.
- Gate self-test and controls: `java harness/gates/commit-scope.java --self-test` exits 0 and covers the exact `frontend/nginx.conf` declaration. The existing generated fixture `undeclared exact path frontend/nginx.conf` exits 1, and the declared exact-path fixture accepts `frontend/nginx.conf` with exit 0. After the gate extension, bounded probes must show the same results for `frontend/nginx.conf`, reject the neighboring path `frontend/nginx.conf.bak` as a changed path and with `frontend/nginx.conf` declared, reject `frontend/nginx.conf.bak`, `frontend/`, and `frontend/*.conf` as allowances, keep `frontend/src/nginxConfig.test.ts` and `harness/gates/commit-scope.java` accepted without an allowance, and keep an existing declarable path such as `compose.yaml` accepted when exactly declared.

Standard project checks (retain only those that apply):

- Frontend changes: from `frontend/`, run `npm run typecheck`, `npm test`, and `npm run build`; all must exit 0. The runner runs these commands automatically for the changed frontend paths. `npm test` runs `frontend/src/nginxConfig.test.ts` with Vitest and keeps the existing frontend tests passing.
- Harness gate changes: from the repository root, run `java harness/gates/commit-scope.java --self-test` and `java harness/gates/preflight.java --self-test`; both must exit 0. These commands are listed in the execution profile `checks`.
- No backend paths change, so no backend build or test checks are required. No Markdown files change in the implementation commit. Do not change `harness/gates/CommitScopeTest.java`, `harness/gates/preflight.java`, any specification, documentation, `compose.yaml`, or Dockerfile.
- Changed-path review: run `git diff --name-only <recorded-baseline>..<implementation-commit>` with those pinned endpoints and confirm it contains only `frontend/nginx.conf`, `frontend/src/nginxConfig.test.ts`, and `harness/gates/commit-scope.java`. At closeout, only `harness/plan.md`, `harness/tickets/Bug-T31.md`, `harness/tickets/done/Bug-T31.md`, and verified `learnings/<topic>.md` files may be added. Run `git diff --check`.

## One-time manual verification

- Human-only check: with the updated `frontend/nginx.conf`, build and start the Docker Compose deployment from the repository root with `docker compose up --build -d`, open the UI at `http://localhost:8081` (or the configured `FLIGHTLOG_PORT`), sign in as ADMIN, and upload one synthetic transfer file larger than 6 MiB and at most 64 MiB through the Data transfer import. Confirm Nginx forwards the request to the backend instead of answering `413`: the response must be the documented backend validation or import result. Do not use private flight data or credentials in evidence.

## Acceptance criteria

- `frontend/nginx.conf` sets an effective `client_max_body_size` for requests under `/api/` to at least 65 MiB (or `0` for unlimited), so a request with a documented 64 MiB transfer file plus multipart overhead reaches the backend through the deployed Nginx proxy instead of receiving `413`. The durable assertion `frontend nginx client_max_body_size permits the documented 64 MiB transfer envelope` in `frontend/src/nginxConfig.test.ts` passes, and its `6m`, `64m`, and missing-directive negative controls fail the same assertion.
- All other `frontend/nginx.conf` directives and behavior stay unchanged. Every documented limit, status code, and validation rule in `docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md` stays unchanged, and the 5 MiB model and pilot image upload behavior and every smaller request stay unchanged. No specification, backend, generated contract, documentation, `compose.yaml`, or Dockerfile path changes.
- `harness/gates/commit-scope.java` adds only the exact `frontend/nginx.conf` declaration to `DECLARABLE_PATHS`, and `harness/gates/CommitScopeTest.java` and `harness/gates/preflight.java` are unchanged. Both gate self-tests exit 0, the bounded probes accept `frontend/nginx.conf` only when exactly declared, reject it when undeclared, reject the neighbor `frontend/nginx.conf.bak` and broad `frontend/` or `frontend/*.conf` declarations, and preserve built-in and existing declarable-path acceptance. The new test file `frontend/src/nginxConfig.test.ts` is built-in and needs no allowance.
- Frontend `npm run typecheck`, `npm test`, and `npm run build` exit 0. The implementation commit changes only the three execution-profile paths; at closeout, only standard lifecycle paths and verified learning-topic files may be added. Behavior outside the declared scope remains unchanged.
- The human-only Docker Compose upload check confirms that a transfer file larger than 6 MiB and at most 64 MiB reaches the backend without an Nginx `413` response.

## Optional: Specification changes

None.
