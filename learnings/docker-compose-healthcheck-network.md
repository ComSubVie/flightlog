# Docker Compose Health Check Network

A container's health check and startup context should use its Compose network for proxy services.

## What Happened

Dev-T26 used run `Dev-T26-20261209-143301` to verify the frontend image with Nginx and Compose. A standalone frontend container could not start because Nginx could not resolve `backend:8080`. The same frontend was healthy when started in the full Compose stack, where Compose DNS provided the backend host.

## Takeaway

Test proxy-container health in the same Docker network used in deployment. A standalone startup failure may come from an unresolved upstream host, not from the container's local `/` health check.

## History

- 2026-12-09 (Dev-T26, run Dev-T26-20261209-143301, Evaluator): Reproduced standalone Nginx DNS failure and verified frontend health in the Compose stack.
