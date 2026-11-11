# FlightLog

## Build, test and run

Requires Docker with Compose.

```sh
cp .env.example .env   # set the initial admin account and JWT secret
docker compose up --build
```

The image builds run backend tests and Checkstyle plus frontend typecheck and tests; a failure aborts the build. The UI is served at http://localhost:8081 (`FLIGHTLOG_PORT`) and proxies `/api` to the backend. Sign in with `FLIGHTLOG_BOOTSTRAPADMIN_USERNAME` / `FLIGHTLOG_BOOTSTRAPADMIN_PASSWORD`.

## Real-browser checks

With frontend dependencies installed and a local bootstrap administrator configured in the root `.env`, run `npm run browser-check` from `frontend/`. The command starts an isolated in-memory backend, the Vite frontend, and local Chrome; it requires ports 8080 and 5173 to be free and cleans up only the processes and temporary browser profile it creates. It reports an explicit result for ADMIN, PILOT, and VIEWER scenarios. New browser-check accounts and sample records are synthetic and disappear when the backend process stops. If Chrome is installed outside a standard location, set `CHROME_BIN` to its executable path. The runner and its lifecycle failure checks use Node.js built-ins and add no packages.
