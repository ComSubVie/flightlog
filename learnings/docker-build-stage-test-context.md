# Docker Build-Stage Test Context

Docker build-stage tests can depend on the build user and files copied from the repository.

## What Happened

Dev-T26 used `frontend/Dockerfile` in run `Dev-T26-20261209-143301`. Its build stage ran as root. A browser-check test that asserts non-root process behavior failed, and a Makefile test could not find `/workspace/Makefile`. The Implementor and Evaluator reproduced the baseline failure on commit `8999317` and the fixed result on commit `de1347516bd4003079819818c9ab9d7fba51b325`. The build image now copies the Makefile and runs tests as the `node` user.

## Takeaway

Before a Docker image build gates on tests, copy every repository file that tests read and run tests as the intended non-root user. Rebuild with a fresh cache when the test result depends on process identity or build-context files.

## History

- 2026-12-09 (Dev-T26, run Dev-T26-20261209-143301, Implementor and Evaluator): Verified the build-stage user and repository-context requirements and the fix in `frontend/Dockerfile`.
