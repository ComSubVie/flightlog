# Dev-T26. Add backend and frontend Docker health checks to Compose

When writing or editing human-written prose, follow the shared Simple English rule in `CLAUDE.md`.

## Execution profile

```json
{
  "lane": "full",
  "changeClass": "standard",
  "paths": ["backend/Dockerfile", "compose.yaml", "frontend/Dockerfile"],
  "checks": [
    {
      "cwd": ".",
      "argv": [
        "docker",
        "compose",
        "--env-file",
        ".env.example",
        "config",
        "--quiet"
      ]
    },
    {
      "cwd": ".",
      "argv": ["docker", "compose", "--env-file", ".env.example", "build"]
    }
  ]
}
```

## Intent

Docker Compose starts FlightLog's database, backend, and frontend. The backend image has a Docker health check, but the frontend image does not. Add health checks for both application containers and make Compose use their health status when starting dependent services.

## Scope and contract

- Keep a Docker `HEALTHCHECK` in the final backend image. Its local probe must report healthy only when the backend accepts connections on its application port. The existing TCP probe may be retained if it meets this requirement.
- Add a Docker `HEALTHCHECK` to the final frontend image. It must make a local HTTP request to Nginx on port 80 for `/` and report healthy only when the request succeeds.
- Use only tools available in each final image. Do not add runtime packages or depend on external network access for either check.
- Update `compose.yaml` so Compose uses the image health checks without disabling or replacing them. Keep the backend dependent on a healthy database and the frontend dependent on a healthy backend. Compose must report the health status of both application services.
- Keep the existing database health check, service names, frontend port mapping, and Nginx route to the backend unchanged.
- Do not change application code, product behavior, API contracts, or database configuration.
- Prerequisites: None.

### Lesson provenance

- None.

### Scope-gate allowances

Reserved Orchestrator-closeout-only paths (not implementation deliverables; Implementors must not edit, stage, or commit them under these allowances):

- `harness/plan.md`
- `harness/tickets/Dev-T26.md`
- `harness/tickets/done/Dev-T26.md`

Additional Orchestrator-closeout-only paths:

- None.

Additional implementation paths:

- `backend/Dockerfile`
- `compose.yaml`
- `frontend/Dockerfile`

## Mechanical checks

For full execution, the Evaluator reruns the applicable checks.

Durable automated tests:

- `compose-config-validity`: from the repository root, run `docker compose --env-file .env.example config --quiet` and confirm that Compose accepts the configuration.
- `compose-image-build`: from the repository root, run `docker compose --env-file .env.example build` and confirm that both application images build. The Dockerfiles run their existing backend and frontend test, style, typecheck, and build steps.

Standard project checks:

- Run `docker compose --env-file .env.example config --quiet` and `docker compose --env-file .env.example build` from the repository root. The image builds run the backend and frontend checks; separate host-side project checks are not required for these Dockerfile-only changes.
- `compose-topology-review`: review `compose.yaml` and `frontend/nginx.conf` to confirm that the dependency conditions use `service_healthy` for database-to-backend and backend-to-frontend startup, Compose does not override either application's image health check, and the database health check, service names, frontend port mapping, and Nginx-to-backend route are unchanged.
- Before commit, format this ticket and `harness/plan.md` with `make -o install format-markdown FILES="harness/tickets/Dev-T26.md harness/plan.md"` from the repository root. Then run `git diff --check`.

## One-time manual verification

The runtime health check is manual-only because the repository has no automated test suite that starts these images with a Docker engine and reads their health states.

Run the following as `compose-runtime-health`:

1. If `.env` does not exist, copy `.env.example` to `.env`. If it exists, keep its values and add only missing variables. Replace example passwords and secrets with local values.
2. Run `docker compose up --build -d --wait`.
3. Run `docker compose ps`. Confirm that `database`, `backend`, and `frontend` report healthy.
4. Open the frontend on the port set by `FLIGHTLOG_PORT` (8081 by default). Confirm that the application page loads.
5. Review the effective Compose configuration and confirm that the backend waits for a healthy database and the frontend waits for a healthy backend.
6. Run `docker compose down` without `-v`.

## Acceptance criteria

- The final backend and frontend images each define a working Docker health check. The backend check probes its local application port; the frontend check confirms a successful local HTTP request to Nginx at `/`. The image build and `compose-runtime-health` manual check verify these outcomes.
- Compose uses those image health checks, reports both application services as healthy after startup, and starts the backend and frontend only after their declared dependencies are healthy. The configuration review and `compose-runtime-health` manual check verify these outcomes.
- The database health check, frontend port mapping, service names, and Nginx-to-backend route remain unchanged. `compose-topology-review` verifies these preservation requirements.
- Both application images build, their existing checks pass, the Compose configuration is valid, and Markdown formatting and `git diff --check` pass.

## Optional: Specification changes

None.
