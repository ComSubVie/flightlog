# Bug-T31. Let the reverse proxy accept the documented 64 MiB transfer files

Draft from Compliance-01-20261228-2230: needs Ticket Author refinement before implementation

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": ["frontend/nginx.conf"],
  "checks": []
}
```

## Intent

The specifications accept transfer files up to 64 MiB inclusive. In the Docker Compose deployment, Nginx is the only published entry point and proxies `/api` to the backend. Its current `client_max_body_size 6m;` rejects larger request bodies with `413` before the backend sees them, so the documented flight import, battery import, and backup import sizes cannot be used through the deployed application.

### Source

Source: Run `Compliance-01-20261228-2230`, report `## Findings` entry 1, at revision `bd10b765842478ee205cc3a64f43a5b0678f5655`: `frontend/nginx.conf:5` sets `client_max_body_size 6m;` while `docs/SPEC.md:314` says "Files are limited to 64 MiB inclusive and are rejected before parsing above that limit.", `docs/SPEC.md:337` says "Enforce inclusive limits of 64 MiB for the data file", `backend/SPEC.md:160` says "Files larger than 64 MiB are rejected before parsing with `400`; exactly 64 MiB is accepted.", and `backend/SPEC.md:200` says "the inclusive 64 MiB file is accepted". `compose.yaml:49-50` publishes only the frontend port, so every deployed `/api` request passes that proxy; `docs/architecture.md:32` describes Nginx proxying `/api` requests to the backend.

## Scope and contract

- The existing defect: the deployed Nginx proxy rejects request bodies above 6 MB, so a transfer file between 6 MB and 64 MiB fails with `413` instead of reaching the documented `400`/`409` validation or a successful import.
- Correct the deployment configuration so the reverse proxy accepts every request body that the specifications allow. The largest documented request body is a 64 MiB transfer file plus multipart overhead, and the backend multipart limit in `backend/src/main/resources/application.yml` is `max-file-size: 64MB` and `max-request-size: 65MB`.
- Keep existing behavior for the 5 MiB model and pilot image uploads and for every smaller request unchanged. Do not change any product requirement, validation rule, status code, or limit stated in `docs/SPEC.md`, `backend/SPEC.md`, or `frontend/SPEC.md`.
- Do not weaken a specification to match the current configuration. The specifications are the source of truth.
- Do not change backend application code, API annotations, the generated contract, or frontend source.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Bug-T31.md`
- `harness/tickets/done/Bug-T31.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `frontend/nginx.conf` is outside the built-in commit-scope allowlist and is not listed in `harness/gates/commit-scope.java` `DECLARABLE_PATHS`. It needs an owner-authorized exact declarable-path extension before implementation.

## Mechanical checks

Durable automated tests:

- Add one durable assertion that reads `frontend/nginx.conf` and proves the effective `client_max_body_size` permits at least the 65 MiB request envelope the backend allows, so a later reduction fails the check. Name the test file and its assertion in the refined ticket.
- Keep a negative control beside it that a deliberately smaller value would fail the same assertion.

Standard project checks (retain only those that apply):

- Documentation-only or harness-only changes: no application build or test checks are required; state that explicitly. Harness changes must also run the documented gate self-tests in `harness/README.md` that read the changed files.
- For Markdown changes, run `git diff --check` and inspect the changed text for malformed structure.
- Before a commit containing Markdown files, confirm `frontend/node_modules/.bin/prettier` is available, run `make -o install format-markdown FILES="<exact repo-relative Markdown paths in the commit>"` from the repository root as the pre-commit step, and review the exact changed-file list. Run `git diff --check`.

## One-time manual verification

- Human-only check: in the Docker Compose deployment, upload one transfer file larger than 6 MiB and at most 64 MiB to `/data-transfer` import, and confirm Nginx forwards the request to the backend instead of answering `413`.

## Acceptance criteria

- A request body up to the documented 64 MiB transfer file plus multipart overhead reaches the backend through the deployed Nginx proxy instead of being rejected with `413`, and the durable configuration assertion covers the configured value.
- Every documented limit, status code, and validation rule in `docs/SPEC.md`, `backend/SPEC.md`, and `frontend/SPEC.md` stays unchanged, and the model and pilot image upload behavior is unchanged.
- The applicable project checks pass, and behavior outside the declared scope remains unchanged.
